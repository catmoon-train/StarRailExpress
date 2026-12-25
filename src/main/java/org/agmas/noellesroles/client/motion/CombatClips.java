package org.agmas.noellesroles.client.motion;

import static org.agmas.noellesroles.client.motion.Ease.*;
import static org.agmas.noellesroles.client.motion.PoseClip.Bone.*;

/** 列车上的普通骨架。只做相对动作，保留原版行走、装备和资源包已有的举枪角。 */
public final class CombatClips {
    private CombatClips() {}

    public static final PoseClip BLINK = new PoseClip(9, (p, t) -> {
        float w = 1 - SMOOTH.between(1, 9, t);
        p.rotate(TORSO, 17*w, -11*w, -6*w);
        p.rotate(MAIN_ARM, 38*w, 0, 18*w);
        p.rotate(OFF_ARM, -46*w, 0, -14*w);
        p.rotate(MAIN_LEG, -22*w, 0, 0);
        p.rotate(OFF_LEG, 24*w, 0, 0);
        p.rotate(VIEW, 3*w, -2*w, -4*w);
    });

    private static final FloatTrack THRUST = new FloatTrack(0).to(5, .62f, SMOOTH)
            .to(6, 1, OUT_QUINT).to(10, .89f, LINEAR).to(17, 0, SMOOTH);
    public static final PoseClip SPEAR = new PoseClip(17, (p, t) -> {
        float aim = THRUST.sample(t), draw = SMOOTH.between(0, 4, t) * (1 - OUT_CUBIC.between(5, 7, t));
        p.rotate(TORSO, 6*aim, 16*aim - 29*draw, 0);
        p.rotate(MAIN_ARM, -82*aim, -13*aim + 32*draw, 30*draw);
        p.rotate(OFF_ARM, -24*aim, 0, -18*aim);
        p.rotate(VIEW, 6*draw - 5*aim, 0, 7*draw);
    });

    public static final PoseClip METEOR = new PoseClip(24, (p, t) -> {
        float lift = OUT_CUBIC.between(0, 7, t) * (1 - SMOOTH.between(11, 16, t));
        float cast = OUT_QUINT.between(11, 16, t) * (1 - SMOOTH.between(17, 24, t));
        p.rotate(HEAD, -12*lift, 0, 0);
        p.rotate(TORSO, -7*lift + 9*cast, -12*lift, 0);
        p.rotate(MAIN_ARM, -143*lift - 52*cast, -9*cast, 12*lift);
        p.rotate(VIEW, 8*lift - 6*cast, 0, 4*lift);
    });

    public static final PoseClip DOMAIN = new PoseClip(26, (p, t) -> {
        float seal = OUT_CUBIC.between(0, 5, t), open = OUT_BACK.between(6, 14, t);
        float w = seal * (1 - SMOOTH.between(16, 26, t));
        p.rotate(HEAD, (8 - 16*open)*w, 0, 0);
        p.rotate(MAIN_ARM, (-73 + 39*open)*w, -25*w, 70*open*w);
        p.rotate(OFF_ARM, (-73 + 39*open)*w, 25*w, -70*open*w);
        p.rotate(VIEW, 4*w, 0, 7*open*w);
    });

    private static final FloatTrack SWEEP = new FloatTrack(-1).to(2.3f, 1, OUT_CUBIC)
            .to(4, .92f, SMOOTH).to(10, 0, SMOOTH);
    public static final PoseClip CUT = new PoseClip(10, (p, t) -> {
        float turn = SWEEP.sample(t), w = 1 - SMOOTH.between(3, 10, t);
        p.rotate(TORSO, 4*w, 14*turn, -4*w);
        p.rotate(MAIN_ARM, -52*w, -31*turn, 18*turn);
        p.rotate(OFF_ARM, 17*w, 0, -12*w);
        p.rotate(VIEW, -3*w, 8*turn, -12*turn);
    });
    public static final PoseClip REPEL = new PoseClip(11, (p, t) -> {
        float w = 1 - SMOOTH.between(2, 11, t), kick = 1 - OUT_CUBIC.between(1, 6, t);
        p.rotate(TORSO, -7*kick, 9*w, 0);
        p.rotate(MAIN_ARM, -19*w - 12*kick, -6*w, 0);
        p.rotate(VIEW, 8*kick, 0, 4*w);
    });
}
