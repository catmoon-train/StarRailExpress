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
    // 在原版自己的 push/pop 内绕车轮接地点压弯；不改变骑乘坐标或其他玩家的动作。
    @org.spongepowered.asm.mixin.injection.Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
    private void sre$lean(LivingEntity rider, float yaw, float partial, com.mojang.blaze3d.vertex.PoseStack pose,
                          net.minecraft.client.renderer.MultiBufferSource buffers, int light,
                          org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (!(rider.getVehicle() instanceof VehicleEntity car) || !car.model().bike()) return;
        double y = car.model().seat(0).y;
        float heading = net.minecraft.util.Mth.rotLerp(partial, car.yRotO, car.getYRot());
        pose.translate(0, car.bounce - y, 0);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-heading));
        pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(car.bank(partial)));
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(heading));
        pose.translate(0, y, 0);
    }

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
