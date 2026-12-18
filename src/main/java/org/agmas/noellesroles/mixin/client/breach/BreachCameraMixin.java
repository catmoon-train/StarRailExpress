package org.agmas.noellesroles.mixin.client.breach;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import org.agmas.noellesroles.game.modes.breach.client.BreachClient;
import org.agmas.noellesroles.game.modes.breach.client.BreachFeedback;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 只作用于当帧视图矩阵，不修改相机实体或玩家朝向。 */
@Mixin(GameRenderer.class)
public abstract class BreachCameraMixin {
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void breach$steadyView(PoseStack pose, float partial, CallbackInfo ci) {
        if (BreachClient.active()) ci.cancel();
    }

    @Inject(method = "bobHurt", at = @At("HEAD"))
    private void breach$shake(PoseStack pose, float partial, CallbackInfo ci) {
        if (BreachClient.active()) BreachFeedback.shake(pose, partial);
    }
}
