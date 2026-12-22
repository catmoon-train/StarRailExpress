package org.agmas.noellesroles.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.agmas.noellesroles.vehicle.client.TankSight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class TankScopeMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void sre$updatePerspective(CallbackInfo ci) {
        org.agmas.noellesroles.vehicle.client.VehicleClient.updatePerspective(Minecraft.getInstance());
    }

    @WrapMethod(method = "getFov")
    private double sre$tankOptics(Camera camera, float partial, boolean world, Operation<Double> original) {
        double fov = original.call(camera, partial, world);
        if (!world || camera.getEntity() != Minecraft.getInstance().player) return fov;
        if (TankSight.zoomed()) return TankSight.scopedFov(fov);
        return org.agmas.noellesroles.vehicle.client.MechClient.fov(fov, partial);
    }

    @Inject(method = {"renderItemInHand", "bobView"}, at = @At("HEAD"), cancellable = true)
    private void sre$steadySight(CallbackInfo ci) {
        if (TankSight.zoomed() || org.agmas.noellesroles.vehicle.client.MechClient.controlled() != null) ci.cancel();
    }
}
