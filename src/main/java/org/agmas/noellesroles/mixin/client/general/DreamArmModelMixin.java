package org.agmas.noellesroles.mixin.client.general;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** renderHand 会重新设置模型可见性，不能让旁观分支只保留头部。 */
@Mixin(PlayerRenderer.class)
public abstract class DreamArmModelMixin {
    @ModifyExpressionValue(method = "setModelProperties", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;isSpectator()Z"))
    private boolean noellesroles$visibleDreamArms(boolean spectator, @Local(argsOnly = true) AbstractClientPlayer player) {
        return spectator && !(TrueDreamClient.isPermanentDream() && player == Minecraft.getInstance().player);
    }
}
