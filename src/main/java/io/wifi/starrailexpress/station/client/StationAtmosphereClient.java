package io.wifi.starrailexpress.station.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.station.gen.StationGenerator;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * 空间站深空星空天幕 Shader、中央穹顶能量环流特效与黑夜明亮光照状态控制器。
 */
public final class StationAtmosphereClient {

    private static final double ACTIVE_RADIUS_SQ = 185.0 * 185.0;
    private static final long TIMEOUT_TICKS = 30L;

    @Nullable
    private static BlockPos hubAnchorPos;
    private static long lastSeenGameTime = -1000L;
    private static float intensity = 0.0f;

    private StationAtmosphereClient() {
    }

    /**
     * 由中央大厅浑天仪在客户端渲染时调用，用于锁定穹顶能量罩特效的精确中心锚点。
     */
    public static void notifyCentralHub(BlockPos armillaryPos) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        hubAnchorPos = armillaryPos.immutable();
        lastSeenGameTime = level.getGameTime();
    }

    /**
     * 由任意空间站设备渲染时续命大气状态（即使玩家走到最远翼区也保持星空与明亮照明）。
     */
    public static void notifyStationDeviceSeen() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        lastSeenGameTime = level.getGameTime();
    }

    public static void tickClient() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            intensity = 0.0f;
            hubAnchorPos = null;
            lastSeenGameTime = -1000L;
            return;
        }

        // 单人/同服下兜底识别生成器原点
        BlockPos genOrigin = StationGenerator.getLastOrigin();
        boolean nearGenerator = genOrigin != null
                && StationGenerator.getLastLevel() != null
                && StationGenerator.getLastLevel().dimension().equals(level.dimension())
                && mc.player.blockPosition().distSqr(genOrigin) <= ACTIVE_RADIUS_SQ;

        long elapsed = level.getGameTime() - lastSeenGameTime;
        boolean seenRecently = elapsed >= 0L && elapsed <= TIMEOUT_TICKS;
        if (nearGenerator && hubAnchorPos == null) {
            hubAnchorPos = genOrigin.offset(0, 4, 0);
        }

        float target = (nearGenerator || seenRecently) ? 1.0f : 0.0f;
        intensity = Mth.lerp(0.10f, intensity, target);
        if (intensity < 0.005f && target == 0.0f) {
            intensity = 0.0f;
        }
    }

    public static boolean isActive() {
        return intensity > 0.01f;
    }

    /**
     * 当前玩家是否处于空间站视觉范围内（供原版与 Iris 天空盒兼容路径共同判定）。
     */
    public static boolean isWithinStationRange() {
        if (!isActive()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        return hubAnchorPos == null || mc.player == null
                || mc.player.blockPosition().distSqr(hubAnchorPos) <= ACTIVE_RADIUS_SQ;
    }

    public static float getIntensity() {
        return intensity;
    }

    /**
     * 在 LevelRenderer.renderSky 尾部叠加 360° 全向深空银河星场与流星 Shader 穹顶。
     */
    public static void renderStarfieldSky(Matrix4f modelView, float partialTick) {
        if (!isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (hubAnchorPos != null && mc.player != null && mc.player.blockPosition().distSqr(hubAnchorPos) > ACTIVE_RADIUS_SQ) {
            return;
        }
        ShaderInstance skyShader = StationShaders.getSkyShader();
        ClientLevel level = mc.level;
        if (skyShader == null || level == null) {
            return;
        }

        float time = (level.getGameTime() + partialTick) * 0.05f;
        RenderSystem.getModelViewStack().pushMatrix();
        RenderSystem.getModelViewStack().identity().mul(modelView);
        RenderSystem.applyModelViewMatrix();

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        try {
            skyShader.safeGetUniform("Time").set(time);
            skyShader.safeGetUniform("Intensity").set(intensity);
            RenderSystem.setShader(() -> skyShader);

            BufferBuilder buf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            float r = 90.0f;
            int latSeg = 18;
            int lonSeg = 32;
            for (int i = 0; i < latSeg; i++) {
                double theta0 = Math.PI * (-0.5 + (double) i / latSeg);
                double theta1 = Math.PI * (-0.5 + (double) (i + 1) / latSeg);
                float y0 = (float) Math.sin(theta0) * r;
                float y1 = (float) Math.sin(theta1) * r;
                float c0 = (float) Math.cos(theta0) * r;
                float c1 = (float) Math.cos(theta1) * r;

                for (int j = 0; j < lonSeg; j++) {
                    double phi0 = 2.0 * Math.PI * j / lonSeg;
                    double phi1 = 2.0 * Math.PI * (j + 1) / lonSeg;
                    float x00 = (float) Math.cos(phi0) * c0, z00 = (float) Math.sin(phi0) * c0;
                    float x10 = (float) Math.cos(phi1) * c0, z10 = (float) Math.sin(phi1) * c0;
                    float x11 = (float) Math.cos(phi1) * c1, z11 = (float) Math.sin(phi1) * c1;
                    float x01 = (float) Math.cos(phi0) * c1, z01 = (float) Math.sin(phi0) * c1;

                    buf.addVertex(x00, y0, z00).setColor(1.0f, 1.0f, 1.0f, 1.0f);
                    buf.addVertex(x10, y0, z10).setColor(1.0f, 1.0f, 1.0f, 1.0f);
                    buf.addVertex(x11, y1, z11).setColor(1.0f, 1.0f, 1.0f, 1.0f);
                    buf.addVertex(x01, y1, z01).setColor(1.0f, 1.0f, 1.0f, 1.0f);
                }
            }
            BufferUploader.drawWithShader(buf.buildOrThrow());
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    /**
     * 在半透明阶段之后绘制中央穹顶天幕力场光环、能量流柱与列车舱气闸激光框。
     */
    public static void renderWorldEffects(WorldRenderContext context) {
        if (!isActive() || hubAnchorPos == null || context.matrixStack() == null || context.consumers() == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }

        Vec3 cam = context.camera().getPosition();
        if (cam.distanceToSqr(Vec3.atCenterOf(hubAnchorPos)) > ACTIVE_RADIUS_SQ) {
            return;
        }

        float time = (level.getGameTime() + context.tickCounter().getGameTimeDeltaPartialTick(false)) * 0.05f;
        PoseStack pose = context.matrixStack();
        MultiBufferSource consumers = context.consumers();

        // hubAnchorPos 是中央浑天仪方块 (0, originY + 4, 0)
        double cx = hubAnchorPos.getX() + 0.5;
        double deckY = hubAnchorPos.getY() - 4.0;
        double cz = hubAnchorPos.getZ() + 0.5;

        pose.pushPose();
        pose.translate(cx - cam.x, deckY - cam.y, cz - cam.z);

        // 1. 中央玻璃穹顶赤道能量稳定环 (R = 26.2, Y = +9.5)
        pose.pushPose();
        pose.translate(0.0, 9.5, 0.0);
        pose.mulPose(Axis.YP.rotationDegrees(time * 8.0f));
        StationRenderHelper.drawRingXZ(pose, consumers, 26.2f, 0.24f, 64,
                0.35f, 0.82f, 0.96f, 0.24f * intensity);
        pose.popPose();

        // 2. 穹顶顶部观星天窗环 (R = 7.6, Y = +26.2)
        pose.pushPose();
        pose.translate(0.0, 26.2, 0.0);
        pose.mulPose(Axis.YP.rotationDegrees(-time * 14.0f));
        StationRenderHelper.drawRingXZ(pose, consumers, 7.6f, 0.22f, 48,
                0.72f, 0.90f, 1.0f, 0.36f * intensity);
        pose.popPose();

        // 3. 穹顶内旋转双子能量光环（柔和香槟星金呼应中央浑天仪）
        float breathY = 20.5f + Mth.sin(time * 0.9f) * 1.1f;
        pose.pushPose();
        pose.translate(0.0, breathY, 0.0);
        pose.mulPose(Axis.YP.rotationDegrees(time * 11.0f));
        StationRenderHelper.drawRingXZ(pose, consumers, 15.8f, 0.16f, 56,
                0.95f, 0.82f, 0.52f, 0.26f * intensity);
        pose.popPose();

        // 4. 列车停靠库东西两端气闸能量封锁环 (X = ±55, Z = +63, Y = +4.5)
        for (float side : new float[]{-55.0f, 55.0f}) {
            pose.pushPose();
            pose.translate(side, 4.5, 63.0);
            pose.mulPose(Axis.ZP.rotationDegrees(90.0f));
            pose.mulPose(Axis.YP.rotationDegrees(time * 24.0f));
            StationRenderHelper.drawRingXZ(pose, consumers, 4.6f, 0.18f, 32,
                    0.38f, 0.84f, 0.98f, 0.30f * intensity);
            pose.popPose();
        }

        pose.popPose();
    }
}
