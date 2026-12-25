package org.agmas.noellesroles.mixin.client.motion;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.client.motion.FirstPersonArm;
import org.agmas.noellesroles.client.motion.PlayerMotion;
import org.agmas.noellesroles.client.motion.PoseClip;
import org.agmas.noellesroles.client.motion.PunchyHands;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class MotionHandMixin {
    @Shadow private ItemStack mainHandItem;
    @Shadow private ItemStack offHandItem;
    @Shadow protected abstract void renderPlayerArm(PoseStack stack, MultiBufferSource buffers, int light,
                                                    float equip, float swing, HumanoidArm arm);

    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", ordinal = 0, shift = At.Shift.AFTER,
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V"))
    private void motion$hand(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                             float swing, ItemStack item, float equip, PoseStack stack, MultiBufferSource buffers,
                             int light, CallbackInfo ci) {
        var pose = PlayerMotion.hand(player, partial);
        if (pose == null || player.isInvisible() || player.isUsingItem() || PunchyHands.owns(item)) return;
        if (mainHandItem.is(Items.FILLED_MAP) || offHandItem.is(Items.FILLED_MAP)
                || mainHandItem.getItem() instanceof BioGunItem || offHandItem.getItem() instanceof BioGunItem) return;

        boolean main = hand == InteractionHand.MAIN_HAND;
        var arm = main ? player.getMainArm() : player.getMainArm().getOpposite();
        var motion = FirstPersonArm.sample(pose, hand, arm);
        if (motion == null) {
            if (main) pose.apply(stack, PoseClip.Bone.VIEW, false);
            return;
        }
        // 原版只为空主手绘制手臂。空副手和普通持物手复用同一皮肤、袖子及伪装入口。
        if (main && item.isEmpty()) {
            motion.arm(stack, false);
            return;
        }
        stack.pushPose();
        try {
            motion.arm(stack, true);
            renderPlayerArm(stack, buffers, light, 0, 0, arm);
        } finally {
            stack.popPose();
        }
        if (!item.isEmpty()) motion.item(stack);
    }
}
