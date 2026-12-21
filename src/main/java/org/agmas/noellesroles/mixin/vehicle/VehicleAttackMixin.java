package org.agmas.noellesroles.mixin.vehicle;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.vehicle.VehicleCombat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 左键敲击载具的唯一转发点：优先级高于其它 {@code ServerPlayer#attack} 注入，
 * 保证球棒、双节棍等近战武器对载具的判定先于职业/武器自身的左键分支。
 * 具体规则全部在 {@link VehicleCombat#onPlayerAttack}。
 */
@Mixin(value = ServerPlayer.class, priority = 1500)
public class VehicleAttackMixin {
    @Inject(method = "attack(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void sre$attackVehicle(Entity target, CallbackInfo ci) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (VehicleCombat.onPlayerAttack(player, target, InteractionHand.MAIN_HAND)) {
            ci.cancel();
        }
    }
}
