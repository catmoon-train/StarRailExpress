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

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;

import io.wifi.starrailexpress.api.data.RoleData;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.client.hud.UnifiedSkillHud;
import org.agmas.noellesroles.role_data.innocence.BoxerRoleData;
import org.agmas.noellesroles.role.ModRoles;

/**
 * 斗士 HUD Mixin
 * 
 * 显示斗士的技能状态：
 * - 技能冷却时间
 * - 无敌状态激活提示
 * - 技能就绪提示
 */
public class BoxerHud {

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.FIGHTER_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();

            // 获取斗士组件
            var boxerData = RoleData.getOptional(BoxerRoleData.class, client.player);
            if (boxerData.isEmpty()) return;
            var boxerComponent = boxerData.get();

            // 渲染位置 - 贴统一技能 HUD 面板上方，按右边缘对齐，避免压住面板边框
            int rightEdge = context.guiWidth() - 8;
            Font textRenderer = client.font;
            int y = UnifiedSkillHud.getExtraContentBottomY(context.guiHeight(), textRenderer.lineHeight);

            // 检查无敌状态
            if (boxerComponent.isInvulnerable) {
                // 无敌激活 - 显示黄色闪烁文字
                Component activeText = Component.translatable("hud.noellesroles.boxer.active",
                        String.format("%.1f", boxerComponent.getInvulnerabilitySeconds()));

                // 使用黄色表示无敌激活
                int color = 0xFFFF00; // 黄色
                context.drawString(textRenderer, activeText, rightEdge - textRenderer.width(activeText), y, color);

            } else if (boxerComponent.cooldown > 0) {
                // 显示技能冷却
                float cdSeconds = boxerComponent.getCooldownSeconds();
                Component cdText = Component.translatable("hud.noellesroles.boxer.cooldown",
                        String.format("%.1f", cdSeconds));

                // 红色文字表示冷却中
                context.drawString(textRenderer, cdText, rightEdge - textRenderer.width(cdText), y,
                        CommonColors.RED);

            } else {
                // 技能就绪 - 显示绿色提示
                Component readyText = Component.translatable("hud.noellesroles.boxer.ready",
                        NoellesrolesClient.abilityBind.getTranslatedKeyMessage());
                context.drawString(textRenderer, readyText, rightEdge - textRenderer.width(readyText), y,
                        CommonColors.GREEN);
            }
        });
    }
}