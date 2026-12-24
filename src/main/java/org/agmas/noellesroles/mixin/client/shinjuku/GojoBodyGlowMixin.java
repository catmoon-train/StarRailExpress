package org.agmas.noellesroles.mixin.client.shinjuku;

import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 仅对服务端给出的真实遗体启用六眼描边，其他遗体沿用已有透视规则。 */
@Mixin(Entity.class)
abstract class GojoBodyGlowMixin {
    @Inject(method = "isCurrentlyGlowing", at = @At("HEAD"), cancellable = true)
    private void shinjuku$glow(CallbackInfoReturnable<Boolean> cir) {
        if ((Object)this instanceof PlayerBodyEntity body && body.level().isClientSide
                && ShinjukuClient.highlightsBody(body.getId())) cir.setReturnValue(true);
    }

    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void shinjuku$color(CallbackInfoReturnable<Integer> cir) {
        if ((Object)this instanceof PlayerBodyEntity body && body.level().isClientSide
                && ShinjukuClient.highlightsBody(body.getId())) cir.setReturnValue(0x46ddff);
    }
}
