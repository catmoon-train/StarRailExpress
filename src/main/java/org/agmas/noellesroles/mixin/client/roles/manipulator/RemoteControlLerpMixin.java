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

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pro.fazeclan.river.stupid_express.client.modifier.split_personality.SplitPersonalityControlClient;

/**
 * 远程控制时阻止服务端陈旧位置包回拉本地预测，大传送偏差时将插值步数降至 1 步。
 */
@Mixin(LivingEntity.class)
public abstract class RemoteControlLerpMixin {

    @Inject(method = "lerpTo", at = @At("HEAD"), cancellable = true)
    private void noellesroles$skipStalePredictionLerp(double x, double y, double z, float yRot, float xRot, int steps,
            CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof Player player && SplitPersonalityControlClient.isHostControlledByLocal(player)) {
            if (player.distanceToSqr(x, y, z) <= 256.0) {
                ci.cancel();
            }
        }
    }

    @ModifyVariable(method = "lerpTo", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int noellesroles$reduceRemoteControlLerpSteps(int steps) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof Player player && SplitPersonalityControlClient.isHostControlledByLocal(player)) {
            return 1;
        }
        return steps;
    }
}
