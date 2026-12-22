package org.agmas.noellesroles.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.renderer.LauncherAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 发射器只覆盖自身的拉弓姿态，不改动相机、控制输入或实际手持物。 */
public final class LauncherMixins {
    private LauncherMixins() {}

    @Mixin(ItemInHandRenderer.class)
    public abstract static class Hand {
        @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
        private void launcher$hand(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                   float swing, ItemStack stack, float equip, PoseStack ps, MultiBufferSource out,
                                   int light, CallbackInfo ci) {
            if (LauncherAnimation.firstPerson(player, hand, stack, partial, equip, swing, ps, out, light)) ci.cancel();
        }
    }

    @Mixin(HumanoidModel.class)
    public abstract static class Arms {
        @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
        private void launcher$arms(LivingEntity entity, float walk, float stride, float age, float yaw, float pitch,
                                   CallbackInfo ci) {
            if (entity instanceof Player player) LauncherAnimation.arms((HumanoidModel<?>) (Object) this, player, age - player.tickCount);
        }
    }

    @Mixin(ItemInHandLayer.class)
    public abstract static class SpentTube {
        @ModifyExpressionValue(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
                at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
        private ItemStack launcher$main(ItemStack stack, @Local(argsOnly = true) LivingEntity entity) {
            return entity instanceof Player player ? LauncherAnimation.visible(player, InteractionHand.MAIN_HAND, stack) : stack;
        }

        @ModifyExpressionValue(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
                at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
        private ItemStack launcher$off(ItemStack stack, @Local(argsOnly = true) LivingEntity entity) {
            return entity instanceof Player player ? LauncherAnimation.visible(player, InteractionHand.OFF_HAND, stack) : stack;
        }
    }
}
