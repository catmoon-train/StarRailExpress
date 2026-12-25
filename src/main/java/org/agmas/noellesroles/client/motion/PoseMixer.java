package org.agmas.noellesroles.client.motion;

import org.agmas.noellesroles.client.motion.PoseClip.Pose;

/** 每名玩家独占。中断只冻结切招瞬间的姿势，不排队，也不保留上一条动作的引用链。 */
public final class PoseMixer {
    private PoseClip clip;
    private Pose from;
    private double start;
    private float transition;

    public void play(PoseClip next, double tick, float blendTicks) {
        from = sample(tick, false);
        start = tick;
        clip = next;
        transition = Math.clamp(blendTicks, 0, next.duration());
    }

    public boolean finished(double tick) { return clip == null || tick - start >= clip.duration(); }

    public boolean playing(PoseClip target) { return clip != null && clip == target; }

    public Pose sample(double tick, boolean leftHanded) {
        if (finished(tick) || tick < start) return new Pose();
        float age = (float) (tick - start);
        Pose result = clip.sample(age);
        if (age < transition) result.blendFrom(from, Ease.SMOOTH.apply(age / transition));
        if (leftHanded) result.mirror();
        return result;
    }
}
