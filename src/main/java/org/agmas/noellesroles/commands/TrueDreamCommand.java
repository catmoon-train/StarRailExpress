package org.agmas.noellesroles.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.content.effects.TrueDreamManager;

public final class TrueDreamCommand {
    private static final int DEFAULT_SECONDS = 90;

    private TrueDreamCommand() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            registerRoot(dispatcher, "sre:dream");
            registerRoot(dispatcher, "truedream");
        });
    }

    private static void registerRoot(CommandDispatcher<CommandSourceStack> dispatcher, String root) {
        dispatcher.register(Commands.literal(root)
                .requires(source -> source.hasPermission(2))
                .executes(ctx -> startDream(ctx.getSource(), ctx.getSource().getPlayerOrException(), DEFAULT_SECONDS))
                .then(Commands.literal("wake").then(Commands.argument("target", EntityArgument.player())
                        .executes(ctx -> manage(ctx, false))))
                .then(Commands.literal("orb").then(Commands.argument("target", EntityArgument.player())
                        .executes(ctx -> manage(ctx, true))))
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(ctx -> startDream(ctx.getSource(),
                                EntityArgument.getPlayer(ctx, "player"), DEFAULT_SECONDS))
                        .then(Commands.argument("seconds", IntegerArgumentType.integer(10, 90))
                                .executes(ctx -> startDream(ctx.getSource(),
                                        EntityArgument.getPlayer(ctx, "player"),
                                        IntegerArgumentType.getInteger(ctx, "seconds"))))));
    }

    private static int manage(CommandContext<CommandSourceStack> ctx, boolean orb) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(ctx, "target");
        boolean success = orb ? org.agmas.noellesroles.content.effects.DreamLoopManager.spawnOrb(target)
                : org.agmas.noellesroles.content.effects.DreamLoopManager.wake(target);
        if (!success) {
            ctx.getSource().sendFailure(Component.translatable("command.noellesroles.true_dream.unavailable", target.getName()));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable(orb ? "command.noellesroles.true_dream.orb"
                : "command.noellesroles.true_dream.wake", target.getName()), false);
        return 1;
    }

    private static int startDream(CommandSourceStack source, ServerPlayer target, int seconds)
            throws CommandSyntaxException {
        if (!target.isAlive() || target.isSpectator()) {
            source.sendFailure(Component.translatable("command.noellesroles.true_dream.no_bed",
                    target.getDisplayName()));
            return 0;
        }
        if (!TrueDreamManager.startCommandBedDream(target, seconds * 20)) {
            source.sendFailure(Component.translatable("command.noellesroles.true_dream.no_bed",
                    target.getDisplayName()));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.noellesroles.true_dream.started",
                target.getDisplayName(), String.format("%d", seconds)), false);
        return 1;
    }
}
