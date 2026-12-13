package io.wifi.starrailexpress.jiangnan.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import io.wifi.starrailexpress.jiangnan.block.JiangnanNatureBlockEntity;
import io.wifi.starrailexpress.jiangnan.block.JiangnanTaihuRockBlock;
import io.wifi.starrailexpress.jiangnan.client.mesh.JiangnanMeshPrimitives;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public class JiangnanNatureBlockEntityRenderer implements BlockEntityRenderer<JiangnanNatureBlockEntity> {
    public JiangnanNatureBlockEntityRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(JiangnanNatureBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        Block block = state.getBlock();
        Level lvl = be.getLevel();
        BlockPos pos = be.getBlockPos();
        float time = lvl != null ? (lvl.getGameTime() + partialTick) * 0.06f : 0f;
        float seed = (pos.getX() * 0.73f + pos.getZ() * 1.17f);

        poseStack.pushPose();
        VertexConsumer vc = bufferSource.getBuffer(JiangnanMeshPrimitives.SOLID_PAINT);

        if (block == JiangnanBlocks.TAIHU_ROCK) {
            int variant = state.getValue(JiangnanTaihuRockBlock.VARIANT);
            JiangnanMeshPrimitives.submitQuads(poseStack, vc, JiangnanMeshPrimitives.TAIHU_ROCKS[variant], packedLight);
        } else if (block == JiangnanBlocks.WILLOW_CANOPY) {
            renderWillow(poseStack, vc, time, seed, packedLight);
        } else if (block == JiangnanBlocks.BAMBOO_CLUSTER) {
            renderBamboo(poseStack, vc, time, seed, packedLight);
        } else if (block == JiangnanBlocks.LOTUS_POND) {
            renderLotusAndKoi(poseStack, vc, time, seed, packedLight);
        }

        poseStack.popPose();
    }

    private static void renderWillow(PoseStack poseStack, VertexConsumer vc, float time, float seed, int light) {
        // 苍劲垂枝顶冠 + 7 缕随风轻摇垂柳丝带
        JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.30f, 0.76f, 0.30f, 0.70f, 0.96f, 0.70f,
                0.28f, 0.22f, 0.16f, 1.0f, light);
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
                float y0 = 0.88f - t0 * drop;
                float y1 = 0.88f - t1 * drop;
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

    private static void renderBamboo(PoseStack poseStack, VertexConsumer vc, float time, float seed, int light) {
        float[] ox = {0.22f, 0.68f, 0.44f, 0.78f};
        float[] oz = {0.26f, 0.22f, 0.62f, 0.74f};
        float[] heights = {2.2f, 2.75f, 1.85f, 2.45f};
        for (int i = 0; i < 4; i++) {
            float sway = Mth.sin(time + i * 1.2f + seed) * 0.06f;
            poseStack.pushPose();
            poseStack.translate(ox[i], 0.0f, oz[i]);
            poseStack.mulPose(Axis.ZP.rotationDegrees(sway * 28.0f + (i - 1.5f) * 3.0f));
            for (int j = 0; j < 4; j++) {
                float y0 = j * (heights[i] / 4.0f);
                float y1 = (j + 1) * (heights[i] / 4.0f) - 0.03f;
                JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, -0.045f, y0, -0.045f, 0.045f, y1, 0.045f,
                        0.30f, 0.50f, 0.34f, 1.0f, light);
                if (j >= 2) {
                    JiangnanMeshPrimitives.drawQuadImmediate(poseStack, vc,
                            0.0f, y1, 0.0f, 0.26f, y1 + 0.08f, 0.08f,
                            0.32f, y1 + 0.03f, -0.04f, 0.0f, y1 - 0.02f, 0.0f,
                            0.28f, 0.52f, 0.36f, 0.92f, light);
                }
            }
            poseStack.popPose();
        }
    }

    private static void renderLotusAndKoi(PoseStack poseStack, VertexConsumer vc, float time, float seed, int light) {
        // 荷叶圆盘 + 粉白莲花苞
        float bob = Mth.sin(time + seed) * 0.015f;
        JiangnanMeshPrimitives.drawWaveRing(poseStack, vc, 0.05f + bob, 0.02f, 0.42f, 0.24f, 0.48f, 0.32f, 0.96f, 10);
        poseStack.pushPose();
        poseStack.translate(0.5f, 0.06f + bob, 0.5f);
        JiangnanMeshPrimitives.drawWaveRing(poseStack, vc, 0.0f, 0.01f, 0.34f, 0.26f, 0.52f, 0.35f, 0.96f, 10);
        // 粉白菡萏花冠
        JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, -0.08f, 0.02f, -0.08f, 0.08f, 0.16f, 0.08f,
                0.96f, 0.72f, 0.76f, 1.0f, light);
        JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, -0.04f, 0.14f, -0.04f, 0.04f, 0.22f, 0.04f,
                0.98f, 0.88f, 0.70f, 1.0f, light);
        poseStack.popPose();

        // 水下绕圈游动的朱砂小锦鲤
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
