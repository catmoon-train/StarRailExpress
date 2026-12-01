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
import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import org.agmas.noellesroles.role_data.killer.ManipulatorRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pro.fazeclan.river.stupid_express.client.modifier.split_personality.SplitPersonalityControlClient;

/**
 * 远程操控期间冻结本地移动输入（不改变 {@code KeyMapping#isDown}，远程驱动器仍可读取按键）：
 * <ul>
 *   <li>操纵师附身期间：冻结操纵师本体。</li>
 *   <li>双重人格控制权在第二人格时：冻结第一人格主体，并冻结第二人格旁观者自身的漂浮移动。</li>
 * </ul>
 */
@Mixin(KeyboardInput.class)
public abstract class ManipulatorControllerInputMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void noe$freezeControllerBody(boolean isSneaking, float sneakSpeed, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) {
            return;
        }
        ManipulatorRoleData comp = RoleData.getNullable(ManipulatorRoleData.class, client.player);
        boolean manipulatorControlling = comp != null && comp.isControlling && comp.target != null;
        boolean splitFrozen = SplitPersonalityControlClient.isMainControlledBySecond(client)
                || SplitPersonalityControlClient.isSecondMerged(client);
        if (manipulatorControlling || splitFrozen) {
            Input self = (Input) (Object) this;
            self.up = false;
            self.down = false;
            self.left = false;
            self.right = false;
            self.jumping = false;
            self.shiftKeyDown = false;
            self.forwardImpulse = 0f;
            self.leftImpulse = 0f;
        }
    }
}
