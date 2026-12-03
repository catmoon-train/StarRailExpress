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

package io.wifi.starrailexpress.mixin.entity.player;

import io.wifi.starrailexpress.content.item.SleepingBagManager;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 玩家躺在睡袋里期间，把 {@code updatePlayerPose} 维持在 {@link Pose#SLEEPING}，
 * 否则原版每 tick 都会把姿态改回站立。两端生效，判定见 {@link SleepingBagManager#isLying}。
 *
 * <p>另外把「身体 / 头部的朝向」锁在躺下那一刻的方向：否则玩家转视角时，
 * 模型会跟着一起转，看起来像陀螺一样打转。相机本身不受影响，仍然可以正常四处看。
 */
@Mixin(Player.class)
public class SleepingBagPoseMixin {

    @Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
    private void sre$sleepingBagLiePose(CallbackInfo ci) {
        Player player = (Player) (Object) this;
        if (SleepingBagManager.isLying(player)) {
            player.setPose(Pose.SLEEPING);
            Float lockedYaw = SleepingBagManager.getClientLyingYaw(player);
            if (lockedYaw != null) {
                player.setYBodyRot(lockedYaw);
                player.yBodyRotO = lockedYaw;
                player.setYHeadRot(lockedYaw);
                player.yHeadRotO = lockedYaw;
            }
            ci.cancel();
        }
    }
}
