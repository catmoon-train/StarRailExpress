package org.agmas.noellesroles.mixin.client.scatterer;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.agmas.noellesroles.client.fx.ScattererPossessionPost;
import org.agmas.noellesroles.client.fx.ScattererVoxelClientFx;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GameRenderer.class, priority = 900)
public abstract class ScattererGameRenderMixin {
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void scatterer$hideHands(Camera camera, float partial, Matrix4f projection, CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player != null && camera.getEntity() == player && ScattererVoxelClientFx.hideHands(player, partial)) ci.cancel();
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V"))
    private void scatterer$screen(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
        if (renderLevel) ScattererPossessionPost.render(delta.getGameTimeDeltaPartialTick(false));
    }
}
