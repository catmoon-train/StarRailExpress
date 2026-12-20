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

package org.agmas.noellesroles.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.network.original.GunShootPayload;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.vehicle.VehicleGunfire;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 枪械开火（左轮/德林加/处刑枪等 {@code GunShootPayload}）成功后（方法尾部）广播弹道轨迹
 * （复用服务端命中点，避免重新从旧包中取到车后玩家）。
 */
@Mixin(GunShootPayload.Receiver.class)
public abstract class GunFireTracerMixin {

    @Inject(method = "shoot", at = @At("TAIL"))
    private static void noellesroles$gunTracer(ServerPlayer player, int targetId, CallbackInfo ci,
            @Local VehicleGunfire.Hit shot) {
        if (player.getMainHandItem().is(TMMItemTags.GUNS)) shot.trace(player, 30.0D);
    }
}
