package org.agmas.noellesroles.client.motion;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Quaternionf;

import java.util.Objects;

/** 以刻为单位，角度为度。采样器只写局部增量，不持有玩家、模型或上次绘制的状态。 */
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
        }

        void mirror() {
            for (int i = 0; i < SIZE; i += 3) {
                angles[i + 1] *= -1;
                angles[i + 2] *= -1;
            }
        }

        /** 在 EMF 等完成本次局部变换后叠加；不改 ModelPart，不影响下一个实体。 */
        public void apply(PoseStack stack, Bone bone, boolean punchyOwnsHands) {
            if (bone == Bone.VIEW && punchyOwnsHands) return;
            float x = pitch(bone), y = yaw(bone), z = roll(bone);
            if (x == 0 && y == 0 && z == 0) return;
            float rad = (float) Math.PI / 180;
            stack.mulPose(new Quaternionf().rotationZYX(z * rad, y * rad, x * rad));
        }
    }
}
