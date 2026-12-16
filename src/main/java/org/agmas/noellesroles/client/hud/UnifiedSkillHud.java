/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.ui.UiText;
import io.wifi.starrailexpress.api.RolePassive;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import pro.fazeclan.river.stupid_express.client.modifier.split_personality.SplitPersonalityControlClient;

import java.util.List;

/**
 * 统一技能 HUD —— 极简扁平黄铜 HUD 风格（{@code SRETheme} / {@code UiSurface}）。
 *
 * 设计要点：
 * - 紧凑的深灰黑半透明微圆角卡片 + 1px 暗铜描边，不挡画面、无冗余装饰线与多余图标；
 * - 技能名左对齐（亮黄铜 + 硬阴影），状态右对齐（就绪=绿 / 冷却=蓝 / 耗尽=暗铜）；
 * - 仅存在多个可切换技能时才显示左侧 2px 黄铜选中条与微亮底，单技能保持零干扰；
 * - 冷却中在行底绘制 1px 极细黄铜进度条；
 * - 被动技能以 1px 黄铜细线分隔，紧凑单行收尾。
 */
public final class UnifiedSkillHud {
    private UnifiedSkillHud() {
    }

    // ── 色板（统一取自 SRETheme）──────────────────────────────────
    private static final int PANEL_BG = SRETheme.withAlpha(SRETheme.SURFACE_TOP, 0xCC);
    private static final int PANEL_BORDER = SRETheme.withAlpha(SRETheme.BORDER, 0xCC);
    private static final int SELECT_BG = SRETheme.withAlpha(SRETheme.GOLD, 0x1C);
    private static final int COOLDOWN_TRACK = SRETheme.withAlpha(SRETheme.INK, 0x80);

    // ── 紧凑布局 ────────────────────────────────────────────────
    private static final int PAD_X = 6;
    private static final int PAD_Y = 4;
    private static final int ROW_H = 12;
    private static final int PASSIVE_ROW_H = 11;
    private static final int PASSIVE_GAP = 3;
    private static final int ACCENT_W = 2;
    private static final int ACCENT_GAP = 4;
    private static final int NAME_STATE_GAP = 8;
    private static final int MARGIN_RIGHT = 8;
    private static final int MARGIN_BOTTOM = 12;

    /** 额外信息与技能框之间的垂直留白。 */
    private static final int EXTRA_GAP = 4;

    private static int bottomMargin(int guiWidth) {
        // 生化模式窄屏下，技能和上方状态共用同一基线，避开中央快捷栏。
        return guiWidth < 520 && org.agmas.noellesroles.game.modes.biohazard.client.BiohazardClientState.isActive()
                ? 44 : MARGIN_BOTTOM;
    }

    /**
     * 返回职业自定义 HUD 最后一行信息应当绘制的顶部 Y 坐标。
     * 该坐标位于统一技能 HUD 面板之上，保证额外信息不遮挡技能名/冷却。
     * 多行信息请逐行向上递减 {@code font.lineHeight + 行间距}。
     */
    public static int getExtraContentBottomY(int guiHeight, int fontLineHeight) {
        Minecraft client = Minecraft.getInstance();
        var role = SREClient.getCachedPlayerRole();
        int skillCount = 0;
        boolean hasPassives = false;
        Player body = SplitPersonalityControlClient.resolveBodyPlayer(client.player);
        if (body != null && role != null) {
            skillCount = (int) RoleSkill.getDefinitions(role).stream()
                    .filter(RoleSkill.Definition::showOnHud)
                    .filter(skill -> skill.isVisible(body))
                    .count();
            hasPassives = !RolePassive.getDefinitions(role).isEmpty();
        }
        int panelH = PAD_Y * 2 + skillCount * ROW_H
                + (hasPassives ? (skillCount > 0 ? PASSIVE_GAP : 0) + PASSIVE_ROW_H : 0);
        int panelTopY = guiHeight - panelH - bottomMargin(client.getWindow().getGuiScaledWidth());
        return panelTopY - EXTRA_GAP - fontLineHeight;
    }

    public static void register() {
        CommonHudRenderCallback.EVENT.register((graphics, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || client.screen != null || SREClient.gameComponent == null) {
                return;
            }
            var role = SREClient.getCachedPlayerRole();
            // 布袋鬼有自绘的鬼术 HUD，跳过
            if (role != null && role.identifier().equals(org.agmas.noellesroles.role.ModRoles.MA_CHEN_XU_ID)) {
                return;
            }
            // 小镇做题家有自绘的 HUD，跳过
            if (role != null && role.identifier().equals(org.agmas.noellesroles.role.ModRoles.EXAMPLER_ID)) {
                return;
            }
            // 归途旅人有自绘的 HUD（两个技能独立状态），跳过通用技能 HUD
            if (role != null && role.identifier().equals(org.agmas.noellesroles.role.ModRoles.RETURN_TRAVELER_ID)) {
                return;
            }
            // 领袖有自绘的 HUD（技能状态/倒计时/追随者列表），跳过通用技能 HUD
            if (role != null && role.identifier().equals(org.agmas.noellesroles.role.ModRoles.LEADER_ID)) {
                return;
            }
            List<RoleSkill.Definition> skills = RoleSkill.getDefinitions(role);
            List<RolePassive.Definition> passives = RolePassive.getDefinitions(role);
            if (skills.isEmpty() && passives.isEmpty()) {
                return;
            }

            Player body = SplitPersonalityControlClient.resolveBodyPlayer(client.player);
            List<RoleSkill.Definition> visible = skills.stream()
                    .filter(RoleSkill.Definition::showOnHud)
                    .filter(skill -> skill.isVisible(body))
                    .toList();
            if (visible.isEmpty() && passives.isEmpty()) {
                return;
            }

            var ability = SREAbilityPlayerComponent.KEY.get(body);
            ability.ensureSkills(skills);

            List<RoleSkill.Definition> selectable = RoleSkill.getSelectableDefinitions(role, body);
            boolean multiSelectable = selectable.size() > 1;
            RoleSkill.Definition selectedDef = selectable.isEmpty() ? null
                    : selectable.get(Mth.clamp(ability.getSelectedSkill(), 0, selectable.size() - 1));

            int skillCount = visible.size();
            boolean hasPassives = !passives.isEmpty();
            int rowCount = skillCount + (hasPassives ? 1 : 0);
            Component[] names = new Component[rowCount];
            Component[] states = new Component[rowCount];
            int[] nameColors = new int[rowCount];
            int[] stateColors = new int[rowCount];
            float[] cooldownProgress = new float[rowCount]; // <0 = 无冷却条
            int selectedIdx = -1;
            int maxRowW = 0;

            int idx = 0;
            for (RoleSkill.Definition skill : visible) {
                SREAbilityPlayerComponent.SkillState state = ability.getSkillState(skill.id());
                boolean isSelected = multiSelectable && skill.equals(selectedDef);
                if (isSelected) {
                    selectedIdx = idx;
                }

                Component name = UiText.of(skill.nameKey());
                if (state.maxCharges > 0) {
                    name = name.copy().append(Component.literal(" x" + Math.max(0, state.charges))
                            .withStyle(s -> s.withColor(SRETheme.GOLD & SRETheme.RGB)));
                }

                Component stateText;
                int stateColor;
                int nameColor;
                float progress = -1.0F;
                if (state.cooldown > 0) {
                    stateText = UiText.of("hud.sre.skill.cooldown",
                            String.format("%.1f", state.cooldown / 20.0F));
                    stateColor = SRETheme.BLUE;
                    nameColor = isSelected ? SRETheme.TEXT : SRETheme.BODY;
                    if (skill.cooldownTicks() > 0) {
                        progress = 1.0F - Mth.clamp(state.cooldown / (float) skill.cooldownTicks(), 0.0F, 1.0F);
                    }
                } else if (state.charges == 0) {
                    stateText = UiText.of("hud.sre.skill.empty");
                    stateColor = SRETheme.MUTED;
                    nameColor = SRETheme.MUTED;
                } else {
                    stateText = skill.shifted()
                            ? UiText.of("hud.sre.skill.ready_shift",
                                    client.options.keyShift.getTranslatedKeyMessage(),
                                    NoellesrolesClient.abilityBind.getTranslatedKeyMessage())
                            : UiText.of("hud.sre.skill.ready");
                    stateColor = SRETheme.GREEN;
                    nameColor = (isSelected || !multiSelectable) ? SRETheme.BRASS_BRIGHT : SRETheme.TEXT;
                }

                names[idx] = name;
                states[idx] = stateText;
                nameColors[idx] = nameColor;
                stateColors[idx] = stateColor;
                cooldownProgress[idx] = progress;
                int rowW = client.font.width(name) + NAME_STATE_GAP + client.font.width(stateText);
                maxRowW = Math.max(maxRowW, rowW);
                idx++;
            }

            if (hasPassives) {
                Component passiveLine = UiText.of("hud.sre.passive_label");
                for (int i = 0; i < passives.size(); i++) {
                    passiveLine = passiveLine.copy().append(UiText.of(passives.get(i).nameKey()));
                    if (i < passives.size() - 1) {
                        passiveLine = passiveLine.copy().append(UiText.literal(" · "));
                    }
                }
                names[idx] = passiveLine;
                states[idx] = null;
                nameColors[idx] = SRETheme.MUTED;
                stateColors[idx] = SRETheme.MUTED;
                cooldownProgress[idx] = -1.0F;
                maxRowW = Math.max(maxRowW, client.font.width(passiveLine));
            }

            // ── 紧凑绘制（右下角锚定：扁平微圆角卡片）──────────────────
            int leftInset = multiSelectable ? (ACCENT_W + ACCENT_GAP) : 0;
            int panelW = maxRowW + PAD_X * 2 + leftInset;
            int panelH = PAD_Y * 2 + skillCount * ROW_H
                    + (hasPassives ? (skillCount > 0 ? PASSIVE_GAP : 0) + PASSIVE_ROW_H : 0);
            int baseX = graphics.guiWidth() - panelW - MARGIN_RIGHT;
            int baseY = graphics.guiHeight() - panelH - bottomMargin(graphics.guiWidth());
            int right = baseX + panelW;

            UiSurface.card(graphics, baseX, baseY, panelW, panelH, PANEL_BG, PANEL_BORDER, UiSurface.RADIUS_ROW);

            int textX = baseX + PAD_X + leftInset;
            int curY = baseY + PAD_Y;
            for (int r = 0; r < rowCount; r++) {
                boolean passiveRow = hasPassives && r == rowCount - 1;
                boolean selected = r == selectedIdx;
                int curH = passiveRow ? PASSIVE_ROW_H : ROW_H;

                if (passiveRow && skillCount > 0) {
                    UiSurface.divider(graphics, baseX + PAD_X, curY + 1, panelW - PAD_X * 2);
                    curY += PASSIVE_GAP;
                }

                if (selected) {
                    graphics.fill(baseX + 1, curY, right - 1, curY + curH, SELECT_BG);
                    float pulse = 0.72F + 0.28F * Mth.sin((Util.getMillis() % 1600L) / 1600.0F * Mth.TWO_PI);
                    int accent = SRETheme.withAlpha(SRETheme.GOLD, (int) (0xFF * pulse));
                    graphics.fill(baseX + PAD_X, curY + 1, baseX + PAD_X + ACCENT_W, curY + curH - 1, accent);
                }

                int textY = curY + (curH - client.font.lineHeight) / 2;
                int rowTextX = passiveRow ? (baseX + PAD_X) : textX;
                UiText.draw(graphics, client.font, names[r], rowTextX, textY, nameColors[r]);

                if (states[r] != null) {
                    UiText.drawRight(graphics, client.font, states[r], right - PAD_X, textY, stateColors[r]);
                }

                // 冷却恢复进度条（行底 1px 极细黄铜条）
                if (cooldownProgress[r] >= 0.0F) {
                    int trackX0 = textX;
                    int trackX1 = right - PAD_X;
                    int trackY = curY + curH - 1;
                    graphics.fill(trackX0, trackY, trackX1, trackY + 1, COOLDOWN_TRACK);
                    int fillX1 = trackX0 + Math.round((trackX1 - trackX0) * cooldownProgress[r]);
                    if (fillX1 > trackX0) {
                        graphics.fill(trackX0, trackY, fillX1, trackY + 1, SRETheme.BRASS);
                    }
                }

                curY += curH;
            }
        });
    }
}
