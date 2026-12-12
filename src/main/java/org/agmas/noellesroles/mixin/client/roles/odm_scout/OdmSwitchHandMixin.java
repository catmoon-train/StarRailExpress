package org.agmas.noellesroles.mixin.client.roles.odm_scout;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.fx.OdmScoutClientFx;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.vigilante.OdmScoutPhysics;
import org.agmas.noellesroles.role.vigilante.OdmScoutRole;
import org.agmas.noellesroles.role_data.vigilante.OdmScoutRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 立体机动开关切换与第一人称双刃握持/斜斩挥击动画。 */
@Mixin(ItemInHandRenderer.class)
public class OdmSwitchHandMixin {

    @Inject(
            method = "renderArmWithItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
            )
    )
    private void odmScout$animateSwitch(AbstractClientPlayer player, float partialTicks, float pitch,
            InteractionHand hand, float swingProgress, ItemStack stack, float equippedProgress,
            PoseStack poseStack, MultiBufferSource buffer, int light, CallbackInfo ci) {
        if (stack.is(ModItems.ODM_BLADES)) {
            animateFirstPersonBlades(player, hand, swingProgress, poseStack);
            return;
        }
        if (!stack.is(ModItems.ODM_SWITCH)) {
            return;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, player);
        if (data == null || data.transformTicks <= 0) {
            return;
        }
        float rawProgress = (OdmScoutPhysics.TRANSFORM_TICKS - data.transformTicks + partialTicks)
                / (float) OdmScoutPhysics.TRANSFORM_TICKS;
        float progress = Mth.clamp(rawProgress, 0.0F, 1.0F);
        float press = Mth.sin(progress * Mth.PI);
        float snap = progress > 0.32F && progress < 0.68F
                ? Mth.sin((progress - 0.32F) * 28.0F) * 0.035F
                : 0.0F;
        int side = hand == InteractionHand.MAIN_HAND
                ? (player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1)
                : (player.getMainArm() == HumanoidArm.RIGHT ? -1 : 1);

        poseStack.translate(-side * 0.16F * press + snap, 0.14F * press - 0.06F * Math.max(0.0F, press - 0.5F), -0.22F * press);
        poseStack.mulPose(Axis.XP.rotationDegrees(-32.0F * press));
        poseStack.mulPose(Axis.ZP.rotationDegrees(side * 18.0F * press));
    }

    private static void animateFirstPersonBlades(AbstractClientPlayer player, InteractionHand hand,
            float swingProgress, PoseStack poseStack) {
        int side = hand == InteractionHand.MAIN_HAND
                ? (player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1)
                : (player.getMainArm() == HumanoidArm.RIGHT ? -1 : 1);
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, player);
        boolean psycho = data != null && (data.psychoActive || OdmScoutRole.isPsychoActive(player));

        // 战备反手斜持：挂索高速飞行时稍微压低刀身流线
        float grappleFactor = data != null && data.grappling ? 1.0F : 0.0F;
        poseStack.translate(0.0F, -0.02F * grappleFactor, -0.06F * grappleFactor);
        poseStack.mulPose(Axis.XP.rotationDegrees(-10.0F - 14.0F * grappleFactor));
        poseStack.mulPose(Axis.ZP.rotationDegrees(side * (-8.0F - 10.0F * grappleFactor)));

        if (swingProgress > 0.0F) {
            float slash = Mth.sin(Mth.sqrt(swingProgress) * Mth.PI);
            float sweep = Mth.sin(swingProgress * Mth.PI);
            int dir = OdmScoutClientFx.resolveClientSlashSign(player) * side;
            float amp = psycho ? 1.25F : 1.0F;

            poseStack.translate(-dir * 0.28F * slash * amp, -0.10F * sweep, -0.26F * slash);
            poseStack.mulPose(Axis.YP.rotationDegrees(dir * 52.0F * slash * amp));
            poseStack.mulPose(Axis.XP.rotationDegrees(-34.0F * slash - 18.0F * sweep));
            poseStack.mulPose(Axis.ZP.rotationDegrees(-dir * 42.0F * slash));
        }
    }
}
