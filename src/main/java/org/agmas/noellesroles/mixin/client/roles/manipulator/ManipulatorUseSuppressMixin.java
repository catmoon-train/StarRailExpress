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

package org.agmas.noellesroles.mixin.client.roles.manipulator;

import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.agmas.noellesroles.role_data.killer.ManipulatorRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pro.fazeclan.river.stupid_express.client.modifier.split_personality.SplitPersonalityControlClient;

/**
 * 拦截左键攻击与右键使用：
 * <ul>
 *   <li>操纵师控制中 / 被第二人格控制中的宿主：禁止本地本体触发原版交互。</li>
 *   <li>正在控制身体的第二人格：拦截旁观者原版交互，改为立即通过远程动作包转发给第一人格主体执行。</li>
 * </ul>
 */
@Mixin(Minecraft.class)
public abstract class ManipulatorUseSuppressMixin {

    private static boolean noe$manipulatorOrControlledHost() {
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return false;
        }
        LocalPlayer player = client.player;
        if (player == null) {
            return false;
        }
        ManipulatorRoleData comp = RoleData.getNullable(ManipulatorRoleData.class, player);
        if (comp != null && comp.isControlling && comp.target != null) {
            return true;
        }
        return SplitPersonalityControlClient.isMainControlledBySecond(client)
                || (SplitPersonalityControlClient.isSecondMerged(client)
                        && !SplitPersonalityControlClient.isSecondControllingMain(client));
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void noe$cancelControllerUse(CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (SplitPersonalityControlClient.isSecondControllingMain(client)) {
            SplitPersonalityControlClient.onUsePressed(client);
            ci.cancel();
            return;
        }
        if (noe$manipulatorOrControlledHost()) {
            ci.cancel();
        }
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void noe$cancelControllerAttack(CallbackInfoReturnable<Boolean> cir) {
        Minecraft client = Minecraft.getInstance();
        if (SplitPersonalityControlClient.isSecondControllingMain(client)) {
            SplitPersonalityControlClient.onAttackPressed(client);
            cir.setReturnValue(false);
            return;
        }
        if (noe$manipulatorOrControlledHost()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void noe$cancelControllerContinueAttack(boolean leftClick, CallbackInfo ci) {
        if (SplitPersonalityControlClient.isSecondControllingMain(Minecraft.getInstance())
                || noe$manipulatorOrControlledHost()) {
            ci.cancel();
        }
    }
}
