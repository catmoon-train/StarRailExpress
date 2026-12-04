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

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.innocence.StrikerRoleData;

/** 前锋 HUD：跑位激活期间显示剩余时间与当前移速加成。 */
public class StrikerHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.STRIKER_ID, (guiGraphics, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.gameComponent == null || !SREClient.isPlayerAliveAndInSurvival() || client.player == null) {
                return;
            }
            StrikerRoleData data = RoleData.getNullable(StrikerRoleData.class, client.player);
            if (data == null || !data.isPositioningActive()) {
                return;
            }
            int seconds = (data.getPositioningTicks() + 19) / 20;
            int speedPct = data.getSpeedBonusPercent();
            Component text = Component.translatable("hud.noellesroles.striker.positioning", seconds, speedPct)
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
            int screenWidth = client.getWindow().getGuiScaledWidth();
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int textWidth = client.font.width(text);
            guiGraphics.drawString(client.font, text,
                    (screenWidth - textWidth) / 2, screenHeight - 52, 0xFFFFFF);
        });
    }
}
