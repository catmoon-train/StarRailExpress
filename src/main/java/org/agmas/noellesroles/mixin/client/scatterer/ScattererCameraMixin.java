package org.agmas.noellesroles.mixin.client.scatterer;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.agmas.noellesroles.client.fx.ScattererVoxelClientFx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 不写入 Options，原本已在第三人称的玩家也保留镜头方向与距离。 */
@Mixin(Camera.class)
public abstract class ScattererCameraMixin {
    @Shadow private boolean detached;
    @Shadow private float getMaxZoom(float distance) { throw new AssertionError(); }
    @Shadow protected abstract void move(float forward, float up, float sideways);

    @Inject(method = "setup", at = @At("RETURN"))
    private void scatterer$easeCamera(BlockGetter level, Entity entity, boolean thirdPerson, boolean reversed,
                                      float partial, CallbackInfo ci) {
        if (thirdPerson || detached) return;
        float distance = ScattererVoxelClientFx.cameraDistance(entity, partial);
        if (distance <= .001F) return;
        float zoom = getMaxZoom(distance);
        move(-zoom, 0, 0);
        detached = zoom > .1F;
    }
}
