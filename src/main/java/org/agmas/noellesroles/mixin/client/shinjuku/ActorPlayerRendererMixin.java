package org.agmas.noellesroles.mixin.client.shinjuku;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuActors;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 在选择玩家渲染器之前接管决斗演员，避免换肤、披风、装备和手持物叠画。 */
@Mixin(value = EntityRenderDispatcher.class, priority = 1900)
public abstract class ActorPlayerRendererMixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void shinjuku$body(Entity entity, double x, double y, double z, float yaw, float partial,
                               PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer player
                && ShinjukuActors.body(player, x, y, z, partial, poses, buffers, light)) ci.cancel();
    }

    /** 仅可继承的真实遗体跳过普通遗体的 36 格距离裁剪；仍需已跟踪且在视野中。 */
    @Inject(method = "shouldRender", at = @At("RETURN"), cancellable = true)
    private void shinjuku$guidedBody(Entity entity, Frustum frustum, double x, double y, double z,
                                     CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && entity instanceof PlayerBodyEntity body
                && ShinjukuClient.highlightsBody(body.getId()) && frustum.isVisible(body.getBoundingBoxForCulling())) {
            cir.setReturnValue(true);
        }
    }
}
