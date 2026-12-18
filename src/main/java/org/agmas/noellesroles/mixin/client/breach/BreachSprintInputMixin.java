package org.agmas.noellesroles.mixin.client.breach;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.agmas.noellesroles.game.modes.biohazard.client.BioGunClientAnimState;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.breach.Arsenal;
import org.agmas.noellesroles.game.modes.breach.BreachMode;
import org.agmas.noellesroles.game.modes.breach.BreachMovement;
import org.agmas.noellesroles.game.modes.breach.client.SmokeAim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 只改本次移动输入，不交换全局键位。静步不改变碰撞箱，蹲下由原版同步姿态。 */
@Mixin(LocalPlayer.class)
abstract class BreachSprintInputMixin {
    @Inject(method = "aiStep", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/player/Input;tick(ZF)V"))
    private void breach$stance(CallbackInfo ci) {
        LocalPlayer player = (LocalPlayer)(Object)this;
        if (!BreachMode.controlsMovement(player) || player.isPassenger() || player.isInWaterOrBubble()
                || player.isInLava() || player.onClimbable() || SmokeAim.active()) return;
        var options = Minecraft.getInstance().options;
        double ads = player.getMainHandItem().getItem() instanceof BioGunItem gun
                ? 1 - (1-Arsenal.kindOf(gun.spec()).aimSpeed) * BioGunClientAnimState.localAdsProgress() : 1;
        BreachMovement.of(player).stance(player.input.shiftKeyDown, ads);
        player.input.shiftKeyDown = options.keySprint.isDown();
    }

    @ModifyExpressionValue(method = "serverAiStep", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/player/Input;jumping:Z"))
    private boolean breach$jumpPressed(boolean down) {
        LocalPlayer player = (LocalPlayer)(Object)this;
        if (!BreachMode.controlsMovement(player) || player.isPassenger() || player.isInWaterOrBubble()
                || player.isInLava() || player.onClimbable()) return down;
        return BreachMovement.of(player).footwork.jumpInput(down, player.onGround());
    }

    @ModifyReturnValue(method = "canStartSprinting", at = @At("RETURN"))
    private boolean breach$canStartSprinting(boolean allowed) {
        return allowed && !BreachMode.controlsMovement((LocalPlayer)(Object)this);
    }
}
