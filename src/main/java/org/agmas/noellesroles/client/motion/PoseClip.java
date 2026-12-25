package org.agmas.noellesroles.client.motion;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

import java.util.Objects;

/** 以刻为单位，角度为度。只写当前帧的姿态，不持有玩家或模型。 */
public record PoseClip(float duration, Sampler sampler) {
    public enum Bone { HEAD, TORSO, MAIN_ARM, OFF_ARM, MAIN_LEG, OFF_LEG, VIEW }
    @FunctionalInterface public interface Sampler { void sample(Pose out, float age); }

    public PoseClip {
        if (!(duration > 0) || !Float.isFinite(duration)) throw new IllegalArgumentException("无效的动作时长");
        Objects.requireNonNull(sampler);
    }

    public Pose sample(float age) {
        Pose result = new Pose();
        if (age >= 0 && age < duration) sampler.sample(result, age);
        return result;
    }

    public static final class Pose {
        private static final int SIZE = Bone.values().length * 3;
        private final float[] angles = new float[SIZE];
        private final float[] control = new float[SIZE / 3];
        private float lift;
        private float armReach;

        /** 视觉离地量（格）。不写实体位置、碰撞箱或相机。 */
        public void lift(float blocks) { lift = blocks; }
        public float lift() { return lift; }

        /** 双腕沿手臂局部轴收放（格），不缩放手持物，袖子与物品层使用同一位移。 */
        public void armReach(float blocks) { armReach = blocks; }
        float armReach() { return armReach; }

        float armWeight(Bone arm) {
            float weight = control[arm.ordinal()];
            if (weight > 0) return weight;
            // 相对动作没有 aim 权重，按旋转幅度收放原本不显示的手臂。
            float turn = Math.max(Math.abs(pitch(arm)), Math.max(Math.abs(yaw(arm)), Math.abs(roll(arm))));
            return Ease.SMOOTH.between(0, 24, turn);
        }

        /** 蓄力、接触、收势期间逐渐接管某根骨骼；不接管时完整保留走路和资源包姿势。 */
        public void aim(Bone bone, float weight, float pitch, float yaw, float roll) {
            float w = Math.clamp(weight, 0f, 1f);
            control[bone.ordinal()] = w;
            rotate(bone, pitch*w, yaw*w, roll*w);
        }

        public void rotate(Bone bone, float pitch, float yaw, float roll) {
            int i = bone.ordinal() * 3;
            angles[i] += pitch;
            angles[i + 1] += yaw;
            angles[i + 2] += roll;
        }

        public float pitch(Bone bone) { return angles[bone.ordinal() * 3]; }
        public float yaw(Bone bone) { return angles[bone.ordinal() * 3 + 1]; }
        public float roll(Bone bone) { return angles[bone.ordinal() * 3 + 2]; }

        void blendFrom(Pose start, float weight) {
            for (int i = 0; i < SIZE; i++) angles[i] = start.angles[i] * (1 - weight) + angles[i] * weight;
            for (int i = 0; i < control.length; i++) control[i] = start.control[i] * (1 - weight) + control[i] * weight;
            lift = start.lift * (1 - weight) + lift * weight;
            armReach = start.armReach * (1 - weight) + armReach * weight;
        }

        void mirror() {
            for (int i = 0; i < SIZE; i += 3) {
                angles[i + 1] *= -1;
                angles[i + 2] *= -1;
            }
        }

        public void applyPart(PoseStack stack, Bone bone, ModelPart part) {
            float w = control[bone.ordinal()];
            if (w > 0) {
                // 仅抵消本帧的局部旋转，保留细臂、EMF 和手持物已经算好的肩部锚点。
                var inverse = new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot).conjugate();
                stack.mulPose(w == 1 ? inverse : new Quaternionf().slerp(inverse, w));
            }
            apply(stack, bone, false);
            if (armReach != 0 && (bone == Bone.MAIN_ARM || bone == Bone.OFF_ARM)) stack.translate(0, armReach, 0);
        }

        /** 在 EMF 等完成本次局部变换后叠加；不改 ModelPart，不影响下一个实体。 */
        public void apply(PoseStack stack, Bone bone, boolean punchyOwnsHands) {
            if (bone == Bone.VIEW && punchyOwnsHands) return;
            var rotation = rotation(bone);
            if (rotation != null) stack.mulPose(rotation);
        }

        @Nullable Quaternionf rotation(Bone bone) {
            float x = pitch(bone), y = yaw(bone), z = roll(bone);
            if (x == 0 && y == 0 && z == 0) return null;
            float rad = (float) Math.PI / 180;
            return new Quaternionf().rotationZYX(z * rad, y * rad, x * rad);
        }
    }
}
