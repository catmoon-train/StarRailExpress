package org.agmas.noellesroles.mixin.client.biohazard;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.agmas.noellesroles.game.modes.biohazard.client.BioGunThirdPersonPose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ModelPart.class, priority = 900)
public abstract class BioGunModelPartMixin {
    // 只更改当前绘制矩阵，颈部原点不动；头盔复用同一个 head 变换。
    @Inject(method = "translateAndRotate(Lcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("RETURN"))
    private void breach$head(PoseStack poses, CallbackInfo ci) {
        if (BioGunThirdPersonPose.scaleHead((ModelPart)(Object)this)) {
            float sc = org.agmas.noellesroles.game.modes.breach.BreachNet.HEAD_SCALE;
            poses.scale(sc, sc, sc);
        }
    }

    // 身体绘制和 translateToHand 都经过这里；不替换原版矩阵，也不覆盖细臂的临时偏移。
    @Inject(method = "translateAndRotate(Lcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("HEAD"))
    private void bio$alignPart(PoseStack poses, CallbackInfo ci) {
        BioGunThirdPersonPose.align((ModelPart) (Object) this);
    }
}
