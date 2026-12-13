package io.wifi.starrailexpress.jiangnan.block;

import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class JiangnanArchBlockEntity extends BlockEntity {
    public JiangnanArchBlockEntity(BlockPos pos, BlockState state) {
        super(JiangnanBlocks.ARCH_BE, pos, state);
    }
}
