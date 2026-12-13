package io.wifi.starrailexpress.jiangnan.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.content.block.api.LightBlockInterface;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import io.wifi.starrailexpress.jiangnan.block.JiangnanLanternBlock;
import io.wifi.starrailexpress.jiangnan.block.JiangnanPropBlockEntity;
import io.wifi.starrailexpress.jiangnan.block.JiangnanSeatBlock;
import io.wifi.starrailexpress.jiangnan.client.mesh.JiangnanMeshPrimitives;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public class JiangnanPropBlockEntityRenderer implements BlockEntityRenderer<JiangnanPropBlockEntity> {
    public JiangnanPropBlockEntityRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void render(JiangnanPropBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        Block block = state.getBlock();
        poseStack.pushPose();

        if (block == JiangnanBlocks.TAISHI_CHAIR) {
            Direction facing = state.getValue(JiangnanSeatBlock.FACING);
            JiangnanArchBlockEntityRenderer.rotateHorizontal(poseStack, facing);
            JiangnanMeshPrimitives.submitQuads(poseStack, bufferSource, JiangnanMeshPrimitives.TAISHI_CHAIR, packedLight);
        } else if (block == JiangnanBlocks.DRUM_STOOL) {
            JiangnanMeshPrimitives.submitQuads(poseStack, bufferSource, JiangnanMeshPrimitives.DRUM_STOOL, packedLight);
        } else if (block == JiangnanBlocks.PALACE_LANTERN || block == JiangnanBlocks.STONE_LANTERN) {
            Direction facing = state.getValue(JiangnanLanternBlock.FACING);
            JiangnanArchBlockEntityRenderer.rotateHorizontal(poseStack, facing);
            boolean lit = state.getValue(LightBlockInterface.LIT) && state.getValue(LightBlockInterface.ACTIVE);
            Level lvl = be.getLevel();
            if (lvl != null) {
                SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(lvl);
                if (blackout != null && (blackout.blackOutRemainingTicks > 0 || blackout.isNightEventActive())) {
                    lit = false;
                }
            }
            int renderLight = lit ? LightTexture.FULL_BRIGHT : packedLight;
            if (block == JiangnanBlocks.PALACE_LANTERN) {
                JiangnanMeshPrimitives.submitQuads(poseStack, bufferSource,
                        lit ? JiangnanMeshPrimitives.PALACE_LANTERN_LIT : JiangnanMeshPrimitives.PALACE_LANTERN_OFF,
                        renderLight);
            } else {
                JiangnanMeshPrimitives.submitQuads(poseStack, bufferSource,
                        lit ? JiangnanMeshPrimitives.STONE_LANTERN_LIT : JiangnanMeshPrimitives.STONE_LANTERN_OFF,
                        renderLight);
            }
            if (lit) {
                VertexConsumer vc = bufferSource.getBuffer(JiangnanMeshPrimitives.SOLID_PAINT);
                JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, 0.43f, 0.42f, 0.43f, 0.57f, 0.58f, 0.57f,
                        1.0f, 0.55f, 0.25f, 0.85f, LightTexture.FULL_BRIGHT);
            }
        }

        poseStack.popPose();
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
