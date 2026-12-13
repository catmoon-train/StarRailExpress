package org.agmas.noellesroles.mixin.roles.odm_scout;

import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.role.vigilante.OdmScoutRole;
import org.agmas.noellesroles.role_data.vigilante.OdmScoutRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class OdmScoutTakeoffMixin {
    // 跳跃未被其他规则取消、且原版确实要施加起跳速度时才扣费。
    @Inject(method = "jumpFromGround", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setDeltaMovement(DDD)V"), cancellable = true)
    private void noellesroles$payForOdmTakeoff(CallbackInfo ci) {
        if (!((Object) this instanceof Player player) || !(player instanceof ServerPlayer || player.isLocalPlayer())
                || !player.onGround() || player.isInWater() || !OdmScoutRole.canUseOdmGear(player)
                || !OdmScoutRole.isTinyOdmActive(player)) return;
        var data = RoleData.getNullable(OdmScoutRoleData.class, player);
        if (data != null && !data.grappling && !data.tryGroundTakeoff(player)) ci.cancel();
    }
}
