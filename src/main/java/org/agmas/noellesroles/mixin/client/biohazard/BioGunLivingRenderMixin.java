package org.agmas.noellesroles.mixin.client.biohazard;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.agmas.noellesroles.game.modes.biohazard.client.BioGunThirdPersonPose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(LivingEntityRenderer.class)
public abstract class BioGunLivingRenderMixin {
    @Shadow public abstract EntityModel<?> getModel();

    @WrapMethod(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    private void bio$renderWithPose(LivingEntity entity, float yaw, float tickDelta, PoseStack poses,
                                    MultiBufferSource buffers, int light, Operation<Void> original) {
        BioGunThirdPersonPose previous = BioGunThirdPersonPose.begin(getModel(), entity);
        try {
            original.call(entity, yaw, tickDelta, poses, buffers, light);
        } finally {
            BioGunThirdPersonPose.restore(previous);
        }
    }
}
