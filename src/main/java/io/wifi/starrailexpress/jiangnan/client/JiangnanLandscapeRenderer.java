package io.wifi.starrailexpress.jiangnan.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.compat.IrisHelper;
import io.wifi.starrailexpress.jiangnan.gen.JiangnanWaterwaySpec;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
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
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setOutputState(RenderStateShard.MAIN_TARGET)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    @Nullable
    private static ShaderInstance meshShader;
    @Nullable
    private static VertexBuffer staticLandscapeVbo;
    private static double cachedCenterX = Double.NaN;
    private static double cachedWaterY = Double.NaN;
    private static double cachedCenterZ = Double.NaN;

    private JiangnanLandscapeRenderer() {
    }

    public static void register() {
        CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(
                SRE.id("jiangnan_shanshui_mesh"),
                DefaultVertexFormat.POSITION_TEX_COLOR,
                loaded -> meshShader = loaded));
        WorldRenderEvents.AFTER_TRANSLUCENT.register(JiangnanLandscapeRenderer::render);
    }

    public static void release() {
        if (staticLandscapeVbo != null) {
            staticLandscapeVbo.close();
            staticLandscapeVbo = null;
        }
        cachedCenterX = Double.NaN;
    }

    private static boolean shouldRender(@Nullable AreasWorldComponent areas) {
        if (areas == null || areas.areasSettings == null) {
            return false;
        }
        return areas.areasSettings.landscapeHorizonPreset == AreasSettings.LandscapeHorizonPreset.JIANGNAN_MISTY_MOUNTAINS;
    }

    private static void render(WorldRenderContext context) {
        AreasWorldComponent areas = SREClient.areaComponent;
        if (!shouldRender(areas) || Minecraft.getInstance().level == null) {
            return;
        }
        AABB play = areas.getPlayArea();
        if (play == null || play.maxX <= play.minX) {
            return;
        }

        double cx = (play.minX + play.maxX) * 0.5;
        double cz = (play.minZ + play.maxZ) * 0.5;
        double waterY = play.minY + JiangnanWaterwaySpec.WATER_Y + 0.15;

        if (staticLandscapeVbo == null || Math.abs(cx - cachedCenterX) > 0.5
                || Math.abs(waterY - cachedWaterY) > 0.5 || Math.abs(cz - cachedCenterZ) > 0.5) {
            rebuildStaticVbo(cx, waterY, cz);
        }

        Minecraft mc = Minecraft.getInstance();
        float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(false);
        float time = (mc.level.getGameTime() + partialTick) * 0.05f;
        float blackout = 0.0f;
        SREWorldBlackoutComponent blk = SREWorldBlackoutComponent.KEY.get(mc.level);
        if (blk != null && (blk.blackOutRemainingTicks > 0 || blk.isNightEventActive())) {
            blackout = 1.0f;
        }

        Vec3 cam = context.camera().getPosition();
        PoseStack poseStack = context.matrixStack();
        poseStack.pushPose();
        poseStack.translate(cx - cam.x, waterY - cam.y, cz - cam.z);
        Matrix4f modelView = new Matrix4f(poseStack.last().pose());

        boolean useCustomShader = meshShader != null && !IrisHelper.isIrisShaderPackInUse();
        if (useCustomShader && staticLandscapeVbo != null) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            meshShader.safeGetUniform("Time").set(time);
            meshShader.safeGetUniform("BlackoutFactor").set(blackout);
            RenderSystem.setShader(() -> meshShader);
            staticLandscapeVbo.bind();
            staticLandscapeVbo.drawWithShader(modelView, context.projectionMatrix(), meshShader);
            VertexBuffer.unbind();
            renderDynamicSailsAndBirds(poseStack, time, blackout, context.projectionMatrix());
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        } else if (context.consumers() != null) {
            // Iris 光影开启时改走 MAIN_TARGET 安全 RenderType，避免远山与孤帆被光影管线吞掉
            VertexConsumer vc = context.consumers().getBuffer(SAFE_FALLBACK_TYPE);
            emitLandscapeToFallback(vc, poseStack.last().pose(), blackout);
            emitDynamicSailsAndBirdsFallback(vc, poseStack.last().pose(), time, blackout);
        }
        poseStack.popPose();
    }

    private static void rebuildStaticVbo(double cx, double waterY, double cz) {
        if (staticLandscapeVbo != null) {
            staticLandscapeVbo.close();
            staticLandscapeVbo = null;
        }
        cachedCenterX = cx;
        cachedWaterY = waterY;
        cachedCenterZ = cz;

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        emitRiverSurface(buf);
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

    private static void emitRiverSurface(BufferBuilder buf) {
        int segs = 96;
        float rInner = 76.0f;
        float rOuter = 340.0f;
        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0 * i) / segs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            emitTriTex(buf, c0 * rInner, -0.1f, s0 * rInner, c1 * rInner, -0.1f, s1 * rInner,
                    c1 * rOuter, -0.1f, s1 * rOuter, 0.48f, 0.58f, 0.58f, 0.92f, -1.0f, 0.0f);
            emitTriTex(buf, c0 * rInner, -0.1f, s0 * rInner, c1 * rOuter, -0.1f, s1 * rOuter,
                    c0 * rOuter, -0.1f, s0 * rOuter, 0.48f, 0.58f, 0.58f, 0.92f, -1.0f, 0.0f);
        }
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

                emitTriTex(buf, x00, y00, z00, x10, y10, z10, x11, y11, z11, cr, cg, cb, 0.98f, hWeight0, layerIdx);
                emitTriTex(buf, x00, y00, z00, x11, y11, z11, x01, y01, z01, cr, cg, cb, 0.98f, hWeight1, layerIdx);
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

    private static void renderDynamicSailsAndBirds(PoseStack poseStack, float time, float blackout, org.joml.Matrix4f proj) {
        if (meshShader == null) {
            return;
        }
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
        meshShader.safeGetUniform("Time").set(time);
        meshShader.safeGetUniform("BlackoutFactor").set(blackout);
        RenderSystem.setShader(() -> meshShader);
        try (MeshData data = buf.buildOrThrow()) {
            BufferUploader.drawWithShader(data);
        }
    }

    private static void emitLandscapeToFallback(VertexConsumer vc, Matrix4f mat, float blackout) {
        float dim = 1.0f - blackout * 0.62f;
        int segs = 72;
        float[] radii = {120.0f, 195.0f, 285.0f};
        float[] heights = {34.0f, 60.0f, 92.0f};
        float[][] cols = {{0.26f, 0.44f, 0.43f}, {0.38f, 0.50f, 0.52f}, {0.58f, 0.66f, 0.66f}};
        for (int layer = 0; layer < 3; layer++) {
            float r = radii[layer];
            float h = heights[layer];
            float[] c = cols[layer];
            for (int i = 0; i < segs; i++) {
                double a0 = (Math.PI * 2.0 * i) / segs;
                double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
                float p0 = mountainProfile(a0, layer) * h * riverMouthGapFactor(a0);
                float p1 = mountainProfile(a1, layer) * h * riverMouthGapFactor(a1);
                float x0 = (float) Math.cos(a0) * r, z0 = (float) Math.sin(a0) * r;
                float x1 = (float) Math.cos(a1) * r, z1 = (float) Math.sin(a1) * r;
                float xm = (x0 + x1) * 0.5f, zm = (z0 + z1) * 0.5f;
                float pm = (p0 + p1) * 0.55f;
                vc.addVertex(mat, x0, -2.0f, z0).setColor(0.84f * dim, 0.87f * dim, 0.84f * dim, 0.85f);
                vc.addVertex(mat, x1, -2.0f, z1).setColor(0.84f * dim, 0.87f * dim, 0.84f * dim, 0.85f);
                vc.addVertex(mat, xm, pm, zm).setColor(c[0] * dim, c[1] * dim, c[2] * dim, 0.94f);
            }
        }
    }

    private static void emitDynamicSailsAndBirdsFallback(VertexConsumer vc, Matrix4f mat, float time, float blackout) {
        float dim = 1.0f - blackout * 0.55f;
        for (int i = 0; i < 4; i++) {
            float sailZ = ((i * 60.0f + time * 3.0f) % 220.0f) - 110.0f;
            if (Math.abs(sailZ) < 82.0f) {
                sailZ = sailZ >= 0 ? 88.0f + i * 24.0f : -88.0f - i * 24.0f;
            }
            float sailX = (i - 1.5f) * 20.0f;
            vc.addVertex(mat, sailX - 1.4f, 0.2f, sailZ).setColor(0.18f * dim, 0.22f * dim, 0.24f * dim, 0.9f);
            vc.addVertex(mat, sailX + 1.4f, 0.2f, sailZ).setColor(0.18f * dim, 0.22f * dim, 0.24f * dim, 0.9f);
            vc.addVertex(mat, sailX, 5.8f, sailZ).setColor(0.18f * dim, 0.22f * dim, 0.24f * dim, 0.9f);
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
