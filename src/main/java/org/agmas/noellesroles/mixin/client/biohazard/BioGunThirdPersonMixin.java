package org.agmas.noellesroles.mixin.client.biohazard;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.agmas.noellesroles.game.modes.biohazard.client.BioGunThirdPersonPose;
import org.agmas.noellesroles.game.modes.breach.client.BreachCast;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
public abstract class BioGunThirdPersonMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void bio$poseArms(LivingEntity entity, float limbSwing, float amount, float age,
                              float yaw, float pitch, CallbackInfo ci) {
        // 爆破技能占手时不缓存持枪角度，防止手持层覆盖施法姿态。
        if (entity instanceof Player player && BreachCast.isCasting(player)) return;
        BioGunThirdPersonPose.setup((HumanoidModel<?>) (Object) this, entity, yaw, pitch);
    }
}
