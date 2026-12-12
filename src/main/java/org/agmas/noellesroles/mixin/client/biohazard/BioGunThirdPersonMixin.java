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

    @Inject(method = "poseRightArm", at = @At("TAIL"))
    private void bio$poseRightArm(T entity, CallbackInfo ci) {
        bio$applyTwoHandedGunPose(entity, HumanoidArm.RIGHT, this.rightArm, this.leftArm);
    }

    @Inject(method = "poseLeftArm", at = @At("TAIL"))
    private void bio$poseLeftArm(T entity, CallbackInfo ci) {
        bio$applyTwoHandedGunPose(entity, HumanoidArm.LEFT, this.leftArm, this.rightArm);
    }

    private void bio$applyTwoHandedGunPose(T entity, HumanoidArm armSide, ModelPart mainArm, ModelPart offArm) {
        ItemStack held = entity.getMainArm() == armSide ? entity.getMainHandItem() : entity.getOffhandItem();
        if (!(held.getItem() instanceof BioGunItem gunItem)) {
            return;
        }
        BiohazardGunSpec spec = gunItem.spec();
        BioGunClientAnimState.SampledAnim anim = BioGunClientAnimState.sample(entity.getUUID());
        int sign = armSide == HumanoidArm.RIGHT ? 1 : -1;

        float recoilUp = anim.recoil * (spec == BiohazardGunSpec.HEAVY_RIFLE ? 0.24F : 0.14F);
        float reloadDrop = anim.reloading ? 0.35F * (float) Math.sin(anim.reloadProgress * Math.PI) : 0.0F;

        mainArm.xRot = -1.42F + this.head.xRot * 0.85F - recoilUp + reloadDrop;
        mainArm.yRot = -0.10F * sign + this.head.yRot * 0.75F;
        mainArm.zRot = 0.0F;

        if (spec != BiohazardGunSpec.PISTOL) {
            // 长枪双手持握：副手前托护木，换弹时回落至弹匣位置
            offArm.xRot = -1.32F + this.head.xRot * 0.85F - recoilUp * 0.7F + reloadDrop * 0.85F;
            offArm.yRot = 0.48F * sign + this.head.yRot * 0.75F;
            offArm.zRot = 0.0F;
        }
    }
}
