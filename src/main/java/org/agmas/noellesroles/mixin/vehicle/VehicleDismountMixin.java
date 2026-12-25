package org.agmas.noellesroles.mixin.vehicle;

import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 自定义载具的原版潜行下车统一在这里拦截，改由客户端 Shift 二次确认后发送
 * {@code VehicleNetwork.Crew.LEAVE} 放行；不干扰其他骑乘与强制下车。
 */
@Mixin(Player.class)
public abstract class VehicleDismountMixin {
    @Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
    private void noellesroles$requireVehicleExitConfirm(CallbackInfoReturnable<Boolean> cir) {
        Player self = (Player) (Object) this;
        if (!self.level().isClientSide && self.getVehicle() instanceof VehicleEntity) {
            cir.setReturnValue(false);
        }
    }
}
