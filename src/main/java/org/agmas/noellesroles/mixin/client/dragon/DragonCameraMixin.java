package org.agmas.noellesroles.mixin.client.dragon;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.dragon.DragonFlight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** 先将相机移到投矛轴，再由原版沿视线向后避障，近墙时不改变准星方向。 */
@Mixin(Camera.class)
public abstract class DragonCameraMixin {
    @Shadow public abstract Entity getEntity();
    @Shadow public abstract Vec3 getPosition();
    @Shadow public abstract float getXRot();
    @Shadow public abstract float getYRot();
    @Shadow protected abstract void setPosition(Vec3 position);

    @ModifyArg(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"), index = 0)
    private float dragon$shoulder(float distance) {
        if (!(getEntity() instanceof LocalPlayer rider) || rider != Minecraft.getInstance().player
                || !DragonFlight.riding(rider)) return distance;
        setPosition(DragonFlight.aimOrigin(rider, getPosition(), getXRot(), getYRot()));
        return distance * 1.4f;
    }
}
