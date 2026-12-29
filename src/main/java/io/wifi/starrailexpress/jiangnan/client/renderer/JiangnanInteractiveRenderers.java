package io.wifi.starrailexpress.jiangnan.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.SRE;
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
import net.minecraft.resources.ResourceLocation;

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

    /** 固定部分见江南任务点方块模型，下面只画有动画或自发光的部件。 */
    public static class FolkTask implements BlockEntityRenderer<JiangnanFolkTaskBlockEntity> {
        private static final ResourceLocation TEX_TEA_EMBER =
                SRE.id("textures/block/jiangnan_tea_stove_ember.png");
        private static final ResourceLocation TEX_FOLK_WOOD =
                SRE.id("textures/block/jiangnan_folk_wood.png");
        private static final ResourceLocation TEX_DYE_CLOTH =
                SRE.id("textures/block/jiangnan_dye_rack_cloth.png");
        private static final ResourceLocation TEX_INKSTONE =
                SRE.id("textures/block/jiangnan_folk_inkstone.png");
        private static final ResourceLocation TEX_BUCKET = SRE.id("textures/block/jiangnan_well_bucket.png");
        private static final ResourceLocation TEX_BRONZE = SRE.id("textures/block/jiangnan_bronze.png");
        private static final ResourceLocation TEX_GONG_BRASS =
                SRE.id("textures/block/jiangnan_opera_gong_brass.png");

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
            // 与 JSON 模型共用以 1/16 格为单位的局部坐标，正面朝北。
            poseStack.scale(1 / 16f, 1 / 16f, 1 / 16f);
            Level lvl = be.getLevel();
            float time = lvl != null ? (lvl.getGameTime() + partialTick) * 0.08f : 0f;
            float act = Mth.clamp((be.getActionTicks() - partialTick) / 40f, 0f, 1f);
            switch (block.getKind()) {
                case TEA_STOVE -> renderTeaStove(poseStack, bufferSource, time, act);
                case DYE_RACK -> renderDyeRack(poseStack, bufferSource, packedLight, time, act);
                case CALLIGRAPHY_DESK -> renderCalligraphyDesk(poseStack, bufferSource, packedLight, act);
                case WELL_WINCH -> renderWellWinch(poseStack, bufferSource, packedLight, act);
                case OPERA_GONG -> renderOperaGong(poseStack, bufferSource, packedLight, act);
            }
            poseStack.popPose();
        }

        private static VertexConsumer textured(MultiBufferSource bufferSource, ResourceLocation texture) {
            return bufferSource.getBuffer(JiangnanMeshPrimitives.texturedCutout(texture));
        }

        private static void texBox(PoseStack poseStack, MultiBufferSource bufferSource, ResourceLocation texture,
                float x0, float y0, float z0, float x1, float y1, float z1, int light) {
            JiangnanMeshPrimitives.drawTexturedBox(poseStack, textured(bufferSource, texture),
                    x0, y0, z0, x1, y1, z1, light);
        }

        private static void renderTeaStove(PoseStack pose, MultiBufferSource buffers, float time, float act) {
            texBox(pose, buffers, TEX_TEA_EMBER, 5, 1, 3.875f, 11, 5, 4, LightTexture.FULL_BRIGHT);
            float steamY = 12.5f + Mth.sin(time * 1.4f) * 0.5f + act * 4;
            JiangnanMeshPrimitives.drawBoxImmediate(pose, buffers.getBuffer(JiangnanMeshPrimitives.SOLID_PAINT),
                    14, steamY, 7.5f, 15, steamY + 1.5f, 8.5f,
                    0.94f, 0.94f, 0.92f, 0.55f, LightTexture.FULL_BRIGHT);
        }

        private static void renderDyeRack(PoseStack pose, MultiBufferSource buffers, int light, float time, float act) {
            VertexConsumer cloth = textured(buffers, TEX_DYE_CLOTH);
            float z = 8;
            for (int strip = 0; strip < 5; strip++) {
                float v0 = strip / 5f;
                float v1 = (strip + 1) / 5f;
                float nextZ = 8 + Mth.sin(time + (strip + 1) * 0.7f + act * 4) * (3.2f * v1);
                JiangnanMeshPrimitives.drawTexturedCard(pose, cloth, 3, 13, 20 - v0 * 16, 20 - v1 * 16,
                        z, nextZ, v0, v1, light);
                z = nextZ;
            }
        }

        private static void renderCalligraphyDesk(PoseStack pose, MultiBufferSource buffers, int light, float act) {
            float x = 4 + Mth.sin(act * 12) * 1.5f;
            texBox(pose, buffers, TEX_FOLK_WOOD, x, 11.25f, 6, x + 5, 11.75f, 6.5f, light);
            texBox(pose, buffers, TEX_INKSTONE, x + 5, 11.25f, 6, x + 6, 11.75f, 6.5f, light);
        }

        private static void renderWellWinch(PoseStack pose, MultiBufferSource buffers, int light, float act) {
            float bottom = 5 + Mth.sin(act * Mth.PI) * 4.25f;
            texBox(pose, buffers, TEX_FOLK_WOOD, 7.75f, bottom + 4, 7.75f, 8.25f, 14, 8.25f, light);
            texBox(pose, buffers, TEX_BUCKET, 6, bottom, 6, 10, bottom + 4, 10, light);
        }

        private static void renderOperaGong(PoseStack pose, MultiBufferSource buffers, int light, float act) {
            pose.pushPose();
            // 以系绳下端为轴，锣面与凸起的锣心一起摆动。
            pose.translate(8, 15, 8);
            pose.mulPose(Axis.XP.rotationDegrees(Mth.sin(act * 18) * 12));
            pose.translate(0, -4, 0);
            texBox(pose, buffers, TEX_BRONZE, -1, -1, -1, 1, 1, 0, light);
            pose.mulPose(Axis.XP.rotationDegrees(90));
            JiangnanMeshPrimitives.drawTexturedDisc(pose, textured(buffers, TEX_GONG_BRASS), 0, 0, 5, 12, light);
            pose.popPose();
        }
    }
}
