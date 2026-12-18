package org.agmas.noellesroles.mixin.client.breach;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.player.AbstractClientPlayer;
import org.agmas.noellesroles.game.modes.breach.BreachMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 只去掉移速属性引起的视角抽动，武器开镜仍单独改变视野。 */
@Mixin(AbstractClientPlayer.class)
abstract class BreachSprintFovMixin {
    @ModifyExpressionValue(method = "getFieldOfViewModifier", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
    private double breach$stableFov(double movement) {
        var player = (AbstractClientPlayer)(Object)this;
        return BreachMode.controlsMovement(player) ? player.getAbilities().getWalkingSpeed() : movement;
    }
}
