package io.wifi.starrailexpress.game.modes.doors.client;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.doors.DoorSanityHandler;
import io.wifi.starrailexpress.game.modes.doors.network.DoorStateS2CPayload;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * Door 模式客户端 HUD 渲染器。
 */
public final class DoorHudRenderer {
    private static boolean active;
    private static int currentHighestDoor;
    private static int playerDoor;
    private static int totalKillerCores;
    private static int maxKillerCores;
    private static boolean killerManifestedNearby;
    private static int alertType;
    private static int alertTicks;
    private static long alertExpireMs;
    private static boolean hidingInCloset;
    private static float health = 20.0f;
    private static float trailingHealth = 20.0f;
    private static long lastFrameMs = 0L;
    private static long doorAdvanceAnimMs = 0L;
    private static float maxHealth = 20.0f;
    private static boolean isKiller;
    private static int voidLagThreshold = 5;

    private DoorHudRenderer() {
    }

    public static void update(DoorStateS2CPayload payload) {
        active = payload.active();
        if (payload.currentHighestDoor() > currentHighestDoor && currentHighestDoor > 0) {
            doorAdvanceAnimMs = System.currentTimeMillis();
        }
        currentHighestDoor = payload.currentHighestDoor();
        playerDoor = payload.playerDoor();
        totalKillerCores = payload.totalKillerCores();
        maxKillerCores = payload.maxKillerCores();
        killerManifestedNearby = payload.killerManifestedNearby();
        alertType = payload.alertType();
        alertTicks = payload.alertTicks();
        if (alertType != DoorStateS2CPayload.ALERT_NONE && alertTicks > 0) {
            alertExpireMs = System.currentTimeMillis() + alertTicks * 50L;
            if (alertType == DoorStateS2CPayload.ALERT_CRUCIFIX_BANISH) {
                DoorClientAnimHandler.triggerCrucifixRaise();
            } else if (alertType == DoorStateS2CPayload.ALERT_VOID
                    || alertType == DoorStateS2CPayload.ALERT_CLOSET_AMBUSH) {
                DoorClientAnimHandler.triggerHudShake(3.2f, 360L);
            } else if (alertType == DoorStateS2CPayload.ALERT_MANIFEST_FLICKER) {
                DoorClientAnimHandler.triggerHudShake(1.6f, 260L);
            }
        } else if (alertType == DoorStateS2CPayload.ALERT_NONE) {
            alertExpireMs = 0L;
        }
        hidingInCloset = payload.hidingInCloset();
        if (payload.health() < health - 0.5f) {
            DoorClientAnimHandler.triggerHudShake(2.4f, 220L);
        }
        health = payload.health();
        if (trailingHealth < health) {
            trailingHealth = health;
        }
        maxHealth = Math.max(1.0f, payload.maxHealth());
        isKiller = payload.isKiller();
        voidLagThreshold = Math.max(2, payload.voidLagThreshold());
    }

    public static void reset() {
        active = false;
        alertType = DoorStateS2CPayload.ALERT_NONE;
        alertExpireMs = 0L;
        hidingInCloset = false;
    }

    public static void render(Player player, Font font, FakeGuiGraphics context) {
        if (!active || SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()) {
            return;
        }
        long nowMs = System.currentTimeMillis();
        float dt = lastFrameMs == 0L ? 0.016f : Math.min(0.1f, (nowMs - lastFrameMs) / 1000.0f);
        lastFrameMs = nowMs;
        if (trailingHealth > health) {
            trailingHealth = Math.max(health, trailingHealth - dt * 11.5f);
        } else {
            trailingHealth = health;
        }

        int w = context.guiWidth();
        int h = context.guiHeight();
        int cx = w / 2 + DoorClientAnimHandler.computeHudShakeX();
        int sy = DoorClientAnimHandler.computeHudShakeY();

<<<<<<< Updated upstream
        // 顶部 DOORS 门牌进度（带推门金色点亮动效）与灵核计数器
        boolean doorPulse = (nowMs - doorAdvanceAnimMs) < 900L;
        String prefix = doorPulse ? SreI18n.tr("sre.auto.d53f46f19169") : SreI18n.tr("sre.auto.23e2e8b4f5e2");
        String progressStr = String.format("%s%04d / 0100", prefix, currentHighestDoor);
        Component progressComp = Component.literal(progressStr)
                .withStyle(doorPulse ? ChatFormatting.GREEN : ChatFormatting.GOLD, ChatFormatting.BOLD);
        context.drawCenteredString(font, progressComp, cx, 24 + sy, doorPulse ? 0xFF7CFF9B : 0xFFFFD275);
=======
        // 顶部 DOORS 门牌进度与灵核计数器
        String progressStr = String.format(SreI18n.tr("sre.auto.19634ead9bdb"), currentHighestDoor);
        Component progressComp = Component.literal(progressStr).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        context.drawCenteredString(font, progressComp, cx, 24, 0xFFFFD275);
>>>>>>> Stashed changes

        // 24/32人总灵核较多时，按最多 10 格浓缩条渲染避免撑爆 HUD 宽度
        StringBuilder coreIcons = new StringBuilder();
        if (maxKillerCores <= 10) {
            for (int i = 0; i < Math.max(0, maxKillerCores); i++) {
                coreIcons.append(i < totalKillerCores ? "◆" : "◇");
            }
        } else {
            int barSlots = 10;
            int filled = totalKillerCores <= 0 ? 0
                    : Math.max(1, (int) Math.round((totalKillerCores * (double) barSlots) / maxKillerCores));
            for (int i = 0; i < barSlots; i++) {
                coreIcons.append(i < filled ? "◆" : "◇");
            }
        }
        Component coreComp = Component.translatable("hud.sre.door_mode.cores",
                coreIcons.toString(), totalKillerCores, maxKillerCores);
        context.drawCenteredString(font, coreComp, cx, 36 + sy, killerManifestedNearby ? 0xFFFF5555 : 0xFFE580FF);

        if (player != null && GameUtils.isPlayerAliveAndSurvival(player)) {
            if (!isKiller) {
                // 生命值条（带延迟追赶白色残影掉血动画）
                int barW = 108;
                int barH = 8;
                int barX = cx - barW / 2;
                int barY = h - 54 + sy;
                float ratio = Mth.clamp(health / maxHealth, 0.0f, 1.0f);
                float trailRatio = Mth.clamp(trailingHealth / maxHealth, ratio, 1.0f);
                context.fill(barX - 1, barY - 1, barX + barW + 1, barY + barH + 1, 0xCC18100C);
                if (trailRatio > ratio + 0.005f) {
                    context.fill(barX, barY, barX + Math.round(barW * trailRatio), barY + barH, 0xDDFFF0D8);
                }
                int fillColor = ratio > 0.5f ? 0xFFE04848 : (ratio > 0.25f ? 0xFFFF8822 : 0xFFFF1A1A);
                context.fill(barX, barY, barX + Math.round(barW * ratio), barY + barH, fillColor);
                String hpText = String.format(SreI18n.tr("sre.auto.1c5dc5e7ce1e"), health, maxHealth, playerDoor);
                context.drawCenteredString(font, hpText, cx, barY - 10, 0xFFFCE8C8);

                // 低 SAN 减速提示
                if (SREClient.moodComponent != null) {
                    float mult = DoorSanityHandler.computeSanitySpeedMultiplier(SREClient.moodComponent.getMood());
                    if (mult < 0.99f) {
                        int penaltyPct = Math.round((1.0f - mult) * 100.0f);
                        Component sanWarn = Component.translatable("hud.sre.door_mode.san_slow", penaltyPct)
                                .withStyle(ChatFormatting.DARK_PURPLE);
                        context.drawCenteredString(font, sanWarn, cx, barY - 21, 0xFFD070FF);
                    }
                }

                // Void 落后危险提示（基于本局人数的动态阈值）
                int lag = currentHighestDoor - playerDoor;
                int warnAt = Math.max(2, voidLagThreshold - 1);
                if (lag >= warnAt) {
                    boolean flash = (System.currentTimeMillis() / 220L) % 2L == 0L;
                    Component lagComp = Component.translatable("hud.sre.door_mode.void_warning", lag, voidLagThreshold)
                            .withStyle(flash ? ChatFormatting.RED : ChatFormatting.DARK_RED, ChatFormatting.BOLD);
                    context.drawCenteredString(font, lagComp, cx, 49, 0xFFFF4444);
                }

                if (hidingInCloset) {
                    Component hideComp = Component.translatable("hud.sre.door_mode.hiding")
                            .withStyle(ChatFormatting.AQUA);
                    context.drawCenteredString(font, hideComp, cx, h / 2 + 28, 0xFF7CE8FF);
                }
            } else {
                String stateKey = hidingInCloset ? "hud.sre.door_mode.killer_ambushing"
                        : (killerManifestedNearby ? "hud.sre.door_mode.killer_manifested" : "hud.sre.door_mode.killer_room");
                Component roleTip = Component.translatable(stateKey, String.format("%04d", playerDoor))
                        .withStyle(killerManifestedNearby ? ChatFormatting.GOLD : ChatFormatting.RED);
                context.drawCenteredString(font, roleTip, cx, 49 + sy, 0xFFFF7070);
            }
        }

        // 中央突发事件闪烁警示（Halt / Screech / Void / 灯光闪烁 / 十字架神圣镇压 / 柜魔伏击）
        if (alertType != DoorStateS2CPayload.ALERT_NONE && nowMs <= alertExpireMs) {
            boolean pulse = (nowMs / 140L) % 2L == 0L;
            int bobY = Math.round(Mth.sin(nowMs * 0.015f) * 2.0f) + sy;
            if (alertType == DoorStateS2CPayload.ALERT_HALT_TURN) {
                Component haltText = Component.translatable("hud.sre.door_mode.alert.halt")
                        .withStyle(pulse ? ChatFormatting.AQUA : ChatFormatting.WHITE, ChatFormatting.BOLD);
                context.drawCenteredString(font, haltText, cx, h / 2 - 34 + bobY, 0xFF55FFFF);
            } else if (alertType == DoorStateS2CPayload.ALERT_SCREECH_PSST) {
                Component psstText = Component.translatable("hud.sre.door_mode.alert.screech")
                        .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD);
                context.drawCenteredString(font, psstText, cx, h / 2 - 34 + bobY, 0xFFDF80FF);
            } else if (alertType == DoorStateS2CPayload.ALERT_MANIFEST_FLICKER && pulse) {
                Component warnText = Component.translatable("hud.sre.door_mode.alert.flicker")
                        .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD);
                context.drawCenteredString(font, warnText, cx, h / 2 - 42 + bobY, 0xFFFFE066);
            } else if (alertType == DoorStateS2CPayload.ALERT_VOID) {
                Component voidText = Component.translatable("hud.sre.door_mode.alert.void")
                        .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD);
                context.drawCenteredString(font, voidText, cx, h / 2 - 34 + bobY, 0xFFAA44FF);
            } else if (alertType == DoorStateS2CPayload.ALERT_CRUCIFIX_BANISH) {
                Component banishText = Component.translatable("hud.sre.door_mode.alert.crucifix")
                        .withStyle(pulse ? ChatFormatting.AQUA : ChatFormatting.WHITE, ChatFormatting.BOLD);
                context.drawCenteredString(font, banishText, cx, h / 2 - 36 + bobY, 0xFF7CFFFF);
            } else if (alertType == DoorStateS2CPayload.ALERT_CLOSET_AMBUSH) {
                Component ambushText = Component.translatable("hud.sre.door_mode.alert.ambush")
                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD);
                context.drawCenteredString(font, ambushText, cx, h / 2 - 34 + bobY, 0xFFFF3344);
            }
        }
    }
}
