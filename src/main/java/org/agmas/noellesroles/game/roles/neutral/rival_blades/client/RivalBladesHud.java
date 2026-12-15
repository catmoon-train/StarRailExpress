package org.agmas.noellesroles.game.roles.neutral.rival_blades.client;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.content.item.RivalDuelWeaponItem;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRules;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.RivalBladeClashStateS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
/**
 * 「对立双刀」客户端 HUD：
 * <ul>
 * <li>对决期间右侧展示战斗阶位解锁进度、战术道具解锁阶段与脱战倒计时警告；</li>
 * <li>拼刀角力期间中央展示 AB 角力对抗条与动态 A（左键）/ B（右键）提示；</li>
 * <li>击败宿敌后提示按技能键打开阵营抉择界面或释放「角争」。</li>
 * </ul>
 */
public final class RivalBladesHud {

    /** 十字准星冲击：受击 / 振刀时短暂撑开准星，给玩家「打到了 / 被打到了」的直觉反馈。 */
    private static long crosshairPunchEndMillis = 0L;
    private static float crosshairPunchStrength = 0.0F;
    private static final long CROSSHAIR_PUNCH_MS = 180L;

    /** 由战斗反馈触发一次准星冲击；{@code strength} 0~1.6。 */
    public static void punchCrosshair(float strength) {
        crosshairPunchStrength = Math.max(crosshairPunchStrength, Mth.clamp(strength, 0.0F, 1.6F));
        crosshairPunchEndMillis = Math.max(crosshairPunchEndMillis, System.currentTimeMillis() + CROSSHAIR_PUNCH_MS);
    }

    /** 当前准星外扩量（0 表示无冲击）。 */
    public static float crosshairPunch() {
        long remain = crosshairPunchEndMillis - System.currentTimeMillis();
        if (remain <= 0L) {
            crosshairPunchStrength = 0.0F;
            return 0.0F;
        }
        return crosshairPunchStrength * ((float) remain / (float) CROSSHAIR_PUNCH_MS);
    }

    private RivalBladesHud() {
    }
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.RIVAL_BLADES_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || client.options.hideGui || SREClient.isPlayerSpectator()
                    || net.exmo.sre.camera.client.AdvancedCameraDirector.shouldOverride()) {
                return;
            }
            if (client.player.hasEffect(ModEffects.SKILL_BANED)) {
                return;
            }
            RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, client.player);
            if (data == null) {
                return;
            }

            if (RivalBladesClientState.isLocalInClash()) {
                renderClashOverlay(context, client, RivalBladesClientState.getClashState());
            }

            if (data.phase == RivalBladesRoleData.Phase.DUELING) {
                renderDuelSidebar(context, client, data);
            } else if (data.phase == RivalBladesRoleData.Phase.WON_PENDING_FACTION || data.isNeutralWinner()) {
                var font = client.font;
                Component prompt = Component.translatable("hud.noellesroles.rival_blades.pending_faction");
                if (data.isNeutralWinner()) {
                    long left = data.stealthReadyAt - client.player.level().getGameTime();
                    prompt = left > 0 ? Component.translatable("hud.noellesroles.rival_blades.stealth_cd", (left + 19) / 20)
                            : Component.translatable(client.player.isInvisible() && client.player.isShiftKeyDown()
                                    ? "hud.noellesroles.rival_blades.hidden" : "hud.noellesroles.rival_blades.ready");
                }
                int x = 12;
                int y = context.guiHeight() - font.lineHeight - 12;
                context.fill(x - 4, y - 3, x + font.width(prompt) + 4, y + font.lineHeight + 2, 0x80101218);
                context.drawString(font, prompt, x, y, 0xFFFFD166);
            }
        });
    }

    private record HudLine(Component text, int color) {
    }

    private static Component resolvePlayerName(Minecraft client, UUID uuid) {
        if (client.level != null) {
            Player player = client.level.getPlayerByUUID(uuid);
            if (player != null) {
                return player.getDisplayName();
            }
        }
        if (client.getConnection() != null) {
            PlayerInfo info = client.getConnection().getPlayerInfo(uuid);
            if (info != null) {
                return info.getTabListDisplayName() != null
                        ? info.getTabListDisplayName()
                        : Component.literal(info.getProfile().getName());
            }
        }
        return Component.literal("???");
    }

    private static void drawSidebarLines(FakeGuiGraphics context, Minecraft client, List<HudLine> lines) {
        if (lines.isEmpty()) {
            return;
        }
        var font = client.font;
        int left = 12;
        int lineH = font.lineHeight + 3;
        int bottomY = context.guiHeight() - font.lineHeight - 12;
        int topY = bottomY - (lines.size() - 1) * lineH;
        int maxW = 0;
        for (HudLine line : lines) {
            maxW = Math.max(maxW, font.width(line.text()));
        }
        context.fill(left - 4, topY - 4, left + maxW + 5, bottomY + font.lineHeight + 3, 0x77101218);
        int y = topY;
        for (HudLine line : lines) {
            context.drawString(font, line.text(), left, y, line.color());
            y += lineH;
        }
    }

    private static void renderDuelSidebar(
            FakeGuiGraphics context, Minecraft client, RivalBladesRoleData data) {
        List<HudLine> lines = new ArrayList<>(7);

        if (data.tournament && (data.tournamentCandidate || data.rivalUuid == null)) {
            int maxShields = Math.max(1, data.tournamentBaseShields) + data.tournamentBonusShields;
            lines.add(new HudLine(
                    Component.translatable("hud.noellesroles.rival_blades.candidate"),
                    0xFFFFD166));
            lines.add(new HudLine(
                    Component.translatable("hud.noellesroles.rival_blades.tournament_kills",
                            data.tournamentKills, maxShields),
                    0xFFFFD166));
            drawSidebarLines(context, client, lines);
            return;
        }

        long gameTime = client.player.level().getGameTime();
        DreamHealthComponent selfHealth = DreamHealthComponent.KEY.get(client.player);
        lines.add(new HudLine(Component.literal("自身虚拟血量：" + selfHealth.getEffectiveHealth(gameTime)
                + " / " + selfHealth.effectiveMaxHealth()), 0xFF66FFCC));

        // 目标虚拟血量直接读取目标实体的已同步组件，避免只显示客户端默认值 0。
        if (data.rivalUuid != null && client.level != null
                && client.level.getPlayerByUUID(data.rivalUuid) instanceof Player rival) {
            DreamHealthComponent rivalHealth = DreamHealthComponent.KEY.get(rival);
            lines.add(new HudLine(Component.literal("目标虚拟血量：" + rivalHealth.getEffectiveHealth(gameTime)
                    + " / " + rivalHealth.effectiveMaxHealth()), 0xFFFF7777));
        }

        // 当前目标
        if (data.rivalUuid != null) {
            lines.add(new HudLine(Component.translatable("hud.noellesroles.rival_blades.target",
                    resolvePlayerName(client, data.rivalUuid)), 0xFFFF5555));
        }
        // 2. 锦标赛击杀与满盾上限
        if (data.tournament) {
            int maxShields = Math.max(1, data.tournamentBaseShields) + data.tournamentBonusShields;
            lines.add(new HudLine(
                    Component.translatable("hud.noellesroles.rival_blades.tournament_kills",
                            data.tournamentKills, maxShields),
                    0xFFFFD166));
        }

        // 3. 当前阶位
        Component tierLine = Component.translatable("hud.noellesroles.rival_blades.tier", data.unlockedTier, 5);
        int tierColor = data.side == 1 ? 0xFF66B2FF : 0xFFFF6677;
        lines.add(new HudLine(tierLine, tierColor));

        long now = client.player.level().getGameTime();
        var held = client.player.getMainHandItem();
        if (RivalDuelWeaponItem.isAwakenedDuelWeapon(held)) {
            var kind = RivalDuelWeaponItem.kindOf(held);
            int completed = kind.progress(data.comboStep, data.comboResetAt, now);
            String move = kind.next(completed).move().name().toLowerCase(java.util.Locale.ROOT);
            lines.add(new HudLine(Component.translatable("hud.noellesroles.rival_blades.combo",
                    held.getHoverName(), completed, kind.combo.size(),
                    Component.translatable("hud.noellesroles.rival_blades.move." + move)),
                    completed == kind.combo.size() - 1 ? 0xFFFFD166 : 0xFFE0F6FF));
        }
        if (now < data.heavyReadyUntil) {
            long tenths = Math.ceilDiv(data.heavyReadyUntil - now, 2L);
            lines.add(new HudLine(Component.translatable("hud.noellesroles.rival_blades.heavy_ready",
                    tenths / 10 + "." + tenths % 10), tenths <= 10 ? 0xFFFF5555 : 0xFFFFD166));
        }

        // 4. 战术道具累计战斗解锁进度（粘液弹 / 燃烧弹的先后顺序每局随机，因此先用占位文案）
        Component itemLine = switch (data.itemGrantStage) {
            case 0 -> Component.translatable("hud.noellesroles.rival_blades.next_item_random",
                    Math.max(0, (RivalBladesRules.ITEM_SLIME_TICKS - data.combatActiveTicks) / 20));
            case 1 -> {
                Boolean slimeFirst = data.slimeFirst;
                String key = slimeFirst == null
                        ? "hud.noellesroles.rival_blades.next_item_random"
                        : (slimeFirst
                                ? "hud.noellesroles.rival_blades.next_item_incendiary"
                                : "hud.noellesroles.rival_blades.next_item_slime");
                yield Component.translatable(key,
                        Math.max(0, (RivalBladesRules.ITEM_INCENDIARY_TICKS - data.combatActiveTicks) / 20));
            }
            case 2 -> Component.translatable("hud.noellesroles.rival_blades.next_item_grenade",
                    Math.max(0, (RivalBladesRules.ITEM_GRENADE_TICKS - data.combatActiveTicks) / 20));
            case 3 -> Component.translatable("hud.noellesroles.rival_blades.next_item_gun",
                    Math.max(0, (RivalBladesRules.ITEM_GUN_TICKS - data.combatActiveTicks) / 20));
            default -> Component.translatable("hud.noellesroles.rival_blades.items_complete");
        };
        lines.add(new HudLine(itemLine, 0xFFDDDDDD));

        // 5. 脱战警告（2 分钟保护期结束后显示）
        if (data.duelElapsedTicks >= RivalBladesRules.GRACE_TICKS && data.outOfCombatTicks > 100) {
            int remainTicks = Math.max(0, RivalBladesRules.OUT_OF_COMBAT_TRIGGER_TICKS - data.outOfCombatTicks);
            Component oocOrGrace = remainTicks > 0
                    ? Component.translatable("hud.noellesroles.rival_blades.ooc_warn",
                            String.format("%.1f", remainTicks / 20.0F))
                    : Component.translatable("hud.noellesroles.rival_blades.ooc_active");
            int oocColor = remainTicks > 100 ? 0xFFFFAA33 : 0xFFFF4444;
            lines.add(new HudLine(oocOrGrace, oocColor));
        } else if (data.duelElapsedTicks < RivalBladesRules.GRACE_TICKS) {
            int graceSec = (int) Math.ceil((RivalBladesRules.GRACE_TICKS - data.duelElapsedTicks) / 20.0D);
            lines.add(new HudLine(
                    Component.translatable("hud.noellesroles.rival_blades.grace", graceSec),
                    0xFF88CCFF));
        }

        drawSidebarLines(context, client, lines);
    }

    private static void renderClashOverlay(
            FakeGuiGraphics context, Minecraft client, RivalBladeClashStateS2CPacket clash) {
        if (clash == null) {
            return;
        }
        var font = client.font;
        int cx = context.guiWidth() / 2;
        int cy = context.guiHeight() / 2 - 58;
        int barW = 180;
        int barH = 12;
        int left = cx - barW / 2;

        // 标题
        Component title = Component.translatable("hud.noellesroles.rival_blades.clash_title", clash.opponentName());
        context.drawCenteredString(font, title, cx, cy - 16, 0xFFFFD166);

        // 底框
        context.fill(left - 2, cy - 2, left + barW + 2, cy + barH + 2, 0xCC101218);
        // 左侧我方能量、右侧宿敌能量
        float ratio = (clash.gauge() + 100.0F) / 200.0F;
        ratio = Math.max(0.05F, Math.min(0.95F, ratio));
        int splitX = left + Math.round(barW * ratio);
        int myColor = clash.mySide() == 1 ? 0xFF2D8BFF : 0xFFE63946;
        int rivalColor = clash.mySide() == 1 ? 0xFFE63946 : 0xFF2D8BFF;
        context.fill(left, cy, splitX, cy + barH, myColor);
        context.fill(splitX, cy, left + barW, cy + barH, rivalColor);
        // 中央火花分隔线
        context.fill(splitX - 1, cy - 2, splitX + 1, cy + barH + 2, 0xFFFFFFFF);

        // 倒计时条
        float timeRatio = clash.maxTicks() > 0
                ? Math.max(0.0F, Math.min(1.0F, (float) clash.remainingTicks() / (float) clash.maxTicks()))
                : 0.0F;
        context.fill(left, cy + barH + 3, left + Math.round(barW * timeRatio), cy + barH + 5, 0xFFFFD166);

        // 当前提示按键（A 左键 / B 右键）
        String keyKey = clash.expectedInput() == 1
                ? "hud.noellesroles.rival_blades.clash_key_b"
                : "hud.noellesroles.rival_blades.clash_key_a";
        Component prompt = Component.translatable(keyKey, clash.streak());
        int promptColor = clash.expectedInput() == 1 ? 0xFF55DDFF : 0xFFFF6677;
        context.drawCenteredString(font, prompt, cx, cy + barH + 10, promptColor);
    }
}
