package org.agmas.noellesroles.commands;
import io.wifi.utils.SreI18n;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.role.bouns.roles.PurpleMonsterRole;

/** Test command: bypasses map, player count, mood and role-disable conditions. */
public final class PurpleMonsterCommand {
    private PurpleMonsterCommand() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> dispatcher.register(
                Commands.literal("sre:purple_monster")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("trigger")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(PurpleMonsterCommand::trigger)))));
    }

    private static int trigger(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(context, "player");
        if (!PurpleMonsterRole.forceStart(target)) {
            context.getSource().sendFailure(Component.translatable("sre.auto.88d3e9f36755"));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.17320611bfdd").append(String.valueOf(target.getName().getString())).append(Component.translatable("sre.auto.4c501369bc48")), true);
        return 1;
    }
}
