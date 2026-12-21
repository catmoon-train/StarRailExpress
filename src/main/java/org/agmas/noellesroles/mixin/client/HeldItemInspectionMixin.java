package org.agmas.noellesroles.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.hud.HeldItemInspectionHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 只采集第三人称实际绘制的物品，保留手持层的隐藏、伪装和幻觉替换。 */
@Mixin(ItemInHandRenderer.class)
abstract class HeldItemInspectionMixin {
    @Inject(method = "renderItem", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V"))
    private void noellesroles$inspectHand(LivingEntity entity, ItemStack stack, ItemDisplayContext display,
                                         boolean left, PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (entity instanceof Player player && (display == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || display == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)) {
            HeldItemInspectionHud.inspect(player, stack, poses.last().pose());
        }
    }
}
