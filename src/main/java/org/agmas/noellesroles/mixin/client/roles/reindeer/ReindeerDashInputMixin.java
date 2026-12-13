package org.agmas.noellesroles.mixin.client.roles.reindeer;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import org.agmas.noellesroles.game.christmas.role.ReindeerData;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public abstract class ReindeerDashInputMixin extends Input {
    @Inject(method = "tick", at = @At("TAIL"))
    private void reindeer$runForward(boolean slow, float multiplier, CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (!ReindeerData.isDashing(player) || GameUtils.isTimeFrozen(player.level())
                || player.hasEffect(ModEffects.MOVE_BANED) || player.hasEffect(ModEffects.MOVEMENT_KEY_BLOCK)
                || player.hasEffect(ModEffects.GHOST_CURSE)) return;
        // 仅覆盖本帧输入，保留转向、跳跃与原版碰撞，不修改按键绑定状态。
        up = true;
        down = left = right = shiftKeyDown = false;
        forwardImpulse = 1.0F;
        leftImpulse = 0.0F;
    }
}
