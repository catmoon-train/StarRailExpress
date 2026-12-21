package org.agmas.noellesroles.mixin.dragon;

import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.dragon.DragonData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 原版每刻按旁观状态重写 noPhysics，在实际移动前按服务端同步的骑龙状态恢复穿墙。 */
@Mixin(Player.class)
abstract class DragonPhysicsMixin {
    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;tick()V"))
    private void dragon$phaseDuringFlight(CallbackInfo ci) {
        Player player = (Player) (Object) this;
        if (!player.isSpectator() && DragonData.isFlying(player)) {
            player.noPhysics = true;
            player.setOnGround(false);
            player.fallDistance = 0;
        }
    }
}
