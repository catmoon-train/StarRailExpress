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
import org.agmas.noellesroles.client.gunfx.ClassicGunPose;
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

    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", ordinal = 0, shift = At.Shift.AFTER,
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V"))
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
            int packedLight,
            CallbackInfo ci) {
        if (player == null || stack.isEmpty()) return;
        int side = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT) ? 1 : -1;
        if (!(stack.getItem() instanceof BioGunItem gunItem)) {
            ClassicGunPose.apply(player, hand, stack, side, partialTicks, poseStack);
            return;
        }
        BiohazardGunSpec spec = gunItem.spec();
        if (hand == InteractionHand.MAIN_HAND || !(player.getMainHandItem().getItem() instanceof BioGunItem)) {
            BioGunClientAnimState.updateLocalPose(player, spec);
        }

        BioGunClientAnimState.SampledAnim anim = BioGunClientAnimState.sample(player.getUUID());
        float invAim = 1.0F - anim.poseAim;
        float ads = 1.0F - invAim * invAim * invAim;
        boolean breach = org.agmas.noellesroles.game.modes.breach.client.BreachClient.active();
        float hipScale = 1.0F - ads;
        float tx = (anim.swayX * 0.7F + anim.walkBobX) * hipScale;
        float ty = (anim.swayY * 0.7F + anim.walkBobY + anim.verticalInertia) * hipScale;
        float tz = 0.0F;
        float rx = 0.0F;
        float ry = 0.0F;
        float rz = anim.swayRoll * hipScale;
        if (breach) {
            tx *= .42f;
            ty *= .44f;
            rz *= .28f;
        }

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
        if (!breach) ty += Mth.sin(breath) * 0.004F * (1.0F - anim.braceProgress * 0.7F) * hipScale;
        if (anim.braceProgress > 0) {
            float b = anim.braceProgress * (1.0F - ads) * (breach ? .25f : 1f);
            tx -= 0.072F * b * side;
            ty += 0.022F * b;
            rz += 14.0F * b * side;
            ry -= 3.5F * b * side;
        }

        // 原版锚点只补偿一次。腰射收向画面内侧，开镜沿同一条曲线归中。
        boolean compact = spec.isSidearm();
        boolean heavy = spec.isDrumFed() || spec.hasScopeOverlay();
        boolean light = !compact && spec.profile == BiohazardGunSpec.SMG;
        float scale = compact ? 1.01F : heavy ? 0.83F : light ? 0.955F : 0.90F;
        tx += ((compact ? 0.255F : light ? 0.286F : 0.317F) * hipScale - ANCHOR_X) * side;
        ty += Mth.lerp(ads, compact ? -0.267F : heavy ? -0.347F : -0.305F, -scale * spec.sightHeightY()) - ANCHOR_Y;
        tz += Mth.lerp(ads, compact ? -0.58F : light ? -0.706F : -0.765F, compact ? -0.54F : -0.668F) - ANCHOR_Z;
        ry += (compact ? 10 : 8) * hipScale * side;
        rz -= (compact ? 4 : light ? 3 : 1.5F) * hipScale * side;

        float run = anim.runProgress * hipScale * (breach ? .65f : 1f);
        if (run > 0) {
            float t = (player.tickCount + partialTicks) * 0.45F;
            tx += (-0.055F + Mth.sin(t) * 0.022F) * side * run;
            ty -= (0.045F + Math.abs(Mth.cos(t)) * 0.018F) * run;
            ry += 20.0F * side * run;
            rx -= 12.0F * run;
        }

        // 欠阻尼弹簧后坐（按枪械后坐力等级缩放，开镜时略微收敛保持视野）
        if (Math.abs(anim.recoil) > 0.002F) {
            float kick = anim.recoil;
            float kickScale = Math.min(1.75F, 0.96F + spec.recoilPitch * 0.36F);
            float adsKickDamp = 1.0F - 0.42F * ads;
            float k = kick * kickScale * adsKickDamp * (breach ? .68f : 1f);
            tz += (heavy ? 0.083F : 0.064F) * k;
            ty += 0.014F * k;
            rx += (compact ? 9.6F : heavy ? 5.2F : 6.9F) * k;
            rz -= (spec.hasRevolvingCylinder() ? 5.8F : 2.5F) * k * side;
            ry += ((anim.shotSeq & 1) == 0 ? 1 : -1) * k * 0.85F;
        }

        // 四段式战术换弹（抬枪露出弹仓 -> 退弹匣 -> 拍入新弹匣 -> 拉栓锁定）
        if (anim.reloadWeight > 0) {
            float p = anim.reloadProgress;
            float lift = p < 0.18F ? p / 0.18F : (p > 0.84F ? (1.0F - p) / 0.16F : 1.0F);
            lift = lift * lift * (3 - 2 * lift) * anim.reloadWeight;
            ty -= (compact ? 0.045F : 0.066F) * lift;
            tx -= 0.055F * lift * side;
            rx -= (heavy ? 9 : 14) * lift;
            ry += (compact ? 36 : 25) * lift * side;
            rz -= (spec.hasRevolvingCylinder() ? 49 : heavy ? 15 : 26) * lift * side;

            if (p >= 0.56F && p <= 0.70F) {
                float slap = Mth.sin(((p - 0.56F) / 0.14F) * (float) Math.PI) * anim.reloadWeight;
                ty += 0.040F * slap;
                rx += 5.0F * slap;
            }
            if (p > 0.72F && p < 0.94F) {
                float rack = Mth.sin(((p - 0.72F) / 0.22F) * (float) Math.PI) * anim.reloadWeight;
                tz += 0.048F * rack;
                rz += 7.0F * rack * side;
            }
        }
        if (anim.inspectWeight > 0) {
            float p = anim.inspectProgress;
            float env = p < 0.22F ? (p / 0.22F) : (p > 0.78F ? (1.0F - p) / 0.22F : 1.0F);
            float ease = env * env * (3.0F - 2.0F * env) * anim.inspectWeight;
            tx -= 0.085F * ease * side;
            ty += 0.038F * ease;
            tz += 0.045F * ease;
            rx -= 10.0F * ease;
            ry += (compact ? 58 : heavy ? 33 : 43) * ease * side;
            rz -= 24.0F * ease * side;
            if (p >= 0.35F && p <= 0.70F) {
                float flip = Mth.sin(((p - 0.35F) / 0.35F) * (float) Math.PI) * anim.inspectWeight;
                rz += 18.0F * flip * side;
            }
        }

        // 在原版手持锚点周围缩放与旋转，避免平移量跟随模型尺寸变化。
        poseStack.translate(tx + ANCHOR_X * side, ty + ANCHOR_Y, tz + ANCHOR_Z);
        if (rz != 0.0F) poseStack.mulPose(Axis.ZP.rotationDegrees(rz));
        if (ry != 0.0F) poseStack.mulPose(Axis.YP.rotationDegrees(ry));
        if (rx != 0.0F) poseStack.mulPose(Axis.XP.rotationDegrees(rx));
        poseStack.scale(scale, scale, scale);
        poseStack.translate(-ANCHOR_X * side, -ANCHOR_Y, -ANCHOR_Z);
    }
}
