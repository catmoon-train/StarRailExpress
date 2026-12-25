package org.agmas.noellesroles.mixin.client.motion;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.agmas.noellesroles.client.motion.PlayerMotion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(LivingEntityRenderer.class)
public abstract class MotionLivingMixin {
    @Shadow public abstract EntityModel<?> getModel();

    @WrapMethod(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    private void motion$bind(LivingEntity entity, float yaw, float partial, PoseStack stack,
                             MultiBufferSource buffers, int light, Operation<Void> original) {
        var previous = PlayerMotion.begin(getModel(), entity, partial);
        float lift = entity.isPassenger() || entity.isSwimming() ? 0 : PlayerMotion.lift();
        if (lift != 0) stack.pushPose();
        try {
            if (lift != 0) stack.translate(0, lift * entity.getScale(), 0);
            original.call(entity, yaw, partial, stack, buffers, light);
        } finally {
            PlayerMotion.restore(previous);
            if (lift != 0) stack.popPose();
        }
    }
}
