package org.agmas.noellesroles.mixin.client.breach;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvent;
import org.agmas.noellesroles.game.modes.breach.BreachAcoustics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 本机玩家重写了 playSound，不经过 Player 的落地声拦截。 */
@Mixin(LocalPlayer.class)
abstract class BreachFootstepLocalMixin {
    @Inject(method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V", at = @At("HEAD"), cancellable = true)
    private void breach$localFall(SoundEvent event, float volume, float pitch, CallbackInfo ci) {
        if (BreachAcoustics.replacesLanding((LocalPlayer)(Object)this, event)) ci.cancel();
    }
}
