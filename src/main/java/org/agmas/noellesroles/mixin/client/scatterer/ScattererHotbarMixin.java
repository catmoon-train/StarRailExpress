package org.agmas.noellesroles.mixin.client.scatterer;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import org.agmas.noellesroles.client.fx.ScattererControls;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 仅在散相或前摇阶段拦截 Shift+滚轮进行零停顿换相，绝不干扰常态潜行切刀。 */
@Mixin(Inventory.class)
public abstract class ScattererHotbarMixin {
    @Inject(method = "swapPaint", at = @At("HEAD"), cancellable = true)
    private void scatterer$cycleFormOnScroll(double direction, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || player.getInventory() != (Object) this || !player.isAlive() || player.isSpectator()) return;
        if (!mc.options.keyShift.isDown()) return;
        var data = ScattererRoleData.get(player);
        if (data == null) return;
        var phase = data.phase();
        if (phase != ScattererRoleData.Phase.SCATTER && phase != ScattererRoleData.Phase.TRANSITION) return;
        ScattererControls.cycleForm(direction);
        ci.cancel();
    }
}
