package org.agmas.noellesroles.mixin.client;

import net.minecraft.client.Minecraft;
import org.agmas.noellesroles.vehicle.client.CabinInteraction;
import org.agmas.noellesroles.vehicle.client.ExteriorInteraction;
import org.agmas.noellesroles.vehicle.client.TankSight;
import org.agmas.noellesroles.vehicle.client.MechClient;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 炮手输入先于手持枪械的同名注入；非炮手仍按原流程处理。 */
@Mixin(value = Minecraft.class, priority = 1100)
public abstract class VehicleCabinMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void sre$fireTank(CallbackInfoReturnable<Boolean> cir) {
        if (MechClient.attack() || TankSight.attack()) cir.setReturnValue(false);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void sre$preventMining(boolean held, CallbackInfo ci) {
        if (MechClient.usingWeapons()) ci.cancel();
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void sre$useCabin(CallbackInfo ci) {
        if (MechClient.use() || TankSight.optics() || CabinInteraction.use() || ExteriorInteraction.use()) ci.cancel();
    }
}
