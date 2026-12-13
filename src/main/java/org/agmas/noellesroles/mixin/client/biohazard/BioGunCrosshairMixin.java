package org.agmas.noellesroles.mixin.client.biohazard;

import io.wifi.starrailexpress.client.gui.CrosshairRenderer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CrosshairRenderer.class)
public abstract class BioGunCrosshairMixin {
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true, remap = false)
    private static void bio$hideSreCrosshairWhenHoldingBioGun(
            Minecraft client, LocalPlayer player, GuiGraphics context, DeltaTracker tickCounter, CallbackInfo ci) {
        if (player != null && !player.isSpectator() && player.getMainHandItem().getItem() instanceof BioGunItem) {
            ci.cancel();
        }
    }
}
