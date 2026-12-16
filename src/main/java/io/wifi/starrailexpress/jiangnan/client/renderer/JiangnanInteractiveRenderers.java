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

    /**
     * 江南民俗场景任务点渲染器：使用自绘像素贴图重绘的实体模型（保留原动画）。
     */
    public static class FolkTask implements BlockEntityRenderer<JiangnanFolkTaskBlockEntity> {
        private static final ResourceLocation TEX_TEA_CLAY =
                SRE.id("textures/block/jiangnan_tea_stove_clay.png");
        private static final ResourceLocation TEX_TEA_EMBER =
                SRE.id("textures/block/jiangnan_tea_stove_ember.png");
        private static final ResourceLocation TEX_TEA_KETTLE =
                SRE.id("textures/block/jiangnan_tea_stove_kettle.png");
        private static final ResourceLocation TEX_FOLK_WOOD =
                SRE.id("textures/block/jiangnan_folk_wood.png");
        private static final ResourceLocation TEX_DYE_CLOTH =
                SRE.id("textures/block/jiangnan_dye_rack_cloth.png");
        private static final ResourceLocation TEX_DESK_WOOD =
                SRE.id("textures/block/jiangnan_calligraphy_desk_wood.png");
        private static final ResourceLocation TEX_DESK_PAPER =
                SRE.id("textures/block/jiangnan_calligraphy_desk_paper.png");
        private static final ResourceLocation TEX_INKSTONE =
                SRE.id("textures/block/jiangnan_folk_inkstone.png");
        private static final ResourceLocation TEX_WELL_STONE =
                SRE.id("textures/block/jiangnan_well_winch_stone.png");
        private static final ResourceLocation TEX_WELL_WATER =
                SRE.id("textures/block/jiangnan_well_winch_water.png");
        private static final ResourceLocation TEX_GONG_LACQUER =
                SRE.id("textures/block/jiangnan_opera_gong_lacquer.png");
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
            Level lvl = be.getLevel();
            float time = lvl != null ? (lvl.getGameTime() + partialTick) * 0.08f : 0f;
            float act = be.getActionTicks() > 0 ? (be.getActionTicks() - partialTick) / 40.0f : 0f;
            switch (block.getKind()) {
                case TEA_STOVE -> renderTeaStove(poseStack, bufferSource, packedLight, time, act);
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

        /** 红泥茶灶：陶砖炉身 + 炉口柴火 + 紫砂提梁壶 + 袅袅茶烟。 */
        private static void renderTeaStove(PoseStack poseStack, MultiBufferSource bufferSource,
                int light, float time, float act) {
            texBox(poseStack, bufferSource, TEX_TEA_CLAY, 0.25f, 0.0f, 0.25f, 0.75f, 0.375f, 0.75f, light);
            texBox(poseStack, bufferSource, TEX_TEA_CLAY, 0.2f, 0.375f, 0.2f, 0.8f, 0.45f, 0.8f, light);
            texBox(poseStack, bufferSource, TEX_TEA_EMBER, 0.34375f, 0.0625f, 0.1625f,
                    0.65625f, 0.25f, 0.275f, LightTexture.FULL_BRIGHT);
            texBox(poseStack, bufferSource, TEX_TEA_KETTLE, 0.375f, 0.45f, 0.375f, 0.625f, 0.6375f, 0.625f, light);
            texBox(poseStack, bufferSource, TEX_TEA_KETTLE, 0.4125f, 0.6375f, 0.4125f, 0.5875f, 0.675f, 0.5875f, light);
            texBox(poseStack, bufferSource, TEX_TEA_KETTLE, 0.475f, 0.675f, 0.475f, 0.525f, 0.70625f, 0.525f, light);
            texBox(poseStack, bufferSource, TEX_TEA_KETTLE, 0.369f, 0.6375f, 0.4625f, 0.406f, 0.744f, 0.5375f, light);
            texBox(poseStack, bufferSource, TEX_TEA_KETTLE, 0.594f, 0.6375f, 0.4625f, 0.631f, 0.744f, 0.5375f, light);
            texBox(poseStack, bufferSource, TEX_TEA_KETTLE, 0.369f, 0.744f, 0.4625f, 0.631f, 0.7875f, 0.5375f, light);
            texBox(poseStack, bufferSource, TEX_TEA_KETTLE, 0.625f, 0.5125f, 0.4625f, 0.7125f, 0.55625f, 0.5375f, light);
            float steamBob = Mth.sin(time * 1.4f) * 0.06f + act * 0.25f;
            JiangnanMeshPrimitives.drawBoxImmediate(poseStack,
                    bufferSource.getBuffer(JiangnanMeshPrimitives.SOLID_PAINT),
                    0.45f, 0.68f + steamBob, 0.45f, 0.55f, 0.84f + steamBob, 0.55f,
                    0.94f, 0.94f, 0.92f, 0.55f, LightTexture.FULL_BRIGHT);
        }

        /** 染坊晾布架：陈年木架 + 随风起伏的蓝印花布。 */
        private static void renderDyeRack(PoseStack poseStack, MultiBufferSource bufferSource,
                int light, float time, float act) {
            texBox(poseStack, bufferSource, TEX_FOLK_WOOD, 0.075f, 0.0f, 0.45f, 0.15f, 1.4125f, 0.55f, light);
            texBox(poseStack, bufferSource, TEX_FOLK_WOOD, 0.85f, 0.0f, 0.45f, 0.925f, 1.4125f, 0.55f, light);
            texBox(poseStack, bufferSource, TEX_FOLK_WOOD, 0.075f, 1.325f, 0.4375f, 0.925f, 1.4125f, 0.5375f, light);
            texBox(poseStack, bufferSource, TEX_FOLK_WOOD, 0.075f, 0.175f, 0.45f, 0.925f, 0.2625f, 0.55f, light);
            for (int s = 0; s < 5; s++) {
                float yTop = 1.325f - s * 0.2125f;
                float yBottom = yTop - 0.2125f;
                float zTop = 0.5f + Mth.sin(time + s * 0.7f + act * 4.0f) * (0.04f * s);
                float zBottom = 0.5f + Mth.sin(time + (s + 1) * 0.7f + act * 4.0f) * (0.04f * (s + 1));
                JiangnanMeshPrimitives.drawTexturedCard(poseStack, textured(bufferSource, TEX_DYE_CLOTH),
                        0.18125f, 0.81875f, yTop, yBottom, zTop, zBottom, light);
            }
        }

        /** 文房画案：紫檀条案 + 宣纸墨迹 + 墨砚朱砂 + 挥毫毛笔。 */
        private static void renderCalligraphyDesk(PoseStack poseStack, MultiBufferSource bufferSource,
                int light, float act) {
            texBox(poseStack, bufferSource, TEX_DESK_WOOD, 0.0625f, 0.625f, 0.1625f, 0.9375f, 0.725f, 0.8375f, light);
            texBox(poseStack, bufferSource, TEX_DESK_WOOD, 0.1125f, 0.0f, 0.2f, 0.1875f, 0.625f, 0.275f, light);
            texBox(poseStack, bufferSource, TEX_DESK_WOOD, 0.8125f, 0.0f, 0.2f, 0.8875f, 0.625f, 0.275f, light);
            texBox(poseStack, bufferSource, TEX_DESK_WOOD, 0.1125f, 0.0f, 0.725f, 0.1875f, 0.625f, 0.8f, light);
            texBox(poseStack, bufferSource, TEX_DESK_WOOD, 0.8125f, 0.0f, 0.725f, 0.8875f, 0.625f, 0.8f, light);
            texBox(poseStack, bufferSource, TEX_DESK_WOOD, 0.1875f, 0.5375f, 0.175f, 0.8125f, 0.625f, 0.225f, light);
            texBox(poseStack, bufferSource, TEX_DESK_WOOD, 0.1875f, 0.5375f, 0.775f, 0.8125f, 0.625f, 0.825f, light);
            texBox(poseStack, bufferSource, TEX_DESK_PAPER, 0.2125f, 0.725f, 0.2625f, 0.7875f, 0.74375f, 0.7375f, light);
            texBox(poseStack, bufferSource, TEX_INKSTONE, 0.8f, 0.725f, 0.2875f, 0.9125f, 0.76875f, 0.4625f, light);
            float brushX = 0.33f + Mth.sin(act * 12.0f) * 0.12f;
            texBox(poseStack, bufferSource, TEX_DESK_WOOD, brushX, 0.74375f, 0.3875f,
                    brushX + 0.2875f, 0.76875f, 0.425f, light);
            texBox(poseStack, bufferSource, TEX_INKSTONE, brushX + 0.2875f, 0.74375f, 0.3875f,
                    brushX + 0.35f, 0.76875f, 0.425f, light);
        }

        /** 青石井辘轳：青石井栏 + 辘轳木架 + 起落吊桶。 */
        private static void renderWellWinch(PoseStack poseStack, MultiBufferSource bufferSource,
                int light, float act) {
            texBox(poseStack, bufferSource, TEX_WELL_STONE, 0.225f, 0.0f, 0.225f, 0.775f, 0.35f, 0.35f, light);
            texBox(poseStack, bufferSource, TEX_WELL_STONE, 0.225f, 0.0f, 0.65f, 0.775f, 0.35f, 0.775f, light);
            texBox(poseStack, bufferSource, TEX_WELL_STONE, 0.225f, 0.0f, 0.35f, 0.35f, 0.35f, 0.65f, light);
            texBox(poseStack, bufferSource, TEX_WELL_STONE, 0.65f, 0.0f, 0.35f, 0.775f, 0.35f, 0.65f, light);
            texBox(poseStack, bufferSource, TEX_WELL_STONE, 0.2125f, 0.35f, 0.2125f, 0.3625f, 0.45f, 0.3625f, light);
            texBox(poseStack, bufferSource, TEX_WELL_STONE, 0.6375f, 0.35f, 0.2125f, 0.7875f, 0.45f, 0.3625f, light);
            texBox(poseStack, bufferSource, TEX_WELL_STONE, 0.2125f, 0.35f, 0.6375f, 0.3625f, 0.45f, 0.7875f, light);
            texBox(poseStack, bufferSource, TEX_WELL_STONE, 0.6375f, 0.35f, 0.6375f, 0.7875f, 0.45f, 0.7875f, light);
            texBox(poseStack, bufferSource, TEX_WELL_WATER, 0.35f, 0.2625f, 0.35f, 0.65f, 0.2875f, 0.65f, light);
            texBox(poseStack, bufferSource, TEX_FOLK_WOOD, 0.0875f, 0.0f, 0.4375f, 0.1625f, 1.1625f, 0.55f, light);
            texBox(poseStack, bufferSource, TEX_FOLK_WOOD, 0.8375f, 0.0f, 0.4375f, 0.9125f, 1.1625f, 0.55f, light);
            texBox(poseStack, bufferSource, TEX_FOLK_WOOD, 0.0875f, 1.0625f, 0.425f, 0.9125f, 1.1375f, 0.5375f, light);
            texBox(poseStack, bufferSource, TEX_FOLK_WOOD, 0.4f, 0.825f, 0.425f, 0.6f, 1.025f, 0.575f, light);
            float bucketBottom = 0.3375f + Mth.sin(act * (float) Math.PI) * 0.42f;
            float bucketTop = bucketBottom + 0.2f;
            if (bucketTop < 0.82f) {
                JiangnanMeshPrimitives.drawTexturedCard(poseStack, textured(bufferSource, TEX_FOLK_WOOD),
                        0.4875f, 0.5125f, 0.825f, bucketTop, 0.5f, 0.5f, light);
            }
            texBox(poseStack, bufferSource, TEX_FOLK_WOOD, 0.425f, bucketBottom, 0.425f, 0.575f, bucketTop, 0.575f, light);
        }

        /** 梨园铜锣架：朱漆木架 + 黄铜锣面（受击摆动）。 */
        private static void renderOperaGong(PoseStack poseStack, MultiBufferSource bufferSource,
                int light, float act) {
            texBox(poseStack, bufferSource, TEX_GONG_LACQUER, 0.075f, 0.0f, 0.4375f, 0.15f, 1.4f, 0.55f, light);
            texBox(poseStack, bufferSource, TEX_GONG_LACQUER, 0.85f, 0.0f, 0.4375f, 0.925f, 1.4f, 0.55f, light);
            texBox(poseStack, bufferSource, TEX_GONG_LACQUER, 0.075f, 1.3125f, 0.425f, 0.925f, 1.4f, 0.5375f, light);
            texBox(poseStack, bufferSource, TEX_GONG_LACQUER, 0.075f, 0.0f, 0.4375f, 0.925f, 0.075f, 0.55f, light);
            texBox(poseStack, bufferSource, TEX_GONG_LACQUER, 0.3125f, 1.075f, 0.481f, 0.3375f, 1.3125f, 0.506f, light);
            texBox(poseStack, bufferSource, TEX_GONG_LACQUER, 0.6625f, 1.075f, 0.481f, 0.6875f, 1.3125f, 0.506f, light);
            poseStack.pushPose();
            poseStack.translate(0.5f, 0.8375f, 0.5f);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0f + Mth.sin(act * 18.0f) * 12.0f));
            JiangnanMeshPrimitives.drawTexturedDisc(poseStack, textured(bufferSource, TEX_GONG_BRASS),
                    0f, 0.02f, 0.32f, 20, light);
            poseStack.popPose();
        }
    }
}
