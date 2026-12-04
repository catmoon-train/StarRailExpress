package io.wifi.starrailexpress.station.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.station.block.StartCrystalBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * 星穹启程水晶渲染器：巨型双层悬浮能量水晶 + 4 枚绕行碎晶 + 双重倾斜光环 + 面向玩家的启程铭牌。
 */
public class StartCrystalBlockEntityRenderer implements BlockEntityRenderer<StartCrystalBlockEntity> {

    public StartCrystalBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(StartCrystalBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        StationAtmosphereClient.notifyStationDeviceSeen();
        Level level = be.getLevel();
        float time = level != null ? (level.getGameTime() + partialTick) * 0.05f : 0.0f;

        float scale = be.getScale();
        float bob = Mth.sin(time * 1.9f) * 0.16f;
        float centerY = 2.65f + bob;

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);

        // 底座向水晶核心的竖直脉冲光柱
        StationRenderHelper.drawBeamColumn(poseStack, bufferSource, 0.24f, 0.7f, centerY - 0.8f * scale,
                0.38f, 0.90f, 1.0f, 0.22f, 0.62f);

        // 巨型双层悬浮水晶核心
        poseStack.pushPose();
        poseStack.translate(0.0, centerY, 0.0);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 28.0f));
        // 明亮冰白内核
        StationRenderHelper.drawCrystalPrism(poseStack, bufferSource,
                0.38f * scale, 1.08f * scale, 0.88f, 0.98f, 1.0f, 0.92f);
        // 晶蓝外层晶壳
        StationRenderHelper.drawCrystalPrism(poseStack, bufferSource,
                0.56f * scale, 1.38f * scale, 0.28f, 0.85f, 1.0f, 0.42f);
        poseStack.popPose();

        // 4 枚环绕公转小晶簇
        for (int i = 0; i < 4; i++) {
            double ang = time * 1.45 + i * (Math.PI * 0.5);
            float orbitR = 1.25f * scale;
            float sy = centerY + Mth.sin(time * 2.4f + i * 1.6f) * 0.35f;
            poseStack.pushPose();
            poseStack.translate(Math.cos(ang) * orbitR, sy, Math.sin(ang) * orbitR);
            poseStack.mulPose(Axis.YP.rotationDegrees(-time * 60.0f + i * 90.0f));
            StationRenderHelper.drawCrystalPrism(poseStack, bufferSource,
                    0.12f * scale, 0.32f * scale, 0.55f, 0.94f, 1.0f, 0.88f);
            poseStack.popPose();
        }

        // 双倾斜旋转能量光环
        poseStack.pushPose();
        poseStack.translate(0.0, centerY, 0.0);
        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(18.0f));
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 36.0f));
        StationRenderHelper.drawRingXZ(poseStack, bufferSource, 1.15f * scale, 0.05f * scale, 40,
                0.42f, 0.92f, 1.0f, 0.80f);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(-22.0f));
        poseStack.mulPose(Axis.YP.rotationDegrees(-time * 26.0f));
        StationRenderHelper.drawRingXZ(poseStack, bufferSource, 1.45f * scale, 0.045f * scale, 44,
                0.96f, 0.84f, 0.48f, 0.72f);
        poseStack.popPose();
        poseStack.popPose();

        // 面向相机的启程水晶双行提示铭牌
        float camYaw = Minecraft.getInstance().gameRenderer.getMainCamera().getYRot();
        poseStack.pushPose();
        poseStack.translate(0.0, centerY + 1.68f * scale, 0.0);
        poseStack.mulPose(Axis.YP.rotationDegrees(-camYaw + 180.0f));
        StationRenderHelper.drawCenteredText(poseStack, bufferSource, be.getLabel(), 0.0f, 0.032f, 0xFF9DF4FF);
        if (!be.getSublabel().isEmpty()) {
            StationRenderHelper.drawCenteredText(poseStack, bufferSource, be.getSublabel(), -0.34f, 0.020f, 0xFFF2F8FF);
        }
        poseStack.popPose();

        poseStack.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(StartCrystalBlockEntity blockEntity) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 192;
    }
}
