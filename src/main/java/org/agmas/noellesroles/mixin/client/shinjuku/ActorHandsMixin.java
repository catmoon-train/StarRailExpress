package org.agmas.noellesroles.mixin.client.shinjuku;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuActors;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在原版选择单手之前接管双手；取消后仍需完成原方法末尾的批次提交。 */
@Mixin(value = ItemInHandRenderer.class, priority = 1900)
public abstract class ActorHandsMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void shinjuku$hands(float partial, PoseStack poses, MultiBufferSource.BufferSource buffers,
                                LocalPlayer player, int light, CallbackInfo ci) {
        if (ShinjukuActors.hands(player, partial, poses, buffers, light)) {
            buffers.endBatch();
            ci.cancel();
        }
    }
}
