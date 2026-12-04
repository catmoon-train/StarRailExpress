package io.wifi.starrailexpress.station.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.station.block.TechTerminalBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * 科幻交互终端台渲染器：在终端上方渲染悬浮发光全息棱晶、微光环与双行看板标识。
 */
public class TechTerminalBlockEntityRenderer implements BlockEntityRenderer<TechTerminalBlockEntity> {

    public TechTerminalBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(TechTerminalBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Level level = be.getLevel();
        float time = level != null ? (level.getGameTime() + partialTick) * 0.05f : 0.0f;

        int accent = be.getAccentColor();
        float r = ((accent >> 16) & 0xFF) / 255.0f;
        float g = ((accent >> 8) & 0xFF) / 255.0f;
        float b = (accent & 0xFF) / 255.0f;

        float bob = Mth.sin(time * 2.2f + be.getBlockPos().getZ() * 0.4f) * 0.07f;

        poseStack.pushPose();
        poseStack.translate(0.5, 1.38 + bob, 0.5);

        // 悬浮旋转晶核与环
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 48.0f));
        StationRenderHelper.drawOctahedron(poseStack, bufferSource, 0.16f, r, g, b, 0.92f);
        poseStack.mulPose(Axis.XP.rotationDegrees(25.0f));
        StationRenderHelper.drawRingXZ(poseStack, bufferSource, 0.30f, 0.025f, 24, r, g, b, 0.78f);
        poseStack.popPose();

        // 面向相机文字
        float camYaw = Minecraft.getInstance().gameRenderer.getMainCamera().getYRot();
        poseStack.translate(0.0, 0.56, 0.0);
        poseStack.mulPose(Axis.YP.rotationDegrees(-camYaw + 180.0f));
        StationRenderHelper.drawCenteredText(poseStack, bufferSource, "◈ " + be.getLabel(), 0.0f, 0.021f, 0xFF9AF0FF);
        if (!be.getSublabel().isEmpty()) {
            StationRenderHelper.drawCenteredText(poseStack, bufferSource, be.getSublabel(), -0.22f, 0.015f, 0xFFE6F0FA);
        }

        poseStack.popPose();
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
