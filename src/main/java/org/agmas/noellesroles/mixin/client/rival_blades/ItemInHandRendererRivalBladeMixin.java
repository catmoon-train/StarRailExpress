package org.agmas.noellesroles.mixin.client.rival_blades;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.item.RivalLongbladeItem;
import org.agmas.noellesroles.content.item.katana.KatanaAnim;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladeAnim;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladesClientState;
import org.agmas.noellesroles.init.ModItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 「对立双刃」长刀第一人称与第三人称手持渲染动画：
 * <ul>
 * <li>第一人称挥击：屏蔽原版挥击偏移并替换为四段连招曲线；</li>
 * <li>第一人称格挡：锁定标准手部锚点并屏蔽 UseAnim.NONE 后的重复装备偏移，防止刀身飞出屏幕；</li>
 * <li>第一人称拼刀：在持刀手部锚点上叠加锁刃震颤姿态。</li>
 * </ul>
 */
@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererRivalBladeMixin {

    @WrapOperation(method = "renderArmWithItem", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/ItemInHandRenderer;applyItemArmAttackTransform(" +
                    "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V"))
    private void rivalBlades$renderFirstPersonMove(ItemInHandRenderer instance, PoseStack poseStack, HumanoidArm arm,
            float swingProgress, Operation<Void> original, @Local(argsOnly = true) ItemStack stack,
            @Local(argsOnly = true) AbstractClientPlayer player,
            @Local(argsOnly = true) InteractionHand hand) {
        if (stack.is(ModItems.RIVAL_LONGBLADE) && !RivalLongbladeItem.isBlank(stack)) {
            if (RivalBladesClientState.isInClash(player.getUUID()) && hand == InteractionHand.MAIN_HAND) {
                int side = arm == HumanoidArm.RIGHT ? 1 : -1;
                float partialTicks = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
                RivalBladeAnim.applyFirstPersonClash(poseStack, side, player.tickCount + partialTicks);
                return;
            }
            float progress = RivalBladesClientState.swingProgress(player.getUUID());
            if (progress >= 0.0F) {
                RivalBladeAnim.applyFirstPersonMove(
                        poseStack, RivalBladesClientState.swingMove(player.getUUID()), progress);
                return;
            }
        }
        original.call(instance, poseStack, arm, swingProgress);
    }

    @WrapOperation(method = "renderArmWithItem", at = @At(value = "INVOKE", target =
            "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", ordinal = 12))
    private void rivalBlades$suppressFirstPersonSwing(PoseStack poseStack, float x, float y, float z,
            Operation<Void> original, @Local(argsOnly = true) ItemStack stack,
            @Local(argsOnly = true) AbstractClientPlayer player) {
        if (stack.is(ModItems.RIVAL_LONGBLADE) && !RivalLongbladeItem.isBlank(stack)
                && (RivalBladesClientState.swingProgress(player.getUUID()) >= 0.0F
                        || RivalBladesClientState.isInClash(player.getUUID()))) {
            return;
        }
        original.call(poseStack, x, y, z);
    }

    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/ItemStack;getUseAnimation()Lnet/minecraft/world/item/UseAnim;",
            shift = At.Shift.AFTER))
    private void rivalBlades$renderFirstPersonGuard(AbstractClientPlayer player, float partialTicks, float pitch,
            InteractionHand hand, float swingProgress, ItemStack stack, float equippedProgress, PoseStack poseStack,
            MultiBufferSource buffer, int light, CallbackInfo ci, @Share("rbSuppress") LocalBooleanRef suppress) {
        if (!stack.is(ModItems.RIVAL_LONGBLADE) || RivalLongbladeItem.isBlank(stack)) {
            return;
        }
        if (player.isUsingItem() && player.getUsedItemHand() == hand) {
            int side = hand == InteractionHand.MAIN_HAND
                    ? (player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1)
                    : (player.getMainArm() == HumanoidArm.RIGHT ? -1 : 1);
            poseStack.translate(side * 0.56F, -0.52F, -0.72F);
            float raise = Math.min(1.0F, (player.getTicksUsingItem() + partialTicks) / 4.0F);
            KatanaAnim.applyFirstPersonBlock(poseStack, raise, side);
            suppress.set(true);
            return;
        }
        // 本地预判：右键刚按下、服务端还没确认 isUsingItem 时先播抬手，避免“按了没反应”的延迟感。
        if (player == Minecraft.getInstance().player) {
            float predicted = RivalBladesClientState.localParryProgress();
            if (predicted > 0.0F) {
                int side = hand == InteractionHand.MAIN_HAND
                        ? (player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1)
                        : (player.getMainArm() == HumanoidArm.RIGHT ? -1 : 1);
                poseStack.translate(side * 0.56F, -0.52F, -0.72F);
                KatanaAnim.applyFirstPersonBlock(poseStack, predicted, side);
                suppress.set(true);
            }
        }
    }

    @WrapOperation(method = "renderArmWithItem", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/ItemInHandRenderer;applyItemArmTransform(" +
                    "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V",
            ordinal = 2))
    private void rivalBlades$suppressEquipOffsetForGuard(ItemInHandRenderer instance, PoseStack poseStack,
            HumanoidArm arm, float equippedProgress, Operation<Void> original,
            @Share("rbSuppress") LocalBooleanRef suppress) {
        if (!suppress.get()) {
            original.call(instance, poseStack, arm, equippedProgress);
        }
    }

    @Inject(method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;" +
            "Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;" +
            "Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"))
    private void rivalBlades$renderThirdPersonItem(LivingEntity entity, ItemStack stack,
            ItemDisplayContext context, boolean leftHanded, PoseStack poseStack, MultiBufferSource buffer, int light,
            CallbackInfo ci) {
        if (!stack.is(ModItems.RIVAL_LONGBLADE) || RivalLongbladeItem.isBlank(stack)) {
            return;
        }
        if (context != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                && context != ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            return;
        }
        float partialTicks = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        int side = leftHanded ? -1 : 1;
        if (RivalBladesClientState.isInClash(entity.getUUID())) {
            KatanaAnim.applyThirdPersonBlockItem(poseStack, 1.0F, side);
            return;
        }
        if (entity.isUsingItem() && entity.getUseItem().equals(stack)) {
            float raise = Math.min(1.0F, (entity.getTicksUsingItem() + partialTicks) / 4.0F);
            KatanaAnim.applyThirdPersonBlockItem(poseStack, raise, side);
            return;
        }
        // 本机玩家的格挡预判同样作用于第三人称（自己开第三人称视角时动作不滞后）。
        if (entity == Minecraft.getInstance().player) {
            float predicted = RivalBladesClientState.localParryProgress();
            if (predicted > 0.0F) {
                KatanaAnim.applyThirdPersonBlockItem(poseStack, predicted, side);
                return;
            }
        }
        float progress = RivalBladesClientState.swingProgress(entity.getUUID());
        if (progress >= 0.0F) {
            RivalBladeAnim.applyThirdPersonMoveItem(
                    poseStack, RivalBladesClientState.swingMove(entity.getUUID()), progress, side);
        }
    }
}
