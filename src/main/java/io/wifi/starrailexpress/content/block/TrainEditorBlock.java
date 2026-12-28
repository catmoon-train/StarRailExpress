package io.wifi.starrailexpress.content.block;

import io.wifi.starrailexpress.train.TrainEditor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class TrainEditorBlock extends Block implements GameMasterBlock {
    public TrainEditorBlock() { super(Properties.of().strength(-1, 3600000).noLootTable()); }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.canUseGameMasterBlocks()) return InteractionResult.FAIL;
        if (player instanceof ServerPlayer server) TrainEditor.open(server, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
