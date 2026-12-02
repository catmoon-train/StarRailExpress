package org.agmas.noellesroles.mixin.client.rival_blades;

import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladesClientState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 拼刀与终结斩击瞬间触发轻微镜头打击震感，增强战斗反馈。
 */
@Mixin(Camera.class)
public class RivalBladeCameraShakeMixin {

    @Inject(method = "setup", at = @At("RETURN"))
    private void rivalBlades$applyCombatShake(BlockGetter area, Entity focusedEntity,
            boolean thirdPerson, boolean inverseView, float tickDelta, CallbackInfo ci) {
        float amp = RivalBladesClientState.currentShakeAmplitude();
        if (amp <= 0.001F) {
            return;
        }
        float t = (System.currentTimeMillis() % 10000L) * 0.09F;
        float yaw = Mth.sin(t * 2.1F) * amp * 1.4F;
        float pitch = Mth.cos(t * 2.7F) * amp * 1.2F;
        Camera camera = (Camera) (Object) this;
        camera.setRotation(camera.getYRot() + yaw, camera.getXRot() + pitch);
    }
}
