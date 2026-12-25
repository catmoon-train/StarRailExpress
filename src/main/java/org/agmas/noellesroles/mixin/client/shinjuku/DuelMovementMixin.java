package org.agmas.noellesroles.mixin.client.shinjuku;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import org.agmas.noellesroles.game.roles.shinjuku.DomainClashRules;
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
        if (state == null) return;
        if (state.time() >= 0 && !state.finishing()) {
            var player = Minecraft.getInstance().player;
            var actor = player == null ? null : state.actor(player.getId());
            if (actor != null && DomainClashRules.voidLocked(actor.sukuna() ? 1 : 2, state.phase(), state.owner())) {
                forwardImpulse = leftImpulse = 0;
                jumping = false;
                return;
            }
            if (actor != null && (actor.flags() & 4) != 0) {
                forwardImpulse *= .25f;
                leftImpulse *= .25f;
                jumping = false;
            }
            return;
        }
        forwardImpulse = leftImpulse = 0;
        jumping = shiftKeyDown = false;
    }
}
