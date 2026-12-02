package org.agmas.noellesroles.game.roles.neutral.rival_blades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.content.item.katana.KatanaAnim;

/**
 * 「对立双刀」长刀第一人称 & 第三人称动作曲线：
 * 横斩、逆撩、突进刺、终结劈、破阵重击、格挡架势与 AB 拼刀震颤僵持。
 */
public final class RivalBladeAnim {
    private RivalBladeAnim() {
    }

    public static void applyFirstPersonMove(PoseStack poseStack, int move, float progress) {
        switch (move) {
            case RivalBladesClientState.MOVE_UP_SLASH -> applyFirstPersonUpSlash(poseStack, progress);
            case RivalBladesClientState.MOVE_THRUST -> KatanaAnim.applyFirstPersonThrust(poseStack, progress);
            case RivalBladesClientState.MOVE_CLEAVE, RivalBladesClientState.MOVE_HEAVY ->
                    KatanaAnim.applyFirstPersonSlash(poseStack, progress);
            default -> KatanaAnim.applyFirstPersonSweep(poseStack, progress);
        }
    }

    private static void applyFirstPersonUpSlash(PoseStack poseStack, float progress) {
        float[] ph = KatanaAnim.phases(progress, 0.20F, 0.56F);
        float wind = ph[0], strike = ph[1], recover = ph[2];
        float x = 0.28F * wind - 0.56F * strike + 0.28F * recover;
        float y = -0.22F * wind + 0.44F * strike - 0.22F * recover;
        float yaw = 65.0F * wind - 140.0F * strike + 75.0F * recover;
        float roll = 50.0F * wind - 85.0F * strike + 35.0F * recover;
        poseStack.translate(x, y, 0.0F);
        KatanaAnim.mulPoseAround(poseStack, Axis.YP.rotationDegrees(yaw), 0.0F, 0.05F, 0.0F);
        KatanaAnim.mulPoseAround(poseStack, Axis.ZP.rotationDegrees(roll), 0.0F, 0.0F, 0.0F);
    }

    public static void applyFirstPersonClash(PoseStack poseStack, int side, float ageTicks) {
        float jitterX = Mth.sin(ageTicks * 1.9F) * 0.018F;
        float jitterY = Mth.cos(ageTicks * 2.3F) * 0.015F;
        poseStack.translate(side * -0.14F + jitterX, 0.14F + jitterY, -0.12F);
        KatanaAnim.mulPoseAround(poseStack, Axis.ZP.rotationDegrees(-42.0F), 0.0F, 0.0F, 0.0F);
        KatanaAnim.mulPoseAround(poseStack, Axis.YP.rotationDegrees(side * -52.0F), 0.0F, 0.0F, 0.0F);
        KatanaAnim.mulPoseAround(poseStack, Axis.XP.rotationDegrees(-24.0F), 0.0F, 0.0F, 0.0F);
    }

    public static void applyThirdPersonMoveItem(PoseStack poseStack, int move, float progress, int side) {
        switch (move) {
            case RivalBladesClientState.MOVE_UP_SLASH -> {
                KatanaAnim.applyThirdPersonSweepItem(poseStack, progress, -side);
            }
            case RivalBladesClientState.MOVE_THRUST -> KatanaAnim.applyThirdPersonThrustItem(poseStack, progress);
            case RivalBladesClientState.MOVE_CLEAVE, RivalBladesClientState.MOVE_HEAVY ->
                    KatanaAnim.applyThirdPersonSlashItem(poseStack, progress);
            default -> KatanaAnim.applyThirdPersonSweepItem(poseStack, progress, side);
        }
    }

    public static float[] thirdPersonMoveArm(int move, float progress, int side, float headPitch) {
        return switch (move) {
            case RivalBladesClientState.MOVE_UP_SLASH -> KatanaAnim.thirdPersonSweep(progress, -side);
            case RivalBladesClientState.MOVE_THRUST -> KatanaAnim.thirdPersonThrust(progress, headPitch);
            case RivalBladesClientState.MOVE_CLEAVE, RivalBladesClientState.MOVE_HEAVY ->
                    KatanaAnim.thirdPersonSlash(progress);
            default -> KatanaAnim.thirdPersonSweep(progress, side);
        };
    }
}
