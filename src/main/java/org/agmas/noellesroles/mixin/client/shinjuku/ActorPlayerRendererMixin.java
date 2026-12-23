package org.agmas.noellesroles.mixin.client.shinjuku;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuActors;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 锁定期间整体替换玩家，不叠加原皮肤、披风、装备层和手持物。 */
@Mixin(value = PlayerRenderer.class, priority = 1900)
public abstract class ActorPlayerRendererMixin {
    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void shinjuku$body(AbstractClientPlayer player, float yaw, float partial, PoseStack poses,
                               MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (ShinjukuActors.body(player, partial, poses, buffers, light)) ci.cancel();
    }
}
