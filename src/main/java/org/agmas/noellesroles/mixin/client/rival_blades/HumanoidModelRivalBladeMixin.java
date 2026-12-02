package org.agmas.noellesroles.mixin.client.rival_blades;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.item.RivalLongbladeItem;
import org.agmas.noellesroles.content.item.katana.KatanaAnim;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladeAnim;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladesClientState;
import org.agmas.noellesroles.init.ModItems;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第三人称「对立双刀」长刀连招、格挡与拼刀手臂姿势。
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelRivalBladeMixin<T extends LivingEntity> {

    @Shadow
    @Final
    public ModelPart rightArm;

    @Shadow
    @Final
    public ModelPart leftArm;

    @Shadow
    @Final
    public ModelPart head;

    @Inject(method = "poseRightArm", at = @At("TAIL"))
    private void rivalBlades$poseRightArm(T entity, CallbackInfo ci) {
        rivalBlades$poseArm(entity, this.rightArm, HumanoidArm.RIGHT);
    }

    @Inject(method = "poseLeftArm", at = @At("TAIL"))
    private void rivalBlades$poseLeftArm(T entity, CallbackInfo ci) {
        rivalBlades$poseArm(entity, this.leftArm, HumanoidArm.LEFT);
    }

    private void rivalBlades$poseArm(T entity, ModelPart arm, HumanoidArm humanoidArm) {
        ItemStack heldStack = entity.getMainArm() == humanoidArm
                ? entity.getMainHandItem() : entity.getOffhandItem();
        if (!heldStack.is(ModItems.RIVAL_LONGBLADE) || RivalLongbladeItem.isBlank(heldStack)) {
            return;
        }
        int side = humanoidArm == HumanoidArm.RIGHT ? 1 : -1;
        if (RivalBladesClientState.isInClash(entity.getUUID())) {
            float[] r = KatanaAnim.thirdPersonBlock(1.0F);
            arm.xRot = r[0];
            arm.yRot = r[1] * side;
            arm.zRot = r[2] * side;
            return;
        }
        if (entity.isUsingItem() && entity.getUseItem().is(ModItems.RIVAL_LONGBLADE)) {
            float raise = Math.min(1.0F, entity.getTicksUsingItem() / 4.0F);
            float[] r = KatanaAnim.thirdPersonBlock(raise);
            arm.xRot = r[0];
            arm.yRot = r[1] * side;
            arm.zRot = r[2] * side;
            return;
        }
        float progress = RivalBladesClientState.swingProgress(entity.getUUID());
        if (progress >= 0.0F) {
            int move = RivalBladesClientState.swingMove(entity.getUUID());
            float[] r = RivalBladeAnim.thirdPersonMoveArm(move, progress, side, this.head.xRot);
            arm.xRot = r[0];
            arm.yRot = r[1];
            arm.zRot = r[2];
        }
    }

    @Inject(method = "setupAttackAnimation", at = @At("HEAD"), cancellable = true)
    private void rivalBlades$setupAttackAnimation(T entity, float ageInTicks, CallbackInfo ci) {
        if (entity.getAttackAnim(ageInTicks) <= 0.0F) {
            return;
        }
        ItemStack stack = entity.swingingArm == InteractionHand.MAIN_HAND
                ? entity.getMainHandItem() : entity.getOffhandItem();
        if (stack != null && stack.is(ModItems.RIVAL_LONGBLADE) && !RivalLongbladeItem.isBlank(stack)) {
            ci.cancel();
        }
    }
}
