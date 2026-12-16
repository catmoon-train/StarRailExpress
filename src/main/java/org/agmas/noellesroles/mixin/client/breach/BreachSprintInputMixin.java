package org.agmas.noellesroles.mixin.client.breach;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.player.LocalPlayer;
import org.agmas.noellesroles.game.modes.biohazard.client.BioGunClientAnimState;
import org.agmas.noellesroles.game.modes.breach.BreachSprint;
import org.agmas.noellesroles.game.modes.breach.client.BreachClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 在原版读取疾跑键或双击前进前拦住起跑，避免一直按键时反复开关移速属性。 */
@Mixin(LocalPlayer.class)
abstract class BreachSprintInputMixin {
    @ModifyReturnValue(method = "canStartSprinting", at = @At("RETURN"))
    private boolean breach$canStartSprinting(boolean allowed) {
        LocalPlayer player = (LocalPlayer)(Object)this;
        if (!allowed || !BreachClient.active() || player.isSpectator()) return allowed;
        return !BioGunClientAnimState.isLocalAdsHeld() && !BreachSprint.of(player).blocked(player.tickCount);
    }
}
