package org.agmas.noellesroles.mixin.client.dragon;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.agmas.noellesroles.game.dragon.DragonData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 只隐藏恶龙自己的第一人称手臂和物品，乘客正常操作。 */
@Mixin(ItemInHandRenderer.class)
public abstract class DragonHandMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void dragon$hands(float partial, PoseStack poses, MultiBufferSource.BufferSource buffers,
                              LocalPlayer player, int light, CallbackInfo ci) {
        if (DragonData.isSmoke(player) || (DragonData.isDragon(player) && DragonData.isFlying(player))) ci.cancel();
    }
}
