package org.agmas.noellesroles.mixin.client.breach;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.agmas.noellesroles.game.modes.breach.client.BreachCast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 仅当角色处于爆破施法手势期间修改手臂姿态；其他实体和其他模式不改。 */
@Mixin(HumanoidModel.class)
abstract class BreachCastPoseMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void breach$castPose(LivingEntity entity, float limbSwing, float limbSwingAmount,
                                 float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        BreachCast.pose((HumanoidModel<?>)(Object)this, entity);
    }
}
