package org.agmas.noellesroles.mixin.roles.southern_cockroach;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.role_data.neutral.CockroachRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 原版 SCALE 最小值为 0.0625，双端从同步的职业修饰符还原真实体型。 */
@Mixin(LivingEntity.class)
public abstract class CockroachScaleMixin {
    @Inject(method = "getScale", at = @At("RETURN"), cancellable = true)
    private void cockroach$scale(CallbackInfoReturnable<Float> result) {
        if (!((Object) this instanceof Player player) || player.getAttributes() == null) return;
        var scale = player.getAttribute(Attributes.SCALE);
        if (scale == null) return;
        var modifier = scale.getModifier(CockroachRoleData.SCALE_ID);
        if (modifier != null) result.setReturnValue((float) (1.0 + modifier.amount()));
    }
}
