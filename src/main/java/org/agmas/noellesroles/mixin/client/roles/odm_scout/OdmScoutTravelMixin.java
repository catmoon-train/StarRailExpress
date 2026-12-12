package org.agmas.noellesroles.mixin.client.roles.odm_scout;

import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.role.vigilante.OdmScoutPhysics;
import org.agmas.noellesroles.role.vigilante.OdmScoutRole;
import org.agmas.noellesroles.role_data.vigilante.OdmScoutRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 客户端立体机动零延迟物理驱动：挂索摆荡接管牵引与切向转向，小型模式空中保留灵活气动微操。
 */
@Mixin(LivingEntity.class)
public class OdmScoutTravelMixin {

    @ModifyVariable(method = "travel", at = @At("HEAD"), argsOnly = true)
    private Vec3 odmScout$travel(Vec3 input) {
        LivingEntity self = (LivingEntity) (Object) this;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || self != client.player) {
            return input;
        }
        if (!(self instanceof Player player) || player.level() == null || !player.level().isClientSide()) {
            return input;
        }
        if (!OdmScoutRole.isOdmScout(player)) {
            return input;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, player);
        if (data == null || !data.miniMode || data.transformTicks > 0) {
            return input;
        }

        float rightInput = (float) -input.x;
        float forwardInput = (float) input.z;

        if (data.grappling && data.gas > 0.0F) {
            if (client.options.keyShift.isDown()) {
                player.setNoGravity(false);
                player.resetFallDistance();
                return input;
            }
            boolean boostHold = client.options.keyJump.isDown();
            player.setNoGravity(true);
            player.resetFallDistance();
            Vec3 next = OdmScoutPhysics.computeAgileSwingVelocity(
                    player.getDeltaMovement(),
                    player.getBoundingBox().getCenter(),
                    data.getAnchorCenter(),
                    player.getViewVector(1.0F),
                    rightInput,
                    forwardInput,
                    boostHold);
            player.setDeltaMovement(next);
            return Vec3.ZERO;
        }

        if (!player.onGround() && !player.isInWater()) {
            player.resetFallDistance();
            Vec3 airVel = OdmScoutPhysics.computeAirControlVelocity(
                    player.getDeltaMovement(),
                    player.getViewVector(1.0F),
                    rightInput,
                    forwardInput);
            player.setDeltaMovement(airVel);
        }
        return input;
    }
}
