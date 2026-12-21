package org.agmas.noellesroles.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.agmas.noellesroles.vehicle.client.TankSight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
public abstract class TankScopeMixin {
    @ModifyReturnValue(method = "getFov", at = @At("RETURN"))
    private double sre$tankOptics(double fov, Camera camera, float partial, boolean world) {
        return world && camera.getEntity() == Minecraft.getInstance().player && TankSight.zoomed() ? fov * .42 : fov;
    }
}
