package io.wifi.starrailexpress.station.block;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.replay.board.ReplayBoardService;
import io.wifi.starrailexpress.cca.AutoStartComponent;
import io.wifi.starrailexpress.cca.ParticipationComponent;
import io.wifi.starrailexpress.network.OpenBackpackScreenPayload;
import io.wifi.starrailexpress.network.OpenProgressionScreenPayload;
import io.wifi.starrailexpress.network.OpenRoleRosterScreenPayload;
import io.wifi.starrailexpress.network.OpenSkinScreenPaylod;
import io.wifi.starrailexpress.network.ShowStatsPayload;
import io.wifi.starrailexpress.station.gen.StationZone;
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

/**
 * 空间站大厅功能方块统一交互调度器（悬浮屏与科幻控制台共用）。
 */
public final class StationActions {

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
                        Component.literal("✦ [参战状态] 当前已切换为：" + (joined ? "§a参与下局游戏" : "§e暂不参与（观战）")),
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
                player.getFoodData().eat(6, 0.8f);
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 30, 0, false, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 8, 0, false, false, true));
                spawnParticles(player, ParticleTypes.END_ROD, 16);
                player.displayClientMessage(
                        Component.literal("✦ [星穹餐饮区] 已为您调制「液态星云拿铁」，能量与移速已补充！").withStyle(ChatFormatting.AQUA),
                        false);
                return true;
            }
            case "lounge_relax" -> {
                playTechChime(player, 1.1f);
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 10, 0, false, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 20 * 8, 0, false, false, true));
                spawnParticles(player, ParticleTypes.SNOWFLAKE, 18);
                player.displayClientMessage(
                        Component.literal("✦ [星穹休息区] 重力舒缓场已开启，祝您旅途惬意。").withStyle(ChatFormatting.WHITE),
                        false);
                return true;
            }
            case "chess_hint" -> {
                playTechChime(player, 1.28f);
                spawnParticles(player, ParticleTypes.END_ROD, 10);
                player.displayClientMessage(
                        Component.literal("✦ [棋牌室] 欢迎来到星穹对弈大厅，可与同伴在圆桌落座休整、交流战术。").withStyle(ChatFormatting.AQUA),
                        false);
                return true;
            }
            case "train_info" -> {
                player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(),
                        SoundSource.BLOCKS, 0.8f, 1.2f);
                player.displayClientMessage(
                        Component.literal("✦ [终末星空列车] 正在 1 号星轨月台待命 · 跃迁引擎预热中，随时准备驶向下一片星域。")
                                .withStyle(ChatFormatting.AQUA),
                        false);
                return true;
            }
            default -> {
                return false;
            }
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
        player.sendSystemMessage(Component.literal("§7设计理念：以「终末列车」为主题，连接星空的未来空间站。点击下方分区即可快捷跃迁："));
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
        player.sendSystemMessage(Component.literal("§7提示：站在「星穹传送阵」上潜行或右键，也可直接进行空间跃迁。"));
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
