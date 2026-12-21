package org.agmas.noellesroles.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 只改变货斗乘员的模型姿态，位置仍由服务器的乘坐关系同步。 */
@Mixin(LivingEntityRenderer.class)
public abstract class VehicleDeckPoseMixin {
    // 机甲使用封闭驾驶舱，变形过程中乘员不应从外壳穿出。
    @org.spongepowered.asm.mixin.injection.Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void sre$closedCabin(LivingEntity rider, float yaw, float partial, com.mojang.blaze3d.vertex.PoseStack pose,
                                 net.minecraft.client.renderer.MultiBufferSource buffers, int light,
                                 org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (rider.getVehicle() instanceof VehicleEntity car && car.mech() != null) ci.cancel();
    }

    @ModifyExpressionValue(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isPassenger()Z", ordinal = 0))
    private boolean sre$deckStanding(boolean sitting, LivingEntity rider) {
        return sitting && !(rider.getVehicle() instanceof VehicleEntity car && car.onDeck(rider));
    }
}
