package org.agmas.noellesroles.mixin.client.rival_blades;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladeRollAnim;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladesClientState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 翻滚时收臂屈膝（与「回声站」同款收身）：原版每帧都会重设基础姿势，
 * 因此这里只在 TAIL 叠加偏移，动作结束后不会留下骨骼残留。
 */
@Mixin(PlayerModel.class)
public class RivalBladeRollModelMixin {

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void rivalBlades$rollCurl(LivingEntity entity, float limbSwing, float amount, float age,
            float yaw, float pitch, CallbackInfo ci) {
        float progress = RivalBladesClientState.rollProgress(entity.getUUID());
        if (progress < 0.0F) {
            return;
        }
        float curl = RivalBladeRollAnim.curl(progress);
        if (curl <= 0.001F) {
            return;
        }
        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        model.head.xRot += 0.6F * curl;
        model.body.xRot += 0.25F * curl;
        model.rightArm.xRot -= 1.7F * curl;
        model.leftArm.xRot -= 1.7F * curl;
        model.rightArm.zRot = 0.2F * curl;
        model.leftArm.zRot = -0.2F * curl;
        model.rightLeg.xRot -= 1.2F * curl;
        model.leftLeg.xRot -= 1.2F * curl;
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }
}
