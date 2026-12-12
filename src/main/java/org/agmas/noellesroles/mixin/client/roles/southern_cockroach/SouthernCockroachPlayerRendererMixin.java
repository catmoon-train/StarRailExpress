package org.agmas.noellesroles.mixin.client.roles.southern_cockroach;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.agmas.noellesroles.client.SouthernCockroachRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 替换被标记玩家的人形渲染，旁观者均依据服务端同步的标记绘制蟑螂模型。 */
@Mixin(value = PlayerRenderer.class, priority = 1900)
public abstract class SouthernCockroachPlayerRendererMixin {
    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void southernCockroach$replace(AbstractClientPlayer player, float yaw, float partial,
                                           PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (SouthernCockroachRenderer.replace(player, yaw, partial, poses, buffers, light)) ci.cancel();
    }
}
