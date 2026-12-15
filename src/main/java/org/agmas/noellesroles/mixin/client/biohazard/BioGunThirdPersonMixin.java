package org.agmas.noellesroles.mixin.client.biohazard;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.modes.biohazard.client.BioGunClientAnimState;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
public abstract class BioGunThirdPersonMixin<T extends LivingEntity> {
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart head;

    // 等两臂的原版姿态全部计算完再统一校正，避免后计算的一侧把托举姿态覆盖掉。
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void bio$poseArms(T entity, float limbSwing, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        bio$applyTwoHandedGunPose(entity, HumanoidArm.RIGHT, rightArm, leftArm);
        bio$applyTwoHandedGunPose(entity, HumanoidArm.LEFT, leftArm, rightArm);
    }

    private void bio$applyTwoHandedGunPose(T entity, HumanoidArm armSide, ModelPart mainArm, ModelPart offArm) {
        ItemStack held = entity.getMainArm() == armSide ? entity.getMainHandItem() : entity.getOffhandItem();
        if (!(held.getItem() instanceof BioGunItem gunItem)) {
            return;
        }
        BiohazardGunSpec spec = gunItem.spec();
        BioGunClientAnimState.SampledAnim anim = BioGunClientAnimState.sample(entity.getUUID());
        int sign = armSide == HumanoidArm.RIGHT ? 1 : -1;

        float recoilUp = anim.recoil * (spec.hasScopeOverlay() ? 0.24F : spec.isSidearm() ? 0.19F : 0.13F);
        float reloadDrop = anim.reloading ? 0.35F * (float) Math.sin(anim.reloadProgress * Math.PI) : 0.0F;

        mainArm.xRot = (spec.isSidearm() ? -1.48F : -1.43F) + this.head.xRot * 0.85F - recoilUp + reloadDrop;
        mainArm.yRot = -0.19F * sign + this.head.yRot * 0.85F;
        mainArm.zRot = -reloadDrop * (spec.hasRevolvingCylinder() ? 1.1F : 0.55F) * sign;

        if (spec.isTwoHandedGrip() && entity.getMainArm() == armSide && entity.getOffhandItem().isEmpty()) {
            // 长枪双手持握：副手前托护木，换弹时回落至弹匣位置
            offArm.xRot = mainArm.xRot + 0.09F + reloadDrop * 0.28F;
            offArm.yRot = ((spec.isSidearm() ? 0.83F : 0.64F) + reloadDrop * 0.32F) * sign + this.head.yRot * 0.85F;
            offArm.zRot = -0.06F * sign;
        }
    }
}
