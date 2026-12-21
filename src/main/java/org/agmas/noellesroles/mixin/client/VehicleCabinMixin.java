package org.agmas.noellesroles.mixin.client;

import net.minecraft.client.Minecraft;
import org.agmas.noellesroles.vehicle.client.CabinInteraction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class VehicleCabinMixin {
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void sre$useCabin(CallbackInfo ci) {
        if (CabinInteraction.use()) ci.cancel();
    }
}
