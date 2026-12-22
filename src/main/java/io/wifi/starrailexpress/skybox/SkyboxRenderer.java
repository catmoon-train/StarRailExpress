package io.wifi.starrailexpress.skybox;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.jiangnan.client.JiangnanRenderArea;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;

/**
 * 地图天空盒渲染器。
 *
 * <p>在以摄像机为中心的单位球面上按方向生成天空，地图与空间站复用同一份静态网格。
 *
 * <p>是否启用、启用哪一种，都由地图配置 {@link AreasSettings#skyboxEnabled} 与
 * {@link AreasSettings#skyboxType} 决定；这里每帧现读，不缓存设置对象。
 */
public final class SkyboxRenderer {

    /** 球面细分数：经向（水平）与纬向（垂直）。 */
    private static final int LON_SEGMENTS = 48;
    private static final int LAT_SEGMENTS = 24;
    @Nullable
    private static VertexBuffer skySphere;

    /** 「已开始」的滞回标记，避免 gameStatus 抖动导致天空盒闪烁。 */
    private static boolean startedLatch = false;

    /** 与原版天空一致，按当前镜头实体判断，不受直觉夜视影响。 */
    public static boolean isSkyBlockedByEffects(Camera camera) {
        return camera.getEntity() instanceof LivingEntity entity
                && (entity.hasEffect(MobEffects.BLINDNESS) || entity.hasEffect(MobEffects.DARKNESS));
    }

    private SkyboxRenderer() {
    }

    /** 当前镜头是否有可由原版管线绘制的自定义天空盒。 */
    public static boolean isActive() {
        Minecraft mc = Minecraft.getInstance();
        return currentType(mc, mc.gameRenderer.getMainCamera()) != null && SkyboxShaders.getSkyboxShader() != null;
    }

    /**
     * 忽略 Iris 光影开关，仅按游戏状态与地图配置返回当前激活的天空盒类型（供 Iris 兼容管线使用）。
     */
    @Nullable
    public static SkyboxType currentActiveTypeIgnoringIris() {
        Minecraft mc = Minecraft.getInstance();
        return currentType(mc, mc.gameRenderer.getMainCamera());
    }

    /**
     * 游戏是否已经开始。
     *
     * <p>用 CCA 里同步到客户端的 {@code gameStatus} 判定（与服务端
     * {@code GameUtils.isGameStarted} 的时机基本一致），这样多人服务器上也能用。
     *
     * <p>只有「未开始」（{@code INACTIVE}）和「等待开局」（{@code STARTING}）算没开始：
     * 初始化中、进行中、结算中玩家都已经身处该地图，天空盒应当生效。
     *
     * <p>这里带了滞回：客户端偶尔会收到乱序的同步包，让状态在
     * {@code ACTIVE} 与 {@code STARTING} 之间来回跳，进而让天空盒闪烁。
     * 所以一旦进入「进行中」就保持生效，只有明确回到 {@code INACTIVE} 才复位。
     */
    private static boolean isGameStarted() {
        var game = SREClient.gameComponent;
        if (game == null) {
            return false;
        }
        var status = game.getGameStatus();
        if (status == SREGameWorldComponent.GameStatus.INACTIVE) {
            startedLatch = false;
        } else if (status != SREGameWorldComponent.GameStatus.STARTING) {
            startedLatch = true;
        }
        return startedLatch;
    }

    /**
     * 渲染当前地图的天空盒。
     *
     * @param modelView   当前视图矩阵（LevelRenderer 传入）
     * @param projection  当前投影矩阵
     * @param camera      当前摄像机
     * @param partialTick 客户端插值 tick
     * @return true 表示天空盒已接管天空，调用方应当取消原版天空渲染
     */
    public static boolean render(Matrix4f modelView, Matrix4f projection, Camera camera, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        SkyboxType type = currentType(mc, camera);
        if (type == null) {
            return false;
        }
        ShaderInstance shader = SkyboxShaders.getSkyboxShader();
        if (shader == null) {
            return false;
        }

        ClientLevel level = mc.level;
        // 球面必须整个落在远裁剪面之内，否则会被裁掉；留 10% 余量。
        float far = mc.gameRenderer.getDepthFar();
        float radius = Math.max(1.0F, far * 0.9F);

        RenderSystem.getModelViewStack().pushMatrix();
        // 球体半径由矩阵控制，视距改变无需重建网格；仅保留视图旋转，避免远坐标抖动。
        RenderSystem.getModelViewStack().set(modelView).setTranslation(0.0F, 0.0F, 0.0F).scale(radius);
        RenderSystem.applyModelViewMatrix();
        // 与原版一致：透视投影 + 按到原点距离排序
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        // 与原版天空一致：只写颜色不写深度，深度测试保持开启。
        // 这样无论天空在地形之前还是之后绘制，被地形遮挡的部分都会正确显示地形。
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        SkyboxType.Style style = type.getStyle();
        RenderSystem.setShader(() -> shader);
        try {
            // 全部程序化：把该类型的参数写进 shader（配色、银河带、星点密度、流星强度等）
            float time = level == null ? 0.0F : (level.getGameTime() + partialTick) * 0.05F;
            applyStyleUniforms(shader, style, time, 1.0F);
            drawUnitSphere(shader);
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
        return true;
    }

    /**
     * 将 {@link SkyboxType.Style} 的全部程序化天空参数写入给定着色器（原版天空盒与 Iris 兼容天空盒共用）。
     */
    public static void applyStyleUniforms(ShaderInstance shader, SkyboxType.Style style, float time, float intensity) {
        float daylight = 0.0F;
        float sunset = 0.0F;
        if (style.mode() == 6.0F) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                float tick = mc.getTimer().getGameTimeDeltaPartialTick(true);
                daylight = (float) Math.max(0, Math.cos(mc.level.getSunAngle(tick)));
                sunset = Math.max(0.0F, 1.0F - Math.abs((mc.level.getDayTime() % 24000L + tick) - 12000) / 1700);
                sunset = sunset * sunset * (3 - 2 * sunset);
                // 飞鸟的所有周期均整除一小时；先取模再插值，避免长时间运行后丢失精度。
                time = (mc.level.getGameTime() % 72_000L + tick) / 20.0F;
            }
        }
        shader.safeGetUniform("Time").set(time);
        shader.safeGetUniform("Intensity").set(intensity);
        shader.safeGetUniform("SreVoidA")
                .set((float) style.voidA().x, (float) style.voidA().y, (float) style.voidA().z);
        shader.safeGetUniform("SreVoidB")
                .set((float) style.voidB().x, (float) style.voidB().y, (float) style.voidB().z);
        shader.safeGetUniform("SreNebA")
                .set((float) style.nebA().x, (float) style.nebA().y, (float) style.nebA().z);
        shader.safeGetUniform("SreNebB")
                .set((float) style.nebB().x, (float) style.nebB().y, (float) style.nebB().z);
        shader.safeGetUniform("SreNebC")
                .set((float) style.nebC().x, (float) style.nebC().y, (float) style.nebC().z);
        shader.safeGetUniform("SreHaloColor")
                .set((float) style.haloColor().x, (float) style.haloColor().y, (float) style.haloColor().z);
        shader.safeGetUniform("SreBandDir")
                .set((float) style.bandDir().x, (float) style.bandDir().y, (float) style.bandDir().z);
        shader.safeGetUniform("SreParams0")
                .set(style.bandWidth(), style.bandStr(), style.nebScale(), style.nebStr());
        shader.safeGetUniform("SreParams1")
                .set(style.starScale(), style.starDens(), style.starBright(), style.haloStr());
        shader.safeGetUniform("SreMeteorStr").set(style.meteorStr());
        // 渲染模式：0 = 深空银河，1 = 云隙光，2 = 黑洞，3 = 东方快车夜雪，4 = 太极，5 = 江南水墨山水，6 = 青溪红日
        shader.safeGetUniform("SreMode").set(style.mode(), daylight, sunset, 0.0F);
        if (style.mode() > 4.5F) {
            shader.safeGetUniform("SreParams2").set(style.taiji(), style.haloStr(), style.bandWidth(), style.meteorStr());
        } else if (style.mode() > 1.5F) {
            // 黑洞及其之后的模式额外参数：SreParams2 = (-, -, 引力透镜/图案强度, 光子环强度)
            shader.safeGetUniform("SreParams2").set(0.0F, 0.0F, style.taiji(), style.meteorStr());
        } else {
            shader.safeGetUniform("SreParams2").set(0.0F, 0.0F, 0.0F, 0.0F);
        }
        // 太极图案：只在 mode = 4 时启用，避免 mode >= 5 的扩展模式误触太极分支。
        if (style.mode() > 3.5F && style.mode() < 4.5F) {
            shader.safeGetUniform("SreTaiji").set(1.0F, style.taiji(), 0.0F, 0.0F);
        } else {
            shader.safeGetUniform("SreTaiji").set(0.0F, 1.6F, 0.0F, 0.0F);
        }
    }

    /**
     * 读取当前地图配置里指定的天空盒类型。
     *
     * @return null 表示未启用天空盒（或类型为空），此时应保留原版天空
     */
    @Nullable
    private static SkyboxType currentType(Minecraft mc, Camera camera) {
        if (mc.level == null) {
            return null;
        }
        var areas = AreasWorldComponent.KEY.get(mc.level);
        AreasSettings settings = areas.areasSettings;
        // 即使此帧没有可用天空盒，也维护既有开局滞回状态。
        boolean started = isGameStarted();
        // 客户端总开关：关闭后即使地图配置了特殊天空盒，也只画原版天空。
        if (!SREClientConfig.instance().enableMapSkybox || settings == null || !settings.skyboxEnabled
                || settings.skyboxType == null) {
            return null;
        }
        SkyboxType type = settings.skyboxType;
        if (type == SkyboxType.QINGXI_RED_SUN) {
            // 地图配置生效时即可预览，不依赖江南生成地图的 ID 或玩家药水。
            return camera.getFluidInCamera() == FogType.NONE ? type : null;
        }
        // 江南水墨丹青是通用天空盒，任何地图都能用；
        // 但在江南水乡地图里，远山在等待开局时也绘制，水墨天空必须与它使用同一空间范围（并避开水中宿雾）。
        // 不满足这个特例时，一律按通用天空盒处理，与其他类型一样在开局后生效。
        if (type == SkyboxType.JIANGNAN_SHANSHUI
                && JiangnanRenderArea.activeAreas(mc.level, camera) != null) {
            return camera.getFluidInCamera() == FogType.NONE ? type : null;
        }
        return started && type != SkyboxType.NONE ? type : null;
    }

    /** 地图和主城共用单位球。调用方在视图矩阵中设置半径，传入当前资源加载周期的着色器。 */
    public static void drawUnitSphere(ShaderInstance shader) {
        try {
            if (skySphere == null) {
                BufferBuilder buf = Tesselator.getInstance()
                        .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                buildUnitSphere(buf);
                skySphere = new VertexBuffer(VertexBuffer.Usage.STATIC);
                skySphere.bind();
                skySphere.upload(buf.buildOrThrow());
            } else {
                skySphere.bind();
            }
            skySphere.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), shader);
        } catch (RuntimeException | Error failure) {
            releaseSkySphere();
            throw failure;
        } finally {
            VertexBuffer.unbind();
        }
    }

    static void releaseSkySphere() {
        if (skySphere != null) {
            skySphere.close();
            skySphere = null;
        }
    }

    private static void buildUnitSphere(BufferBuilder buf) {
        // 纬度带从北极一直铺到南极：i=0 的 theta0 正好是 +90°，i=LAT-1 的 theta1 是 -90°。
        // 早先用的 (i+0.5)/LAT 让两极各缺了 3.75° 的球冠，抬头看天顶就是一个黑洞。
        for (int i = 0; i < LAT_SEGMENTS; i++) {
            double theta0 = Math.PI * (0.5 - (double) i / LAT_SEGMENTS);
            double theta1 = Math.PI * (0.5 - (double) (i + 1) / LAT_SEGMENTS);
            float sinT0 = (float) Math.sin(theta0);
            float cosT0 = (float) Math.cos(theta0);
            float sinT1 = (float) Math.sin(theta1);
            float cosT1 = (float) Math.cos(theta1);

            for (int j = 0; j < LON_SEGMENTS; j++) {
                double phi0 = 2.0 * Math.PI * j / LON_SEGMENTS;
                double phi1 = 2.0 * Math.PI * (j + 1) / LON_SEGMENTS;

                float x00 = (float) Math.sin(phi0) * cosT0;
                float z00 = (float) -Math.cos(phi0) * cosT0;
                float x10 = (float) Math.sin(phi1) * cosT0;
                float z10 = (float) -Math.cos(phi1) * cosT0;
                float x11 = (float) Math.sin(phi1) * cosT1;
                float z11 = (float) -Math.cos(phi1) * cosT1;
                float x01 = (float) Math.sin(phi0) * cosT1;
                float z01 = (float) -Math.cos(phi0) * cosT1;

                buf.addVertex(x00, sinT0, z00).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                buf.addVertex(x10, sinT0, z10).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                buf.addVertex(x11, sinT1, z11).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                buf.addVertex(x01, sinT1, z01).setColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }
    }
}
