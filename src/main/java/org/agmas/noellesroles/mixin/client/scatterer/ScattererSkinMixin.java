package org.agmas.noellesroles.mixin.client.scatterer;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.client.fx.ScattererVoxelClientFx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 黑影和残响沿用玩家皮肤，不继承 SRE 的狂暴皮肤覆盖。 */
@Mixin(value = PlayerRenderer.class, priority = 1050)
public abstract class ScattererSkinMixin {
    @Inject(method = "getTextureLocation(Lnet/minecraft/client/player/AbstractClientPlayer;)Lnet/minecraft/resources/ResourceLocation;",
            at = @At("HEAD"), cancellable = true)
    private void scatterer$realSkin(AbstractClientPlayer player, CallbackInfoReturnable<ResourceLocation> cir) {
        if (ScattererVoxelClientFx.usesRealSkin(player)) cir.setReturnValue(player.getSkin().texture());
    }
}
