package org.agmas.noellesroles.mixin.client.gunfx;

import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.customitem.CustomItemLoader;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.gunfx.ClassicGunPose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
abstract class ClassicGunUseMixin {
    @Inject(method = "useItem", at = @At("RETURN"))
    private void gunfx$use(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (!cir.getReturnValue().consumesAction()) return;
        var stack = player.getItemInHand(hand);
        if (stack.getItem() instanceof SniperRifleItem) return;
        var data = CustomItemLoader.getData(stack);
        if (data != null && data.fireButton() == CustomItemData.FireButton.LEFT) return;
        ClassicGunPose.ready(player, hand);
    }

    @Inject(method = "releaseUsingItem", at = @At("HEAD"))
    private void gunfx$release(Player player, CallbackInfo ci) {
        if (player.isUsingItem()) ClassicGunPose.ready(player, player.getUsedItemHand());
    }
}
