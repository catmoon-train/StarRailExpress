package org.agmas.noellesroles.mixin.client.breach;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.agmas.noellesroles.game.modes.breach.client.BreachCast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在通用动作之后、玩家袖子复制之前写入持械和施法姿态。 */
@Mixin(value = HumanoidModel.class, priority = 850)
abstract class BreachCastPoseMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void breach$castPose(LivingEntity entity, float limbSwing, float limbSwingAmount,
                                 float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        BreachCast.pose((HumanoidModel<?>)(Object)this, entity);
    }
}
