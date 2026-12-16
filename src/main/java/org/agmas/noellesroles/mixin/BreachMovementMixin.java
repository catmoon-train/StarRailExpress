package org.agmas.noellesroles.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.modes.breach.BreachMode;
import org.agmas.noellesroles.game.modes.breach.BreachSprint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 包住列车已计算好的步行、疾跑及技能修正，避免基础属性被覆盖或重复减速。 */
@Mixin(Player.class)
abstract class BreachMovementMixin implements BreachSprint.Access {
    @Unique private final BreachSprint breach$motion = new BreachSprint();

    @Override public BreachSprint breach$sprint() { return breach$motion; }

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void breach$accelerate(CallbackInfo ci) {
        Player player = (Player)(Object)this;
        if (!BreachMode.controlsMovement(player)) {
            breach$motion.reset();
            return;
        }
        boolean sprinting = player.isSprinting();
        if (!breach$motion.advance(player.tickCount, sprinting) && sprinting) player.setSprinting(false);
    }

    @WrapMethod(method = "getSpeed")
    private float breach$movement(Operation<Float> original) {
        float speed = original.call();
        Player player = (Player)(Object)this;
        float factor = BreachMode.movementFactor(player);
        if (factor != 1f && player.isSprinting()) factor *= breach$motion.speedFactor();
        return speed * factor;
    }
}
