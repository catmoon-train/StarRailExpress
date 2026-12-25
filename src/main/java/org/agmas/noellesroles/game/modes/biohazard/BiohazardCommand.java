package org.agmas.noellesroles.game.modes.biohazard;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;
import org.agmas.noellesroles.game.modes.biohazard.crisis.BiohazardCrisisDirector;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSession;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.vehicle.Vehicles;

import java.util.Arrays;
import java.util.List;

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
                                                        StringArgumentType.getString(ctx, "id"))))))
                        .then(Commands.literal("vehicle")
                                .then(Commands.literal("list").executes(ctx -> listVehicles(ctx.getSource())))
                                .then(Commands.literal("spawn")
                                        .then(Commands.argument("preset", StringArgumentType.word())
                                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                        Arrays.stream(BiohazardVehicles.Preset.values()).map(p -> p.id), builder))
                                                .executes(ctx -> spawnVehicle(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "preset"), null))
                                                .then(Commands.argument("pos", Vec3Argument.vec3())
                                                        .executes(ctx -> spawnVehicle(ctx.getSource(),
                                                                StringArgumentType.getString(ctx, "preset"),
                                                                Vec3Argument.getVec3(ctx, "pos"))))))
                                .then(Commands.literal("card")
                                        .then(Commands.argument("target", EntityArgument.player())
                                                .then(Commands.argument("preset", StringArgumentType.word())
                                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                                Arrays.stream(BiohazardVehicles.Preset.values()).map(p -> p.id), builder))
                                                        .executes(ctx -> giveVehicleCard(ctx.getSource(),
                                                                EntityArgument.getPlayer(ctx, "target"),
                                                                StringArgumentType.getString(ctx, "preset")))))))
                        .then(Commands.literal("rpg")
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(ctx -> giveRpg(ctx.getSource(), EntityArgument.getPlayer(ctx, "target"), 6))
                                        .then(Commands.argument("ammo", IntegerArgumentType.integer(0, 64))
                                                .executes(ctx -> giveRpg(ctx.getSource(), EntityArgument.getPlayer(ctx, "target"),
                                                        IntegerArgumentType.getInteger(ctx, "ammo"))))))
                        .then(Commands.literal("hero")
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(ctx -> forceHero(ctx.getSource(), EntityArgument.getPlayer(ctx, "target"), "armor"))
                                        .then(Commands.argument("type", StringArgumentType.word())
                                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                        List.of("armor", "hunter", "commando"), builder))
                                                .executes(ctx -> forceHero(ctx.getSource(),
                                                        EntityArgument.getPlayer(ctx, "target"),
                                                        StringArgumentType.getString(ctx, "type"))))))));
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

    private static int listVehicles(CommandSourceStack src) {
        src.sendSuccess(() -> Component.literal("Biohazard vehicles (/biohazard vehicle spawn <preset> [pos]):")
                .withStyle(ChatFormatting.GOLD), false);
        for (BiohazardVehicles.Preset preset : BiohazardVehicles.Preset.values()) {
            src.sendSuccess(() -> Component.literal(" - " + preset.id + ": " + preset.summary())
                    .withStyle(ChatFormatting.AQUA), false);
        }
        return BiohazardVehicles.Preset.values().length;
    }

    private static int spawnVehicle(CommandSourceStack src, String presetId, Vec3 explicitPos) {
        BiohazardVehicles.Preset preset = BiohazardVehicles.Preset.byId(presetId);
        if (preset == null) {
            src.sendFailure(Component.translatable("commands.noellesroles.biohazard.unknown_vehicle"));
            return 0;
        }
        float yaw = src.getRotation().y;
        Vec3 pos = explicitPos;
        if (pos == null) {
            pos = src.getPosition();
            if (src.getEntity() instanceof Player) {
                double distance = preset.model.flying() ? 6.5 : Math.max(3.5, preset.model.length / 2 + 1);
                pos = pos.add(Vec3.directionFromRotation(0, yaw).scale(distance));
            }
        }
        if (!BiohazardVehicles.spawnPreset(src.getLevel(), pos, yaw, preset)) {
            src.sendFailure(Component.translatable("commands.noellesroles.biohazard.vehicle_space"));
            return 0;
        }
        Vec3 finalPos = pos;
        src.sendSuccess(() -> Component.translatable("commands.noellesroles.biohazard.vehicle_spawned",
                Component.translatable("vehicle.biohazard." + preset.id),
                (int) Math.floor(finalPos.x), (int) Math.floor(finalPos.y), (int) Math.floor(finalPos.z)), true);
        return 1;
    }

    private static int giveVehicleCard(CommandSourceStack src, ServerPlayer target, String presetId) {
        BiohazardVehicles.Preset preset = BiohazardVehicles.Preset.byId(presetId);
        if (preset == null) {
            src.sendFailure(Component.translatable("commands.noellesroles.biohazard.unknown_vehicle"));
            return 0;
        }
        target.addItem(preset.card());
        src.sendSuccess(() -> Component.translatable("commands.noellesroles.biohazard.vehicle_card_given",
                Component.translatable("vehicle.biohazard." + preset.id), target.getScoreboardName()), true);
        return 1;
    }

    private static int giveRpg(CommandSourceStack src, ServerPlayer target, int ammo) {
        target.addItem(ModItems.RPG.getDefaultInstance());
        if (ammo > 0) {
            target.addItem(new ItemStack(Vehicles.AMMO, ammo));
        }
        src.sendSuccess(() -> Component.translatable("commands.noellesroles.biohazard.rpg_given",
                target.getScoreboardName(), ammo), true);
        return 1;
    }

    private static int forceHero(CommandSourceStack src, ServerPlayer target, String type) {
        BiohazardSession session = BiohazardSessions.active(src.getLevel());
        if (session == null) {
            src.sendFailure(Component.translatable("commands.noellesroles.biohazard.no_session"));
            return 0;
        }
        boolean ok = switch (type.toLowerCase(java.util.Locale.ROOT)) {
            case "armor" -> session.forceAwakenArmorHero(target);
            case "hunter" -> session.forceAwakenHunter(target, false);
            case "commando" -> session.forceAwakenHunter(target, true);
            default -> false;
        };
        if (!ok) {
            src.sendFailure(Component.translatable("commands.noellesroles.biohazard.no_session"));
            return 0;
        }
        src.sendSuccess(() -> Component.translatable("commands.noellesroles.biohazard.hero_forced",
                target.getScoreboardName(), type), true);
        return 1;
    }
}
