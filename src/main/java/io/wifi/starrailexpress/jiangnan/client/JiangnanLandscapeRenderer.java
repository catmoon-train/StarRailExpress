package io.wifi.starrailexpress.jiangnan.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.compat.IrisHelper;
import io.wifi.starrailexpress.jiangnan.gen.JiangnanWaterwaySpec;
import io.wifi.starrailexpress.skybox.SkyboxRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/** 360° 多层 3D 视差山水环景网格（外江镜面、三层青黛奇峰、云带、孤帆与归雁）。 */
public final class JiangnanLandscapeRenderer {
    private static final RenderType SAFE_FALLBACK_TYPE = RenderType.create(
            "sre_jiangnan_landscape_safe",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES,
            131072,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                    .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
                    .setOutputState(RenderStateShard.MAIN_TARGET)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    @Nullable
    private static ShaderInstance meshShader;
    @Nullable
    private static VertexBuffer staticLandscapeVbo;
    private static int cachedWidth;

    private JiangnanLandscapeRenderer() {
    }

    public static void register() {
        CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(
                SRE.id("jiangnan_shanshui_mesh"),
                DefaultVertexFormat.POSITION_TEX_COLOR,
                loaded -> meshShader = loaded));
        // 在半透明水面与 Iris 的不透明深度快照之前写入远景，避免后续天空合成盖住山水。
        WorldRenderEvents.BEFORE_ENTITIES.register(JiangnanLandscapeRenderer::render);
    }

    public static void release() {
        if (staticLandscapeVbo != null) {
            staticLandscapeVbo.close();
            staticLandscapeVbo = null;
        }
    }

    private static boolean shouldRender(@Nullable AreasWorldComponent areas) {
        if (areas == null || areas.areasSettings == null) {
            return false;
        }
        return areas.areasSettings.landscapeHorizonPreset == AreasSettings.LandscapeHorizonPreset.JIANGNAN_MISTY_MOUNTAINS;
    }

    private static void render(WorldRenderContext context) {
        var level = context.world();
        AreasWorldComponent areas = JiangnanRenderArea.activeAreas(level, context.camera());
        if (!shouldRender(areas) || SkyboxRenderer.isSkyBlockedByEffects(context.camera())
                || context.camera().getFluidInCamera() != FogType.NONE) {
            return;
        }
        AABB play = areas.getPlayArea();
        if (play == null || play.maxX <= play.minX) {
            return;
        }

        int width = JiangnanWaterwaySpec.layoutWidth(play.getXsize());
        double cx = play.minX + width * 0.5;
        double cz = play.minZ + width * 0.5;
        // 原版源水水面在方块底部以上 8/9；外江稍低，重叠处由透明水覆盖且不共面。
        double waterY = play.minY + JiangnanWaterwaySpec.WATER_Y + 8.0 / 9.0;


        float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(false);
        float time = (level.getGameTime() + partialTick) * 0.05f;
        float blackout = 0.0f;
        SREWorldBlackoutComponent blk = SREWorldBlackoutComponent.KEY.get(level);
        if (blk != null && (blk.blackOutRemainingTicks > 0 || blk.isNightEventActive())) {
            blackout = 1.0f;
        }

        Vec3 cam = context.camera().getPosition();
        // 实体 PoseStack 只处理局部变换；手动绘制 VBO 必须显式带上世界视图旋转。
        Matrix4f modelView = new Matrix4f(context.positionMatrix())
                .translate((float) (cx - cam.x), (float) (waterY - cam.y), (float) (cz - cam.z));
        RenderSystem.getModelViewStack().pushMatrix().set(modelView);
        RenderSystem.applyModelViewMatrix();
        try {
            if (meshShader != null && !IrisHelper.isIrisShaderPackInUse()) {
                if (staticLandscapeVbo == null || cachedWidth != width) {
                    rebuildStaticVbo(width);
                }
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(true);
                RenderSystem.disableCull();
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                try {
                    meshShader.safeGetUniform("Time").set(time);
                    meshShader.safeGetUniform("BlackoutFactor").set(blackout);
                    RenderSystem.setShader(() -> meshShader);
                    staticLandscapeVbo.bind();
                    staticLandscapeVbo.drawWithShader(modelView, context.projectionMatrix(), meshShader);
                    VertexBuffer.unbind();
                    renderDynamicSailsAndBirds(time);
                } finally {
                    RenderSystem.enableCull();
                    RenderSystem.disableBlend();
                }
            } else {
                // Iris 用即时绘制，避免共享缓冲在视图矩阵恢复后才提交。
                BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
                emitLandscapeToFallback(buf, blackout, width);
                emitDynamicSailsAndBirdsFallback(buf, time, blackout);
                SAFE_FALLBACK_TYPE.draw(buf.buildOrThrow());
            }
        } finally {
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static void rebuildStaticVbo(int width) {
        if (staticLandscapeVbo != null) {
            staticLandscapeVbo.close();
            staticLandscapeVbo = null;
        }
        cachedWidth = width;

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        emitRiverSurface(buf, width);
        emitMountainLayer(buf, 118.0f, 165.0f, 38.0f, 0.0f, 160, 0.24f, 0.43f, 0.42f);
        emitMountainLayer(buf, 195.0f, 255.0f, 68.0f, 1.0f, 160, 0.34f, 0.47f, 0.50f);
        emitMountainLayer(buf, 290.0f, 360.0f, 108.0f, 2.0f, 160, 0.56f, 0.65f, 0.66f);

        try (MeshData data = buf.buildOrThrow()) {
            staticLandscapeVbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
            staticLandscapeVbo.bind();
            staticLandscapeVbo.upload(data);
            VertexBuffer.unbind();
        }
    }

    private static void emitRiverSurface(BufferBuilder buf, int width) {
        int segs = 96;
        float rOuter = 365.0f;
        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0 * i) / segs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float r0 = riverInnerRadius(c0, s0, width), r1 = riverInnerRadius(c1, s1, width);
            emitTriTex(buf, c0 * r0, -0.02f, s0 * r0, c1 * r1, -0.02f, s1 * r1,
                    c1 * rOuter, -0.02f, s1 * rOuter, 0.48f, 0.58f, 0.58f, 1.0f, -1.0f, 0.0f);
            emitTriTex(buf, c0 * r0, -0.02f, s0 * r0, c1 * rOuter, -0.02f, s1 * rOuter,
                    c0 * rOuter, -0.02f, s0 * rOuter, 0.48f, 0.58f, 0.58f, 1.0f, -1.0f, 0.0f);
        }
    }

    private static float riverInnerRadius(float cos, float sin, int width) {
        // 外江内沿贴合方形地图的外围水带，而不是留下削到地图内部的圆环断边。
        return (width * 0.5f - 3.0f) / Math.max(Math.abs(cos), Math.abs(sin));
    }

    private static void emitMountainLayer(BufferBuilder buf, float rBase, float rDepth, float maxH,
                                          float layerIdx, int segs, float cr, float cg, float cb) {
        int rings = 6;
        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0 * i) / segs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
            float gap0 = riverMouthGapFactor(a0);
            float gap1 = riverMouthGapFactor(a1);
            float peak0 = mountainProfile(a0, layerIdx) * maxH * gap0;
            float peak1 = mountainProfile(a1, layerIdx) * maxH * gap1;

            for (int r = 0; r < rings; r++) {
                float u0 = (float) r / rings;
                float u1 = (float) (r + 1) / rings;
                float rad0 = Mth.lerp(u0, rBase, rDepth);
                float rad1 = Mth.lerp(u1, rBase, rDepth);
                float hWeight0 = (float) Math.sin(u0 * Math.PI);
                float hWeight1 = (float) Math.sin(u1 * Math.PI);
                float y00 = peak0 * hWeight0 - 2.0f;
                float y10 = peak1 * hWeight0 - 2.0f;
                float y01 = peak0 * hWeight1 - 2.0f;
                float y11 = peak1 * hWeight1 - 2.0f;

                float x00 = (float) Math.cos(a0) * rad0, z00 = (float) Math.sin(a0) * rad0;
                float x10 = (float) Math.cos(a1) * rad0, z10 = (float) Math.sin(a1) * rad0;
                float x01 = (float) Math.cos(a0) * rad1, z01 = (float) Math.sin(a0) * rad1;
                float x11 = (float) Math.cos(a1) * rad1, z11 = (float) Math.sin(a1) * rad1;

                buf.addVertex(x00, y00, z00).setUv(hWeight0, layerIdx).setColor(cr, cg, cb, 1.0f);
                buf.addVertex(x10, y10, z10).setUv(hWeight0, layerIdx).setColor(cr, cg, cb, 1.0f);
                buf.addVertex(x11, y11, z11).setUv(hWeight1, layerIdx).setColor(cr, cg, cb, 1.0f);
                buf.addVertex(x00, y00, z00).setUv(hWeight0, layerIdx).setColor(cr, cg, cb, 1.0f);
                buf.addVertex(x11, y11, z11).setUv(hWeight1, layerIdx).setColor(cr, cg, cb, 1.0f);
                buf.addVertex(x01, y01, z01).setUv(hWeight1, layerIdx).setColor(cr, cg, cb, 1.0f);
            }
        }
    }

    /** 在正南/正北主河道延伸方向留出山水豁口，塑造远帆天际透视。 */
    private static float riverMouthGapFactor(double angle) {
        double dNorth = Math.abs(Math.sin(angle));
        // angle ≈ +-PI/2 对应南北主航道方向
        float gap = 1.0f - (float) Math.pow(dNorth, 14.0) * 0.85f;
        return Mth.clamp(gap, 0.12f, 1.0f);
    }

    private static float mountainProfile(double angle, float layerIdx) {
        double p = angle + layerIdx * 1.15;
        float ridge1 = 1.0f - Math.abs((float) Math.sin(p * 3.0 + 0.5));
        float ridge2 = 1.0f - Math.abs((float) Math.cos(p * 7.0 - 1.2));
        float ridge3 = 0.5f + 0.5f * (float) Math.sin(p * 13.0 + layerIdx);
        return Mth.clamp(0.28f + ridge1 * 0.42f + ridge2 * 0.22f + ridge3 * 0.14f, 0.18f, 1.05f);
    }

    private static void renderDynamicSailsAndBirds(float time) {
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        // 5 叶远江水墨孤帆
        for (int i = 0; i < 5; i++) {
            float sailZ = ((i * 52.0f + time * 3.2f) % 240.0f) - 120.0f;
            if (Math.abs(sailZ) < 82.0f) {
                sailZ = sailZ >= 0 ? 85.0f + i * 28.0f : -85.0f - i * 28.0f;
            }
            float sailX = (i - 2) * 18.0f + Mth.sin(time * 0.25f + i) * 6.0f;
            emitTriTex(buf, sailX - 1.4f, 0.3f, sailZ, sailX + 1.4f, 0.3f, sailZ,
                    sailX + 0.2f, 6.2f, sailZ, 0.18f, 0.22f, 0.24f, 0.90f, 0.5f, 3.0f);
            emitTriTex(buf, sailX - 2.4f, 0.0f, sailZ, sailX + 2.4f, 0.0f, sailZ,
                    sailX, 0.5f, sailZ, 0.10f, 0.12f, 0.13f, 0.95f, 0.5f, 3.0f);
        }
        // 天际人字形振翅飞鸟
        float flockAngle = time * 0.12f;
        float flockCx = Mth.cos(flockAngle) * 145.0f;
        float flockCz = Mth.sin(flockAngle) * 145.0f;
        for (int b = -3; b <= 3; b++) {
            float bx = flockCx + b * 2.8f;
            float bz = flockCz + Math.abs(b) * 2.2f;
            float by = 42.0f + Mth.sin(time * 3.6f + b * 0.6f) * 0.65f;
            float flap = Mth.sin(time * 5.2f + b) * 0.55f;
            emitTriTex(buf, bx, by, bz, bx - 1.3f, by + flap, bz + 0.3f, bx - 0.3f, by + 0.1f, bz - 0.5f,
                    0.11f, 0.13f, 0.15f, 0.88f, 0.5f, 3.0f);
            emitTriTex(buf, bx, by, bz, bx + 0.3f, by + 0.1f, bz - 0.5f, bx + 1.3f, by + flap, bz + 0.3f,
                    0.11f, 0.13f, 0.15f, 0.88f, 0.5f, 3.0f);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    private static void emitLandscapeToFallback(VertexConsumer vc, float blackout, int width) {
        float dim = 1.0f - blackout * 0.62f;
        int segs = 96;
        float[] radii = {120.0f, 195.0f, 285.0f};
        float[] heights = {34.0f, 60.0f, 92.0f};
        float[][] cols = {{0.26f, 0.44f, 0.43f}, {0.38f, 0.50f, 0.52f}, {0.58f, 0.66f, 0.66f}};
        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0 * i) / segs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            emitFallbackStrip(vc, c0, s0, c1, s1,
                    riverInnerRadius(c0, s0, width), riverInnerRadius(c1, s1, width), -0.02f, -0.02f,
                    365.0f, -0.02f, -0.02f, 0.48f * dim, 0.58f * dim, 0.58f * dim,
                    0.73f * dim, 0.80f * dim, 0.78f * dim);
            for (int layer = 0; layer < radii.length; layer++) {
                float r = radii[layer];
                float p0 = mountainProfile(a0, layer) * heights[layer] * riverMouthGapFactor(a0);
                float p1 = mountainProfile(a1, layer) * heights[layer] * riverMouthGapFactor(a1);
                float[] c = cols[layer];
                emitFallbackStrip(vc, c0, s0, c1, s1, r, r, -2.0f, -2.0f,
                        r + 23.0f, p0, p1, 0.77f * dim, 0.82f * dim, 0.79f * dim,
                        c[0] * dim, c[1] * dim, c[2] * dim);
            }
        }
    }

    /** 相邻扇段共享边缘顶点和颜色，避免把山脚画成一排分离的尖齿。 */
    private static void emitFallbackStrip(VertexConsumer vc, float c0, float s0, float c1, float s1,
            float r0, float r1, float y0, float y1, float rOuter, float y2, float y3,
            float innerR, float innerG, float innerB, float outerR, float outerG, float outerB) {
        vc.addVertex(c0 * r0, y0, s0 * r0).setColor(innerR, innerG, innerB, 1.0f);
        vc.addVertex(c1 * r1, y1, s1 * r1).setColor(innerR, innerG, innerB, 1.0f);
        vc.addVertex(c1 * rOuter, y3, s1 * rOuter).setColor(outerR, outerG, outerB, 1.0f);
        vc.addVertex(c0 * r0, y0, s0 * r0).setColor(innerR, innerG, innerB, 1.0f);
        vc.addVertex(c1 * rOuter, y3, s1 * rOuter).setColor(outerR, outerG, outerB, 1.0f);
        vc.addVertex(c0 * rOuter, y2, s0 * rOuter).setColor(outerR, outerG, outerB, 1.0f);
    }

    private static void emitDynamicSailsAndBirdsFallback(VertexConsumer vc, float time, float blackout) {
        float dim = 1.0f - blackout * 0.55f;
        for (int i = 0; i < 4; i++) {
            float sailZ = ((i * 60.0f + time * 3.0f) % 220.0f) - 110.0f;
            if (Math.abs(sailZ) < 82.0f) {
                sailZ = sailZ >= 0 ? 88.0f + i * 24.0f : -88.0f - i * 24.0f;
            }
            float sailX = (i - 1.5f) * 20.0f;
            vc.addVertex(sailX - 1.4f, 0.2f, sailZ).setColor(0.18f * dim, 0.22f * dim, 0.24f * dim, 1.0f);
            vc.addVertex(sailX + 1.4f, 0.2f, sailZ).setColor(0.18f * dim, 0.22f * dim, 0.24f * dim, 1.0f);
            vc.addVertex(sailX, 5.8f, sailZ).setColor(0.18f * dim, 0.22f * dim, 0.24f * dim, 1.0f);
        }
    }

    private static void emitTriTex(BufferBuilder buf,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float r, float g, float b, float a,
            float u, float v) {
        buf.addVertex(x0, y0, z0).setUv(u, v).setColor(r, g, b, a);
        buf.addVertex(x1, y1, z1).setUv(u, v).setColor(r, g, b, a);
        buf.addVertex(x2, y2, z2).setUv(u, v).setColor(r, g, b, a);
    }
}
