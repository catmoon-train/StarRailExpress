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

import net.minecraft.client.player.RemotePlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pro.fazeclan.river.stupid_express.client.modifier.split_personality.SplitPersonalityControlClient;

@Mixin(RemotePlayer.class)
public abstract class RemotePlayerControlMixin {

    // 防止服务端滞后的速度包通过 lerpDeltaMovementSteps 覆盖副人格本地物理预测
    @Inject(method = "lerpMotion", at = @At("HEAD"), cancellable = true)
    private void noellesroles$skipStaleMotionLerp(double x, double y, double z, CallbackInfo ci) {
        if (SplitPersonalityControlClient.isHostControlledByLocal((RemotePlayer) (Object) this)) {
            ci.cancel();
        }
    }
}
