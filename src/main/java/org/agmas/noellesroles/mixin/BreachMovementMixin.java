package org.agmas.noellesroles.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.modes.breach.BreachMode;
import org.spongepowered.asm.mixin.Mixin;

/** 包住列车已计算好的步行、疾跑及技能修正，避免基础属性被覆盖或重复减速。 */
@Mixin(Player.class)
abstract class BreachMovementMixin {
    @WrapMethod(method = "getSpeed")
    private float breach$movement(Operation<Float> original) {
        float speed = original.call();
        return BreachMode.controlsMovement((Player)(Object)this) ? speed * .8f : speed;
    }
}
