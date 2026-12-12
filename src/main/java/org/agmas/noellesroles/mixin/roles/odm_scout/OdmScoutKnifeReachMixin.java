package org.agmas.noellesroles.mixin.roles.odm_scout;

import io.wifi.starrailexpress.network.original.KnifeStabPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.role.vigilante.OdmScoutPhysics;
import org.agmas.noellesroles.role.vigilante.OdmScoutRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 服务端刀击距离校验放宽：攻击微型调查兵时允许更大的命中距离。 */
@Mixin(KnifeStabPayload.Receiver.class)
public class OdmScoutKnifeReachMixin {

    @Redirect(
            method = "stab",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerPlayer;distanceTo(Lnet/minecraft/world/entity/Entity;)F",
                    remap = true
            ),
            remap = false
    )
    private static float odmScout$expandKnifeReach(ServerPlayer target, Entity attacker) {
        float dist = target.distanceTo(attacker);
        if (attacker instanceof ServerPlayer && OdmScoutRole.isTinyOdmActive(target)
                && dist <= OdmScoutPhysics.KNIFE_VULNERABLE_SERVER_RANGE) {
            return 0.0F;
        }
        return dist;
    }
}
