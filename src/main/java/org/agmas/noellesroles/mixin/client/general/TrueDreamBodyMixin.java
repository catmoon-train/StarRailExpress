package org.agmas.noellesroles.mixin.client.general;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.LevelRenderer;
import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 只放行世界里的睡眠本体，不把第一人称相机全局标为第三人称。 */
@Mixin(LevelRenderer.class)
public abstract class TrueDreamBodyMixin {
    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;isDetached()Z"))
    private boolean noellesroles$showDreamBody(boolean detached) {
        return detached || TrueDreamClient.shouldRenderSleepingBody();
    }
}
