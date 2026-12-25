package org.agmas.noellesroles.mixin.client.motion;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.agmas.noellesroles.client.motion.PlayerMotion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ModelPart.class, priority = 850)
public abstract class MotionPartMixin {
    // EMF 会延迟到部件绘制再改姿势。袖子及手持物也经过这里，不能在 setupAnim 中重复加角。
    @Inject(method = "translateAndRotate", at = @At("RETURN"))
    private void motion$afterPart(PoseStack stack, CallbackInfo ci) {
        PlayerMotion.part((ModelPart) (Object) this, stack);
    }
}
