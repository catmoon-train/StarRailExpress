package org.agmas.noellesroles.mixin.client.scatterer;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.fx.ScattererVoxelClientFx;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(EntityRenderDispatcher.class)
public abstract class ScattererEntityRenderMixin {
    @WrapMethod(method = "render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    private void scatterer$render(Entity entity, double x, double y, double z, float yaw, float partialTick,
                                  PoseStack poses, MultiBufferSource buffers, int light, Operation<Void> original) {
        Vec3 shift = ScattererVoxelClientFx.smoothRenderOffset(entity, partialTick);
        double rx = x + shift.x, ry = y + shift.y, rz = z + shift.z;
        if (ScattererVoxelClientFx.replace(entity, rx, ry, rz, partialTick, poses, buffers, light)) return;
        original.call(entity, rx, ry, rz, yaw, partialTick, poses, buffers, light);
    }
}
