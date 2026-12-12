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

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StatusBarHUD;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;

import java.util.Locale;

public class BlackoutTimerHud {
    private static final String STATUS_ID = "blackout_remaining_time";
    private static boolean active = false;

    public static void register() {
        CommonHudRenderCallback.EVENT.register((graphics, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || client.level == null || SREClient.gameComponent == null
                    || !SREClient.gameComponent.isRunning()) {
                clearStatusBar();
                return;
            }

            SRERole role = SREClient.getCachedPlayerRole();
            if (role == null) {
                role = SREClient.gameComponent.getRole(client.player);
            }
            if (role == null || !role.isKillerTeam()) {
                clearStatusBar();
                return;
            }

            SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(client.level);
            if (blackout.isNightEventActive() || blackout.blackOutAvgRemainingTicks <= 0) {
                clearStatusBar();
                return;
            }

            String seconds = String.format(Locale.ROOT, "%.1f", blackout.blackOutAvgRemainingTicks / 20.0f);
            String title = Component.translatable("hud.noellesroles.blackout_timer", seconds)
                    .withStyle(ChatFormatting.GOLD)
                    .getString();
            float progress = blackout.blackOutInitialAvgTicks > 0
                    ? Mth.clamp((float) blackout.blackOutAvgRemainingTicks / blackout.blackOutInitialAvgTicks, 0f, 1f)
                    : 0f;
            StatusBarHUD.getInstance().addStatusBar(STATUS_ID, title, () -> progress, 1000L);
            active = true;
        });
    }

    private static void clearStatusBar() {
        if (active) {
            StatusBarHUD.getInstance().removeStatusBar(STATUS_ID);
            active = false;
        }
    }
}
