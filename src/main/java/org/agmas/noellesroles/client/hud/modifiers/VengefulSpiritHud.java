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

package org.agmas.noellesroles.client.hud.modifiers;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.game.modifier.vengeful_spirit.client.VengefulSpiritClientState;
import org.agmas.noellesroles.role.TraitorAndModifiers;

/**
 * 怨灵修饰符 HUD：死亡触发修饰符并附身到击杀者身上时，
 * 在屏幕中央下方（与难民修饰符同一位置）显示两行提示。
 */
public abstract class VengefulSpiritHud {

    public static void register() {
        CommonHudRenderCallback.EVENT.register((context, deltaTracker) -> {
            final var client = Minecraft.getInstance();
            if (client.player == null || client.level == null) {
                return;
            }

            // 只有附身生效（修饰符触发）时才提示
            if (!VengefulSpiritClientState.isPossessing()) {
                return;
            }

            String targetName = VengefulSpiritClientState.targetName();
            if (targetName == null || targetName.isEmpty()) {
                return;
            }

            // 必须仍然持有怨灵修饰符（复活后修饰符会被移除）
            WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(client.level);
            if (worldModifierComponent == null
                    || !worldModifierComponent.isModifier(client.player.getUUID(), TraitorAndModifiers.VENGEFUL_SPIRIT)) {
                return;
            }

            Component name = Component.literal(targetName).withStyle(ChatFormatting.LIGHT_PURPLE);
            Component line1 = Component.translatable("gui.noellesroles.vengeful_spirit.possess", name)
                    .withStyle(ChatFormatting.GOLD);
            Component line2 = Component.translatable("gui.noellesroles.vengeful_spirit.possess.chat", name)
                    .withStyle(ChatFormatting.GRAY);

            int screenWidth = client.getWindow().getGuiScaledWidth();
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int color = 0xffffffff;

            // 与难民修饰符 HUD 同一位置：屏幕中央下方
            int x = screenWidth / 2;
            int y = screenHeight - 102;

            context.drawString(client.font, line1, x - client.font.width(line1) / 2, y, color);
            context.drawString(client.font, line2, x - client.font.width(line2) / 2, y + 12, color);
        });
    }
}
