package org.agmas.noellesroles.mixin.client.breach;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.modes.breach.client.BreachCast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在枪械变换、刀具物品渲染之前接管双手，保留原版相机晃动与批次提交。 */
@Mixin(value = ItemInHandRenderer.class, priority = 1100)
abstract class BreachCastHandMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void breach$hands(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                               float swing, ItemStack stack, float equip, PoseStack ps, MultiBufferSource out,
                               int light, CallbackInfo ci) {
        if (BreachCast.firstPerson(player, hand, ps, out, light, partial)) ci.cancel();
    }
}
