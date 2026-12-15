package org.agmas.noellesroles.mixin.client.breach;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import org.agmas.noellesroles.game.modes.breach.client.BreachClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Inventory.class)
abstract class BreachScrollMixin {
    @Inject(method = "swapPaint", at = @At("HEAD"), cancellable = true)
    private void breach$scroll(double direction, CallbackInfo ci) {
        var p = Minecraft.getInstance().player;
        if (!BreachClient.active() || p == null || p.isSpectator() || p.getInventory() != (Object)this || direction == 0) return;
        var inv = p.getInventory();
        int step = direction > 0 ? -1 : 1;
        for (int n = 1; n <= 9; n++) {
            int slot = Math.floorMod(inv.selected + step * n, 9);
            if (slot < 3 && !inv.getItem(slot).isEmpty()) {
                inv.selected = slot;
                break;
            }
        }
        ci.cancel();
    }
}
