package org.agmas.noellesroles.mixin.client.motion;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.motion.PlayerMotion;
import org.agmas.noellesroles.client.motion.PoseClip;
import org.agmas.noellesroles.client.motion.PunchyHands;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemInHandRenderer.class)
public abstract class MotionHandMixin {
    @WrapMethod(method = "renderArmWithItem")
    private void motion$hand(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                             float swing, ItemStack item, float equip, PoseStack stack, MultiBufferSource buffers,
                             int light, Operation<Void> original) {
        var pose = hand == InteractionHand.MAIN_HAND ? PlayerMotion.hand(player, partial) : null;
        if (pose != null) stack.pushPose();
        try {
            if (pose != null) pose.apply(stack, PoseClip.Bone.VIEW, PunchyHands.owns(item));
            original.call(player, partial, pitch, hand, swing, item, equip, stack, buffers, light);
        } finally {
            if (pose != null) stack.popPose();
        }
    }
}
