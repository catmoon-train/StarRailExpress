package io.wifi.starrailexpress.mixin.client.cinematic;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.client.cinematic.CinematicFeelClient;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = ItemInHandRenderer.class, priority = 1050)
public class CinematicHandMixin {

    @WrapMethod(method = "renderArmWithItem")
    private void sre$cinematicHandTransform(AbstractClientPlayer player, float partialTicks, float pitch,
            InteractionHand hand, float swingProgress, ItemStack stack, float equippedProgress, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, Operation<Void> original) {
        if (!CinematicFeelClient.shouldAffectHand(player)) {
            original.call(player, partialTicks, pitch, hand, swingProgress, stack, equippedProgress, poseStack, buffer,
                    packedLight);
            return;
        }
        float resolvedSwing = CinematicFeelClient.resolveHitstopSwing(hand, swingProgress);
        poseStack.pushPose();
        try {
            CinematicFeelClient.applyHandTransform(poseStack, hand, partialTicks);
            original.call(player, partialTicks, pitch, hand, resolvedSwing, stack, equippedProgress, poseStack, buffer,
                    packedLight);
        } finally {
            poseStack.popPose();
        }
    }
}
