package org.agmas.noellesroles.mixin.client.general;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class TrueDreamCameraMixin {
    @Shadow
    private boolean detached;

    @Shadow
    public abstract float getYRot();

    @Shadow
    public abstract float getXRot();

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    public abstract void setPosition(Vec3 vec3);

    @Inject(method = "setup", at = @At("RETURN"))
    private void noellesroles$applyDreamCamera(BlockGetter area, Entity focusedEntity, boolean thirdPerson,
                                               boolean inverseView, float tickDelta, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || focusedEntity != mc.player) {
            return;
        }
        if (TrueDreamClient.isDrowsy()) {
            float pitchOffset = TrueDreamClient.getDrowsyPitchOffset(tickDelta);
            setRotation(getYRot(), Mth.clamp(getXRot() + pitchOffset, -89.0F, 89.0F));
            return;
        }
        if (TrueDreamClient.isImmersed()) {
            setPosition(TrueDreamClient.getCameraPos(tickDelta));
            setRotation(TrueDreamClient.getCameraYaw(tickDelta), TrueDreamClient.getCameraPitch(tickDelta));
            if (TrueDreamClient.shouldRenderSleepingBody()) {
                this.detached = true;
            }
            return;
        }
        float wakePitch = TrueDreamClient.getWakeBreathPitchOffset(tickDelta);
        if (Math.abs(wakePitch) > 0.01F) {
            setRotation(getYRot(), Mth.clamp(getXRot() + wakePitch, -89.0F, 89.0F));
        }
    }
}
