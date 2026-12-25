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
        float raise = -pose.pitch(bone), turn = pose.yaw(bone), tilt = pose.roll(bone);
        // 把举过头顶的动作压到镜头前方；左右手共用同一空间，鼓掌时腕心靠拢。
        float x = side * Math.clamp(WRIST_X - .334f * w + side * (.0115f * turn - .006f * tilt), .12f, .73f);
        float y = WRIST_Y + .25f * w + .0031f * raise - .002f * pose.pitch(TORSO) * w;
        float z = WRIST_Z + .135f * w + .00065f * raise - pose.armReach() * w;
        float view = hand == InteractionHand.MAIN_HAND ? .25f : 0;
        return new FirstPersonArm(side, w, x, y, z,
                15 * w + .19f * raise + view * pose.pitch(VIEW),
                side * 32 * w - .45f * turn + view * pose.yaw(VIEW),
                .45f * tilt + view * pose.roll(VIEW));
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
