package io.wifi.starrailexpress.jiangnan.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.jiangnan.block.*;
import io.wifi.starrailexpress.jiangnan.client.mesh.JiangnanMeshPrimitives;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.AttachFace;

public final class JiangnanInteractiveRenderers {
    private JiangnanInteractiveRenderers() {
    }

    public static class BronzeBell implements BlockEntityRenderer<JiangnanBronzeBellBlockEntity> {
        public BronzeBell(BlockEntityRendererProvider.Context ctx) {
        }

        @Override
        public void render(JiangnanBronzeBellBlockEntity be, float partialTick, PoseStack poseStack,
                           MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
            poseStack.pushPose();
            JiangnanArchBlockEntityRenderer.rotateHorizontal(poseStack, be.getBlockState().getValue(JiangnanBronzeBellBlock.FACING));
            JiangnanMeshPrimitives.submitQuads(poseStack, bufferSource, JiangnanMeshPrimitives.BELL_STAND, packedLight);

            int ringTicks = be.getRingTicks();
            float swing = 0.0f;
            if (ringTicks > 0) {
                float elapsed = (60.0f - ringTicks) + partialTick;
                swing = Mth.sin(elapsed * 0.55f) * (float) Math.exp(-elapsed * 0.055f) * 26.0f;
            }
            poseStack.pushPose();
            poseStack.translate(0.5f, 1.50f, 0.5f);
            poseStack.mulPose(Axis.XP.rotationDegrees(swing));
            JiangnanMeshPrimitives.submitQuads(poseStack, bufferSource, JiangnanMeshPrimitives.BELL_BODY, packedLight);
            poseStack.popPose();

            if (ringTicks > 0) {
                float prog = (60.0f - ringTicks + partialTick) / 60.0f;
                VertexConsumer vc = bufferSource.getBuffer(JiangnanMeshPrimitives.SOLID_PAINT);
                poseStack.pushPose();
                poseStack.translate(0.5f, 0.0f, 0.5f);
                float r1 = 0.5f + prog * 3.8f;
                JiangnanMeshPrimitives.drawWaveRing(poseStack, vc, 0.55f, r1, r1 + 0.14f,
                        0.96f, 0.80f, 0.35f, (1.0f - prog) * 0.72f, 24);
                poseStack.popPose();
            }
            poseStack.popPose();
        }

        @Override
        public int getViewDistance() {
            return 144;
        }
    }

    public static class Culvert implements BlockEntityRenderer<JiangnanCulvertBlockEntity> {
        public Culvert(BlockEntityRendererProvider.Context ctx) {
        }

        @Override
        public void render(JiangnanCulvertBlockEntity be, float partialTick, PoseStack poseStack,
                           MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
            poseStack.pushPose();
            VertexConsumer vc = bufferSource.getBuffer(JiangnanMeshPrimitives.SOLID_PAINT);
            AttachFace face = be.getBlockState().getValue(JiangnanCulvertHatchBlock.FACE);
            Direction facing = be.getBlockState().getValue(JiangnanCulvertHatchBlock.FACING);
            JiangnanArchBlockEntityRenderer.rotateHorizontal(poseStack, facing);
            float openProg = be.getOpenProgress();

            if (face == AttachFace.WALL) {
                // 河岸拱形铁栅水门
                JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.04f, 0.02f, 0.88f, 0.14f, 0.96f, 0.98f,
                        0.38f, 0.40f, 0.40f, 1.0f, packedLight);
                JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.86f, 0.02f, 0.88f, 0.96f, 0.96f, 0.98f,
                        0.38f, 0.40f, 0.40f, 1.0f, packedLight);
                poseStack.pushPose();
                poseStack.translate(0.0f, 0.96f, 0.92f);
                poseStack.mulPose(Axis.XP.rotationDegrees(-openProg * 88.0f));
                poseStack.translate(0.0f, -0.96f, -0.92f);
                for (int b = 0; b < 4; b++) {
                    float bx = 0.22f + b * 0.17f;
                    JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, bx, 0.06f, 0.90f, bx + 0.05f, 0.92f, 0.96f,
                            0.18f, 0.19f, 0.21f, 1.0f, packedLight);
                }
                poseStack.popPose();
            } else {
                // 青石枯井口 + 翻盖木板
                JiangnanMeshPrimitives.drawWaveRing(poseStack, vc, 0.05f, 0.34f, 0.48f, 0.46f, 0.49f, 0.48f, 1.0f, 12);
                poseStack.pushPose();
                poseStack.translate(0.5f, 0.06f, 0.14f);
                poseStack.mulPose(Axis.XP.rotationDegrees(-openProg * 95.0f));
                poseStack.translate(-0.5f, -0.06f, -0.14f);
                JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.12f, 0.04f, 0.12f, 0.88f, 0.11f, 0.88f,
                        0.28f, 0.20f, 0.14f, 1.0f, packedLight);
                poseStack.popPose();
            }
            poseStack.popPose();
        }
    }

    public static class FolkTask implements BlockEntityRenderer<JiangnanFolkTaskBlockEntity> {
        public FolkTask(BlockEntityRendererProvider.Context ctx) {
        }

        @Override
        public void render(JiangnanFolkTaskBlockEntity be, float partialTick, PoseStack poseStack,
                           MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
            if (!(be.getBlockState().getBlock() instanceof JiangnanFolkTaskBlock block)) {
                return;
            }
            poseStack.pushPose();
            JiangnanArchBlockEntityRenderer.rotateHorizontal(poseStack, be.getBlockState().getValue(JiangnanFolkTaskBlock.FACING));
            VertexConsumer vc = bufferSource.getBuffer(JiangnanMeshPrimitives.SOLID_PAINT);
            Level lvl = be.getLevel();
            float time = lvl != null ? (lvl.getGameTime() + partialTick) * 0.08f : 0f;
            float act = be.getActionTicks() > 0 ? (be.getActionTicks() - partialTick) / 40.0f : 0f;

            switch (block.getKind()) {
                case TEA_STOVE -> {
                    // 红泥小火炉 + 紫砂壶 + 袅袅茶烟
                    JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.24f, 0.0f, 0.24f, 0.76f, 0.38f, 0.76f,
                            0.55f, 0.32f, 0.24f, 1.0f, packedLight);
                    JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.36f, 0.38f, 0.36f, 0.64f, 0.56f, 0.64f,
                            0.36f, 0.20f, 0.16f, 1.0f, packedLight);
                    float steamBob = Mth.sin(time * 1.4f) * 0.06f + act * 0.25f;
                    JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.45f, 0.68f + steamBob, 0.45f, 0.55f, 0.84f + steamBob, 0.55f,
                            0.94f, 0.94f, 0.92f, 0.55f, LightTexture.FULL_BRIGHT);
                }
                case DYE_RACK -> {
                    // 晒布高木架 + 随风正弦起伏青花长布
                    JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.08f, 0.0f, 0.44f, 0.16f, 1.45f, 0.56f,
                            0.34f, 0.21f, 0.13f, 1.0f, packedLight);
                    JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.84f, 0.0f, 0.44f, 0.92f, 1.45f, 0.56f,
                            0.34f, 0.21f, 0.13f, 1.0f, packedLight);
                    JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.06f, 1.38f, 0.45f, 0.94f, 1.48f, 0.55f,
                            0.38f, 0.24f, 0.15f, 1.0f, packedLight);
                    for (int s = 0; s < 5; s++) {
                        float y0 = 1.38f - s * 0.24f;
                        float y1 = y0 - 0.24f;
                        float z0 = 0.50f + Mth.sin(time + s * 0.7f + act * 4.0f) * (0.04f * s);
                        float z1 = 0.50f + Mth.sin(time + (s + 1) * 0.7f + act * 4.0f) * (0.04f * (s + 1));
                        float blue = (s % 2 == 0) ? 0.56f : 0.74f;
                        JiangnanMeshPrimitives.drawQuadImmediate(poseStack, vc,
                                0.18f, y0, z0, 0.82f, y0, z0,
                                0.82f, y1, z1, 0.18f, y1, z1,
                                0.24f, 0.42f, blue, 0.96f, packedLight);
                    }
                }
                case CALLIGRAPHY_DESK -> {
                    // 紫檀条案 + 宣纸长卷 + 朱砂印泥 + 挥毫毛笔
                    JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.08f, 0.0f, 0.18f, 0.92f, 0.62f, 0.82f,
                            0.32f, 0.18f, 0.12f, 1.0f, packedLight);
                    JiangnanMeshPrimitives.drawQuadImmediate(poseStack, vc,
                            0.18f, 0.64f, 0.28f, 0.82f, 0.64f, 0.28f,
                            0.82f, 0.64f, 0.72f, 0.18f, 0.64f, 0.72f,
                            0.95f, 0.92f, 0.84f, 1.0f, packedLight);
                    float brushX = 0.50f + Mth.sin(act * 12.0f) * 0.18f;
                    JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, brushX - 0.02f, 0.65f, 0.46f,
                            brushX + 0.02f, 0.96f, 0.50f, 0.20f, 0.16f, 0.14f, 1.0f, packedLight);
                }
                case WELL_WINCH -> {
                    // 青石井栏 + 辘轳摇架 + 升降木桶
                    JiangnanMeshPrimitives.drawWaveRing(poseStack, vc, 0.26f, 0.28f, 0.46f, 0.50f, 0.53f, 0.52f, 1.0f, 10);
                    JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.12f, 0.0f, 0.44f, 0.20f, 1.12f, 0.56f,
                            0.36f, 0.23f, 0.14f, 1.0f, packedLight);
                    JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.80f, 0.0f, 0.44f, 0.88f, 1.12f, 0.56f,
                            0.36f, 0.23f, 0.14f, 1.0f, packedLight);
                    JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.18f, 0.94f, 0.45f, 0.82f, 1.06f, 0.55f,
                            0.45f, 0.30f, 0.18f, 1.0f, packedLight);
                    float bucketY = 0.34f + Mth.sin(act * (float) Math.PI) * 0.42f;
                    JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.40f, bucketY, 0.40f, 0.60f, bucketY + 0.24f, 0.60f,
                            0.42f, 0.28f, 0.16f, 1.0f, packedLight);
                }
                case OPERA_GONG -> {
                    // 红漆戏台木架 + 悬吊黄铜大锣 + 震颤声浪
                    JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.10f, 0.0f, 0.44f, 0.18f, 1.32f, 0.56f,
                            0.62f, 0.14f, 0.12f, 1.0f, packedLight);
                    JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.82f, 0.0f, 0.44f, 0.90f, 1.32f, 0.56f,
                            0.62f, 0.14f, 0.12f, 1.0f, packedLight);
                    JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.06f, 1.24f, 0.42f, 0.94f, 1.36f, 0.58f,
                            0.66f, 0.16f, 0.14f, 1.0f, packedLight);
                    poseStack.pushPose();
                    poseStack.translate(0.5f, 0.78f, 0.5f);
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0f + Mth.sin(act * 18.0f) * 12.0f));
                    JiangnanMeshPrimitives.drawWaveRing(poseStack, vc, 0.0f, 0.01f, 0.32f, 0.86f, 0.68f, 0.24f, 1.0f, 14);
                    poseStack.popPose();
                }
            }
            poseStack.popPose();
        }
    }
}
