package io.wifi.starrailexpress.station.block;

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
            "液态星云拿铁",
            "极光冰薄荷苏打",
            "琥珀星尘冷萃"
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
                sendStationScreen(player, "role_intro", "全职业百科图鉴");
                return true;
            }
            case "map_intro" -> {
                playTechChime(player, 1.35f);
                sendStationScreen(player, "map_intro", "全地图机关详情");
                return true;
            }
            case "map_rotation" -> {
                playTechChime(player, 1.3f);
                sendStationScreen(player, "map_rotation", "地图轮换池");
                return true;
            }
            case "role_guess" -> {
                playTechChime(player, 1.25f);
                sendStationScreen(player, "role_guess", "阵营身份推理笔记");
                return true;
            }
            case "command_manual" -> {
                playTechChime(player, 1.3f);
                sendStationScreen(player, "command_manual", "列车指令速查手册");
                return true;
            }
            case "client_settings" -> {
                playTechChime(player, 1.25f);
                sendStationScreen(player, "client_settings", "客户端显示与音效设置");
                return true;
            }
            case "match_records" -> {
                playTechChime(player, 1.3f);
                if (MatchRecordStore.isAvailable()) {
                    MatchRecordService.openListWindow(player, 0, 0);
                } else {
                    player.displayClientMessage(
                            Component.literal("✦ [星穹战绩库] 当前未连接全局数据库，已为您打开个人生涯统计面板。")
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
                            Component.literal("✦ [星穹回放厅] 当前暂无可播放的战局回放记录，完成一局游戏后将自动生成回放。")
                                    .withStyle(ChatFormatting.GRAY),
                            false);
                    return true;
                }
                boolean shown = ReplayBoardService.show(player.serverLevel(), "station_cinema", SRE.REPLAY_MANAGER);
                if (shown) {
                    player.displayClientMessage(
                            Component.literal("✦ [星穹回放厅] 已在巨幕启动本局游戏回放！").withStyle(ChatFormatting.AQUA),
                            true);
                } else {
                    player.displayClientMessage(
                            Component.literal("✦ [星穹回放厅] 暂无回放数据或巨幕尚未注册，完成对局或重新生成空间站后即可播放。")
                                    .withStyle(ChatFormatting.GRAY),
                            false);
                }
                return true;
            }
            case "replay_clear" -> {
                playTechChime(player, 1.1f);
                int cleared = ReplayBoardService.clearScreen(player.serverLevel(), "station_cinema");
                player.displayClientMessage(
                        Component.literal("✦ [星穹回放厅] 已清理巨幕回放文本实体 (" + cleared + " 个)。")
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
                            Component.literal("✦ [职业池投票] 当前已有职业池投票正在进行中。").withStyle(ChatFormatting.YELLOW),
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
                broadcast(player.getServer(), Component.literal("✦ [职业轮换] ")
                        .withStyle(ChatFormatting.AQUA)
                        .append(Component.literal("管理员已一键刷新轮换池（78 职业 / 30 修饰符）。").withStyle(ChatFormatting.WHITE)));
                return true;
            }
            case "gm_roster_toggle" -> {
                if (!requireOp(player)) return true;
                playTechChime(player, 1.25f);
                boolean next = !RoleRosterManager.isEnabled();
                RoleRosterManager.setEnabled(next);
                broadcast(player.getServer(), Component.literal("✦ [职业轮换] ")
                        .withStyle(ChatFormatting.AQUA)
                        .append(Component.literal(next ? "已切换为「工作日轮换限制模式」" : "已切换为「周末全职业开放模式」")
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
                        Component.literal("✦ [投票系统] 已切换为：" + (nextPaused ? "§c已暂停投票" : "§a正常开放投票")),
                        true);
                return true;
            }
            case "gm_panel" -> {
                if (!requireOp(player)) return true;
                playTechChime(player, 1.35f);
                sendStationScreen(player, "game_manage", "全局游戏管理面板");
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
                        Component.literal("✦ [参战状态] 当前已切换为：" + (joined ? "§a参与下局游戏" : "§e暂不参与（观战，注意长时间旁观可能被清理）")),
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
                        Component.literal("✦ [星穹餐饮区] 已为您调制「" + drink + "」，能量与移速已补充！"
                                + (gotCoco ? "（附赠 1 枚可食用「星穹冰椰特饮🥥」）" : ""))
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
                            Component.literal("✦ [星穹休息区] 已恢复标准人工重力。").withStyle(ChatFormatting.GRAY),
                            true);
                } else {
                    player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 12, 0, false, false, true));
                    player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 20 * 45, 0, false, false, true));
                    player.addEffect(new MobEffectInstance(MobEffects.JUMP, 20 * 45, 1, false, false, true));
                    spawnParticles(player, ParticleTypes.SNOWFLAKE, 20);
                    player.displayClientMessage(
                            Component.literal("✦ [星穹休息区] 零重力舒缓场已开启（45s 轻盈漫步 · 再次点击可关闭）。")
                                    .withStyle(ChatFormatting.AQUA),
                            true);
                }
                return true;
            }
            case "chess_hint", "roulette_guide" -> {
                playTechChime(player, 1.28f);
                spawnParticles(player, ParticleTypes.END_ROD, 10);
                player.sendSystemMessage(Component.literal("§6════════ ✦ 棋牌娱乐室 · 恶魔轮盘对战指南 ✦ ════════"));
                player.sendSystemMessage(Component.literal("§f1. 两名玩家分别坐上同一张轮盘赌桌南北或东西两侧的「对战座椅」。"));
                player.sendSystemMessage(Component.literal("§f2. 坐好后§b右键赌桌中心§f登记就绪；双方皆就绪后再次右键中心即可开始对局。"));
                player.sendSystemMessage(Component.literal("§7提示：本区还设有星穹抽奖机与「阵营身份推理笔记」练习终端。"));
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
                    Component.literal("✦ 您的客户端尚未同步「" + fallbackName + "」快捷通道，请通过 ESC/背包菜单打开。")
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
                    Component.literal("✦ 仅管理员（OP 权限 2）可操作此游戏管理终端。").withStyle(ChatFormatting.RED),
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
        player.sendSystemMessage(Component.literal("§b════════ ✦ 终末星空列车 · 空间站导览终端 ✦ ════════"));
        player.sendSystemMessage(Component.literal("§7点击下方任意分区即可立即跃迁，或站在「星穹跃迁阵」上右键切换目标 / 潜行传送："));
        MutableComponent row1 = Component.empty();
        StationZone[] zones = StationZone.values();
        for (int i = 0; i < zones.length; i++) {
            StationZone z = zones[i];
            MutableComponent btn = Component.literal("§f[§b" + z.displayName + "§f] ")
                    .withStyle(style -> style
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/sre:station teleport " + z.id))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                    Component.literal("点击传送至 " + z.displayName))));
            row1.append(btn);
            if ((i + 1) % 4 == 0 || i == zones.length - 1) {
                player.sendSystemMessage(row1);
                row1 = Component.empty();
            }
        }
        MapVotingComponent voting = MapVotingComponent.KEY.get(player.serverLevel());
        int ready = ParticipationComponent.KEY.get(player.serverLevel()).getParticipatingOnlineCount();
        player.sendSystemMessage(Component.literal("§7当前参战就绪: §a" + ready + " 人 §7| 预设模式: §b" + voting.getPresetGameMode()));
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
