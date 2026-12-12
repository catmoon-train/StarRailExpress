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
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.vigilante.OdmScoutPhysics;
import org.agmas.noellesroles.role_data.vigilante.OdmScoutRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 立体机动开关切换模式时的第一人称按压、卡扣震颤与回弹动画。 */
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
}
