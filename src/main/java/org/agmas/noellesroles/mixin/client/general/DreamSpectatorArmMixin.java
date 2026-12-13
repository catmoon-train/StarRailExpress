package org.agmas.noellesroles.mixin.client.general;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.ItemInHandRenderer;
import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 旁观者在世界中仍不可见，仅在永久梦境的第一人称手部通道中显示手臂。 */
@Mixin(ItemInHandRenderer.class)
public abstract class DreamSpectatorArmMixin {
    @ModifyExpressionValue(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;isInvisible()Z"))
    private boolean noellesroles$showDreamArm(boolean invisible) {
        return invisible && !TrueDreamClient.isPermanentDream();
    }
}
