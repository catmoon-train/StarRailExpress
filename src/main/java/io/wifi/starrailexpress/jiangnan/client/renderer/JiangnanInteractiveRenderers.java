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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.AttachFace;

public final class JiangnanInteractiveRenderers {
    private static final ResourceLocation TEX_FOLK_WOOD = SRE.id("textures/block/jiangnan_folk_wood.png");
    private static final ResourceLocation TEX_SLATE = SRE.id("textures/block/jiangnan_slate.png");
    private static final ResourceLocation TEX_BRONZE = SRE.id("textures/block/jiangnan_bronze.png");
    private static final ResourceLocation TEX_PATINA = SRE.id("textures/block/jiangnan_patina.png");
    private static final ResourceLocation TEX_IRON = SRE.id("textures/block/jiangnan_tea_stove_kettle.png");
    private static final ResourceLocation TEX_WELL_STONE = SRE.id("textures/block/jiangnan_well_winch_stone.png");

    private JiangnanInteractiveRenderers() {
    }

    private static VertexConsumer textured(MultiBufferSource bufferSource, ResourceLocation texture) {
        return bufferSource.getBuffer(JiangnanMeshPrimitives.texturedCutout(texture));
    }

    /** 青铜古钟：钟架见方块模型，这里画可摆动的钟身与敲响时的声波。 */
    public static class BronzeBell implements BlockEntityRenderer<JiangnanBronzeBellBlockEntity> {
        public BronzeBell(BlockEntityRendererProvider.Context ctx) {
        }

        @Override
        public void render(JiangnanBronzeBellBlockEntity be, float partialTick, PoseStack poseStack,
                           MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
            poseStack.pushPose();
            JiangnanArchBlockEntityRenderer.rotateHorizontal(poseStack, be.getBlockState().getValue(JiangnanBronzeBellBlock.FACING));
            int ringTicks = be.getRingTicks();
            float swing = 0.0f;
            if (ringTicks > 0) {
                float elapsed = (60.0f - ringTicks) + partialTick;
                swing = Mth.sin(elapsed * 0.55f) * (float) Math.exp(-elapsed * 0.055f) * 26.0f;
            }
            // 与 JSON 模型共用 1/16 格坐标，绕钟架横梁下沿的挂点摆动。
            poseStack.pushPose();
            poseStack.translate(0.5f, 13 / 16f, 0.5f);
            poseStack.mulPose(Axis.XP.rotationDegrees(swing));
            poseStack.scale(1 / 16f, 1 / 16f, 1 / 16f);
            poseStack.translate(-8f, -13f, -8f);
            // 钟钮、钟肩、钟身、腰箍、钟口、钟唇、钟舌与三处乳钉。
            JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_BRONZE,
                    7, 11, 7, 9, 13, 9, packedLight);
            JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_PATINA,
                    6, 10, 6, 10, 11, 10, packedLight);
            JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_PATINA,
                    5, 5, 5, 11, 10, 11, packedLight);
            JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_BRONZE,
                    4.75f, 8, 4.75f, 11.25f, 9, 11.25f, packedLight);
            JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_PATINA,
                    4, 3, 4, 12, 5, 12, packedLight);
            JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_BRONZE,
                    3.5f, 2, 3.5f, 12.5f, 3, 12.5f, packedLight);
            JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_BRONZE,
                    7, 1, 7, 9, 2, 9, packedLight);
            JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_BRONZE,
                    5, 6, 4.5f, 5.75f, 7, 5, packedLight);
            JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_BRONZE,
                    8, 6, 4.5f, 8.75f, 7, 5, packedLight);
            JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_BRONZE,
                    10, 6, 4.5f, 10.75f, 7, 5, packedLight);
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

    /**
     * 暗渠盖：地面/顶面的青石井口由方块模型绘制，这里只画按开启进度掀起的木板盖；
     * 岸墙拱形铁栅水门没有像素模型，整块按新贴图重绘。
     */
    public static class Culvert implements BlockEntityRenderer<JiangnanCulvertBlockEntity> {
        public Culvert(BlockEntityRendererProvider.Context ctx) {
        }

        @Override
        public void render(JiangnanCulvertBlockEntity be, float partialTick, PoseStack poseStack,
                           MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
            AttachFace face = be.getBlockState().getValue(JiangnanCulvertHatchBlock.FACE);
            poseStack.pushPose();
            JiangnanArchBlockEntityRenderer.rotateHorizontal(poseStack,
                    be.getBlockState().getValue(JiangnanCulvertHatchBlock.FACING));
            float openProg = be.getOpenProgress();

            if (face == AttachFace.WALL) {
                // 河岸拱形铁栅水门：青石门柱 + 上掀铁栅。
                JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_WELL_STONE,
                        0.04f, 0.02f, 0.88f, 0.14f, 0.96f, 0.98f, packedLight);
                JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_WELL_STONE,
                        0.86f, 0.02f, 0.88f, 0.96f, 0.96f, 0.98f, packedLight);
                poseStack.pushPose();
                poseStack.translate(0.0f, 0.96f, 0.92f);
                poseStack.mulPose(Axis.XP.rotationDegrees(openProg * 90.0f));
                poseStack.translate(0.0f, -0.96f, -0.92f);
                for (int b = 0; b < 4; b++) {
                    float bx = 0.22f + b * 0.17f;
                    JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_SLATE,
                            bx, 0.06f, 0.90f, bx + 0.05f, 0.92f, 0.96f, packedLight);
                }
                poseStack.popPose();
            } else {
                // 青石枯井的翻盖木板，坐标取自方块模型，绕南侧铰链掀起。
                if (face == AttachFace.CEILING) {
                    poseStack.translate(0.5f, 0.5f, 0.5f);
                    poseStack.mulPose(Axis.XP.rotationDegrees(180f));
                    poseStack.translate(-0.5f, -0.5f, -0.5f);
                }
                poseStack.scale(1 / 16f, 1 / 16f, 1 / 16f);
                poseStack.translate(0f, 3f, 14f);
                poseStack.mulPose(Axis.XP.rotationDegrees(openProg * 90f));
                poseStack.translate(0f, -3f, -14f);
                float[][] planks = {{2f, 4.875f}, {5f, 7.875f}, {8f, 10.875f}, {11f, 13.875f}};
                for (float[] plank : planks) {
                    JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_FOLK_WOOD,
                            2f, 1f, plank[0], 14f, 2.25f, plank[1], packedLight);
                }
                JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_SLATE,
                        3f, 2.25f, 2f, 5f, 2.75f, 14f, packedLight);
                JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_SLATE,
                        11f, 2.25f, 2f, 13f, 2.75f, 14f, packedLight);
                JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_IRON,
                        3f, 2.75f, 12f, 5f, 3.5f, 14f, packedLight);
                JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_IRON,
                        11f, 2.75f, 12f, 13f, 3.5f, 14f, packedLight);
                JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_IRON,
                        6f, 2.25f, 4f, 7f, 3f, 5f, packedLight);
                JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_IRON,
                        9f, 2.25f, 4f, 10f, 3f, 5f, packedLight);
                JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_BRONZE,
                        6f, 3f, 4f, 10f, 4f, 5f, packedLight);
            }
            poseStack.popPose();
        }
    }

    /** 固定部分见江南任务点方块模型，下面只画有动画或自发光的部件。 */
    public static class FolkTask implements BlockEntityRenderer<JiangnanFolkTaskBlockEntity> {
        private static final ResourceLocation TEX_TEA_EMBER =
                SRE.id("textures/block/jiangnan_tea_stove_ember.png");
        private static final ResourceLocation TEX_DYE_CLOTH =
                SRE.id("textures/block/jiangnan_dye_rack_cloth.png");
        private static final ResourceLocation TEX_INKSTONE =
                SRE.id("textures/block/jiangnan_folk_inkstone.png");
        private static final ResourceLocation TEX_BUCKET = SRE.id("textures/block/jiangnan_well_bucket.png");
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

        private static void renderTeaStove(PoseStack pose, MultiBufferSource buffers, float time, float act) {
            JiangnanMeshPrimitives.drawTextureBox(pose, buffers, TEX_TEA_EMBER,
                    5, 1, 3.875f, 11, 5, 4, LightTexture.FULL_BRIGHT);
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
            JiangnanMeshPrimitives.drawTextureBox(pose, buffers, TEX_FOLK_WOOD,
                    x, 11.25f, 6, x + 5, 11.75f, 6.5f, light);
            JiangnanMeshPrimitives.drawTextureBox(pose, buffers, TEX_INKSTONE,
                    x + 5, 11.25f, 6, x + 6, 11.75f, 6.5f, light);
        }

        private static void renderWellWinch(PoseStack pose, MultiBufferSource buffers, int light, float act) {
            float bottom = 5 + Mth.sin(act * Mth.PI) * 4.25f;
            JiangnanMeshPrimitives.drawTextureBox(pose, buffers, TEX_FOLK_WOOD,
                    7.75f, bottom + 4, 7.75f, 8.25f, 14, 8.25f, light);
            JiangnanMeshPrimitives.drawTextureBox(pose, buffers, TEX_BUCKET,
                    6, bottom, 6, 10, bottom + 4, 10, light);
        }

        private static void renderOperaGong(PoseStack pose, MultiBufferSource buffers, int light, float act) {
            pose.pushPose();
            // 以系绳下端为轴，锣面与凸起的锣心一起摆动。
            pose.translate(8, 15, 8);
            pose.mulPose(Axis.XP.rotationDegrees(Mth.sin(act * 18) * 12));
            pose.translate(0, -4, 0);
            JiangnanMeshPrimitives.drawTextureBox(pose, buffers, TEX_BRONZE, -1, -1, -1, 1, 1, 0, light);
            pose.mulPose(Axis.XP.rotationDegrees(90));
            JiangnanMeshPrimitives.drawTexturedDisc(pose, textured(buffers, TEX_GONG_BRASS), 0, 0, 5, 12, light);
            pose.popPose();
        }
    }
}
