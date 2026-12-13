package io.wifi.starrailexpress.jiangnan.block;

import io.wifi.starrailexpress.content.block.VentHatchBlock;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class JiangnanCulvertBlockEntity extends BlockEntity {
    private float openProgress;

    public JiangnanCulvertBlockEntity(BlockPos pos, BlockState state) {
        super(JiangnanBlocks.CULVERT_BE, pos, state);
        this.openProgress = state.getOptionalValue(VentHatchBlock.OPEN).orElse(false) ? 1.0f : 0.0f;
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, JiangnanCulvertBlockEntity be) {
        float target = state.getOptionalValue(VentHatchBlock.OPEN).orElse(false) ? 1.0f : 0.0f;
        be.openProgress += (target - be.openProgress) * 0.28f;
    }

    public float getOpenProgress() {
        return openProgress;
    }
}
