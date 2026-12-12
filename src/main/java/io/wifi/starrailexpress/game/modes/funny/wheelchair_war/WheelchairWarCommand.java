package io.wifi.starrailexpress.game.modes.funny.wheelchair_war;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;

/**
 * 轮椅大战相关命令：/wheelchairwar stash 打开战备仓库与战备背包。
 */
public final class WheelchairWarCommand {
    private WheelchairWarCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("wheelchairwar")
                .then(Commands.literal("stash")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            WheelchairWarStashManager.openStashScreen(player);
                            return 1;
                        })));
    }
}
