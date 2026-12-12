package org.agmas.noellesroles.mixin.client.general;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class TrueDreamTurnMixin {

    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void noellesroles$turnDreamCamera(double yRot, double xRot, CallbackInfo ci) {
        if ((Object) this == Minecraft.getInstance().player && TrueDreamClient.isImmersed()) {
            TrueDreamClient.onMouseTurn(yRot, xRot);
            ci.cancel();
        }
    }
}
