package org.agmas.noellesroles.commands;

import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import org.agmas.noellesroles.game.command_block.CommandBlockDirector;
import org.agmas.noellesroles.game.command_block.CommandBlockFinaleManager;
import org.agmas.noellesroles.packet.CommandBlockFinaleS2CPacket;

/** 祸患的终端：下一局强制刷新命令方块事件，并提供管理员结算演出预览命令。 */
public final class CommandBlockCommand {
    private CommandBlockCommand() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> dispatcher.register(
                Commands.literal("sre:command_block")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("next").executes(CommandBlockCommand::forceNext))
                        .then(Commands.literal("preview")
                                .then(Commands.literal("destroy")
                                        .executes(ctx -> preview(ctx, CommandBlockFinaleS2CPacket.KIND_DESTROYED,
                                                "command.noellesroles.command_block.preview_destroy")))
                                .then(Commands.literal("win")
                                        .executes(ctx -> preview(ctx, CommandBlockFinaleS2CPacket.KIND_VICTORY,
                                                "command.noellesroles.command_block.preview_win")))
                                .then(Commands.literal("stop")
                                        .executes(ctx -> preview(ctx, CommandBlockFinaleS2CPacket.KIND_STOP,
                                                "command.noellesroles.command_block.preview_stop"))))));
    }

    private static int forceNext(CommandContext<CommandSourceStack> context) {
        ServerLevel level = context.getSource().getLevel();
        if (!CommandBlockDirector.forceNextRound(level)) {
            context.getSource().sendFailure(Component.translatable("command.noellesroles.command_block.next_rejected"));
            return 0;
        }
        context.getSource().sendSuccess(
                () -> Component.translatable("command.noellesroles.command_block.next_forced"), true);
        return 1;
    }

    private static int preview(CommandContext<CommandSourceStack> context, int kind, String messageKey) {
        CommandSourceStack source = context.getSource();
        ServerLevel level = source.getLevel();
        CommandBlockFinaleManager.triggerPreview(level, kind, source.getPosition());
        source.sendSuccess(() -> Component.translatable(messageKey), false);
        return 1;
    }
}
