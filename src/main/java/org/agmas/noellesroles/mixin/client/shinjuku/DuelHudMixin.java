package org.agmas.noellesroles.mixin.client.shinjuku;

import net.minecraft.client.gui.Gui;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class DuelHudMixin {
    @Inject(method = "renderHotbarAndDecorations", at = @At("HEAD"), cancellable = true)
    private void shinjuku$replace(CallbackInfo ci) {
        if (ShinjukuClient.state() != null) ci.cancel();
    }
}
