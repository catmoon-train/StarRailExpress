package org.agmas.noellesroles.mixin.client.biohazard;

import io.wifi.starrailexpress.client.render.hud.stamina.utils.HotbarCooldownRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HotbarCooldownRenderer.class)
public abstract class BioGunCooldownSoundMixin {
    @Shadow(remap = false)
    private static boolean playedCooldownSound;

    @Shadow(remap = false)
    private static ItemStack lastMainHandStack;

    @Inject(method = "renderMainHandCooldown", at = @At("HEAD"), remap = false)
    private static void bio$suppressGunCooldownEndSound(GuiGraphics context, LocalPlayer player, float delta, CallbackInfo ci) {
        if ((player != null && player.getMainHandItem().getItem() instanceof BioGunItem)
                || lastMainHandStack.getItem() instanceof BioGunItem) {
            playedCooldownSound = true;
        }
    }
}
