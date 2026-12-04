package io.wifi.starrailexpress.station.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.station.block.HoloArmillaryBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * 全息星象浑天仪渲染器：多层动态旋转的金色/银白/冰蓝星环、脉冲星核与环绕卫星节点。
 */
public class HoloArmillaryBlockEntityRenderer implements BlockEntityRenderer<HoloArmillaryBlockEntity> {

    public HoloArmillaryBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(HoloArmillaryBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        if (be.getMode() == HoloArmillaryBlockEntity.MODE_CENTRAL_ARMILLARY) {
            StationAtmosphereClient.notifyCentralHub(be.getBlockPos());
        } else {
            StationAtmosphereClient.notifyStationDeviceSeen();
        }
        Level level = be.getLevel();
        float rawTime = level != null ? (level.getGameTime() + partialTick) * 0.05f : 0.0f;
        float speed = be.isOverdrive() ? 2.4f : 1.0f;
        float t = rawTime * speed;

        float scale = be.getScale();
        float offsetY = be.getOffsetY() + Mth.sin(rawTime * 1.4f) * 0.14f;
        int mode = be.getMode();

        // 配色：主灰白银 + 冰蓝/紫/淡金点缀
        float[] cCore;
        float[] cRing1;
        float[] cRing2;
        float[] cRing3;
        switch (mode) {
            case HoloArmillaryBlockEntity.MODE_ARCHIVE_GLOBE -> {
                cCore = new float[]{0.35f, 0.88f, 1.0f};
                cRing1 = new float[]{0.86f, 0.94f, 1.0f};
                cRing2 = new float[]{0.25f, 0.76f, 0.98f};
                cRing3 = new float[]{0.60f, 0.92f, 1.0f};
            }
            case HoloArmillaryBlockEntity.MODE_MISSION_SPHERE -> {
                cCore = new float[]{0.65f, 0.52f, 1.0f};
                cRing1 = new float[]{0.88f, 0.92f, 1.0f};
                cRing2 = new float[]{0.45f, 0.82f, 1.0f};
                cRing3 = new float[]{0.72f, 0.56f, 1.0f};
            }
            case HoloArmillaryBlockEntity.MODE_CHANDELIER_HALO -> {
                cCore = new float[]{0.96f, 0.98f, 1.0f};
                cRing1 = new float[]{0.98f, 0.86f, 0.54f};
                cRing2 = new float[]{0.80f, 0.90f, 1.0f};
                cRing3 = new float[]{0.55f, 0.88f, 1.0f};
            }
            default -> {
                // 中央大厅宏伟浑天仪：银白+淡金+冰蓝核心
                cCore = new float[]{0.45f, 0.92f, 1.0f};
                cRing1 = new float[]{0.98f, 0.84f, 0.45f};
                cRing2 = new float[]{0.90f, 0.95f, 1.0f};
                cRing3 = new float[]{0.42f, 0.84f, 1.0f};
            }
        }

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);

        // 底座向核心投射的能量光束柱
        StationRenderHelper.drawBeamColumn(poseStack, bufferSource, 0.22f * Math.min(1.8f, scale * 0.55f),
                0.6f, offsetY, cCore[0], cCore[1], cCore[2], 0.14f, 0.48f);

        poseStack.translate(0.0, offsetY, 0.0);

        // 中心脉冲八面体核心 + 外层光晕
        float pulse = 1.0f + 0.10f * Mth.sin(t * 2.5f);
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(t * 36.0f));
        poseStack.mulPose(Axis.XP.rotationDegrees(18.0f));
        StationRenderHelper.drawOctahedron(poseStack, bufferSource, 0.42f * scale * pulse,
                cCore[0], cCore[1], cCore[2], 0.90f);
        StationRenderHelper.drawOctahedron(poseStack, bufferSource, 0.58f * scale * pulse,
                0.95f, 0.98f, 1.0f, 0.30f);
        poseStack.popPose();

        // 第 1 环：主赤道金银星环
        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(22.0f));
        poseStack.mulPose(Axis.YP.rotationDegrees(t * 22.0f));
        StationRenderHelper.drawRingXZ(poseStack, bufferSource, 1.35f * scale, 0.065f * scale, 48,
                cRing1[0], cRing1[1], cRing1[2], 0.88f);
        drawOrbitNodes(poseStack, bufferSource, 1.35f * scale, 0.09f * scale, 4, cRing1);
        poseStack.popPose();

        // 第 2 环：大倾角银白精密刻度环
        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(54.0f));
        poseStack.mulPose(Axis.YP.rotationDegrees(-t * 31.0f));
        StationRenderHelper.drawRingXZ(poseStack, bufferSource, 1.12f * scale, 0.055f * scale, 44,
                cRing2[0], cRing2[1], cRing2[2], 0.82f);
        drawOrbitNodes(poseStack, bufferSource, 1.12f * scale, 0.075f * scale, 3, cRing2);
        poseStack.popPose();

        // 第 3 环：反倾角冰蓝能量轨道
        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(-48.0f));
        poseStack.mulPose(Axis.ZP.rotationDegrees(-28.0f));
        poseStack.mulPose(Axis.YP.rotationDegrees(t * 42.0f));
        StationRenderHelper.drawRingXZ(poseStack, bufferSource, 0.92f * scale, 0.045f * scale, 40,
                cRing3[0], cRing3[1], cRing3[2], 0.85f);
        poseStack.popPose();

        // 第 4 环：外圈水平脉冲光环
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-t * 14.0f));
        StationRenderHelper.drawRingXZ(poseStack, bufferSource, 1.60f * scale, 0.04f * scale, 56,
                cRing3[0], cRing3[1], cRing3[2], 0.55f);
        poseStack.popPose();

        // 悬浮文字标签
        if (!be.getLabel().isEmpty()) {
            float labelY = -1.35f * scale;
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(0.0f));
            StationRenderHelper.drawCenteredText(poseStack, bufferSource, "✦ " + be.getLabel() + " ✦",
                    labelY, Math.max(0.022f, 0.026f * Math.min(2.2f, scale)), 0xFFE8F6FF);
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    private static void drawOrbitNodes(PoseStack poseStack, MultiBufferSource bufferSource,
                                       float orbitR, float nodeSize, int count, float[] color) {
        for (int i = 0; i < count; i++) {
            double ang = (Math.PI * 2.0 * i) / count;
            poseStack.pushPose();
            poseStack.translate(Math.cos(ang) * orbitR, 0.0, Math.sin(ang) * orbitR);
            StationRenderHelper.drawOctahedron(poseStack, bufferSource, nodeSize,
                    color[0], color[1], color[2], 0.95f);
            poseStack.popPose();
        }
    }

    @Override
    public boolean shouldRenderOffScreen(HoloArmillaryBlockEntity blockEntity) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 192;
    }
}
