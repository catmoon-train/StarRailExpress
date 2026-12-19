package org.agmas.noellesroles.mixin.client.breach;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import org.agmas.noellesroles.game.modes.breach.client.BreachCast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 整层切换，空手也能布设，副手不残留枪刀。 */
@Mixin(value = ItemInHandLayer.class, priority = 1100)
abstract class BreachCastLayerMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void breach$gear(PoseStack ps, MultiBufferSource out, int light, LivingEntity entity, float limb,
                             float stride, float partial, float age, float yaw, float pitch, CallbackInfo ci) {
        var layer = (ItemInHandLayer<?, ?>)(Object)this;
        if (BreachCast.thirdPerson(layer.getParentModel(), entity, ps, out, light)) ci.cancel();
    }
}
