package io.wifi.starrailexpress.mixin.client;

import io.wifi.starrailexpress.client.DeathCinematicClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 死亡演出镜头接管：
 * 心脏骤停定格阶段锁定死亡瞬间视角；聚焦尸体阶段平滑切至尸体上方并推进放大。
 */
@Mixin(value = Camera.class, priority = 2000)
public abstract class DeathCinematicCameraMixin {

    @Shadow
    public abstract void setPosition(Vec3 vec3);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "setup", at = @At(value = "INVOKE",
            shift = At.Shift.BEFORE,
            target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"),
            cancellable = true)
    private void sre$deathCinematicCamera(BlockGetter blockGetter, Entity entity, boolean detached,
            boolean thirdPersonReverse, float partialTick, CallbackInfo ci) {
        if (!DeathCinematicClient.isCameraLocked()) {
            return;
        }
        var pose = DeathCinematicClient.computeCamera();
        setRotation(pose.yaw(), pose.pitch());
        setPosition(pose.pos());
        ci.cancel();
    }
}
