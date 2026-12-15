package org.agmas.noellesroles.mixin.client.breach;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.game.modes.breach.client.TeamSight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LevelRenderer.class, priority = 800)
abstract class BreachColorMixin {
    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getTeamColor()I"))
    private int breach$color(int original, @Local Entity entity) {
        return TeamSight.ally(entity) ? TeamSight.BLUE & 0xffffff : original;
    }
}
