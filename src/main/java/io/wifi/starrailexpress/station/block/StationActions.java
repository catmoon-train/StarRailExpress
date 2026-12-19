package io.wifi.starrailexpress.station.block;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.replay.board.ReplayBoardService;
import io.wifi.starrailexpress.cca.AutoStartComponent;
import io.wifi.starrailexpress.cca.MapVotingComponent;
import io.wifi.starrailexpress.cca.ParticipationComponent;
import io.wifi.starrailexpress.content.vote.RolePoolVote;
import io.wifi.starrailexpress.game.voting.MapVotingManager;
import io.wifi.starrailexpress.network.OpenBackpackScreenPayload;
import io.wifi.starrailexpress.network.OpenProgressionScreenPayload;
import io.wifi.starrailexpress.network.OpenRoleRosterScreenPayload;
import io.wifi.starrailexpress.network.OpenSkinScreenPaylod;
import io.wifi.starrailexpress.network.OpenStationScreenPayload;
import io.wifi.starrailexpress.network.ShowStatsPayload;
import io.wifi.starrailexpress.roster.RoleRosterManager;
import io.wifi.starrailexpress.station.StationInfoService;
import io.wifi.starrailexpress.station.StationModeVoteService;
import io.wifi.starrailexpress.station.gen.StationZone;
import net.exmo.sre.record.MatchRecordService;
import net.exmo.sre.record.MatchRecordStore;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.concurrent.ThreadLocalRandom;

public final class StationActions {

    private static final String[] SPACE_DRINKS = {
            SreI18n.tr("sre.auto.5839453cbd2b"),
            SreI18n.tr("sre.auto.ca59207adb73"),
            SreI18n.tr("sre.auto.82e6738b6725")
    };

    private StationActions() {
    }

    public static boolean execute(ServerPlayer player, String action, String title) {
        if (action == null || action.isBlank() || "none".equalsIgnoreCase(action)) {
            if (title != null && !title.isBlank()) {
                player.displayClientMessage(Component.literal("✦ " + title).withStyle(ChatFormatting.AQUA), true);
                playTechChime(player, 1.35f);
                return true;
            }
            return false;
        }
        switch (action) {
            case "stats" -> {
                playTechChime(player, 1.35f);
                ServerPlayNetworking.send(player, new ShowStatsPayload(player.getUUID()));
                return true;
            }
            case "skins" -> {
                playTechChime(player, 1.45f);
                ServerPlayNetworking.send(player, OpenSkinScreenPaylod.INSTANCE);
                return true;
            }
            case "progression" -> {
                playTechChime(player, 1.25f);
                ServerPlayNetworking.send(player, OpenProgressionScreenPayload.INSTANCE);
                return true;
            }
            case "backpack" -> {
                playTechChime(player, 1.3f);
                ServerPlayNetworking.send(player, OpenBackpackScreenPayload.INSTANCE);
                return true;
            }
            case "roster" -> {
                playTechChime(player, 1.2f);
                ServerPlayNetworking.send(player, new OpenRoleRosterScreenPayload(false));
                return true;
            }
            case "mode_vote" -> {
                playTechChime(player, 1.38f);
                StationModeVoteService.startModeThenMapVote(
                        player.createCommandSourceStack().withPermission(4), player);
                return true;
            }
            case "role_intro" -> {
                playTechChime(player, 1.35f);
                sendStationScreen(player, "role_intro", SreI18n.tr("sre.auto.dade4185d185"));
                return true;
            }
            case "map_intro" -> {
                playTechChime(player, 1.35f);
                sendStationScreen(player, "map_intro", SreI18n.tr("sre.auto.a9b6e863b4c3"));
                return true;
            }
            case "map_rotation" -> {
                playTechChime(player, 1.3f);
                sendStationScreen(player, "map_rotation", SreI18n.tr("sre.auto.2ff6b9f64982"));
                return true;
            }
            case "role_guess" -> {
                playTechChime(player, 1.25f);
                sendStationScreen(player, "role_guess", SreI18n.tr("sre.auto.837a69b77d58"));
                return true;
            }
            case "command_manual" -> {
                playTechChime(player, 1.3f);
                sendStationScreen(player, "command_manual", SreI18n.tr("sre.auto.d80ab251140b"));
                return true;
            }
            case "client_settings" -> {
                playTechChime(player, 1.25f);
                sendStationScreen(player, "client_settings", SreI18n.tr("sre.auto.772bfeb70041"));
                return true;
            }
            case "match_records" -> {
                playTechChime(player, 1.3f);
                if (MatchRecordStore.isAvailable()) {
                    MatchRecordService.openListWindow(player, 0, 0);
                } else {
                    player.displayClientMessage(
                            Component.translatable("sre.auto.ca114ab4938a")
                                    .withStyle(ChatFormatting.YELLOW),
                            false);
                    ServerPlayNetworking.send(player, new ShowStatsPayload(player.getUUID()));
                }
                return true;
            }
            case "newspaper_guide" -> {
                playTechChime(player, 1.4f);
                StationInfoService.sendBeginnerGuideNewspaper(player);
                return true;
            }
            case "newspaper_lore" -> {
                playTechChime(player, 1.35f);
                StationInfoService.sendStationLoreNewspaper(player);
                return true;
            }
            case "quest_summary" -> {
                playTechChime(player, 1.28f);
                StationInfoService.sendPlayerProgressionSummary(player);
                return true;
            }
            case "wallet_info" -> {
                playTechChime(player, 1.32f);
                StationInfoService.sendPlayerWalletSummary(player);
                return true;
            }
            case "replay_show" -> {
                playTechChime(player, 1.3f);
                if (SRE.REPLAY_MANAGER == null) {
                    player.displayClientMessage(
                            Component.translatable("sre.auto.97e09c546184")
                                    .withStyle(ChatFormatting.GRAY),
                            false);
                    return true;
                }
                boolean shown = ReplayBoardService.show(player.serverLevel(), "station_cinema", SRE.REPLAY_MANAGER);
                if (shown) {
                    player.displayClientMessage(
                            Component.translatable("sre.auto.782fb5904b20").withStyle(ChatFormatting.AQUA),
                            true);
                } else {
                    player.displayClientMessage(
                            Component.translatable("sre.auto.b02ca47b74e5")
                                    .withStyle(ChatFormatting.GRAY),
                            false);
                }
                return true;
            }
            case "replay_clear" -> {
                playTechChime(player, 1.1f);
                int cleared = ReplayBoardService.clearScreen(player.serverLevel(), "station_cinema");
                player.displayClientMessage(
                        Component.translatable("sre.auto.bd62d79cf076").append(String.valueOf(cleared)).append(Component.translatable("sre.auto.bb4d43d045f0"))
                                .withStyle(ChatFormatting.AQUA),
                        true);
                return true;
            }
            case "gm_mode_vote" -> {
                if (!requireOp(player)) return true;
                playTechChime(player, 1.4f);
                StationModeVoteService.startModeThenMapVote(
                        player.createCommandSourceStack().withPermission(4), player);
                return true;
            }
            case "gm_pool_vote" -> {
                if (!requireOp(player)) return true;
                playTechChime(player, 1.35f);
                if (RolePoolVote.isRunning()) {
                    player.displayClientMessage(
                            Component.translatable("sre.auto.600fd61b7078").withStyle(ChatFormatting.YELLOW),
                            true);
                } else {
                    runPlayerCommand(player, "tmm:votemap pool");
                }
                return true;
            }
            case "gm_votemap" -> {
                if (!requireOp(player)) return true;
                playTechChime(player, 1.4f);
                runPlayerCommand(player, "tmm:votemap");
                return true;
            }
            case "gm_roster_admin" -> {
                if (!requireOp(player)) return true;
                playTechChime(player, 1.35f);
                ServerPlayNetworking.send(player, new OpenRoleRosterScreenPayload(true));
                return true;
            }
            case "gm_roster_random" -> {
                if (!requireOp(player)) return true;
                playTechChime(player, 1.42f);
                RoleRosterManager.setEnabled(true);
                RoleRosterManager.randomRoster(78, 30, false);
                broadcast(player.getServer(), Component.translatable("sre.auto.6aee2e6f31b5")
                        .withStyle(ChatFormatting.AQUA)
                        .append(Component.translatable("sre.auto.ec6cd0d358b2").withStyle(ChatFormatting.WHITE)));
                return true;
            }
            case "gm_roster_toggle" -> {
                if (!requireOp(player)) return true;
                playTechChime(player, 1.25f);
                boolean next = !RoleRosterManager.isEnabled();
                RoleRosterManager.setEnabled(next);
                broadcast(player.getServer(), Component.translatable("sre.auto.6aee2e6f31b5")
                        .withStyle(ChatFormatting.AQUA)
                        .append((next ? Component.translatable("sre.auto.1b123c508a06")
                                : Component.translatable("sre.auto.8491fde28646"))
                                .withStyle(next ? ChatFormatting.GREEN : ChatFormatting.GOLD)));
                return true;
            }
            case "gm_vote_pause_toggle" -> {
                if (!requireOp(player)) return true;
                playTechChime(player, 1.2f);
                MapVotingManager manager = MapVotingManager.getInstance();
                boolean nextPaused = !manager.isVotingSystemPaused();
                manager.setVotingSystemPaused(nextPaused);
                player.displayClientMessage(
                        Component.translatable("sre.auto.383400856e04")
                                .append(nextPaused ? Component.translatable("sre.auto.730c9906b431")
                                        : Component.translatable("sre.auto.42df2dfa1e61")),
                        true);
                return true;
            }
            case "gm_panel" -> {
                if (!requireOp(player)) return true;
                playTechChime(player, 1.35f);
                sendStationScreen(player, "game_manage", SreI18n.tr("sre.auto.dd2d8cb43d52"));
                return true;
            }
            case "gm_stop" -> {
                if (!requireOp(player)) return true;
                playTechChime(player, 0.9f);
                runPlayerCommand(player, "tmm:stop");
                return true;
            }
            case "gm_autostart" -> {
                if (!requireOp(player)) return true;
                playTechChime(player, 1.3f);
                AutoStartComponent auto = AutoStartComponent.KEY.get(player.serverLevel());
                String cmd = auto.startTime > 0 ? "tmm:autoStart 0" : "tmm:autoStart 15";
                runPlayerCommand(player, cmd);
                return true;
            }
            case "gm_round_reset" -> {
                if (!requireOp(player)) return true;
                playTechChime(player, 1.2f);
                runPlayerCommand(player, "tmm:round reset");
                return true;
            }
            case "gm_participate" -> {
                playTechChime(player, 1.4f);
                boolean joined = ParticipationComponent.KEY.get(player.serverLevel()).toggleParticipating(player);
                player.displayClientMessage(
                        Component.translatable("sre.auto.259bce8ec580")
                                .append(joined ? Component.translatable("sre.auto.6e59ea0dbc4b")
                                        : Component.translatable("sre.auto.ef7b047b8982")),
                        true);
                return true;
            }
            case "tutorial_info", "directory" -> {
                playTechChime(player, 1.4f);
                sendDirectoryGuide(player);
                return true;
            }
            case "dining_serve" -> {
                playTechChime(player, 1.55f);
                String drink = SPACE_DRINKS[ThreadLocalRandom.current().nextInt(SPACE_DRINKS.length)];
                player.getFoodData().eat(6, 0.8f);
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 35, 0, false, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 8, 0, false, false, true));
                boolean gotCoco = StationInfoService.giveCoconutIfAbsent(player);
                spawnParticles(player, ParticleTypes.END_ROD, 16);
                player.displayClientMessage(
                        Component.translatable("sre.auto.3b5169b92018")
                                .append(drink)
                                .append(Component.translatable("sre.auto.73de487c7c69"))
                                .append(gotCoco ? Component.translatable("sre.auto.e8affaaed33a") : Component.empty())
                                .withStyle(ChatFormatting.AQUA),
                        false);
                return true;
            }
            case "lounge_relax" -> {
                playTechChime(player, 1.1f);
                if (player.hasEffect(MobEffects.SLOW_FALLING)) {
                    player.removeEffect(MobEffects.SLOW_FALLING);
                    player.removeEffect(MobEffects.JUMP);
                    player.displayClientMessage(
                            Component.translatable("sre.auto.d4a17f0f56b0").withStyle(ChatFormatting.GRAY),
                            true);
                } else {
                    player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 12, 0, false, false, true));
                    player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 20 * 45, 0, false, false, true));
                    player.addEffect(new MobEffectInstance(MobEffects.JUMP, 20 * 45, 1, false, false, true));
                    spawnParticles(player, ParticleTypes.SNOWFLAKE, 20);
                    player.displayClientMessage(
                            Component.translatable("sre.auto.2b407816576e")
                                    .withStyle(ChatFormatting.AQUA),
                            true);
                }
                return true;
            }
            case "chess_hint", "roulette_guide" -> {
                playTechChime(player, 1.28f);
                spawnParticles(player, ParticleTypes.END_ROD, 10);
                player.sendSystemMessage(Component.translatable("sre.auto.a607d3a3c788"));
                player.sendSystemMessage(Component.translatable("sre.auto.c7be1b5b256a"));
                player.sendSystemMessage(Component.translatable("sre.auto.8d4a28e93aa1"));
                player.sendSystemMessage(Component.translatable("sre.auto.bde541754c0e"));
                return true;
            }
            case "train_info" -> {
                player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(),
                        SoundSource.BLOCKS, 0.8f, 1.2f);
                StationInfoService.sendMapPoolDetailChat(player);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private static void sendStationScreen(ServerPlayer player, String screenId, String fallbackName) {
        if (ServerPlayNetworking.canSend(player, OpenStationScreenPayload.ID)) {
            ServerPlayNetworking.send(player, new OpenStationScreenPayload(screenId));
        } else {
            player.displayClientMessage(
                    Component.translatable("sre.auto.026f7010f34b").append(String.valueOf(fallbackName)).append(Component.translatable("sre.auto.e9bae840ff0e"))
                            .withStyle(ChatFormatting.GRAY),
                    true);
        }
    }

    private static void broadcast(MinecraftServer server, Component msg) {
        if (server == null) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.sendSystemMessage(msg);
        }
    }

    private static boolean requireOp(ServerPlayer player) {
        if (!player.hasPermissions(2)) {
            player.displayClientMessage(
                    Component.translatable("sre.auto.f914a7520226").withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        return true;
    }

    private static void runPlayerCommand(ServerPlayer player, String cmd) {
        MinecraftServer server = player.getServer();
        if (server != null) {
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(4), cmd);
        }
    }

    private static void sendDirectoryGuide(ServerPlayer player) {
        player.sendSystemMessage(Component.translatable("sre.auto.891276039659"));
        player.sendSystemMessage(Component.translatable("sre.auto.74cb7af26ac9"));
        MutableComponent row1 = Component.empty();
        StationZone[] zones = StationZone.values();
        for (int i = 0; i < zones.length; i++) {
            StationZone z = zones[i];
            MutableComponent btn = Component.literal("§f[§b" + z.displayName + "§f] ")
                    .withStyle(style -> style
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/sre:station teleport " + z.id))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                    Component.translatable("sre.auto.35a8c496fe57").append(String.valueOf(z.displayName)))));
            row1.append(btn);
            if ((i + 1) % 4 == 0 || i == zones.length - 1) {
                player.sendSystemMessage(row1);
                row1 = Component.empty();
            }
        }
        MapVotingComponent voting = MapVotingComponent.KEY.get(player.serverLevel());
        int ready = ParticipationComponent.KEY.get(player.serverLevel()).getParticipatingOnlineCount();
        player.sendSystemMessage(Component.translatable("sre.auto.629dc6f5fe27").append(String.valueOf(ready)).append(Component.translatable("sre.auto.817be7d1775e")).append(String.valueOf(voting.getPresetGameMode())));
    }

    private static void playTechChime(ServerPlayer player, float pitch) {
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.BLOCKS, 0.7f, pitch);
    }

    private static void spawnParticles(ServerPlayer player, net.minecraft.core.particles.SimpleParticleType type, int count) {
        if (player.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(type, player.getX(), player.getY() + 1.1, player.getZ(),
                    count, 0.45, 0.45, 0.45, 0.03);
        }
    }
}
