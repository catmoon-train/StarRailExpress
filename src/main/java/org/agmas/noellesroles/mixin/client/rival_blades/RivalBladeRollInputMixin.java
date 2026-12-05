package org.agmas.noellesroles.mixin.client.rival_blades;

import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladesClientState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 翻滚期间锁住新的移动加速与跳跃（与「回声站」翻滚一致）：只清零本 tick 的输入，
 * 不改按键状态，落地后不需要松键重按。
 */
@Mixin(KeyboardInput.class)
public abstract class RivalBladeRollInputMixin extends Input {

    @Inject(method = "tick", at = @At("TAIL"))
    private void rivalBlades$rollInput(boolean slow, float multiplier, CallbackInfo ci) {
        if (!RivalBladesClientState.localRolling()) {
            return;
        }
        this.forwardImpulse = 0.0F;
        this.leftImpulse = 0.0F;
        this.jumping = false;
    }
}
