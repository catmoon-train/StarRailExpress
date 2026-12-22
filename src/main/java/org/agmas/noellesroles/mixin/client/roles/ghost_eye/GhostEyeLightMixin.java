package org.agmas.noellesroles.mixin.client.roles.ghost_eye;

import net.minecraft.client.renderer.LightTexture;
import org.agmas.noellesroles.client.hud.roles.GhostEyeHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** 只染当前客户端的光照贴图，不改变方块亮度。保留原有明暗层次和黑暗效果。 */
@Mixin(LightTexture.class)
public abstract class GhostEyeLightMixin {
    @ModifyArg(method = "updateLightTexture", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/NativeImage;setPixelRGBA(III)V"), index = 2)
    private int noellesroles$crimsonLight(int abgr) {
        if (!GhostEyeHud.inDomain()) return abgr;
        int red = Math.min(255, (abgr & 255) + 32);
        int green = (abgr >> 8 & 255) * 2 / 5;
        int blue = (abgr >> 16 & 255) / 3;
        return (abgr & 0xFF000000) | blue << 16 | green << 8 | red;
    }
}
