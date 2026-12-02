package org.agmas.noellesroles.game.roles.neutral.rival_blades.client;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRules;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.RivalBladeClashStateS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;

/**
 * 「对立双刀」客户端 HUD：
 * <ul>
 * <li>对决期间右侧展示战斗阶位解锁进度、战术道具解锁阶段与脱战倒计时警告；</li>
 * <li>拼刀角力期间中央展示 AB 角力对抗条与动态 A（左键）/ B（右键）提示；</li>
 * <li>击败宿敌后提示按技能键打开阵营抉择界面或释放「角争」。</li>
 * </ul>
 */
public final class RivalBladesHud {
    private RivalBladesHud() {
    }

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.RIVAL_BLADES_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || SREClient.isPlayerSpectator()) {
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
            } else if (data.phase == RivalBladesRoleData.Phase.WON_PENDING_FACTION) {
                var font = client.font;
                Component prompt = Component.translatable("hud.noellesroles.rival_blades.pending_faction");
                int w = font.width(prompt);
                context.drawString(font, prompt,
                        context.guiWidth() - w - 12, context.guiHeight() - font.lineHeight - 14,
                        0xFFFFD166);
            }
        });
    }

    private static void renderDuelSidebar(
            FakeGuiGraphics context, Minecraft client, RivalBladesRoleData data) {
        var font = client.font;
        int right = context.guiWidth() - 12;
        int y = context.guiHeight() - font.lineHeight - 14;

        // 1. 脱战警告（2 分钟保护期结束后显示）
        if (data.duelElapsedTicks >= RivalBladesRules.GRACE_TICKS && data.outOfCombatTicks > 100) {
            int remainTicks = Math.max(0, RivalBladesRules.OUT_OF_COMBAT_TRIGGER_TICKS - data.outOfCombatTicks);
            Component oocText = remainTicks > 0
                    ? Component.translatable("hud.noellesroles.rival_blades.ooc_warn",
                            String.format("%.1f", remainTicks / 20.0F))
                    : Component.translatable("hud.noellesroles.rival_blades.ooc_active");
            int oocColor = remainTicks > 100 ? 0xFFFFAA33 : 0xFFFF4444;
            context.drawString(font, oocText, right - font.width(oocText), y, oocColor);
            y -= font.lineHeight + 3;
        } else if (data.duelElapsedTicks < RivalBladesRules.GRACE_TICKS) {
            int graceSec = (int) Math.ceil((RivalBladesRules.GRACE_TICKS - data.duelElapsedTicks) / 20.0D);
            Component graceText = Component.translatable("hud.noellesroles.rival_blades.grace", graceSec);
            context.drawString(font, graceText, right - font.width(graceText), y, 0xFF88CCFF);
            y -= font.lineHeight + 3;
        }

        // 2. 战术道具累计战斗解锁进度
        Component itemLine = switch (data.itemGrantStage) {
            case 0 -> Component.translatable("hud.noellesroles.rival_blades.next_item_slime",
                    Math.max(0, (RivalBladesRules.ITEM_SLIME_TICKS - data.combatActiveTicks) / 20));
            case 1 -> Component.translatable("hud.noellesroles.rival_blades.next_item_incendiary",
                    Math.max(0, (RivalBladesRules.ITEM_INCENDIARY_TICKS - data.combatActiveTicks) / 20));
            case 2 -> Component.translatable("hud.noellesroles.rival_blades.next_item_grenade",
                    Math.max(0, (RivalBladesRules.ITEM_GRENADE_TICKS - data.combatActiveTicks) / 20));
            case 3 -> Component.translatable("hud.noellesroles.rival_blades.next_item_gun",
                    Math.max(0, (RivalBladesRules.ITEM_GUN_TICKS - data.combatActiveTicks) / 20));
            default -> Component.translatable("hud.noellesroles.rival_blades.items_complete");
        };
        context.drawString(font, itemLine, right - font.width(itemLine), y, 0xFFCCCCCC);
        y -= font.lineHeight + 3;

        // 3. 当前阶位与下一个战斗技能解锁倒计时
        Component tierLine = Component.translatable("hud.noellesroles.rival_blades.tier", data.unlockedTier, 5);
        int tierColor = data.side == 1 ? 0xFF66B2FF : 0xFFFF6677;
        context.drawString(font, tierLine, right - font.width(tierLine), y, tierColor);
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
