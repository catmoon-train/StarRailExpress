package org.agmas.noellesroles.mixin.client.roles.southern_cockroach;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.client.SouthernCockroachRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 抬高南方大蟑螂第一人称视角，避免小体型下相机贴地穿模。 */
@Mixin(Camera.class)
public abstract class SouthernCockroachCameraMixin {
    @Inject(method = "setup", at = @At("RETURN"))
    private void southernCockroach$liftCamera(net.minecraft.world.level.BlockGetter level,
            Entity entity, boolean detached, boolean mirror, float partialTick, CallbackInfo ci) {
        Camera camera = (Camera) (Object) this;
        var eye = SouthernCockroachRenderer.firstPersonEye(entity, camera.getPosition());
        if (eye != camera.getPosition()) camera.setPosition(eye);
    }
}
