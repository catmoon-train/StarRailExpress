package io.wifi.starrailexpress.content.item;

import io.wifi.starrailexpress.train.TrainEditor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

public final class TrainSpawnTool extends Item {
    public TrainSpawnTool() { super(new Properties().stacksTo(1)); }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        if (player == null || !player.isShiftKeyDown() || !player.canUseGameMasterBlocks()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer server) TrainEditor.bind(server, context.getClickedPos());
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }
}
