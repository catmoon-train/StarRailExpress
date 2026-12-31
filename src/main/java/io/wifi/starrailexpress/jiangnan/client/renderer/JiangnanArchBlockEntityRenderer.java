package io.wifi.starrailexpress.jiangnan.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import io.wifi.starrailexpress.jiangnan.block.*;
import io.wifi.starrailexpress.jiangnan.client.mesh.JiangnanMeshPrimitives;
import io.wifi.starrailexpress.jiangnan.mesh.JiangnanMoonBridgeGeometry;
import io.wifi.starrailexpress.jiangnan.mesh.JiangnanMoonBridgeGeometry.Part;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * 江南建筑渲染器。飞檐、栏板、亭顶的固定造型都来自像素模型：飞檐、栏板由区块烘焙；
 * 亭顶沿用原来的 5×5 覆盖范围，需要按比例放大后在这里绘制；月拱桥石饰锚点仍是整桥构件。
 */
public class JiangnanArchBlockEntityRenderer implements BlockEntityRenderer<JiangnanArchBlockEntity> {
    private static final List<Part> WIDE_X = JiangnanMoonBridgeGeometry.build(false, true);
    private static final List<Part> WIDE_Z = JiangnanMoonBridgeGeometry.build(true, true);
    private static final List<Part> NARROW_X = JiangnanMoonBridgeGeometry.build(false, false);
    private static final List<Part> NARROW_Z = JiangnanMoonBridgeGeometry.build(true, false);
    /** 亭顶像素模型半宽 0.5 格，放大到原来的 2.85 格半径。 */
    private static final float ROOF_SCALE_XZ = 5.7f;
    /** 亭顶像素模型 1 格高，放大到宝顶约 3.2 格。 */
    private static final float ROOF_SCALE_Y = 3.2f;
    private static final ResourceLocation TEX_BRONZE = SRE.id("textures/block/jiangnan_bronze.png");
    private final BlockRenderDispatcher blocks;

    public JiangnanArchBlockEntityRenderer(BlockEntityRendererProvider.Context ctx) {
        blocks = ctx.getBlockRenderDispatcher();
    }

    private void renderMoonBridge(JiangnanArchBlockEntity be, PoseStack pose, MultiBufferSource buffers,
                                  int fallbackLight, int overlay) {
        BlockState state = be.getBlockState();
        boolean alongZ = state.getValue(JiangnanMoonBridgeBlock.AXIS) == Direction.Axis.Z;
        boolean wide = state.getValue(JiangnanMoonBridgeBlock.WIDE);
        List<Part> parts = alongZ ? (wide ? WIDE_Z : NARROW_Z) : (wide ? WIDE_X : NARROW_X);
        // 缓存按负轴侧建模；反向时把模型和取光点同时平移到锚点另一侧。
        int shift = JiangnanMoonBridgeGeometry.transverseShift(state.getValue(JiangnanMoonBridgeBlock.REVERSED));
        int dx = alongZ ? shift : 0, dz = alongZ ? 0 : shift;
        pose.translate(dx, 0, dz);
        Level level = be.getLevel();
        BlockPos.MutableBlockPos sample = new BlockPos.MutableBlockPos();
        for (Part part : parts) {
            sample.setWithOffset(be.getBlockPos(), part.lightX() + dx, part.lightY(), part.lightZ() + dz);
            int light = level != null && level.hasChunkAt(sample) ? LevelRenderer.getLightColor(level, sample) : fallbackLight;
            pose.pushPose();
            pose.translate(part.x(), part.y(), part.z());
            pose.mulPose(part.rotation());
            pose.scale(part.scaleX(), part.scaleY(), part.scaleZ());
            pose.translate(-.5, -.5, -.5);
            blocks.renderSingleBlock(part.material().defaultBlockState(), pose, buffers, light, overlay);
            pose.popPose();
        }
    }

    @Override
    public void render(JiangnanArchBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        Block block = state.getBlock();
        poseStack.pushPose();

        if (block == JiangnanBlocks.MOON_BRIDGE) {
            renderMoonBridge(be, poseStack, bufferSource, packedLight, packedOverlay);
        } else if (block == JiangnanBlocks.PAVILION_ROOF) {
            // 亭顶跨 5×5 格：把单格像素模型放大到原覆盖范围再绘制。
            poseStack.translate(0.5f, 0f, 0.5f);
            poseStack.scale(ROOF_SCALE_XZ, ROOF_SCALE_Y, ROOF_SCALE_XZ);
            poseStack.translate(-0.5f, 0f, -0.5f);
            // renderSingleBlock 会按 ENTITYBLOCK_ANIMATED 分派到物品渲染，无法画出这里的烘焙模型。
            blocks.getModelRenderer().renderModel(poseStack.last(),
                    bufferSource.getBuffer(ItemBlockRenderTypes.getRenderType(state, false)),
                    state, blocks.getBlockModel(state), 1f, 1f, 1f, packedLight, packedOverlay);
        } else if (block == JiangnanBlocks.CURVED_EAVE
                && state.getValue(JiangnanCurvedEaveBlock.SHAPE) == JiangnanCurvedEaveBlock.EaveShape.OUTER_CORNER) {
            // 翘角造型见方块模型，这里只画檐角随风摆动的铜风铎。
            Level lvl = be.getLevel();
            float time = lvl != null ? (lvl.getGameTime() + partialTick) * 0.08f : 0f;
            float sway = Mth.sin(time + be.getBlockPos().getX() * 0.7f) * 6.0f;
            rotateHorizontal(poseStack, state.getValue(JiangnanCurvedEaveBlock.FACING));
            poseStack.translate(0.94f, 0.94f, 0.06f);
            poseStack.mulPose(Axis.ZP.rotationDegrees(sway));
            poseStack.scale(1 / 16f, 1 / 16f, 1 / 16f);
            JiangnanMeshPrimitives.drawTextureBox(poseStack, bufferSource, TEX_BRONZE,
                    -0.6f, -3.2f, -0.6f, 0.6f, 0f, 0.6f, packedLight);
        } else if (block == JiangnanBlocks.LATTICE_PANEL && state.getValue(JiangnanLatticePanelBlock.OPEN)) {
            // 关闭状态由区块烘焙模型，开启时整扇格扇绕轴转开。
            rotateHorizontal(poseStack, state.getValue(JiangnanLatticePanelBlock.FACING));
            poseStack.translate(0.10f, 0.0f, 0.0f);
            poseStack.mulPose(Axis.YP.rotationDegrees(72.0f));
            blocks.renderSingleBlock(state, poseStack, bufferSource, packedLight, packedOverlay);
        }

        poseStack.popPose();
    }

    static void rotateHorizontal(PoseStack poseStack, Direction facing) {
        poseStack.translate(0.5, 0.0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - facing.toYRot()));
        poseStack.translate(-0.5, 0.0, -0.5);
    }

    @Override
    public boolean shouldRenderOffScreen(JiangnanArchBlockEntity be) {
        Block block = be.getBlockState().getBlock();
        return block == JiangnanBlocks.PAVILION_ROOF || block == JiangnanBlocks.MOON_BRIDGE;
    }

    @Override
    public int getViewDistance() {
        return 144;
    }
}
