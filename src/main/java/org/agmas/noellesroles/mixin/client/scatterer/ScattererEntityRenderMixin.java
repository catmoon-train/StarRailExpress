package org.agmas.noellesroles.mixin.client.scatterer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.client.fx.ScattererVoxelClientFx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderDispatcher.class)
public abstract class ScattererEntityRenderMixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void scatterer$replace(Entity entity, double x, double y, double z, float yaw, float partialTick,
                                   PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (ScattererVoxelClientFx.replace(entity, x, y, z, partialTick, poses, buffers, light)) ci.cancel();
    }
}
