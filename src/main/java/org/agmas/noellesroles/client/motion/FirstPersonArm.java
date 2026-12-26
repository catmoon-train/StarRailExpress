package org.agmas.noellesroles.client.motion;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

import static org.agmas.noellesroles.client.motion.PoseClip.Bone.*;

public record FirstPersonArm(float side, float weight, float x, float y, float z, float pitch, float yaw, float roll) {
    // 原版 renderPlayerArm 在无挥动、已装备时的腕心，和物品原点不重合。
    private static final float WRIST_X = .694f, WRIST_Y = -.538f, WRIST_Z = -1.036f;
    private static final float RAD = (float) Math.PI / 180;

    public static @Nullable FirstPersonArm sample(PoseClip.Pose pose, InteractionHand hand, HumanoidArm arm) {
        var bone = hand == InteractionHand.MAIN_HAND ? MAIN_ARM : OFF_ARM;
        float w = pose.armWeight(bone);
        if (w == 0) return null;
        float side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float p = pose.pitch(bone) * RAD, yAngle = pose.yaw(bone) * RAD, r = pose.roll(bone) * RAD;
        float sp = (float) Math.sin(p), cp = (float) Math.cos(p);
        float sy = (float) Math.sin(yAngle), cy = (float) Math.cos(yAngle);
        float sr = (float) Math.sin(r), cr = (float) Math.cos(r);
        // 与 PoseClip.Pose.rotation (rotationZYX) 作用在模型下垂手臂 (0,1,0) 同源，避免 pitch 跨 -90° 时 roll 外展/内收反号。
        float outward = side * (sr * cp - cr * sy * sp);
        float lift = (-sr * sy * sp - cr * cp + 1f) * .5f;
        float spread = outward >= 0 ? .52f * outward : .75f * outward;
        float x = side * Math.clamp(WRIST_X - .334f * w + spread, .12f, .76f);
        float y = WRIST_Y + .20f * w + .52f * lift - .002f * pose.pitch(TORSO) * w;
        float z = WRIST_Z + .135f * w + .11f * lift - pose.armReach() * w;
        float view = hand == InteractionHand.MAIN_HAND ? .25f : 0;
        return new FirstPersonArm(side, w, x, y, z,
                12 * w + 34 * lift + view * pose.pitch(VIEW),
                side * (32 * w - 26 * outward) + view * pose.yaw(VIEW),
                -side * 28 * outward + view * pose.roll(VIEW));
    }

    public void arm(PoseStack stack, boolean extra) {
        stack.translate(x, y - (extra ? 1 - weight : 0), z);
        stack.mulPose(new Quaternionf().rotationZ(roll * RAD).rotateX(pitch * RAD).rotateY(yaw * RAD));
        stack.translate(-side * WRIST_X, -WRIST_Y, -WRIST_Z);
    }

    public void item(PoseStack stack) {
        float rest = 1 - weight;
        stack.translate(x + side * (.56f - WRIST_X) * rest, y + (-.52f - WRIST_Y) * rest, z + (-.72f - WRIST_Z) * rest);
        stack.mulPose(new Quaternionf().rotationZYX(roll * RAD, yaw * RAD * .35f, pitch * RAD * .35f));
        stack.translate(-side * .56f, .52f, .72f);
    }
}
