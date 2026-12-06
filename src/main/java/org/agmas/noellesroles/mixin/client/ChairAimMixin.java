package org.agmas.noellesroles.mixin.client;

import net.minecraft.client.Minecraft;
import org.agmas.noellesroles.wheelchair.client.ChairClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Minecraft.class, priority = 1100)
public class ChairAimMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void chairFire(CallbackInfoReturnable<Boolean> result) {
        if (ChairClient.aimInput(true)) result.setReturnValue(false);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void chairSuppressMining(boolean held, CallbackInfo result) {
        if (ChairClient.isAiming()) result.cancel();
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void chairLeaveAim(CallbackInfo result) {
        if (ChairClient.aimInput(false)) result.cancel();
    }
}
