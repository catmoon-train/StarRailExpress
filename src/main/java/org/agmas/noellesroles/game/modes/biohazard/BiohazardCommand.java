package org.agmas.noellesroles.game.modes.biohazard;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;
import org.agmas.noellesroles.game.modes.biohazard.crisis.BiohazardCrisisDirector;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSession;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;

public final class BiohazardCommand {
    private BiohazardCommand() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("biohazard")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("status").executes(ctx -> status(ctx.getSource())))
                        .then(Commands.literal("draft")
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(ctx -> grantDraft(ctx.getSource(), EntityArgument.getPlayer(ctx, "target"), BiohazardCardId.Rarity.RARE))))
                        .then(Commands.literal("crisis")
                                .then(Commands.argument("type", StringArgumentType.word())
                                        .executes(ctx -> triggerCrisis(ctx.getSource(), StringArgumentType.getString(ctx, "type")))))
                        .then(Commands.literal("rage")
                                .then(Commands.argument("target", EntityArgument.player())
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 100))
                                                .executes(ctx -> addRage(ctx.getSource(), EntityArgument.getPlayer(ctx, "target"),
                                                        IntegerArgumentType.getInteger(ctx, "amount"))))))
                        .then(Commands.literal("gun")
                                .then(Commands.argument("target", EntityArgument.player())
                                        .then(Commands.argument("id", StringArgumentType.word())
                                                .executes(ctx -> giveGun(ctx.getSource(), EntityArgument.getPlayer(ctx, "target"),
                                                        StringArgumentType.getString(ctx, "id"))))))));
    }

    private static int status(CommandSourceStack src) {
        BiohazardSession session = BiohazardSessions.active(src.getLevel());
        if (session == null) {
            src.sendFailure(Component.translatable("commands.noellesroles.biohazard.no_session"));
            return 0;
        }
        src.sendSuccess(() -> Component.translatable("commands.noellesroles.biohazard.status",
                        session.phase().name(),
                        session.crisis().activeTypeId(),
                        session.crisis().remainingSeconds(src.getLevel().getGameTime()))
                .withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static int grantDraft(CommandSourceStack src, ServerPlayer target, BiohazardCardId.Rarity min) {
        BiohazardSession session = BiohazardSessions.active(src.getLevel());
        if (session == null) {
            src.sendFailure(Component.translatable("commands.noellesroles.biohazard.no_session"));
            return 0;
        }
        session.queueGuaranteedOffer(target, min);
        src.sendSuccess(() -> Component.translatable("commands.noellesroles.biohazard.draft_queued", target.getScoreboardName()), true);
        return 1;
    }

    private static int triggerCrisis(CommandSourceStack src, String typeName) {
        BiohazardSession session = BiohazardSessions.active(src.getLevel());
        if (session == null) {
            src.sendFailure(Component.translatable("commands.noellesroles.biohazard.no_session"));
            return 0;
        }
        for (BiohazardCrisisDirector.CrisisType type : BiohazardCrisisDirector.CrisisType.values()) {
            if (type != BiohazardCrisisDirector.CrisisType.NONE && type.cmdName.equalsIgnoreCase(typeName)) {
                session.crisis().forceTrigger(src.getLevel(), session, type);
                src.sendSuccess(() -> Component.translatable("commands.noellesroles.biohazard.crisis_triggered", type.cmdName), true);
                return 1;
            }
        }
        src.sendFailure(Component.translatable("commands.noellesroles.biohazard.unknown_crisis"));
        return 0;
    }

    private static int addRage(CommandSourceStack src, ServerPlayer target, int amount) {
        BiohazardSession session = BiohazardSessions.active(src.getLevel());
        if (session == null) {
            src.sendFailure(Component.translatable("commands.noellesroles.biohazard.no_session"));
            return 0;
        }
        session.addRage(target, amount);
        session.syncSinglePlayer(target);
        src.sendSuccess(() -> Component.translatable("commands.noellesroles.biohazard.rage_added", amount, target.getScoreboardName()), true);
        return 1;
    }

    private static int giveGun(CommandSourceStack src, ServerPlayer target, String id) {
        for (BiohazardGunSpec spec : BiohazardGunSpec.values()) {
            if (spec.name().equalsIgnoreCase(id) || spec.itemId.equalsIgnoreCase(id)) {
                var stack = BiohazardItems.itemForGun(spec).getDefaultInstance();
                BioGunItem.initStack(stack, spec);
                target.addItem(stack);
                src.sendSuccess(() -> Component.translatable("commands.noellesroles.biohazard.gun_given",
                        Component.translatable("item.noellesroles." + spec.itemId), target.getScoreboardName()), true);
                return 1;
            }
        }
        src.sendFailure(Component.translatable("commands.noellesroles.biohazard.unknown_gun"));
        return 0;
    }
}
