package org.agmas.noellesroles.mixin.client.roles.reindeer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.agmas.noellesroles.game.christmas.ReindeerRenderer;
import org.agmas.noellesroles.game.christmas.role.ReindeerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PlayerRenderer.class, priority = 1900)
public abstract class ReindeerPlayerRendererMixin {
    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void reindeer$renderDash(AbstractClientPlayer player, float yaw, float partial, PoseStack poses,
                                     MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (!ReindeerData.isDashing(player) || player.isInvisible()) return;
        ReindeerRenderer.render(player, partial, poses, buffers, light);
        ci.cancel();
    }
}
