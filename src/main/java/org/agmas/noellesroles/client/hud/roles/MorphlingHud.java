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
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.killer.MorphlingRoleData;

public class MorphlingHud {

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.MORPHLING_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.isPlayerSpectator())
                return;

            final var morphOpt = RoleData.getOptional(MorphlingRoleData.class, client.player);
            if (morphOpt.isEmpty())
                return;
            final var morphComp = morphOpt.get();

            // morphTicks 是背包「变形」能力的冷却/持续状态（正=变形中、负=变形冷却、0=就绪），
            // 与默认 UnifiedSkillHud 显示的 G 键技能（召唤假人）不是同一套，故在此完整保留。
            final var morphTicks = morphComp.getMorphTicks();
            int seconds = (int) (morphTicks * 0.05);
            boolean isCooldown = false;
            if (seconds < 0) {
                seconds = -seconds;
                isCooldown = true;
            }
            MutableComponent content;
            if (seconds > 0) {
                content = isCooldown
                        ? Component.translatable("morphling.cooldown", seconds)
                        : Component.translatable("morphling.tip", seconds);
            } else {
                content = Component.translatable("morphling.ready");
            }
            int y = UnifiedSkillHud.getExtraContentBottomY(context.guiHeight(), client.font.lineHeight);
            context.drawString(client.font, content,
                    context.guiWidth() - client.font.width(content) - 12,
                    y, ModRoles.MORPHLING.color());
        });
    }
}
