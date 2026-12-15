package org.agmas.noellesroles.mixin.client.general;

import net.minecraft.client.Minecraft;
import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public class TrueDreamMinecraftMixin {
    @Inject(method = "openChatScreen", at = @At("HEAD"), cancellable = true)
    private void noellesroles$hideDreamChatInput(String initial, CallbackInfo ci) {
        if (TrueDreamClient.isPermanentDream()) ci.cancel();
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void noellesroles$dreamAttack(CallbackInfoReturnable<Boolean> cir) {
        if (TrueDreamClient.isImmersed()) {
            TrueDreamClient.onLocalInteract(false);
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void noellesroles$dreamContinueAttack(boolean leftClick, CallbackInfo ci) {
        if (TrueDreamClient.isImmersed()) {
            ci.cancel();
        }
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void noellesroles$dreamUse(CallbackInfo ci) {
        if (TrueDreamClient.isImmersed()) {
            TrueDreamClient.onLocalInteract(true);
            ci.cancel();
        }
    }
}
