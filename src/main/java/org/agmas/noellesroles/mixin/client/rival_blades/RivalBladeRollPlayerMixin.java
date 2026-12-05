package org.agmas.noellesroles.mixin.client.rival_blades;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladeRollAnim;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladesClientState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 「对立双刀」翻滚第三人称表现（与「回声站」翻滚一致）：
 * 沿翻滚方向绕躯干中心整周前滚，纯渲染层处理，不改变碰撞箱与命中判定。
 */
@Mixin(LivingEntityRenderer.class)
public class RivalBladeRollPlayerMixin {

    @Inject(method = "setupRotations(Lnet/minecraft/world/entity/LivingEntity;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V", at = @At("TAIL"))
    private void rivalBlades$roll(LivingEntity entity, PoseStack pose, float bob, float bodyYaw,
            float partial, float scale, CallbackInfo ci) {
        if (!(entity instanceof AbstractClientPlayer)) {
            return;
        }
        float progress = RivalBladesClientState.rollProgress(entity.getUUID());
        if (progress < 0.0F) {
            return;
        }
        Vec3 dir = RivalBladesClientState.rollDirection(entity.getUUID());
        if (dir == null || dir.horizontalDistanceSqr() < 1e-6) {
            return;
        }
        // 把「翻滚方向」对齐到镜头前方后再滚，保证无论朝哪翻滚都是前空翻的观感。
        float rollYaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        pose.mulPose(Axis.YP.rotationDegrees(bodyYaw - rollYaw));
        pose.translate(0.0, 0.85, 0.0);
        pose.mulPose(Axis.XP.rotationDegrees(RivalBladeRollAnim.turn(progress)));
        pose.translate(0.0, -0.85, 0.0);
    }
}
