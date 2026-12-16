package org.agmas.noellesroles.mixin.client.biohazard;

import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.agmas.noellesroles.game.modes.biohazard.client.BioGunClientAnimState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public class BioGunCameraRecoilMixin {
    @Inject(method = "setup", at = @At("RETURN"))
    private void bio$applyGunCameraRecoil(
            BlockGetter area,
            Entity focusedEntity,
            boolean thirdPerson,
            boolean inverseView,
            float tickDelta,
            CallbackInfo ci) {
        if (AdvancedCameraDirector.shouldOverride()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) {
            return;
        }
        if (org.agmas.noellesroles.game.modes.breach.client.BreachClient.active()) {
            var off = org.agmas.noellesroles.game.modes.breach.client.BreachRecoil.camera();
            if (off.pitch() != 0 || off.yaw() != 0) {
                Camera camera = (Camera) (Object) this;
                camera.setRotation(camera.getYRot() + off.yaw(), Math.clamp(camera.getXRot() + off.pitch(), -90f, 90f));
            }
            return;
        }
        float[] off = BioGunClientAnimState.sampleCameraOffsets();
        if (off[0] == 0.0F && off[1] == 0.0F) {
            return;
        }
        Camera camera = (Camera) (Object) this;
        camera.setRotation(camera.getYRot() + off[1], camera.getXRot() + off[0]);
    }
}
