package io.wifi.starrailexpress.jiangnan.block;

import io.wifi.starrailexpress.content.block_entity.SyncingBlockEntity;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public class JiangnanBronzeBellBlockEntity extends SyncingBlockEntity {
    private int ringTicks = 0;

    public JiangnanBronzeBellBlockEntity(BlockPos pos, BlockState state) {
        super(JiangnanBlocks.BRONZE_BELL_BE, pos, state);
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, JiangnanBronzeBellBlockEntity be) {
        if (be.ringTicks > 0) {
            be.ringTicks--;
        }
    }

    public int getRingTicks() {
        return ringTicks;
    }

    @Override
    public boolean triggerEvent(int type, int data) {
        if (type == 1) {
            this.ringTicks = 60;
            return true;
        }
        return super.triggerEvent(type, data);
    }
}
