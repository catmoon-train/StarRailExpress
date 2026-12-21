package org.agmas.noellesroles.vehicle.pump.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.vehicle.pump.PumpBlockEntity;

/** 机身和默认价牌均为原版模型。仅将两行数码管用同一贴图内的字形覆盖，跟随本机设置。 */
final class PumpDisplay implements BlockEntityRenderer<PumpBlockEntity> {
    private static final RenderType DISPLAY = RenderType.entitySolid(Noellesroles.id("textures/block/fuel_pump_display.png"));

    @Override
    public void render(PumpBlockEntity pump, float partialTick, PoseStack stack, MultiBufferSource buffers,
            int light, int overlay) {
        var facing = pump.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        stack.pushPose();
        stack.translate(0.5, 0, 0.5);
        stack.mulPose(Axis.YP.rotationDegrees(180F - facing.toYRot()));
        // 96×60 面板的左上角位于模型 (14, 28, 2.5)，向外偏移一点以免与玻璃面重叠。
        stack.translate(6F / 16, 28F / 16, -5.54F / 16);
        stack.scale(10F / (16 * 96), 10F / (16 * 96), 1F);
        VertexConsumer out = buffers.getBuffer(DISPLAY);
        row(out, stack.last(), pump.settings().price(), false);
        row(out, stack.last(), Math.round(pump.settings().litres() * 100F), true);
        stack.popPose();
    }

    private static void row(VertexConsumer out, PoseStack.Pose pose, int value, boolean litres) {
        float y = litres ? -32 : -8;
        for (int i = 0; i < 6; i++, value /= 10) {
            int digit = value == 0 && i > (litres ? 2 : 0) ? 10 : value % 10;
            float x = -88 + 11 * i;
            float u = digit * 11;
            float v = !litres ? 64 : i == 2 ? 104 : 84;
            vertex(out, pose, x + 11, y, u, v);
            vertex(out, pose, x + 11, y - 20, u, v + 20);
            vertex(out, pose, x, y - 20, u + 11, v + 20);
            vertex(out, pose, x, y, u + 11, v);
        }
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, float x, float y, float u, float v) {
        out.addVertex(pose, x, y, 0F).setColor(0xFFFFFFFF).setUv(u / 128, v / 128)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, -1);
    }
}
