package org.agmas.noellesroles.mixin.client.roles.southern_cockroach;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.agmas.noellesroles.client.SouthernCockroachRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 使用与双手相同的相机空间，仅对附着目标绘制，不取消手持物。 */
@Mixin(ItemInHandRenderer.class)
public abstract class SouthernCockroachFirstPersonMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"))
    private void southernCockroach$drawCostume(float partial, PoseStack poses,
            MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, CallbackInfo ci) {
        SouthernCockroachRenderer.drawFirstPerson(player, poses, buffers, partial, light);
    }
}
