package io.wifi.starrailexpress.station.client;
import io.wifi.utils.SreI18n;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.station.block.WarpPadBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * 星穹量子传送阵渲染器：绘制地面极坐标量子星阵（Shader）、上升光环、能量光柱与目标标识。
 */
public class WarpPadBlockEntityRenderer implements BlockEntityRenderer<WarpPadBlockEntity> {

    public WarpPadBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(WarpPadBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        StationAtmosphereClient.notifyStationDeviceSeen();
        Level level = be.getLevel();
        float time = level != null ? (level.getGameTime() + partialTick) * 0.05f : 0.0f;

        float radius = be.getRadius();
        float[] primary;
        float[] secondary;
        switch (be.getColorMode()) {
            case WarpPadBlockEntity.COLOR_VIOLET -> {
                primary = new float[]{0.58f, 0.42f, 1.0f};
                secondary = new float[]{0.62f, 0.94f, 1.0f};
            }
            case WarpPadBlockEntity.COLOR_SILVER -> {
                primary = new float[]{0.75f, 0.85f, 1.0f};
                secondary = new float[]{1.0f, 1.0f, 1.0f};
            }
            case WarpPadBlockEntity.COLOR_GOLD -> {
                primary = new float[]{0.94f, 0.76f, 0.42f};
                secondary = new float[]{1.0f, 0.95f, 0.84f};
            }
            default -> {
                primary = new float[]{0.25f, 0.86f, 1.0f};
                secondary = new float[]{0.92f, 0.97f, 1.0f};
            }
        }

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);

        // 地面量子星阵圆盘（EffectMode = 2）
        poseStack.pushPose();
        poseStack.translate(0.0, 0.16, 0.0);
        StationRenderHelper.drawHorizontalDisc(poseStack, bufferSource, radius, 2.0f, time,
                primary, secondary, 0.92f);
        poseStack.popPose();

        // 两道周期性向上攀升的跃迁能量环
        for (int i = 0; i < 2; i++) {
            float phase = (time * 0.38f + i * 0.5f) % 1.0f;
            float ringY = 0.25f + phase * 3.0f;
            float ringR = radius * (0.88f - phase * 0.28f);
            float alpha = (1.0f - phase) * 0.72f;
            poseStack.pushPose();
            poseStack.translate(0.0, ringY, 0.0);
            poseStack.mulPose(Axis.YP.rotationDegrees(time * (i == 0 ? 45.0f : -55.0f)));
            StationRenderHelper.drawRingXZ(poseStack, bufferSource, ringR, 0.055f, 36,
                    secondary[0], secondary[1], secondary[2], alpha);
            poseStack.popPose();
        }

        // 透明垂向全息光柱
        StationRenderHelper.drawBeamColumn(poseStack, bufferSource, radius * 0.34f, 0.16f, 4.2f,
                primary[0], primary[1], primary[2], 0.02f, 0.32f);

        // 朝向相机的目的地悬浮铭牌
        Minecraft mc = Minecraft.getInstance();
        float camYaw = mc.gameRenderer.getMainCamera().getYRot();
        poseStack.pushPose();
        poseStack.translate(0.0, 2.35 + Mth.sin(time * 2.0f) * 0.08f, 0.0);
        poseStack.mulPose(Axis.YP.rotationDegrees(-camYaw + 180.0f));
        String title = be.isMultiZone()
                ? SreI18n.tr("sre.auto.c1c4dbe6d21a") + be.getTargetLabel() + " ✦"
                : SreI18n.tr("sre.auto.777427557957") + be.getTargetLabel() + " ✦";
        StationRenderHelper.drawCenteredText(poseStack, bufferSource, title, 0.0f, 0.026f, 0xFF9DF2FF);
        String hint = be.isMultiZone() ? SreI18n.tr("sre.auto.c05c1c57ce29") : SreI18n.tr("sre.auto.f50d0a0c4045");
        StationRenderHelper.drawCenteredText(poseStack, bufferSource, hint, -0.28f, 0.017f, 0xFFE5F1FF);
        poseStack.popPose();

        poseStack.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(WarpPadBlockEntity blockEntity) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 192;
    }
}
