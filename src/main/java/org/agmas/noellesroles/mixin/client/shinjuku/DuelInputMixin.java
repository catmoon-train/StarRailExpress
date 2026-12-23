package org.agmas.noellesroles.mixin.client.shinjuku;

import net.minecraft.client.Minecraft;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 不取消整个输入循环，留给原版移动、聊天及重映射的快捷键。 */
@Mixin(Minecraft.class)
abstract class DuelInputMixin {
    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void shinjuku$drop(CallbackInfo ci) { ShinjukuClient.keys((Minecraft)(Object)this); }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void shinjuku$attack(CallbackInfoReturnable<Boolean> cir) {
        if (ShinjukuClient.press(false)) cir.setReturnValue(false);
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void shinjuku$use(CallbackInfo ci) {
        if (ShinjukuClient.press(true)) ci.cancel();
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void shinjuku$mine(boolean held, CallbackInfo ci) {
        if (ShinjukuClient.state() != null) ci.cancel();
    }
}
