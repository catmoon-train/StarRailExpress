package org.agmas.noellesroles.mixin.client.breach;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.agmas.noellesroles.game.modes.breach.client.BreachClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 爆破由战况页接管原版玩家列表键，局内不再绘制原版 Tab 列表。 */
@Mixin(Gui.class)
abstract class BreachTabListMixin {
    @Inject(method = "renderTabList", at = @At("HEAD"), cancellable = true)
    private void breach$hideTabList(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
        if (BreachClient.active()) ci.cancel();
    }
}
