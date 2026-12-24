package org.agmas.noellesroles.mixin.client.shinjuku;

import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 与裁判锁定的站位同步，只取消当刻移动，不修改玩家的按键状态。 */
@Mixin(KeyboardInput.class)
abstract class DuelMovementMixin extends Input {
    @Inject(method = "tick", at = @At("TAIL"))
    private void shinjuku$stage(boolean slow, float multiplier, CallbackInfo ci) {
        var state = ShinjukuClient.state();
        if (state == null || state.time() >= 0 && !state.finishing()) return;
        forwardImpulse = leftImpulse = 0;
        jumping = shiftKeyDown = false;
    }
}
