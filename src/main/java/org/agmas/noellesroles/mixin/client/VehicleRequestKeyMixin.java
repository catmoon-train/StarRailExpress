package org.agmas.noellesroles.mixin.client;

import net.minecraft.client.KeyboardHandler;
import org.agmas.noellesroles.vehicle.client.BoardingHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 仅在显示乘车申请时优先处理 Y/N，避免同时切换技能或打开皮肤页。 */
@Mixin(KeyboardHandler.class)
public abstract class VehicleRequestKeyMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void sre$answer(long window, int key, int scanCode, int action, int modifiers, CallbackInfo ci) {
        if (BoardingHud.key(window, key, action)) ci.cancel();
    }
}
