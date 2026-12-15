package org.agmas.noellesroles.mixin.client.breach;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.game.modes.breach.client.TeamSight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = Minecraft.class, priority = 800)
abstract class BreachGlowMixin {
    @ModifyReturnValue(method = "shouldEntityAppearGlowing", at = @At("RETURN"))
    private boolean breach$outline(boolean original, @Local(argsOnly = true) Entity entity) {
        return TeamSight.participant(entity) ? TeamSight.ally(entity) : original;
    }
}
