package io.wifi.starrailexpress.jiangnan.block;

import io.wifi.starrailexpress.content.block_entity.SyncingBlockEntity;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public class JiangnanFolkTaskBlockEntity extends SyncingBlockEntity {
    private int actionTicks = 0;

    public JiangnanFolkTaskBlockEntity(BlockPos pos, BlockState state) {
        super(JiangnanBlocks.FOLK_TASK_BE, pos, state);
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, JiangnanFolkTaskBlockEntity be) {
        if (be.actionTicks > 0) {
            be.actionTicks--;
        }
    }

    public int getActionTicks() {
        return actionTicks;
    }

    @Override
    public boolean triggerEvent(int type, int data) {
        if (type == 1) {
            this.actionTicks = 40;
            return true;
        }
        return super.triggerEvent(type, data);
    }
}
