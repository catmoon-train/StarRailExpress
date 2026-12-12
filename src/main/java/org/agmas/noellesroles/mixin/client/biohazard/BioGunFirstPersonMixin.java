package org.agmas.noellesroles.mixin.client.biohazard;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.modes.biohazard.client.BioGunClientAnimState;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public class BioGunFirstPersonMixin {
    private static final float ANCHOR_X = 0.56F;
    private static final float ANCHOR_Y = -0.52F;
    private static final float ANCHOR_Z = -0.72F;

    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void bio$applyGunHandAnim(
            AbstractClientPlayer player,
            float partialTicks,
            float pitch,
            InteractionHand hand,
            float swingProgress,
            ItemStack stack,
            float equippedProgress,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int light,
            CallbackInfo ci) {
        if (player == null || !(stack.getItem() instanceof BioGunItem gunItem)) {
            return;
        }
        BiohazardGunSpec spec = gunItem.spec();
        if (hand == InteractionHand.MAIN_HAND) {
            BioGunClientAnimState.updateLocalPose(player, spec);
        }
        int side = hand == InteractionHand.MAIN_HAND
                ? (player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1)
                : (player.getMainArm() == HumanoidArm.RIGHT ? -1 : 1);

        BioGunClientAnimState.SampledAnim anim = BioGunClientAnimState.sample(player.getUUID());
        float tx = anim.swayX * 0.7F;
        float ty = anim.swayY * 0.7F;
        float tz = 0.0F;
        float rx = 0.0F;
        float ry = 0.0F;
        float rz = anim.swayRoll;

        // 切枪上提过渡
        if (anim.equipProgress < 0.999F) {
            float drop = 1.0F - anim.equipProgress;
            float ease = drop * drop;
            ty -= 0.16F * ease;
            rx -= 22.0F * ease;
            rz -= 14.0F * ease * side;
        }

        // 呼吸轻微浮动 + 蹲姿侧倾战术据枪
        float breath = (player.tickCount + partialTicks) * 0.09F;
        ty += Mth.sin(breath) * 0.004F * (1.0F - anim.braceProgress * 0.7F);
        if (anim.braceProgress > 0.005F && !anim.reloading) {
            float b = anim.braceProgress;
            tx -= 0.072F * b * side;
            ty += 0.022F * b;
            rz += 14.0F * b * side;
            ry -= 3.5F * b * side;
        }

        if (player.isSprinting()) {
            float t = (player.tickCount + partialTicks) * 0.45F;
            tx += -0.055F * side + Mth.sin(t) * 0.022F * side;
            ty -= 0.045F + Math.abs(Mth.cos(t)) * 0.018F;
            ry += 20.0F * side;
            rx -= 12.0F;
        }

        // 欠阻尼弹簧后坐
        if (Math.abs(anim.recoil) > 0.002F) {
            float kick = anim.recoil;
            float heavy = (spec == BiohazardGunSpec.HEAVY_RIFLE || spec == BiohazardGunSpec.SHOTGUN || spec == BiohazardGunSpec.MAGNUM)
                    ? 1.42F : 1.0F;
            tz += 0.090F * kick * heavy;
            ty += 0.024F * kick * heavy;
            rx += 12.0F * kick * heavy;
            rz += -3.8F * kick * side;
        }

        // 四段式战术换弹（抬枪露出弹仓 -> 退弹匣 -> 拍入新弹匣 -> 拉栓锁定）
        if (anim.reloading) {
            float p = anim.reloadProgress;
            float lift = p < 0.18F ? p / 0.18F : (p > 0.84F ? (1.0F - p) / 0.16F : 1.0F);
            ty -= 0.13F * lift;
            tx -= 0.055F * lift * side;
            rx -= 24.0F * lift;
            ry += 28.0F * lift * side;
            rz -= 22.0F * lift * side;

            if (p >= 0.56F && p <= 0.70F) {
                float slap = Mth.sin(((p - 0.56F) / 0.14F) * (float) Math.PI);
                ty += 0.040F * slap;
                rx += 5.0F * slap;
            }
            if (p > 0.72F && p < 0.94F) {
                float rack = Mth.sin(((p - 0.72F) / 0.22F) * (float) Math.PI);
                tz += 0.048F * rack;
                rz += 7.0F * rack * side;
            }
        }

        if (tx != 0.0F || ty != 0.0F || tz != 0.0F) {
            poseStack.translate(tx, ty, tz);
        }
        if (rx != 0.0F || ry != 0.0F || rz != 0.0F) {
            poseStack.translate(ANCHOR_X * side, ANCHOR_Y, ANCHOR_Z);
            if (rz != 0.0F) poseStack.mulPose(Axis.ZP.rotationDegrees(rz));
            if (ry != 0.0F) poseStack.mulPose(Axis.YP.rotationDegrees(ry));
            if (rx != 0.0F) poseStack.mulPose(Axis.XP.rotationDegrees(rx));
            poseStack.translate(-ANCHOR_X * side, -ANCHOR_Y, -ANCHOR_Z);
        }
    }
}
