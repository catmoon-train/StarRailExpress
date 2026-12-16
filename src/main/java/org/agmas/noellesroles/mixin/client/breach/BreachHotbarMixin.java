package org.agmas.noellesroles.mixin.client.breach;

import net.minecraft.client.gui.Gui;
import org.agmas.noellesroles.game.modes.breach.client.BreachClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 连同原版选中物品名、列车底栏和旁观快捷栏一起交给爆破界面。 */
@Mixin(Gui.class)
abstract class BreachHotbarMixin {
    @Inject(method = "renderHotbarAndDecorations", at = @At("HEAD"), cancellable = true)
    private void breach$replaceHotbar(CallbackInfo ci) {
        if (BreachClient.active()) ci.cancel();
    }
}
