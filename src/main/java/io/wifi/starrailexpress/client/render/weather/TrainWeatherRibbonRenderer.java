/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.client.render.weather;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * 雪 / 沙尘的 2D 飘带层：用几何体（贴着车体的一圈长条四边形，滚动 UV）补足体积感，
 * 让「雪很大」不必靠堆几千颗粒子来达成。
 *
 * <p>绘制思路：以地图的游玩区（车体）为基准，向外一层层铺竖直幕布 + 顶面，
 * 每层沿列车前进方向切成 4 格一段的长条；U 沿前进方向滚动、V 按跨距取贴图，
 * 两端按距离渐隐，逐顶点采样光照贴图，让飘带吃场景明暗。
 *
 * <p>贴图是纯白的雪点（512×256，2:1），颜色全部由顶点色决定：雪用白，沙尘用具
 * {@code SandParticle} 同款的沙黄色，这样两种天气共用一张贴图也不会串色。
 *
 * <p>所有参数来自 {@link SREClientConfig} 的 weather 分类；室内层用
 * {@link WeatherBlend} 的内外过渡系数淡入淡出，进出车厢时不会硬闪。
 */
public final class TrainWeatherRibbonRenderer {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("starrailexpress",
            "textures/environment/train_snow_ribbon.png");

    /** 雪：保持贴图原色（粒子也是纯白）。 */
    private static final int SNOW_R = 255;
    private static final int SNOW_G = 255;
    private static final int SNOW_B = 255;
    /**
     * 沙尘：与 {@code SandParticle} 的 rCol/gCol/bCol（0.76~0.91 / 0.65~0.80 / 0.45~0.55）取中值，
     * 否则同一张白贴图会在沙尘暴里刷出「白雪」，和沙尘粒子对不上。
     */
    private static final int SAND_R = 214;
    private static final int SAND_G = 186;
    private static final int SAND_B = 132;

    private static final int MAX_OUTSIDE_LAYERS = 3;
    private static final int MAX_INSIDE_LAYERS = 2;
    /** 每层 3 条飘带（两侧 + 顶面），相位按固定种子预生成，避免每帧取随机数。 */
    private static final int FACES_PER_LAYER = 3;
    private static final Phase[] PHASES = createPhases((MAX_OUTSIDE_LAYERS + MAX_INSIDE_LAYERS) * FACES_PER_LAYER);

    /** 复用的光照采样坐标：每帧上千个顶点，避免逐个 new BlockPos。 */
    private static final BlockPos.MutableBlockPos LIGHT_SAMPLE = new BlockPos.MutableBlockPos();
    /**
     * 飘带滚动时钟（单位 tick），由每帧真实时长累加，不依赖任何会被服务端覆盖的计数器。
     */
    private static double SCROLL_TICKS;

    /** 单段长度（格）：越小越贴合曲线，越大越省顶点。 */
    private static final double SEGMENT_LENGTH = 4.0D;
    /** 贴图平铺尺寸（格），必须与贴图的 2:1 比例一致（512×256）。 */
    private static final double TILE_WIDTH = 16.0D;
    private static final double TILE_HEIGHT = 8.0D;
    /** 两端渐隐宽度（格），避免飘带边缘出现硬切。 */
    private static final double END_FADE = 8.0D;
    /** V 方向每秒漂移量，模拟雪花下落。 */
    private static final double FALL_SPEED = 0.06D;
    private static final double HULL_PADDING = 0.75D;
    private static final double VIEW_RANGE = 40.0D;
    private static final double OUTSIDE_FIRST_DISTANCE = 2.0D;
    private static final double OUTSIDE_SPACING = 3.5D;
    private static final double INSIDE_FIRST_DISTANCE = 0.5D;
    private static final double INSIDE_SPACING = 4.0D;

    private TrainWeatherRibbonRenderer() {
    }

    private record Phase(double u, double v, double speedScale) {
    }

    private static Phase[] createPhases(int count) {
        java.util.Random random = new java.util.Random(0x5A1E7B3DL);
        Phase[] phases = new Phase[count];
        for (int i = 0; i < count; i++) {
            phases[i] = new Phase(random.nextDouble(), random.nextDouble(), 0.85D + random.nextDouble() * 0.3D);
        }
        return phases;
    }

    /**
     * 飘带坐标系：把水平面拆成「前进方向（along）」与「横向（cross）」两个轴，
     * 地图的滚动轴决定哪个世界轴是 along，这样 X 向列车与 Z 向列车共用同一套绘制代码。
     */
    private record Hull(double alongMin, double alongMax, double crossMin, double crossMax,
                        double minY, double maxY, boolean alongZ) {
        float x(double along, double cross) {
            return (float) (alongZ ? cross : along);
        }

        float z(double along, double cross) {
            return (float) (alongZ ? along : cross);
        }
    }

    public static void register() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(TrainWeatherRibbonRenderer::render);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            WeatherBlend.reset();
            SCROLL_TICKS = 0.0D;
        });
    }

    private static void render(WorldRenderContext context) {
        SREClientConfig config = SREClientConfig.instance();
        // 客户端总开关关闭时，雪/沙尘的移动幕布整体不画
        if (!config.enableMapWeather || !config.weatherRibbons) {
            return;
        }
        ClientLevel level = context.world();
        PoseStack matrices = context.matrixStack();
        if (level == null || matrices == null) {
            return;
        }
        if (!SREClient.isTrainMoving() || SREClient.trainComponent == null || SREClient.areaComponent == null) {
            return;
        }

        AreasWorldComponent areas = SREClient.areaComponent;
        AreasSettings settings = areas.areasSettings;
        if (settings == null) {
            return;
        }
        boolean snow = SREClient.trainComponent.isSnowing() && settings.snowEnabled;
        boolean sand = SREClient.trainComponent.isSandEnabled() && settings.sandEnabled;
        if (!snow && !sand) {
            return;
        }

        AABB play = areas.getPlayArea();
        if (play.getXsize() < 1.0D || play.getZsize() < 1.0D) {
            return;
        }

        Vec3 camera = context.camera().getPosition();
        boolean alongZ = areas.getSceneScroll() == AreasWorldComponent.ScrollAxis.Z;
        double cameraAlong = alongZ ? camera.z : camera.x;
        double cameraCross = alongZ ? camera.x : camera.z;
        // 横向范围夹到相机附近：游玩区可能是整张地图，飘带只该贴着玩家这一截车体铺
        double crossMin = Math.max(alongZ ? play.minX : play.minZ, cameraCross - 16.0D);
        double crossMax = Math.min(alongZ ? play.maxX : play.maxZ, cameraCross + 16.0D);
        if (crossMax - crossMin < 2.0D) {
            crossMin = cameraCross - 6.0D;
            crossMax = cameraCross + 6.0D;
        }
        Hull hull = new Hull(
                alongZ ? play.minZ : play.minX,
                alongZ ? play.maxZ : play.maxX,
                crossMin,
                crossMax,
                play.minY,
                play.maxY,
                alongZ);

        double crossReach = VIEW_RANGE + OUTSIDE_FIRST_DISTANCE + MAX_OUTSIDE_LAYERS * OUTSIDE_SPACING;
        // 相机离车体太远就整层跳过：飘带只是车厢附近的氛围层
        if (camera.y < hull.minY - VIEW_RANGE || camera.y > hull.maxY + VIEW_RANGE
                || cameraCross < hull.crossMin - crossReach || cameraCross > hull.crossMax + crossReach) {
            return;
        }

        // 长车厢没必要整条画：只取相机前后 VIEW_RANGE 内的那一段
        double alongMin = Math.max(hull.alongMin, cameraAlong - VIEW_RANGE);
        double alongMax = Math.min(hull.alongMax, cameraAlong + VIEW_RANGE);
        if (alongMax - alongMin < 1.0D) {
            return;
        }

        float opacity = Mth.clamp(config.weatherRibbonOpacityPercent / 100.0F, 0.0F, 1.0F);
        if (opacity < 0.01F) {
            return;
        }
        double speed = Math.max(0.0D, config.weatherRibbonSpeedPercent / 100.0D);
        RenderType type = config.emissiveWeatherRibbons
                ? RenderType.entityTranslucentEmissive(TEXTURE)
                : RenderType.entityTranslucent(TEXTURE);

        // 动画时钟用每帧真实时长累加：
        // level.getGameTime() 是「客户端本地自增 + 服务端每 20 tick 用时间包覆盖」的计数，
        // 客户端跑得比服务端快时每次覆盖都会把计数往回拉，飘带就会「走一段、倒跳一下」；
        // trainComponent.getTime() 同样是每 10 秒被服务端覆盖一次，同样会顿卡。
        SCROLL_TICKS += Mth.clamp(context.tickCounter().getRealtimeDeltaTicks(), 0.0F, 5.0F);
        double tick = SCROLL_TICKS;

        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer vertices = buffers.getBuffer(type);
        // 世界渲染事件里的 pose 只含相机旋转，这里手动补上相机平移，顶点照常写世界坐标
        Matrix4f matrix = new Matrix4f(matrices.last().pose())
                .translate((float) -camera.x, (float) -camera.y, (float) -camera.z);

        float insideOpacity = opacity * WeatherBlend.inside();
        if (snow) {
            drawWeatherLayers(vertices, matrix, level, hull, alongMin, alongMax, tick, speed,
                    opacity, insideOpacity, SNOW_R, SNOW_G, SNOW_B);
        }
        if (sand) {
            drawWeatherLayers(vertices, matrix, level, hull, alongMin, alongMax, tick, speed,
                    opacity, insideOpacity, SAND_R, SAND_G, SAND_B);
        }

        buffers.endBatch(type);
    }

    /** 一种天气的内外两层幕布：室外层常驻，室内层按能见度淡入淡出。 */
    private static void drawWeatherLayers(VertexConsumer vertices, Matrix4f matrix, ClientLevel level, Hull hull,
            double alongMin, double alongMax, double tick, double speed,
            float opacity, float insideOpacity, int tintR, int tintG, int tintB) {
        drawStack(vertices, matrix, level, hull, alongMin, alongMax, tick, speed,
                MAX_OUTSIDE_LAYERS, OUTSIDE_FIRST_DISTANCE, OUTSIDE_SPACING, opacity, 0, tintR, tintG, tintB);
        if (insideOpacity >= 0.01F) {
            drawStack(vertices, matrix, level, hull, alongMin, alongMax, tick, speed,
                    MAX_INSIDE_LAYERS, INSIDE_FIRST_DISTANCE, INSIDE_SPACING, insideOpacity,
                    MAX_OUTSIDE_LAYERS, tintR, tintG, tintB);
        }
    }

    private static void drawStack(VertexConsumer vertices, Matrix4f matrix, ClientLevel level, Hull hull,
            double alongMin, double alongMax, double tick, double speed,
            int layers, double firstDistance, double spacing, float opacity, int phaseLayerBase,
            int tintR, int tintG, int tintB) {
        // 由远及近绘制，混合顺序更接近物理直觉
        for (int layer = layers - 1; layer >= 0; layer--) {
            double distance = firstDistance + layer * spacing;
            double minY = hull.minY - HULL_PADDING;
            double maxY = hull.maxY + HULL_PADDING + distance;
            double crossNear = hull.crossMin - distance;
            double crossFar = hull.crossMax + distance;
            int base = (phaseLayerBase + layer) * FACES_PER_LAYER;

            drawSideStrip(vertices, matrix, level, hull, alongMin, alongMax, tick, speed,
                    minY, maxY, crossNear, opacity, PHASES[base], tintR, tintG, tintB);
            drawSideStrip(vertices, matrix, level, hull, alongMin, alongMax, tick, speed,
                    minY, maxY, crossFar, opacity, PHASES[base + 1], tintR, tintG, tintB);
            drawTopStrip(vertices, matrix, level, hull, alongMin, alongMax, tick, speed,
                    maxY, crossNear, crossFar, opacity, PHASES[base + 2], tintR, tintG, tintB);
        }
    }

    /** 竖直幕布：沿前进方向延伸，纵向跨越 minY..maxY，横向固定在 cross。 */
    private static void drawSideStrip(VertexConsumer vertices, Matrix4f matrix, ClientLevel level, Hull hull,
            double alongMin, double alongMax, double tick, double speed,
            double minY, double maxY, double cross, float opacity, Phase phase,
            int tintR, int tintG, int tintB) {
        double spanY = maxY - minY;
        if (spanY <= 0.0D) {
            return;
        }

        double uOrigin = scrollOrigin(alongMin, tick, speed, phase, TILE_WIDTH);
        double vOrigin = scrollOrigin(0.0D, tick, speed, phase, TILE_HEIGHT) - TILE_HEIGHT;
        vOrigin -= Math.floor(vOrigin);
        float v0 = (float) vOrigin;
        float v1 = (float) (vOrigin + spanY / TILE_HEIGHT);

        double along = alongMin;
        while (along < alongMax) {
            double next = Math.min(alongMax, (Math.floor(along / SEGMENT_LENGTH) + 1.0D) * SEGMENT_LENGTH);
            float u0 = (float) (uOrigin + (along - alongMin) / TILE_WIDTH);
            float u1 = (float) (uOrigin + (next - alongMin) / TILE_WIDTH);
            int alpha0 = edgeAlpha(along, alongMin, alongMax, opacity);
            int alpha1 = edgeAlpha(next, alongMin, alongMax, opacity);

            vertex(vertices, matrix, level, hull.x(along, cross), minY, hull.z(along, cross), u0, v0, alpha0,
                    tintR, tintG, tintB);
            vertex(vertices, matrix, level, hull.x(next, cross), minY, hull.z(next, cross), u1, v0, alpha1,
                    tintR, tintG, tintB);
            vertex(vertices, matrix, level, hull.x(next, cross), maxY, hull.z(next, cross), u1, v1, alpha1,
                    tintR, tintG, tintB);
            vertex(vertices, matrix, level, hull.x(along, cross), maxY, hull.z(along, cross), u0, v1, alpha0,
                    tintR, tintG, tintB);

            along = next;
        }
    }

    /** 顶面幕布：固定高度，横向铺满 crossNear..crossFar。 */
    private static void drawTopStrip(VertexConsumer vertices, Matrix4f matrix, ClientLevel level, Hull hull,
            double alongMin, double alongMax, double tick, double speed,
            double y, double crossNear, double crossFar, float opacity, Phase phase,
            int tintR, int tintG, int tintB) {
        double spanCross = crossFar - crossNear;
        if (spanCross <= 0.0D) {
            return;
        }

        double uOrigin = scrollOrigin(alongMin, tick, speed, phase, TILE_WIDTH);
        float v0 = (float) phase.v();
        float v1 = (float) (phase.v() + spanCross / TILE_HEIGHT);

        double along = alongMin;
        while (along < alongMax) {
            double next = Math.min(alongMax, (Math.floor(along / SEGMENT_LENGTH) + 1.0D) * SEGMENT_LENGTH);
            float u0 = (float) (uOrigin + (along - alongMin) / TILE_WIDTH);
            float u1 = (float) (uOrigin + (next - alongMin) / TILE_WIDTH);
            int alpha0 = edgeAlpha(along, alongMin, alongMax, opacity);
            int alpha1 = edgeAlpha(next, alongMin, alongMax, opacity);

            vertex(vertices, matrix, level, hull.x(along, crossNear), y, hull.z(along, crossNear), u0, v0, alpha0,
                    tintR, tintG, tintB);
            vertex(vertices, matrix, level, hull.x(next, crossNear), y, hull.z(next, crossNear), u1, v0, alpha1,
                    tintR, tintG, tintB);
            vertex(vertices, matrix, level, hull.x(next, crossFar), y, hull.z(next, crossFar), u1, v1, alpha1,
                    tintR, tintG, tintB);
            vertex(vertices, matrix, level, hull.x(along, crossFar), y, hull.z(along, crossFar), u0, v1, alpha0,
                    tintR, tintG, tintB);

            along = next;
        }
    }

    /** U/V 起点：按时间滚动后取小数部分，保证贴图无缝循环。 */
    private static double scrollOrigin(double origin, double tick, double speed, Phase phase, double tile) {
        double value = origin / tile + phase.u() + phase.v() - tick * speed * phase.speedScale() / tile;
        return value - Math.floor(value);
    }

    /** 两端按距离渐隐：飘带在玩家/视锥边缘不会出现硬边。 */
    private static int edgeAlpha(double along, double alongMin, double alongMax, float opacity) {
        double edge = Math.min(along - alongMin, alongMax - along);
        return (int) (255.0D * opacity * Mth.clamp(edge / END_FADE, 0.0D, 1.0D));
    }

    private static void vertex(VertexConsumer vertices, Matrix4f matrix, ClientLevel level,
            float x, double y, float z, float u, float v, int alpha,
            int tintR, int tintG, int tintB) {
        LIGHT_SAMPLE.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
        int light = LightTexture.pack(
                level.getBrightness(LightLayer.BLOCK, LIGHT_SAMPLE),
                Math.max(10, level.getBrightness(LightLayer.SKY, LIGHT_SAMPLE)));
        vertices.addVertex(matrix, x, (float) y, z)
                .setColor(tintR, tintG, tintB, Math.max(0, alpha))
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(0.0F, 1.0F, 0.0F);
    }
}
