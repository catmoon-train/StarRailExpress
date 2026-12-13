package org.agmas.noellesroles.mixin.roles.southern_cockroach;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.api.visual.SouthernCockroachVisualState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 仅替换扑倒吸金的乘客挂点，抵消原版乘客自身的坐姿偏移。 */
@Mixin(LivingEntity.class)
public abstract class CockroachRideMixin {
    @Inject(method = "getPassengerRidingPosition", at = @At("HEAD"), cancellable = true)
    private void southernCockroach$cling(Entity passenger, CallbackInfoReturnable<Vec3> result) {
        if (!((Object) this instanceof Player host) || !(passenger instanceof Player rider)
                || !SouthernCockroachVisualState.seesAttachedCostume(host)
                || !SouthernCockroachVisualState.wearsCostume(rider)) return;
        var offset = ((SouthernCockroachVisualState.Accessor) host).southernCockroach$offset();
        result.setReturnValue(host.position().add(offset.x, offset.y, offset.z)
                .add(rider.getVehicleAttachmentPoint(host)));
    }
}
