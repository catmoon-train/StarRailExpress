package org.agmas.noellesroles.mixin.roles.ghost_eye;

import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.role_data.vigilante.GhostEyeDomain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 在原版跟踪入口双向隔离，名牌、装备、影子和原版发光都随本体一起消失。 */
@Mixin(ServerPlayer.class)
public abstract class GhostEyeTrackingMixin {
    @Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
    private void noellesroles$separateDomains(ServerPlayer viewer, CallbackInfoReturnable<Boolean> cir) {
        if (GhostEyeDomain.separated(viewer, (ServerPlayer) (Object) this)) cir.setReturnValue(false);
    }
}
