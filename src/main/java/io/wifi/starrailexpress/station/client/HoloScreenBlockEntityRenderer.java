package io.wifi.starrailexpress.station.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.station.block.HoloScreenBlock;
import io.wifi.starrailexpress.station.block.HoloScreenBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 悬浮电子屏渲染器：在底座上方投射带全息光晕、扫描线/星图 Shader 与清晰文字界面的悬浮屏幕。
 */
public class HoloScreenBlockEntityRenderer implements BlockEntityRenderer<HoloScreenBlockEntity> {

    public HoloScreenBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(HoloScreenBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        StationAtmosphereClient.notifyStationDeviceSeen();
        Level level = be.getLevel();
        float time = level != null ? (level.getGameTime() + partialTick) * 0.05f : 0.0f;

        Direction facing = be.getBlockState().hasProperty(HoloScreenBlock.FACING)
                ? be.getBlockState().getValue(HoloScreenBlock.FACING)
                : Direction.SOUTH;

        float halfW = be.getScreenWidth() * 0.5f;
        float halfH = be.getScreenHeight() * 0.5f;
        float bob = Mth.sin(time * 1.8f + be.getBlockPos().getX() * 0.3f) * 0.06f;
        float centerY = be.getOffsetY() + bob;

        int style = be.getStyle();
        float effectMode = (style == HoloScreenBlockEntity.STYLE_COSMIC_CINEMA) ? 1.0f : 0.0f;
        float[] primary;
        float[] secondary;
        switch (style) {
            case HoloScreenBlockEntity.STYLE_COSMIC_CINEMA -> {
                primary = new float[]{0.32f, 0.72f, 1.0f};
                secondary = new float[]{0.88f, 0.93f, 1.0f};
            }
            case HoloScreenBlockEntity.STYLE_SILVER_SIGN -> {
                primary = new float[]{0.72f, 0.80f, 0.92f};
                secondary = new float[]{0.96f, 0.98f, 1.0f};
            }
            case HoloScreenBlockEntity.STYLE_VIOLET_WARP -> {
                primary = new float[]{0.56f, 0.44f, 1.0f};
                secondary = new float[]{0.62f, 0.92f, 1.0f};
            }
            default -> {
                primary = new float[]{0.28f, 0.85f, 1.0f};
                secondary = new float[]{0.90f, 0.96f, 1.0f};
            }
        }

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));

        // 底座到悬浮屏幕的细投影光束
        StationRenderHelper.drawBeamColumn(poseStack, bufferSource, 0.14f, 0.18f,
                Math.max(0.4f, centerY - halfH), primary[0], primary[1], primary[2], 0.12f, 0.52f);

        poseStack.translate(0.0, centerY, 0.0);

        // 主 Shader 屏幕面板
        StationRenderHelper.drawVerticalQuad(poseStack, bufferSource, halfW, halfH,
                effectMode, time, primary, secondary, (float) be.getChannel(), 0.92f, false);

        // 正面文本界面
        renderTextOverlay(poseStack, bufferSource, be, halfW, halfH, style);

        // 背面也渲染一份镜像文字（方便玩家从后方走近阅读）
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
        renderTextOverlay(poseStack, bufferSource, be, halfW, halfH, style);
        poseStack.popPose();

        poseStack.popPose();
    }

    private static void renderTextOverlay(PoseStack poseStack, MultiBufferSource bufferSource,
                                          HoloScreenBlockEntity be, float halfW, float halfH, int style) {
        float titleScale = Math.max(0.016f, Math.min(0.055f, halfH * 0.0155f));
        float subScale = titleScale * 0.66f;
        float bodyScale = titleScale * 0.58f;

        int titleColor = (style == HoloScreenBlockEntity.STYLE_SILVER_SIGN) ? 0xFFF2F7FF : 0xFF8EF4FF;
        int subColor = 0xFFD9E6F7;
        int bodyColor = 0xFFEAF3FF;

        float topY = halfH * 0.68f;
        StationRenderHelper.drawCenteredText(poseStack, bufferSource, be.getTitle(), topY, titleScale, titleColor);

        if (!be.getSubtitle().isEmpty()) {
            StationRenderHelper.drawCenteredText(poseStack, bufferSource, be.getSubtitle(),
                    topY - halfH * 0.28f, subScale, subColor);
        }

        List<String> lines = be.getLines();
        if (!lines.isEmpty() && style != HoloScreenBlockEntity.STYLE_COSMIC_CINEMA) {
            float startY = topY - halfH * 0.62f;
            float step = Math.min(0.32f, (halfH * 1.1f) / Math.max(1, lines.size()));
            for (int i = 0; i < lines.size(); i++) {
                StationRenderHelper.drawCenteredText(poseStack, bufferSource, lines.get(i),
                        startY - i * step, bodyScale, bodyColor);
            }
        } else if (style == HoloScreenBlockEntity.STYLE_COSMIC_CINEMA) {
            StationRenderHelper.drawCenteredText(poseStack, bufferSource, "✦ 右键屏幕切换星穹影院频道 ✦",
                    -halfH * 0.72f, bodyScale * 0.9f, 0xFFBCEBFF);
        }
    }

    @Override
    public boolean shouldRenderOffScreen(HoloScreenBlockEntity blockEntity) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 192;
    }
}
