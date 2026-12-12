package org.agmas.noellesroles.mixin.client.roles.odm_scout;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.role.vigilante.OdmScoutPhysics;
import org.agmas.noellesroles.role.vigilante.OdmScoutRole;
import org.agmas.noellesroles.role_data.vigilante.OdmScoutRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 微型调查兵第三人称身体动态：挂索高速前倾俯冲、回旋刃舞 360° 旋风斩与开关旋转过渡。 */
@Mixin(LivingEntityRenderer.class)
public class OdmScoutBodyAnimMixin {

    @Inject(
            method = "setupRotations(Lnet/minecraft/world/entity/LivingEntity;"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At("TAIL")
    )
    private void odmScout$applyBodyMotion(LivingEntity entity, PoseStack pose, float bob, float bodyYaw,
            float partial, float scale, CallbackInfo ci) {
        if (!(entity instanceof AbstractClientPlayer player) || !OdmScoutRole.isOdmScout(player)) {
            return;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, player);
        if (data == null) {
            return;
        }

        double pivotY = Math.max(0.16D, entity.getBbHeight() * 0.5D);
        if (data.bladeDanceTicks > 0) {
            float progress = Mth.clamp((12.0F - data.bladeDanceTicks + partial) / 12.0F, 0.0F, 1.0F);
            pose.translate(0.0D, pivotY, 0.0D);
            pose.mulPose(Axis.YP.rotationDegrees(progress * 720.0F));
            pose.mulPose(Axis.XP.rotationDegrees(22.0F * Mth.sin(progress * Mth.PI)));
            pose.translate(0.0D, -pivotY, 0.0D);
            return;
        }

        if (data.transformTicks > 0) {
            float progress = Mth.clamp(
                    (OdmScoutPhysics.TRANSFORM_TICKS - data.transformTicks + partial)
                            / (float) OdmScoutPhysics.TRANSFORM_TICKS,
                    0.0F, 1.0F);
            pose.translate(0.0D, pivotY, 0.0D);
            pose.mulPose(Axis.YP.rotationDegrees(progress * 360.0F));
            pose.translate(0.0D, -pivotY, 0.0D);
            return;
        }

        boolean activeMode = data.miniMode || data.psychoActive || OdmScoutRole.isPsychoActive(player);
        if (!activeMode || !data.grappling) {
            return;
        }

        Vec3 vel = entity.getDeltaMovement();
        double horizSpeed = Math.hypot(vel.x, vel.z);
        if (horizSpeed < 0.08D) {
            return;
        }
        float tilt = (float) Math.min(36.0D, horizSpeed * 32.0D);
        float moveYaw = (float) Math.toDegrees(Math.atan2(-vel.x, vel.z));
        pose.mulPose(Axis.YP.rotationDegrees(bodyYaw - moveYaw));
        pose.translate(0.0D, pivotY, 0.0D);
        pose.mulPose(Axis.XP.rotationDegrees(tilt));
        pose.translate(0.0D, -pivotY, 0.0D);
        pose.mulPose(Axis.YP.rotationDegrees(moveYaw - bodyYaw));
    }
}
