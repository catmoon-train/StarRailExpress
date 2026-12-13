package org.agmas.noellesroles.mixin.client.scatterer;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.fx.ScattererControls;
import org.agmas.noellesroles.client.fx.ScattererVoxelClientFx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 散相第三人称防穿模法线偏移，以及受害者被夺身时的帧率级视角呼吸摇曳。 */
@Mixin(Camera.class)
public abstract class ScattererCameraMixin {
    @Shadow private boolean detached;
    @Shadow public abstract float getYRot();
    @Shadow public abstract float getXRot();
    @Shadow public abstract Vec3 getPosition();
    @Shadow protected abstract void setRotation(float yRot, float xRot);
    @Shadow protected abstract void setPosition(double x, double y, double z);
    @Shadow private float getMaxZoom(float distance) { throw new AssertionError(); }
    @Shadow protected abstract void move(float forward, float up, float sideways);

    @Inject(method = "setup", at = @At("RETURN"))
    private void scatterer$easeCamera(BlockGetter level, Entity entity, boolean thirdPerson, boolean reversed,
                                      float partial, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        if (entity == mc.player && mc.level != null) {
            float possess = ScattererVoxelClientFx.possessionProgress(partial);
            if (possess >= 0F) {
                double t = mc.level.getGameTime() + partial;
                float intensity = ScattererVoxelClientFx.smooth(possess / 0.25F);
                float swayYaw = (float) Math.sin(t * 0.34) * (10F + 26F * possess) * intensity;
                float swayPitch = (float) Math.cos(t * 0.31) * (6F + 14F * possess) * intensity;
                setRotation(getYRot() + swayYaw, Mth.clamp(getXRot() + swayPitch, -85F, 85F));
            }
        }
        if (entity == mc.player && ScattererControls.isSmoothingActive()) {
            Vec3 visualShift = ScattererControls.sampleRenderShift(partial);
            if (visualShift.lengthSqr() > 1e-9) {
                Vec3 base = getPosition().add(visualShift);
                setPosition(base.x, base.y, base.z);
            }
        }
        if (thirdPerson || detached) return;
        float distance = ScattererVoxelClientFx.cameraDistance(entity, partial);
        if (distance <= .001F) return;

        Vec3 normOffset = ScattererVoxelClientFx.cameraNormalOffset(partial);
        Vec3 base = getPosition().add(normOffset);
        setPosition(base.x, base.y, base.z);

        float zoom = getMaxZoom(distance);
        move(-zoom, 0, 0);
        // 仅本帧允许第三人称绘制玩家；下一帧由 Camera.setup 恢复原版值。
        detached = zoom > .1F;
    }
}
