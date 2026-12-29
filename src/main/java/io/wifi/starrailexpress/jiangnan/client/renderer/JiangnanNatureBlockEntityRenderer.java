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
 * （垂柳丝带、水面涟漪与水下锦鲤）。
 */
public class JiangnanNatureBlockEntityRenderer implements BlockEntityRenderer<JiangnanNatureBlockEntity> {
    public JiangnanNatureBlockEntityRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(JiangnanNatureBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        Block block = state.getBlock();
        if (block != JiangnanBlocks.WILLOW_CANOPY && block != JiangnanBlocks.LOTUS_POND) {
            return;
        }
        Level lvl = be.getLevel();
        BlockPos pos = be.getBlockPos();
        float time = lvl != null ? (lvl.getGameTime() + partialTick) * 0.06f : 0f;
        float seed = (pos.getX() * 0.73f + pos.getZ() * 1.17f);

        poseStack.pushPose();
        VertexConsumer vc = bufferSource.getBuffer(JiangnanMeshPrimitives.SOLID_PAINT);
        if (block == JiangnanBlocks.WILLOW_CANOPY) {
            renderWillowStrands(poseStack, vc, time, seed, packedLight);
        } else {
            renderLotusAndKoi(poseStack, vc, time, seed, packedLight);
        }
        poseStack.popPose();
    }

    /** 7 缕随风轻摇的垂柳丝带，自柳冠下沿垂下。 */
    private static void renderWillowStrands(PoseStack poseStack, VertexConsumer vc, float time, float seed, int light) {
        for (int i = 0; i < 7; i++) {
            double ang = (Math.PI * 2.0 * i) / 7.0 + seed;
            float rx = 0.5f + (float) Math.cos(ang) * (0.28f + (i % 2) * 0.22f);
            float rz = 0.5f + (float) Math.sin(ang) * (0.28f + (i % 2) * 0.22f);
            float swayX = Mth.sin(time + i * 0.9f + seed) * 0.14f;
            float swayZ = Mth.cos(time * 0.85f + i * 1.1f) * 0.12f;
            float drop = 1.65f + (i % 3) * 0.35f;

            for (int seg = 0; seg < 4; seg++) {
                float t0 = seg / 4.0f;
                float t1 = (seg + 1) / 4.0f;
                float y0 = 0.78f - t0 * drop;
                float y1 = 0.78f - t1 * drop;
                float x0 = rx + swayX * t0 * t0;
                float z0 = rz + swayZ * t0 * t0;
                float x1 = rx + swayX * t1 * t1;
                float z1 = rz + swayZ * t1 * t1;
                float w = 0.085f * (1.0f - 0.35f * t0);
                float gCol = 0.52f + 0.10f * t0;
                JiangnanMeshPrimitives.drawQuadImmediate(poseStack, vc,
                        x0 - w, y0, z0, x0 + w, y0, z0,
                        x1 + w, y1, z1, x1 - w, y1, z1,
                        0.34f, gCol, 0.36f, 0.92f, light);
            }
        }
    }

    /** 荷叶与花苞见方块模型，这里画水面涟漪与水下绕圈游动的朱砂小锦鲤。 */
    private static void renderLotusAndKoi(PoseStack poseStack, VertexConsumer vc, float time, float seed, int light) {
        float bob = Mth.sin(time + seed) * 0.015f;
        JiangnanMeshPrimitives.drawWaveRing(poseStack, vc, 0.05f + bob, 0.02f, 0.42f, 0.24f, 0.48f, 0.32f, 0.96f, 10);
        poseStack.pushPose();
        poseStack.translate(0.5f, 0.06f + bob, 0.5f);
        JiangnanMeshPrimitives.drawWaveRing(poseStack, vc, 0.0f, 0.01f, 0.34f, 0.26f, 0.52f, 0.35f, 0.96f, 10);
        poseStack.popPose();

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
