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

package pro.fazeclan.river.stupid_express.mixin.client.modifier.split_personality;

import io.wifi.starrailexpress.SRE;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.spectator.SpectatorGui;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pro.fazeclan.river.stupid_express.client.modifier.split_personality.SplitPersonalityControlClient;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

/**
 * 拦截旁观者快捷栏菜单：控制权在第二人格时，数字键 1~9 直接切换第一人格的快捷栏槽位，禁止弹出旁观传送菜单。
 */
@Mixin(SpectatorGui.class)
public abstract class BanSpectatorGuiMove {

    @Inject(method = "onHotbarSelected", at = @At("HEAD"), cancellable = true)
    private void se$onHotbarSelected(int i, CallbackInfo ci) {
        if (SRE.isLobby) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) {
            return;
        }
        if (DeathPenaltyComponent.KEY.get(client.player).spectatorTeleportBlocked) {
            ci.cancel();
            return;
        }
        if (SplitPersonalityControlClient.isSecondControllingMain(client)) {
            SplitPersonalityControlClient.onSelectSlot(i);
            ci.cancel();
            return;
        }
        try {
            final var worldModifierComponent = WorldModifierComponent.KEY.get(client.player.level());
            if (worldModifierComponent.isModifier(client.player, SEModifiers.SPLIT_PERSONALITY)) {
                ci.cancel();
            }
        } catch (Exception ignored) {
        }
    }

    @Inject(method = "onMouseMiddleClick", at = @At("HEAD"), cancellable = true)
    private void se$onMouseMiddleClick(CallbackInfo ci) {
        if (SRE.isLobby) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) {
            return;
        }
        if (DeathPenaltyComponent.KEY.get(client.player).spectatorTeleportBlocked) {
            ci.cancel();
            return;
        }
        try {
            final var worldModifierComponent = WorldModifierComponent.KEY.get(client.player.level());
            if (worldModifierComponent.isModifier(client.player, SEModifiers.SPLIT_PERSONALITY)) {
                ci.cancel();
            }
        } catch (Exception ignored) {
        }
    }
}
