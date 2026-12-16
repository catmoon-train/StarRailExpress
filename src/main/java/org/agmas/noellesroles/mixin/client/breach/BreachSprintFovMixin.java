package org.agmas.noellesroles.mixin.client.breach;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.player.AbstractClientPlayer;
import org.agmas.noellesroles.game.modes.breach.BreachMode;
import org.agmas.noellesroles.game.modes.breach.BreachSprint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 只平滑原版疾跑的 30% 属性增幅，保留视野效果滑块、开镜和其他移速修饰。 */
@Mixin(AbstractClientPlayer.class)
abstract class BreachSprintFovMixin {
    @ModifyExpressionValue(method = "getFieldOfViewModifier", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
    private double breach$sprintFov(double movement) {
        var player = (AbstractClientPlayer)(Object)this;
        if (!player.isSprinting() || !BreachMode.controlsMovement(player)) return movement;
        return movement * (1 + .3 * BreachSprint.of(player).progress(1)) / 1.3;
    }
}
