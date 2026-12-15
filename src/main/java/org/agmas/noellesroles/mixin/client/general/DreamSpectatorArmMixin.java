package org.agmas.noellesroles.mixin.client.general;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 旁观者在世界中仍不可见，仅在永久梦境的第一人称手部通道中显示手臂。 */
@Mixin(ItemInHandRenderer.class)
public abstract class DreamSpectatorArmMixin {
    @ModifyExpressionValue(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;isInvisible()Z"))
    private boolean noellesroles$showDreamArm(boolean invisible) {
        return invisible && !TrueDreamClient.isPermanentDream();
    }

    @ModifyExpressionValue(method = "renderHandsWithItems", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;mainHandItem:Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack noellesroles$rememberMain(ItemStack real) {
        return TrueDreamClient.replayItem(InteractionHand.MAIN_HAND, real);
    }

    @ModifyExpressionValue(method = "renderHandsWithItems", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;offHandItem:Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack noellesroles$rememberOff(ItemStack real) {
        return TrueDreamClient.replayItem(InteractionHand.OFF_HAND, real);
    }

    @ModifyExpressionValue(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;isUsingItem()Z"))
    private boolean noellesroles$rememberUse(boolean real) {
        return TrueDreamClient.replaying() ? TrueDreamClient.replayUsingHand() != null : real;
    }

    @ModifyExpressionValue(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;getUsedItemHand()Lnet/minecraft/world/InteractionHand;"))
    private InteractionHand noellesroles$rememberHand(InteractionHand real) {
        InteractionHand hand = TrueDreamClient.replayUsingHand();
        return hand == null ? real : hand;
    }

    @ModifyExpressionValue(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;getUseItemRemainingTicks()I"))
    private int noellesroles$rememberTime(int real) {
        return TrueDreamClient.replaying() ? TrueDreamClient.replayUseTicks() : real;
    }
}
