package org.agmas.noellesroles.mixin.client;

import net.minecraft.client.Camera;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** 以乘员到车身远端的距离为基准，交给原版射线缩短受墙体遮挡的第三人称镜头。 */
@Mixin(Camera.class)
public abstract class VehicleCameraMixin {
    @ModifyArg(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"), index = 0)
    private float sre$chaseDistance(float vanilla) {
        var viewer = ((Camera) (Object) this).getEntity();
        if (viewer == null || !(viewer.getVehicle() instanceof VehicleEntity car)) return vanilla;
        int seat = car.seat(viewer);
        if (seat < 0) return vanilla;
        double radius = car.model().flying() ? 5.25 : car.model().length * .5;
        return Math.max(vanilla, (float) (radius + Math.abs(car.model().seat(seat).z) + 3.2));
    }
}
