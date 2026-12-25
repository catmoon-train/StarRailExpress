package org.agmas.noellesroles.client.motion;

import org.agmas.noellesroles.game.motion.Gesture;

import java.util.EnumMap;

import static org.agmas.noellesroles.client.motion.Ease.*;
import static org.agmas.noellesroles.client.motion.PoseClip.Bone.*;

/** 技能的出力拍由事件决定。人物身体和手部共用同一个时间样本；没有位移预测或伤害判定。 */
public final class SkillClips {
    private static final EnumMap<Gesture, PoseClip> CLIPS = new EnumMap<>(Gesture.class);
    static {
        for (Gesture gesture : Gesture.values()) CLIPS.put(gesture, create(gesture));
    }
    private SkillClips() {}
    public static PoseClip of(Gesture gesture) { return CLIPS.get(gesture); }

    private static PoseClip create(Gesture gesture) {
        return switch (gesture) {
            case SHOUT -> new PoseClip(21, SkillClips::shout);
            case FLYING_KICK -> new PoseClip(12, SkillClips::kick);
            case FRONT_KICK -> new PoseClip(10, (p,t) -> {
                float w = pulse(t,1,4,10), snap = OUT_CUBIC.between(.65f,2,t);
                p.aim(MAIN_LEG,w,-32-48*snap,-5,6);
                p.aim(OFF_LEG,w,4,9,-6);
                p.aim(MAIN_ARM,w,22,-7,22);
                p.aim(OFF_ARM,w,-56,16,-23);
                p.rotate(TORSO,-8*w,18*w,-5*w);
                p.rotate(VIEW,3*w,2*w,-6*w);
            });
            case SPRINT -> new PoseClip(15, (p,t) -> {
                float w = pulse(t,1.8f,9,15), run = (float)Math.cos(t*1.09)*w;
                p.rotate(TORSO,13*w,7*run,0);
                p.rotate(HEAD,-6*w,0,0);
                p.aim(MAIN_ARM,w,-19+46*run,0,14);
                p.aim(OFF_ARM,w,-19-46*run,0,-14);
                p.rotate(VIEW,2*run,0,2*w);
            });
            case DASH, DODGE, LEAP -> new PoseClip(11, (p,t) -> {
                float w=pulse(t,1.15f,4,11), thrust=OUT_CUBIC.between(.7f,3,t);
                float side=gesture==Gesture.DODGE ? 1 : 0, vault=gesture==Gesture.LEAP ? 1 : 0;
                p.rotate(TORSO,(18-12*side)*w,(-13+32*side)*w,(5-21*side)*w);
                p.rotate(HEAD,-8*w,0,9*side*w);
                p.aim(MAIN_ARM,w,41-156*vault*thrust,8,14+31*side);
                p.aim(OFF_ARM,w,-49+88*thrust-68*side,0,-27-28*vault);
                p.aim(MAIN_LEG,w,-37+55*thrust-46*vault,12,13*side);
                p.aim(OFF_LEG,w,26-62*thrust+78*vault,-5,-14*side);
                p.lift(.11f*vault*w);
                p.rotate(VIEW,(4-8*vault)*w,0,(3-11*side)*w);
            });
            case SLASH, SLAM, STUN, THROW, SHOVE, PULL, GRAB -> strike(gesture);
            case SING, BELL, CHANT, STRING, BREW, BUILD -> rhythm(gesture);
            case GUARD, BRACE, MARK, AIM, SCAN, SIGNAL, PLANT, OFFER, DEVOUR, VEIL -> hands(gesture);
            case WARP, RISE, TRANSFORM, SUMMON, LIGHTNING, STOP_TIME, CURSE, WARD, HEAL, WAVE, PULSE, ROAR -> magic(gesture);
        };
    }

    private static float pulse(float t, float start, float hold, float end) {
        return SMOOTH.between(0,start,t)*(1-SMOOTH.between(hold,end,t));
    }

    /** 先吸气收肩，两手拢到嘴边；扩音期间只演一次短促的仰头和吐气。 */
    private static void shout(PoseClip.Pose p, float t) {
        float w=pulse(t,2.6f,13,21), inhale=pulse(t,1,1.5f,3.4f), call=pulse(t,3.4f,10,16);
        float breath=(float)Math.sin(t*1.35f)*call;
        p.rotate(HEAD,7*inhale-16*call+2*breath,0,0);
        p.rotate(TORSO,9*inhale-8*call+2*breath,0,0);
        p.armReach(-.135f*w);
        p.aim(MAIN_ARM,w,-107-9*call+breath,-21,7);
        p.aim(OFF_ARM,w,-107-9*call+breath,21,-7);
        p.rotate(MAIN_LEG,-6*w,0,6*w);
        p.rotate(OFF_LEG,5*w,0,-6*w);
        p.rotate(VIEW,4*call-2*inhale,-4*w,6*w);
    }

    /** 玉将军冲刺的前五刻：蹬地、伸腿、滞空；落地收腿后才恢复走路的摆幅。 */
    private static void kick(PoseClip.Pose p, float t) {
        float w=pulse(t,.85f,6,12), extend=OUT_QUINT.between(.6f,2.6f,t)*(1-SMOOTH.between(5,8,t));
        float air=OUT_CUBIC.between(.35f,3,t)*(1-IN_OUT_CUBIC.between(4.5f,8,t));
        float land=pulse(t,8,8,12)*SMOOTH.between(6,8,t);
        p.lift(.29f*air);
        p.aim(MAIN_LEG,w,-36-60*extend,7,7);
        p.aim(OFF_LEG,w,12+39*air,-12,-14);
        p.aim(MAIN_ARM,w,18+38*extend,-16,34);
        p.aim(OFF_ARM,w,-46-21*extend,26,-22);
        p.rotate(TORSO,-14*air+12*land,19*extend,-8*air);
        p.rotate(HEAD,6*air,-7*extend,5*air);
        p.rotate(VIEW,3*air-4*land,4*extend,-8*air);
    }

    private static PoseClip strike(Gesture g) {
        float length=g==Gesture.SLAM ? 16 : 11;
        return new PoseClip(length,(p,t) -> {
            float w=pulse(t,1.2f,length-6,length), hit=OUT_QUINT.between(1.2f,length-7,t);
            float twist=(hit*2-1)*w;
            switch (g) {
                case SLASH -> {
                    p.aim(MAIN_ARM,w,-128+64*hit,51-94*hit,18-34*hit);
                    p.aim(OFF_ARM,w,-28+46*hit,8,-26);
                    p.rotate(TORSO,6*w,24*twist,-8*twist);
                }
                case SLAM -> {
                    float fall=IN_CUBIC.between(4,8,t);
                    pair(p,w,-154+110*fall,-14,6);
                    p.rotate(TORSO,(-10+31*fall)*w,0,0);
                    p.rotate(HEAD,(-7+23*fall)*w,0,0);
                }
                case THROW -> {
                    p.aim(MAIN_ARM,w,-163+96*hit,24-39*hit,14);
                    p.aim(OFF_ARM,w,-67+85*hit,12,-19);
                    p.rotate(TORSO,9*twist,21*twist,0);
                }
                case STUN -> {
                    p.aim(MAIN_ARM,w,-42-51*hit,-22+19*hit,17-14*hit);
                    p.aim(OFF_ARM,w,-59,29,-6);
                    p.rotate(TORSO,12*w,16*twist,0);
                }
                case SHOVE -> {
                    pair(p,w,-51-36*hit,-21+20*hit,17-10*hit);
                    p.rotate(TORSO,13*twist,0,0);
                    p.rotate(OFF_LEG,14*w,0,0);
                }
                case PULL -> {
                    pair(p,w,-99+62*hit,-6-27*hit,5+19*hit);
                    p.rotate(TORSO,-13*twist,0,0);
                }
                case GRAB -> {
                    p.aim(MAIN_ARM,w,-84+41*hit,-6-31*hit,9);
                    p.rotate(OFF_ARM,-23*w,0,-15*w);
                    p.rotate(TORSO,6*w,-13*twist,0);
                }
                default -> throw new AssertionError(g);
            }
            p.rotate(VIEW,3*w,-3*twist,6*twist);
        });
    }

    private static void pair(PoseClip.Pose p, float w, float pitch, float yaw, float roll) {
        p.aim(MAIN_ARM,w,pitch,yaw,roll);
        p.aim(OFF_ARM,w,pitch,-yaw,-roll);
    }

    private static PoseClip rhythm(Gesture g) {
        return new PoseClip(23,(p,t) -> {
            float w=pulse(t,3,16,23), beat=(float)Math.sin((t-3)*.84), swing=(float)Math.cos(t*.62);
            switch (g) {
                case SING -> {
                    p.aim(MAIN_ARM,w,-108,-24,6);
                    p.aim(OFF_ARM,w,-52+14*swing,3,-52-18*beat);
                    p.rotate(HEAD,-9*w,7*w*swing,5*w*beat);
                }
                case BELL -> {
                    p.aim(MAIN_ARM,w,-124+27*beat,-9,13+12*swing);
                    p.aim(OFF_ARM,w,-36,22,-7);
                    p.rotate(TORSO,0,-12*beat*w,0);
                }
                case CHANT -> {
                    pair(p,w,-76-7*swing,-21,2);
                    p.rotate(HEAD,14*w+4*beat*w,0,0);
                }
                case STRING -> {
                    p.aim(MAIN_ARM,w,-81-17*beat,-14+10*swing,4);
                    p.aim(OFF_ARM,w,-81+17*beat,14+10*swing,-4);
                }
                case BUILD -> {
                    p.aim(MAIN_ARM,w,-74+39*beat,-14,12);
                    p.aim(OFF_ARM,w,-56,18,-3);
                    p.rotate(TORSO,(8+6*beat)*w,-7*w,0);
                }
                case BREW -> {
                    p.aim(MAIN_ARM,w,-60+7*swing,-22+14*beat,8);
                    p.aim(OFF_ARM,w,-43,24,2);
                    p.rotate(HEAD,18*w,4*w*beat,0);
                }
                default -> throw new AssertionError(g);
            }
            p.rotate(VIEW,(2+2*beat)*w,0,3*w*swing);
        });
    }

    private static PoseClip hands(Gesture g) {
        return new PoseClip(15,(p,t) -> {
            float w=pulse(t,2,9,15), s=SMOOTH.between(2,7,t);
            switch (g) {
                case GUARD -> {
                    p.aim(OFF_ARM,w,-77,23,-15);
                    p.aim(MAIN_ARM,w,-41,-18,16);
                    p.rotate(TORSO,7*w,-16*w,0);
                }
                case BRACE -> {
                    pair(p,w,-69+42*s,-28+36*s,8+19*s);
                    p.rotate(TORSO,(12-20*s)*w,0,0);
                }
                case MARK -> {
                    p.aim(MAIN_ARM,w,-76-14*s,-11+6*s,4);
                    p.rotate(TORSO,0,13*w,0);
                }
                case AIM -> {
                    p.aim(MAIN_ARM,w,-83,-5,0);
                    p.aim(OFF_ARM,w,-76,34,-6);
                    p.rotate(HEAD,4*w,0,-6*w);
                }
                case SCAN -> {
                    p.aim(MAIN_ARM,w,-124,-19+18*s,11);
                    p.rotate(HEAD,-4*w,(16-32*s)*w,0);
                }
                case SIGNAL -> {
                    p.aim(MAIN_ARM,w,-132+32*s,15-25*s,35-26*s);
                    p.rotate(TORSO,0,(13-25*s)*w,0);
                }
                case PLANT -> {
                    p.aim(MAIN_ARM,w,-58+32*s,-13,0);
                    p.aim(OFF_ARM,w,-27,10,-30);
                    p.rotate(HEAD,26*w,0,0);
                    p.rotate(TORSO,15*w,-9*w,0);
                }
                case OFFER -> pair(p,w,-38-31*s,-13,0);
                case DEVOUR -> {
                    pair(p,w,-46-61*s,-17,4);
                    p.rotate(HEAD,(17-24*s)*w,0,0);
                    p.rotate(TORSO,(14-17*s)*w,0,0);
                }
                case VEIL -> {
                    p.aim(MAIN_ARM,w,-115,-29+57*s,13);
                    p.aim(OFF_ARM,w,-47,24,-10);
                    p.rotate(HEAD,9*w,12*w,0);
                }
                default -> throw new AssertionError(g);
            }
            p.rotate(VIEW,3*w,(2-4*s)*w,-4*w);
        });
    }

    private static PoseClip magic(Gesture g) {
        return new PoseClip(18,(p,t) -> {
            float w=pulse(t,2.8f,10,18), send=OUT_CUBIC.between(3,8,t), open=send*w;
            switch (g) {
                case WARP -> {
                    pair(p,w,-76+52*send,-26+32*send,6+39*send);
                    p.rotate(TORSO,13*w,-19*open,0);
                }
                case RISE -> {
                    pair(p,w,-23-30*send,0,25+49*send);
                    p.rotate(HEAD,-22*open,0,0);
                    p.lift(.14f*open);
                }
                case TRANSFORM -> {
                    pair(p,w,-46-22*send,-35+41*send,4+64*send);
                    p.rotate(HEAD,(12-22*send)*w,0,0);
                }
                case SUMMON -> {
                    pair(p,w,-36-104*send,-12+24*send,14+19*send);
                    p.rotate(HEAD,-17*open,0,0);
                }
                case LIGHTNING -> {
                    p.aim(MAIN_ARM,w,-167+81*send,0,9);
                    p.aim(OFF_ARM,w,-16,0,-42);
                    p.rotate(TORSO,9*open,16*open,0);
                }
                case STOP_TIME -> {
                    p.aim(MAIN_ARM,w,-51-76*send,-19+23*send,17);
                    p.aim(OFF_ARM,w,22,4,-38);
                    p.rotate(TORSO,-8*open,-17*open,0);
                }
                case CURSE -> {
                    p.aim(MAIN_ARM,w,-97,-2-13*send,16);
                    p.aim(OFF_ARM,w,-44-21*send,31,-5);
                    p.rotate(HEAD,7*w,0,9*w);
                }
                case WARD -> {
                    pair(p,w,-89,-19+32*send,8+12*send);
                    p.rotate(TORSO,-7*open,0,0);
                }
                case HEAL -> {
                    pair(p,w,-43-28*send,-18,2);
                    p.rotate(HEAD,13*w,0,0);
                }
                case WAVE -> {
                    p.aim(MAIN_ARM,w,-85+28*send,44-76*send,15);
                    p.aim(OFF_ARM,w,-55-30*send,28-66*send,-15);
                    p.rotate(TORSO,0,(-24+46*send)*w,0);
                }
                case PULSE -> {
                    p.aim(MAIN_ARM,w,-56-38*send,-27+23*send,10);
                    p.rotate(OFF_ARM,13*w,0,-21*w);
                    p.rotate(TORSO,8*open,9*w,0);
                }
                case ROAR -> {
                    pair(p,w,-52+83*send,-22+36*send,8+38*send);
                    p.rotate(HEAD,(14-39*send)*w,0,0);
                    p.rotate(TORSO,(14-26*send)*w,0,0);
                }
                default -> throw new AssertionError(g);
            }
            p.rotate(VIEW,4*open,-2*w,5*(w-open));
        });
    }
}
