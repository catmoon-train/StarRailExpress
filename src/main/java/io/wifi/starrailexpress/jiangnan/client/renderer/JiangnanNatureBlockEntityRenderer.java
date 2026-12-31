package io.wifi.starrailexpress.jiangnan.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import io.wifi.starrailexpress.jiangnan.block.JiangnanNatureBlockEntity;
import io.wifi.starrailexpress.jiangnan.client.mesh.JiangnanMeshPrimitives;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 江南草木渲染器：叶冠、竹竿、太湖石由区块烘焙像素模型，这里只补画会动的部分
 * （水下锦鲤）。柳枝与浮叶只使用带贴图的方块模型，避免叠加纯色薄片。
 */
public class JiangnanNatureBlockEntityRenderer implements BlockEntityRenderer<JiangnanNatureBlockEntity> {
    public JiangnanNatureBlockEntityRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(JiangnanNatureBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        Block block = state.getBlock();
        if (block != JiangnanBlocks.LOTUS_POND) {
            return;
        }
        Level lvl = be.getLevel();
        BlockPos pos = be.getBlockPos();
        float time = lvl != null ? (lvl.getGameTime() + partialTick) * 0.06f : 0f;
        float seed = (pos.getX() * 0.73f + pos.getZ() * 1.17f);

        poseStack.pushPose();
        VertexConsumer vc = bufferSource.getBuffer(JiangnanMeshPrimitives.SOLID_PAINT);
        renderKoi(poseStack, vc, time, seed, packedLight);
        poseStack.popPose();
    }

    /** 荷叶与花苞见方块模型，这里只画水下绕圈游动的朱砂小锦鲤。 */
    private static void renderKoi(PoseStack poseStack, VertexConsumer vc, float time, float seed, int light) {
        float bob = Mth.sin(time + seed) * 0.015f;

        float angle = time * 0.8f + seed;
        float kx = 0.5f + Mth.cos(angle) * 0.35f;
        float kz = 0.5f + Mth.sin(angle) * 0.35f;
        poseStack.pushPose();
        poseStack.translate(kx, -0.18f, kz);
        poseStack.mulPose(Axis.YP.rotation(-angle));
        JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, -0.04f, -0.03f, -0.10f, 0.04f, 0.03f, 0.10f,
                0.90f, 0.28f, 0.20f, 0.95f, light);
        poseStack.popPose();
    }

    @Override
    public int getViewDistance() {
        return 112;
    }
}
