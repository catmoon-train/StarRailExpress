package org.agmas.noellesroles.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import io.wifi.starrailexpress.network.original.GunShootPayload;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.utils.WeaponDestructibleTargets;
import org.agmas.noellesroles.vehicle.VehicleGunfire;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 手枪打中命令方块裂缝时击碎它。不取消原射击，冷却和枪声照常。 */
@Mixin(GunShootPayload.Receiver.class)
public class CommandBlockCrackGunMixin {
    @Inject(method = "shoot", at = @At("TAIL"))
    private static void noellesroles$shatterCrack(ServerPlayer player, int targetId, CallbackInfo ci,
            @Local VehicleGunfire.Hit shot) {
        if (shot.point() != null) return;
        if (!WeaponDestructibleTargets.tryDestroyWithGun(player, shot.target()) && targetId < 0) {
            WeaponDestructibleTargets.tryDestroyWithGun(player, WeaponDestructibleTargets.alongLook(player, 20.0D));
        }
    }
}
