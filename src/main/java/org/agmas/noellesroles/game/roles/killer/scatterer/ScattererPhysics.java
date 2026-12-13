package org.agmas.noellesroles.game.roles.killer.scatterer;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;

/** 散相客物理体素弹簧阻尼计算与残响抗抖动关键帧时间轴（纯逻辑，零客户端依赖）。 */
public final class ScattererPhysics {
    private ScattererPhysics() {}

    /** 体积守恒法向挤压拉伸：给定法向变形量 s，返回近似保持体积的切向缩放因子。 */
    public static float volumeConservingTangentialScale(float stretch) {
        float clamped = Math.max(-0.45F, Math.min(0.65F, stretch));
        return 1.0F / (float) Math.sqrt(1.0F + clamped);
    }

    /** 三次 Hermite 曲线相对原版线性插值的补偿偏移，骤停/折返或传送时退化为零。 */
    public static Vec3 hermiteRenderDelta(Vec3 prevStep, Vec3 curStep, float partial) {
        if (prevStep == null || curStep == null) return Vec3.ZERO;
        double prevSq = prevStep.lengthSqr();
        double curSq = curStep.lengthSqr();
        if ((prevSq < 1e-10 && curSq < 1e-10) || prevSq > 2.25 || curSq > 2.25) return Vec3.ZERO;
        if (prevStep.dot(curStep) <= 0.0) return Vec3.ZERO;
        double t = Mth.clamp(partial, 0.0, 1.0);
        double weight = 0.5 * t * (1.0 - t) * (1.0 - t);
        return prevStep.subtract(curStep).scale(weight);
    }

    /** 帧率无关的指数平滑追赶；越过阈值直接瞬移对齐。 */
    public static Vec3 smoothFollow(Vec3 current, Vec3 target, double dtSeconds, double responsiveness, double snapDistSq) {
        if (target == null) return current;
        if (current == null || current.distanceToSqr(target) > snapDistSq) return target;
        double dt = Mth.clamp(dtSeconds, 0.0, 0.05);
        if (dt <= 0.0) return current;
        double alpha = 1.0 - Math.exp(-responsiveness * dt);
        Vec3 next = current.lerp(target, alpha);
        return next.distanceToSqr(target) < 1e-9 ? target : next;
    }

    /** 零 GC 3D 弹簧阻尼质点：用于体素团质心惯性滞后与呼吸弹跳。 */
    public static final class SpringState {
        public float x, y, z;
        public float vx, vy, vz;
        public float ox, oy, oz;

        public void reset() {
            x = y = z = vx = vy = vz = ox = oy = oz = 0F;
        }

        public void step(float targetX, float targetY, float targetZ, float impulseX, float impulseY, float impulseZ,
                         float stiffness, float damping, float maxDisplacement) {
            ox = x;
            oy = y;
            oz = z;
            vx = (vx + impulseX + (targetX - x) * stiffness) * damping;
            vy = (vy + impulseY + (targetY - y) * stiffness) * damping;
            vz = (vz + impulseZ + (targetZ - z) * stiffness) * damping;
            x += vx;
            y += vy;
            z += vz;
            float lenSq = x * x + y * y + z * z;
            float maxSq = maxDisplacement * maxDisplacement;
            if (lenSq > maxSq && lenSq > 1e-8F) {
                float scale = maxDisplacement / (float) Math.sqrt(lenSq);
                x *= scale;
                y *= scale;
                z *= scale;
            }
        }

        public float lerpX(float partial) { return Mth.lerp(partial, ox, x); }
        public float lerpY(float partial) { return Mth.lerp(partial, oy, y); }
        public float lerpZ(float partial) { return Mth.lerp(partial, oz, z); }
    }

    /** 一维弹簧阻尼标量：用于挤压拉伸与过渡过冲。 */
    public static final class ScalarSpring {
        public float value, vel, prev;

        public void reset(float initial) {
            value = prev = initial;
            vel = 0F;
        }

        public void step(float target, float impulse, float stiffness, float damping, float minVal, float maxVal) {
            prev = value;
            vel = (vel + impulse + (target - value) * stiffness) * damping;
            value = Mth.clamp(value + vel, minVal, maxVal);
        }

        public float lerp(float partial) {
            return Mth.lerp(partial, prev, value);
        }
    }

    public record EchoKeyframe(double seqTime, Vec3 pos, float yaw, float pitch, int flags) {}
    public record EchoSample(Vec3 pos, float yaw, float pitch, float speed, float strideDelta, int flags) {}

    /**
     * 残响抗抖动环形关键帧缓冲：保持约 2 ticks 缓冲垫，
     * 在网络到达间隔不均时以 0.90~1.12 倍速柔和追赶，彻底消除卡顿感。
     */
    public static final class EchoTimeline {
        private static final double TARGET_BUFFER_TICKS = 2.0D;
        private static final int MAX_FRAMES = 24;

        private final ArrayDeque<EchoKeyframe> frames = new ArrayDeque<>(MAX_FRAMES);
        private double playhead;
        private boolean initialized;
        private double lastRecvTime = -1;
        private Vec3 lastSamplePos;

        public void push(double tickTime, Vec3 pos, float yaw, float pitch, int flags) {
            if (!initialized || lastRecvTime < 0 || tickTime - lastRecvTime > 12.0D
                    || (!frames.isEmpty() && frames.peekLast().pos().distanceToSqr(pos) > 64.0D)) {
                frames.clear();
                frames.addLast(new EchoKeyframe(tickTime, pos, yaw, pitch, flags));
                playhead = tickTime;
                initialized = true;
                lastRecvTime = tickTime;
                lastSamplePos = pos;
                return;
            }
            double seq = Math.max(tickTime, frames.peekLast().seqTime() + 0.05D);
            if (frames.size() >= MAX_FRAMES) frames.pollFirst();
            frames.addLast(new EchoKeyframe(seq, pos, yaw, pitch, flags));
            lastRecvTime = tickTime;
        }

        public EchoSample advanceTick(double currentClock) {
            if (!initialized || frames.isEmpty()) {
                return null;
            }
            double latest = frames.peekLast().seqTime();
            double lead = latest - playhead;
            double rate = 1.0D;
            if (lead > TARGET_BUFFER_TICKS + 1.5D) {
                rate = Math.min(1.12D, 1.0D + (lead - TARGET_BUFFER_TICKS) * 0.04D);
            } else if (lead < TARGET_BUFFER_TICKS - 0.8D) {
                rate = Math.max(0.90D, 1.0D - (TARGET_BUFFER_TICKS - lead) * 0.05D);
            }
            playhead = Math.min(latest, playhead + rate);

            EchoKeyframe[] arr = frames.toArray(EchoKeyframe[]::new);
            int idx = 0;
            while (idx + 1 < arr.length && arr[idx + 1].seqTime() <= playhead) {
                idx++;
            }
            while (frames.size() > 4 && frames.peekFirst() != arr[Math.max(0, idx - 1)]) {
                frames.pollFirst();
            }

            EchoKeyframe a = arr[idx];
            EchoSample sample;
            if (idx + 1 >= arr.length) {
                float speed = lastSamplePos == null ? 0F : (float) Math.min(1.5D, a.pos().distanceTo(lastSamplePos) * 4.5D);
                float stride = lastSamplePos == null ? 0F : (float) Math.min(1.0D, a.pos().distanceTo(lastSamplePos));
                sample = new EchoSample(a.pos(), a.yaw(), a.pitch(), speed, stride, a.flags());
            } else {
                EchoKeyframe b = arr[idx + 1];
                double span = Math.max(1e-4D, b.seqTime() - a.seqTime());
                double t = Mth.clamp((playhead - a.seqTime()) / span, 0.0D, 1.0D);
                EchoKeyframe prev = arr[Math.max(0, idx - 1)];
                EchoKeyframe next = arr[Math.min(arr.length - 1, idx + 2)];
                Vec3 pos = catmullRom(prev.pos(), a.pos(), b.pos(), next.pos(), t);
                float yaw = Mth.rotLerp((float) t, a.yaw(), b.yaw());
                float pitch = Mth.lerp((float) t, a.pitch(), b.pitch());
                double stepDist = lastSamplePos == null ? 0.0D : pos.distanceTo(lastSamplePos);
                float speed = (float) Mth.clamp(stepDist * ((b.flags() & 4) != 0 ? 5.2D : 4.2D), 0.0D, 1.4D);
                float stride = (float) Math.min(1.0D, stepDist);
                sample = new EchoSample(pos, yaw, pitch, speed, stride, t < 0.5D ? a.flags() : b.flags());
            }
            lastSamplePos = sample.pos();
            return sample;
        }

        public double playhead() { return playhead; }

        private static Vec3 catmullRom(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
            double t2 = t * t;
            double t3 = t2 * t;
            double x = 0.5D * ((2.0D * p1.x) + (-p0.x + p2.x) * t
                    + (2.0D * p0.x - 5.0D * p1.x + 4.0D * p2.x - p3.x) * t2
                    + (-p0.x + 3.0D * p1.x - 3.0D * p2.x + p3.x) * t3);
            double y = 0.5D * ((2.0D * p1.y) + (-p0.y + p2.y) * t
                    + (2.0D * p0.y - 5.0D * p1.y + 4.0D * p2.y - p3.y) * t2
                    + (-p0.y + 3.0D * p1.y - 3.0D * p2.y + p3.y) * t3);
            double z = 0.5D * ((2.0D * p1.z) + (-p0.z + p2.z) * t
                    + (2.0D * p0.z - 5.0D * p1.z + 4.0D * p2.z - p3.z) * t2
                    + (-p0.z + 3.0D * p1.z - 3.0D * p2.z + p3.z) * t3);
            return new Vec3(x, y, z);
        }
    }
}
