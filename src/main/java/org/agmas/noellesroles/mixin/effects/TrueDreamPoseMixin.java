package org.agmas.noellesroles.mixin.effects;

import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.content.effects.TrueDreamManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public class TrueDreamPoseMixin {

    @Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
    private void noellesroles$trueDreamLiePose(CallbackInfo ci) {
        Player player = (Player) (Object) this;
        if (TrueDreamManager.isLying(player)) {
            player.setPose(Pose.SLEEPING);
            ci.cancel();
        }
    }
}
