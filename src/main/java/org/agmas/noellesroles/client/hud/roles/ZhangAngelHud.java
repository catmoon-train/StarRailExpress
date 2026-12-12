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

package org.agmas.noellesroles.client.hud.roles;

import org.agmas.noellesroles.client.hud.UnifiedSkillHud;
import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.ZhangAngelRoleData;

public final class ZhangAngelHud {
    /** 距屏幕右边缘的留白。 */
    private static final int MARGIN = 10;
    /** 隐身提示与吞电计数并排时的间隔。 */
    private static final int STEALTH_GAP = 6;

    private ZhangAngelHud() {
    }

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.ZHANG_ANGEL_ID, (guiGraphics, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || client.level == null) {
                return;
            }
            var dataOpt = RoleData.getOptional(ZhangAngelRoleData.class, client.player);
            if (dataOpt.isEmpty()) {
                return;
            }
            ZhangAngelRoleData data = dataOpt.get();
            var font = client.font;
            int right = guiGraphics.guiWidth() - MARGIN;
            // 额外信息统一绘制在技能框上方。
            int y = UnifiedSkillHud.getExtraContentBottomY(guiGraphics.guiHeight(), font.lineHeight);

            Component swallowText = Component.translatable("hud.noellesroles.zhang_angel.swallows",
                    data.getSwallowCount(), ZhangAngelRoleData.SWALLOW_NEEDED)
                    .withStyle(data.getSwallowCount() >= ZhangAngelRoleData.SWALLOW_NEEDED
                            ? ChatFormatting.GOLD : ChatFormatting.AQUA);
            // 隐身提示与吞电计数同一行、排在左侧。
            int swallowLeft = right - font.width(swallowText);
            if (data.isDarknessStealthActive()) {
                Component stealthText = Component.translatable("hud.noellesroles.zhang_angel.stealth")
                        .withStyle(ChatFormatting.GRAY);
                guiGraphics.drawString(font, stealthText,
                        swallowLeft - STEALTH_GAP - font.width(stealthText), y, 0xAAAAAA, true);
            }
            guiGraphics.drawString(font, swallowText, swallowLeft, y, 0xFFFFFF, true);

            if (data.isMergedInLamp()) {
                long remainTicks = Math.max(0L, data.getMergeEndGameTime() - client.level.getGameTime());
                String remainSec = String.format(java.util.Locale.ROOT, "%.1f", remainTicks / 20.0);
                Component mergedText = Component.translatable("hud.noellesroles.zhang_angel.merged_status",
                        remainSec, data.getManualToggleCount(), ZhangAngelRoleData.MANUAL_TOGGLES_PER_CHARGE)
                        .withStyle(ChatFormatting.AQUA);
                int statusY = y - font.lineHeight - 2;
                guiGraphics.drawString(font, mergedText, right - font.width(mergedText), statusY, 0xFFFFFF, true);

                Component hintText = Component.translatable("hud.noellesroles.zhang_angel.merged_hint")
                        .withStyle(ChatFormatting.GRAY);
                int hintY = statusY - font.lineHeight - 2;
                guiGraphics.drawString(font, hintText, right - font.width(hintText), hintY, 0xCCCCCC, true);
            }
        });
    }
}
