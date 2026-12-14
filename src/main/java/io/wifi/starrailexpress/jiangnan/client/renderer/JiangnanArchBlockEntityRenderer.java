package io.wifi.starrailexpress.jiangnan.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import io.wifi.starrailexpress.jiangnan.block.*;
import io.wifi.starrailexpress.jiangnan.client.mesh.JiangnanMeshPrimitives;
import io.wifi.starrailexpress.jiangnan.mesh.JiangnanMeshGeometry;
import io.wifi.starrailexpress.jiangnan.mesh.JiangnanMoonBridgeGeometry;
import io.wifi.starrailexpress.jiangnan.mesh.JiangnanMoonBridgeGeometry.Part;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

public class JiangnanArchBlockEntityRenderer implements BlockEntityRenderer<JiangnanArchBlockEntity> {
    private static final List<Part> WIDE_X = JiangnanMoonBridgeGeometry.build(false, true);
    private static final List<Part> WIDE_Z = JiangnanMoonBridgeGeometry.build(true, true);
    private static final List<Part> NARROW_X = JiangnanMoonBridgeGeometry.build(false, false);
    private static final List<Part> NARROW_Z = JiangnanMoonBridgeGeometry.build(true, false);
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

        if (block == JiangnanBlocks.CURVED_EAVE) {
            Direction facing = state.getValue(JiangnanCurvedEaveBlock.FACING);
            rotateHorizontal(poseStack, facing);
            JiangnanCurvedEaveBlock.EaveShape shape = state.getValue(JiangnanCurvedEaveBlock.SHAPE);
            List<JiangnanMeshGeometry.Quad> quads = switch (shape) {
                case OUTER_CORNER -> JiangnanMeshPrimitives.EAVE_OUTER;
                case INNER_CORNER -> JiangnanMeshPrimitives.EAVE_INNER;
                case RIDGE_END -> JiangnanMeshPrimitives.EAVE_RIDGE;
                default -> JiangnanMeshPrimitives.EAVE_STRAIGHT;
            };
            JiangnanMeshPrimitives.submitQuads(poseStack, bufferSource, quads, packedLight);
            if (shape == JiangnanCurvedEaveBlock.EaveShape.OUTER_CORNER) {
                // 檐角铜风铎微摆
                Level lvl = be.getLevel();
                float time = lvl != null ? (lvl.getGameTime() + partialTick) * 0.08f : 0f;
                float sway = Mth.sin(time + be.getBlockPos().getX() * 0.7f) * 6.0f;
                poseStack.pushPose();
                poseStack.translate(0.98f, 0.44f, -0.08f);
                poseStack.mulPose(Axis.ZP.rotationDegrees(sway));
                VertexConsumer vc = bufferSource.getBuffer(JiangnanMeshPrimitives.SOLID_PAINT);
                JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, -0.04f, -0.20f, -0.04f, 0.04f, 0.0f, 0.04f,
                        0.68f, 0.54f, 0.28f, 1.0f, packedLight);
                poseStack.popPose();
            }
        } else if (block == JiangnanBlocks.PAVILION_ROOF) {
            JiangnanMeshPrimitives.submitQuads(poseStack, bufferSource, JiangnanMeshPrimitives.PAVILION_ROOF, packedLight);
        } else if (block == JiangnanBlocks.MOON_BRIDGE) {
            renderMoonBridge(be, poseStack, bufferSource, packedLight, packedOverlay);
        } else if (block == JiangnanBlocks.ARCH_BRIDGE_TRIM) {
            Direction facing = state.getValue(JiangnanArchBridgeTrimBlock.FACING);
            rotateHorizontal(poseStack, facing);
            int idx = state.getValue(JiangnanArchBridgeTrimBlock.PART).ordinal();
            JiangnanMeshPrimitives.submitQuads(poseStack, bufferSource, JiangnanMeshPrimitives.BRIDGE_PARTS[idx], packedLight);
        } else if (block == JiangnanBlocks.LATTICE_PANEL) {
            Direction facing = state.getValue(JiangnanLatticePanelBlock.FACING);
            rotateHorizontal(poseStack, facing);
            if (state.getValue(JiangnanLatticePanelBlock.OPEN)) {
                poseStack.translate(0.10f, 0.0f, 0.0f);
                poseStack.mulPose(Axis.YP.rotationDegrees(72.0f));
            }
            JiangnanMeshPrimitives.submitQuads(poseStack, bufferSource, JiangnanMeshPrimitives.LATTICE_PANEL, packedLight);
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
