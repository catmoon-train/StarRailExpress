package org.agmas.noellesroles.mixin.client.dragon;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.client.dragon.DragonRenderer;
import org.agmas.noellesroles.game.dragon.DragonData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 在分发器入口替换整个人形，黑烟期间也不留下人形阴影或着火层。 */
@Mixin(EntityRenderDispatcher.class)
public abstract class DragonRenderMixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void dragon$render(Entity entity, double x, double y, double z, float yaw, float partial,
                               PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer player
                && DragonRenderer.replace(player, x, y, z, partial, poses, buffers, light)) ci.cancel();
    }

    /** 人形包围盒离开画面时，翼尖和长尾可能还在视野内。保留原版距离限制。 */
    @Inject(method = "shouldRender", at = @At("RETURN"), cancellable = true)
    private void dragon$wings(Entity entity, Frustum frustum, double x, double y, double z,
                              CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && entity instanceof AbstractClientPlayer player
                && DragonData.isDragon(player) && DragonData.isFlying(player) && !DragonData.isSmoke(player)
                && player.shouldRender(x, y, z) && frustum.isVisible(player.getBoundingBox().inflate(5.5))) {
            cir.setReturnValue(true);
        }
    }
}
