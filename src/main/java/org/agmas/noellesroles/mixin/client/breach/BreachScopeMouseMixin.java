package org.agmas.noellesroles.mixin.client.breach;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.agmas.noellesroles.game.modes.breach.client.BreachClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 对原版换算后的转向量缩放，不改玩家全局灵敏度、反转鼠标或其他玩法。 */
@Mixin(MouseHandler.class)
abstract class BreachScopeMouseMixin {
    @WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void breach$scopeLook(LocalPlayer player, double yaw, double pitch, Operation<Void> original) {
        double factor = 1;
        if (org.agmas.noellesroles.vehicle.client.TankSight.zoomed()) factor = .42;
        else if (BreachClient.active() && !player.isSpectator() && Minecraft.getInstance().getCameraEntity() == player
                && player.getMainHandItem().getItem() instanceof org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem gun) {
            var kind = org.agmas.noellesroles.game.modes.breach.Arsenal.kindOf(gun.spec());
            factor = org.agmas.noellesroles.game.modes.breach.BreachOptics.look(
                    org.agmas.noellesroles.game.modes.biohazard.client.BioGunClientAnimState.localAdsProgress(), kind.zoom);
        }
        original.call(player, yaw*factor, pitch*factor);
    }
}
