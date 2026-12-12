package org.agmas.noellesroles.mixin.client.general;

import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public abstract class TrueDreamInputMixin extends Input {

    @Inject(method = "tick", at = @At("TAIL"))
    private void noellesroles$redirectDreamInput(boolean slowDown, float slowDownFactor, CallbackInfo ci) {
        if (!TrueDreamClient.isImmersed()) {
            return;
        }
        TrueDreamClient.captureInput(this.up, this.down, this.left, this.right, this.jumping, this.shiftKeyDown);
        this.forwardImpulse = 0.0F;
        this.leftImpulse = 0.0F;
        this.up = false;
        this.down = false;
        this.left = false;
        this.right = false;
        this.jumping = false;
        this.shiftKeyDown = false;
    }
}
