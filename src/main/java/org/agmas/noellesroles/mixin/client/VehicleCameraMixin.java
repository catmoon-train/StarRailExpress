package org.agmas.noellesroles.mixin.client;

import net.minecraft.client.Camera;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.vehicle.TankControl;
import org.agmas.noellesroles.vehicle.client.TankSight;

/** 以乘员到车身远端的距离为基准，交给原版射线缩短受墙体遮挡的第三人称镜头。 */
@Mixin(Camera.class)
public abstract class VehicleCameraMixin {
    @Shadow protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "setup", at = @At("RETURN"))
    private void sre$periscope(BlockGetter world, Entity viewer, boolean third, boolean reverse, float partial, CallbackInfo ci) {
        if (third || !(viewer.getVehicle() instanceof VehicleEntity car) || !car.gunner(viewer)) return;
        Vec3 eye = viewer.getEyePosition(partial);
        Vec3 mount = car.getPosition(partial).add(TankControl.RING.yRot(-car.getYRot() * net.minecraft.util.Mth.DEG_TO_RAD));
        Vec3 target = mount.add(0, 1.23, 0);
        if (TankSight.zoomed()) target = TankControl.pivot(car).add(car.getPosition(partial).subtract(car.position()))
                .add(TankControl.direction(car).scale(1.12)).add(0, .32, 0);
        HitResult obstruction = world.clip(new ClipContext(eye, target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer));
        if (obstruction.getType() != HitResult.Type.MISS) target = obstruction.getLocation().add(eye.subtract(target).normalize().scale(.1));
        setPosition(target.x, target.y, target.z);
    }

    @ModifyArg(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"), index = 0)
    private float sre$chaseDistance(float vanilla) {
        var viewer = ((Camera) (Object) this).getEntity();
        if (viewer == null || !(viewer.getVehicle() instanceof VehicleEntity car)) return vanilla;
        int seat = car.seat(viewer);
        if (seat < 0) return vanilla;
        if (car.mech() != null) return 9.2f - car.mech().fold() * 2.45f;
        double radius = car.model().flying() ? 5.25 : car.model().length * .5;
        double z = car.onDeck(viewer) ? car.local(viewer.position()).z : car.model().seat(seat).z;
        if (car.seatBody(seat) != car) z = 0;
        return Math.max(vanilla, (float) (radius + Math.abs(z) + 3.2));
    }
}
