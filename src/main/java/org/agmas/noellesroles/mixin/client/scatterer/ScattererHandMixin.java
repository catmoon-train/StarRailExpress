package org.agmas.noellesroles.mixin.client.scatterer;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.fx.ScattererVoxelClientFx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 球棒只在渲染入口替换，不修改手持物或背包。 */
public final class ScattererHandMixin {
    private ScattererHandMixin() {}

    @Mixin(ItemInHandRenderer.class)
    public abstract static class FirstPerson {
        @WrapOperation(method = "renderHandsWithItems", at = @At(value = "INVOKE", target =
                "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
        private void scatterer$prop(ItemInHandRenderer renderer, AbstractClientPlayer player, float partial, float pitch,
                                    InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack poses,
                                    MultiBufferSource buffers, int light, Operation<Void> original) {
            if (ScattererVoxelClientFx.isShadow(player)) {
                if (hand != InteractionHand.MAIN_HAND) return;
                stack = ScattererVoxelClientFx.shadowBat();
                equip = 0;
            }
            original.call(renderer, player, partial, pitch, hand, swing, stack, equip, poses, buffers, light);
        }
    }

    @Mixin(ItemInHandLayer.class)
    public abstract static class ThirdPerson {
        @WrapOperation(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
                at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
        private ItemStack scatterer$prop(LivingEntity entity, Operation<ItemStack> original) {
            return entity instanceof AbstractClientPlayer player && ScattererVoxelClientFx.isShadow(player)
                    ? ScattererVoxelClientFx.shadowBat() : original.call(entity);
        }
    }
}
