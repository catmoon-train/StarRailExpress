package org.agmas.noellesroles.game.roles.shinjuku.client;

import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.motion.Ease;
import org.agmas.noellesroles.client.motion.FloatTrack;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet.Actor;

import static net.minecraft.util.Mth.lerp;
import static net.minecraft.util.Mth.sin;
import static org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuActorPose.Sign.*;

/** 两个视角共用的动作采样。只读当前动作和经过时间，切招或精防时不会排队播放上一个动作。 */
final class ShinjukuActorPose {
    enum Sign { FIST, OPEN, CLAW, POINT, BLADE, CROSS, SHRINE, PINCH, BOW, SHADOW }

    /** 相对肩线的腕部目标：向外、向上、向前；右手为正，左手镜像。 */
    static final class Hand {
        final int side;
        final boolean lower;
        float out, up, reach, pitch, yaw, roll, elbow;
        Sign sign = FIST;

        Hand(int side, boolean lower) {
            this.side = side;
            this.lower = lower;
        }

        void to(float weight, Sign shape, float x, float y, float z, float rx, float ry, float rz) {
            out = lerp(weight, out, x);
            up = lerp(weight, up, y);
            reach = lerp(weight, reach, z);
            pitch = lerp(weight, pitch, rx);
            yaw = lerp(weight, yaw, ry);
            roll = lerp(weight, roll, rz);
            if (weight > .32f) sign = shape;
        }
    }

    final Hand right = new Hand(1, false), left = new Hand(-1, false);
    final Hand extraRight = new Hand(1, true), extraLeft = new Hand(-1, true);
    final Actor actor;
    final boolean four;
    final float time, age, walk, step, breath;
    float twist, lean, tilt, dip, stride, lunge, head, flinch, knee, kick, dash, guard;

    ShinjukuActorPose(Actor actor, float age, float time, float speed, float distance, boolean crouching) {
        this.actor = actor;
        four = actor.sukuna() && actor.evolved();
        this.time = time;
        this.age = age;
        walk = Mth.clamp(speed, 0, 1);
        step = distance * .74f;
        breath = sin(time * (actor.hp() < 45 ? .28f : .155f));
        stride = sin(step) * walk;
        dip = (crouching ? 2 : 0) + .38f * walk * Math.abs(sin(step)) - .1f * breath;
        twist = -9 + 12 * stride;
        lean = 5 + 9 * walk + breath;
        head = 2 * breath;
        float sway = .26f * breath;
        right.to(1, FIST, 5.2f, -2.7f + sway, 4.7f + stride * 2, -37, 32, 12);
        left.to(1, actor.sukuna() ? CLAW : FIST, 4.9f, -1.6f - sway, 6 - stride * 2, -48, 37, 9);
        if (actor.sukuna()) {
            right.to(.7f, CLAW, 6.1f, -5, 3.8f, -59, 52, 22);
            left.to(.45f, OPEN, 5.6f, -2.2f, 6, -34, 30, 20);
        }
        if (four) {
            right.to(1, CLAW, 4.7f, -.6f + sway, 6.5f + stride, -38, 48, 16);
            left.to(1, OPEN, 4.4f, -.1f - sway, 6.8f - stride, -32, 29, 15);
            extraRight.to(1, FIST, 9.1f, -7.5f + sway, 4 - stride, -61, 32, 14);
            extraLeft.to(1, CLAW, 9, -7 - sway, 4.4f + stride, -54, 37, 15);
        }
        switch (actor.pose()) {
            case 1, 2, 3, 4, 5 -> melee(actor.pose());
            case 6, 11, 22 -> block(actor.pose());
            case 7 -> {
                dash = pulse(.65f, 4.2f, 8);
                if (actor.sukuna()) {
                    body(dash, -27, 49, 12, 3.3f, 1.5f);
                    right.to(dash, CLAW, 7.2f, -6.5f, -6, -135, 32, 5);
                    left.to(dash, BLADE, 3.7f, -.7f, 6.2f, -33, 54, 18);
                } else {
                    body(dash, 32, 26, -13, 1.5f, .65f);
                    right.to(dash, CROSS, 3.3f, 1.2f, 5.5f, -12, 9, -6);
                    left.to(dash, OPEN, 8.3f, -5, -5.8f, -117, 24, 31);
                }
            }
            case 8 -> {
                float heal = pulse(4, 17, 20);
                body(heal, 0, 13, 0, 1, 0);
                head += 16 * heal;
                right.to(heal, OPEN, 2.4f, -2 + sway, 3.6f, -9, 149, -61);
                left.to(heal, OPEN, 2.2f, -5 + sway, 3, -15, 137, -65);
            }
            case 9, 10, 12, 13, 14, 16, 17, 18 -> cast(actor.pose());
            case 15 -> {
                float stop = smooth(0, 2, age);
                body(stop, 18, -3, 0, .3f, 0);
                right.to(stop, OPEN, 5, -.8f + sway, 9, -5, 0, 4);
                left.to(stop, FIST, 4, -5, 2.6f, -87, 47, 8);
            }
            case 19 -> charge();
            case 20 -> {
                float seal = pulse(4, 16, 20);
                body(seal, 0, 1, 0, .1f, 0);
                head += (13 - 21 * smooth(3, 9, age)) * seal;
                if (actor.sukuna()) shrine(seal);
                else {
                    right.to(seal, CROSS, 1.75f, .8f + sway, 5.4f, 4, 10, 7);
                    left.to(seal, OPEN, 5, -6.2f, 2.7f, -114, 55, 25);
                }
            }
            case ShinjukuNet.INTRO_POSE -> opening();
            case ShinjukuNet.EXECUTE -> execute();
            case ShinjukuNet.FALL -> fall();
            case 21 -> {
                flinch = pulse(.55f, 1.25f, 4);
                body(flinch, -32, -19, 13, 1.8f, -1.5f);
                head -= 23 * flinch;
                right.to(flinch, CLAW, 8, -3, 1.7f, -75, 38, 21);
                left.to(flinch, OPEN, 7, .8f, 4, -21, 41, -21);
            }
            default -> { }
        }
        if (four) secondary();
    }

    // 击中拍和收势与原有出拳窗口对齐，独立于帧率与左右手绘制次数。
    private static final FloatTrack JAB = punch(.7f, 1.7f), HEAVY = punch(1.3f, 2.5f);

    private static FloatTrack punch(float windup, float contact) {
        return new FloatTrack(0).to(windup, 0, Ease.HOLD).to(contact, 1, Ease.OUT_CUBIC)
                .to(3.35f, 1, Ease.HOLD).to(6, 0, Ease.SMOOTH);
    }

    private static float smooth(float start, float end, float t) {
        return Ease.SMOOTH.between(start, end, t);
    }

    private float pulse(float rise, float hold, float end) {
        return smooth(0, rise, age) * (1 - smooth(hold, end, age));
    }

    private void body(float w, float turn, float bend, float roll, float sink, float forward) {
        twist = lerp(w, twist, turn);
        lean = lerp(w, lean, bend);
        tilt = lerp(w, tilt, roll);
        dip = lerp(w, dip, sink);
        lunge = lerp(w, lunge, forward);
    }

    /** 六刻的体术分为拉回、击出、短暂停顿与卸力；第三段直接接下一招时不保留膝顶。 */
    private void melee(int kind) {
        boolean heavy = kind >= 4;
        float wind = pulse(heavy ? 1.3f : .8f, 1.4f, 3);
        float hit = (heavy ? HEAVY : JAB).sample(age);
        body(wind, kind == 2 ? 18 : -24, 11, -5, heavy ? 2.3f : 1, -.65f);
        right.to(wind, FIST, 6, -2, 2.6f, -51, 36, 4);
        left.to(wind, FIST, 3.8f, .2f, 6, -29, 22, 6);
        switch (kind) {
            case 1, 5 -> {
                body(hit, heavy ? 36 : 24, heavy ? 17 : 10, 4, .8f, heavy ? 2 : 1);
                right.to(hit, FIST, heavy ? 5.6f : 4.8f, .65f, 10.4f, -87, -13, -5);
                left.to(hit, FIST, 4.6f, -1.3f, 3.2f, -33, 35, 18);
            }
            case 2 -> {
                body(hit, -49, 8, -13, 1, 1.4f);
                left.elbow = hit;
                left.to(hit, FIST, 1.5f, 1, 4, -52, 84, 48);
                right.to(hit, FIST, 3.2f, -2, 4, -26, 55, 38);
            }
            case 3 -> {
                knee = hit;
                body(hit, -14, 16, 6, -.2f, 1.5f);
                right.to(hit, FIST, 7, -5, -2, -89, 11, -15);
                left.to(hit, OPEN, 3.8f, .6f, 8, -28, 12, 8);
            }
            case 4 -> {
                knee = wind;
                kick = hit;
                body(hit, -26, -24, -18, 1.1f, .6f);
                right.to(hit, OPEN, 9, -4, -2, -105, 25, -25);
                left.to(hit, FIST, 4, -.4f, 4.6f, -43, 50, 20);
            }
            default -> { }
        }
    }

    private void opening() {
        float t = age - (actor.sukuna() ? 0 : 19);
        float show = smooth(-2, 8, t) * (1 - smooth(24, 49, t));
        body(show, actor.sukuna() ? -18 : 12, 1, actor.sukuna() ? -4 : 4, 0, 0);
        head += 12 * (1 - smooth(0, 12, t)) - 5 * show;
        right.to(show, actor.sukuna() ? BLADE : CROSS, 3.6f, 1.3f, 5.2f, -9, 13, -4);
        left.to(show, OPEN, 5.1f, -7.3f, 1.1f, -125, 45, 18);
    }

    private void execute() {
        float gather = smooth(0, 9, age);
        float draw = smooth(10, 21, age);
        float release = smooth(22, 25, age);
        float settle = smooth(37, 51, age);
        float follow = smooth(25, 29, age) * (1 - settle);
        if (actor.sukuna()) {
            body(gather, -12, 5, 0, .8f, 0);
            shrine(gather);
            body(draw, -54, 13, -10, 1.9f, -.8f);
            right.to(draw, BLADE, 9, 4, 2, -62, -21, -11);
            left.to(draw, CLAW, 3, -2, 6, -36, 40, 24);
            body(release, 34, 17, 6, 2.4f, 2.6f);
            right.to(release, BLADE, 2, 1.8f, 10.2f, -71, 13, 12);
            left.to(release, OPEN, 8, -5, -2.6f, -119, 48, 11);
            // 斩线越过目标后继续送肩压腕，最后收回手印。
            body(follow, 58, 10, 10, 1.65f, 1.86f);
            right.to(follow, BLADE, -3.7f, -2.1f, 7.3f, -102, 54, 59);
        } else {
            body(gather, -4, 0, -5, .5f, 0);
            float spread = 7.2f - 6.1f * draw;
            right.to(gather, PINCH, spread, .35f, 6, -11, 66, 13);
            left.to(gather, CLAW, spread, -.6f, 6.4f, -19, 61, 9);
            body(release, 21, -8, 1, .45f, -.6f);
            right.to(release, POINT, 3.3f, 1, 10.3f, -84, -4, -12);
            left.to(release, OPEN, 7, -6, .3f, -127, 62, -33);
            body(follow, 29, -13, -3, 1.1f, -1.05f);
            right.to(follow, OPEN, 4, 1.25f, 9.4f, -74, 16, -29);
            left.to(follow, CLAW, 8, -4.6f, -2, -128, 42, -18);
        }
        body(settle, -16, 1, 0, 0, 0);
        right.to(settle, OPEN, 6, -7, 2, -126, 42, 14);
        left.to(settle, FIST, 5, -6, 2.2f, -92, 29, 11);
        head += 12 * draw - 16 * release + 12 * settle;
    }

    float collapse, launch;
    private void fall() {
        float stagger = smooth(0, 12, age);
        float hit = smooth(ShinjukuNet.FINISH_HIT - .5f, ShinjukuNet.FINISH_HIT + 1.5f, age);
        // 先停两刻读清切点，再被推离重心；脚离地后才翻倒，落地有很短的回弹。
        float flight = smooth(33, 46, age);
        launch = sin(flight * Mth.PI) * (actor.sukuna() ? 4.3f : 2.4f)
                + .72f * pulseAfterLanding(age);
        collapse = smooth(34, 46, age);
        body(stagger, -14, 24, 9, 3.2f, .3f);
        body(hit, 8, -23 + 24 * collapse, -7, 1.4f, -1.3f);
        head += 16 * stagger - 32 * hit + 16 * collapse;
        flinch = hit * (1 - collapse);
        right.to(stagger, CLAW, 1, -4, 4, -49, 123, -25);
        left.to(stagger, OPEN, 5, -7, 2, -134, 22, 0);
        right.to(hit, OPEN, 8, -5, 2, -124, 73, 24);
        left.to(hit, OPEN, 9, -6, 3, -127, 38, -32);
    }

    private static float pulseAfterLanding(float age) {
        return smooth(46, 47, age) * (1 - smooth(47, 49, age));
    }

    private void block(int kind) {
        guard = kind == 22 ? pulse(.55f, 2.3f, 6) : smooth(0, 1.3f, age);
        boolean spread = kind == 11;
        body(guard, spread ? -17 : 6, 13, kind == 22 ? 13 : 0, 1.7f, 0);
        Sign shape = kind == 6 ? FIST : OPEN;
        right.to(guard, shape, spread ? 6.6f : 2, -.3f, 5.7f, -21, 19, spread ? -26 : 40);
        left.to(guard, shape, spread ? 6.6f : 1.8f, .4f, 7.8f, -16, 17, spread ? -26 : 43);
    }

    private void shrine(float w) {
        right.to(w, SHRINE, .72f, -.8f, 6.1f, 0, 79, 0);
        left.to(w, SHRINE, .72f, -.8f, 6.1f, 0, 79, 0);
    }

    private void bow(float w, float draw) {
        body(w, -23, 3, -3, .8f, 0);
        left.to(w, BOW, 4, 0, 6 + 4 * draw, -3, -22, -9);
        right.to(w, PINCH, .7f + 4 * draw, -.1f, 6 - 3 * draw, -67, 55, 27);
    }

    private void charge() {
        float hold = smooth(0, 3.8f, age);
        float progress = smooth(0, Math.max(actor.need(), 1), actor.charge() + age - actor.age());
        body(hold, 0, 7, 0, 1 + .6f * progress, 0);
        head += 11 * hold;
        if (actor.sukuna()) {
            if (actor.held() == 3) bow(hold, progress);
            else shrine(hold);
        } else {
            float spread = 5 - 3.3f * progress;
            right.to(hold, PINCH, spread, -.4f, 6, -21, 61, 11);
            left.to(hold, CLAW, spread, -1.9f, 6, -37, 58, 18);
        }
    }

    private void cast(int kind) {
        float wind = pulse(1.7f, 2.3f, 4.6f);
        float release = smooth(1.65f, 3.3f, age) * (1 - smooth(6, 10, age));
        float hold = 1 - smooth(6, 10, age);
        switch (kind) {
            case 9 -> {
                body(wind, -20, 2, 4, 0, 0);
                right.to(wind, BLADE, 8, 1.4f, 6.4f, -55, 17, -8);
                body(release, 29, 6, -5, .55f, .5f);
                right.to(release, BLADE, 1, -.5f, 8, -65, 29, 32);
            }
            case 10 -> {
                body(wind, 0, 13, 0, 1, 0);
                right.to(wind, BLADE, -.4f, 1, 7, -25, 30, 40);
                left.to(wind, BLADE, -.4f, .45f, 5, -25, 30, 40);
                body(release, 0, 9, 0, 1, 1);
                right.to(release, CLAW, 8, 1, 8, -55, -22, -27);
                left.to(release, CLAW, 8, -3, 8, -80, -22, 24);
            }
            case 12 -> {
                float summon = pulse(3, 10, 14);
                body(summon, -5, 18, 0, 2.5f, .7f);
                right.to(summon, SHADOW, .9f, -2, 7.3f, -50, 65, 55);
                left.to(summon, SHADOW, .7f, -2, 5, -47, 68, 51);
            }
            case 13 -> {
                bow(hold, 1);
                right.to(release, OPEN, 8, 1.1f, .7f, -39, 43, -49);
            }
            case 14 -> {
                shrine(hold);
                body(release, 24, 8, 5, .7f, 1);
                right.to(release, BLADE, 4.6f, 0, 10, -86, -21, 0);
                left.to(release, SHRINE, 2.6f, -1, 4, 2, 35, 8);
            }
            case 16 -> {
                body(wind, -20, 9, 0, 1, 0);
                left.to(wind, OPEN, 4, .3f, 9, -26, -8, 0);
                body(release, 22, -5, 2, 1, -.7f);
                left.to(release, CLAW, 3.4f, -.1f, 4, -29, 142, 20);
            }
            case 17, 18 -> {
                boolean purple = kind == 18;
                right.to(purple ? hold : wind, PINCH, 1.8f, .4f, 5, -24, 6, 7);
                if (purple) left.to(hold, BLADE, 2, -2.5f, 6, -15, 57, 48);
                body(release, 20, purple ? -7 : 3, -4, .3f, 0);
                right.to(release, purple ? BLADE : POINT, 4.4f, .1f, 9.7f, -78, -16, 4);
            }
            default -> { }
        }
    }

    /** 受肉副臂按持续施法槽判断，不随上臂的插入体术或短受击切掉咏唱。 */
    private void secondary() {
        if (actor.pose() == ShinjukuNet.EXECUTE) {
            float seal = pulse(7, 29, 47);
            extraRight.to(seal, SHRINE, .72f, -5.6f, 5.3f, 0, 79, 0);
            extraLeft.to(seal, SHRINE, .72f, -5.6f, 5.3f, 0, 79, 0);
        } else if (actor.pose() == ShinjukuNet.FALL) {
            extraRight.to(1, OPEN, 7, -10, 2.6f, -131, 10, 10);
            extraLeft.to(1, CLAW, 7, -10, 2, -121, 35, 35);
        } else if (actor.pose() == 20) {
            float w = pulse(6, 16, 20);
            extraRight.to(w, SHADOW, 7.8f, -5.8f, 4, -22, 38, -14);
            extraLeft.to(w, SHADOW, 7.8f, -5.8f, 4, -22, 38, -14);
        } else if (actor.held() == 3 || actor.held() == 4 || actor.pose() == 14) {
            float w = actor.pose() == 14 ? 1 - smooth(6, 10, age) : smooth(0, 3, actor.charge() + age - actor.age());
            extraRight.to(w, SHRINE, .7f, -6.2f, 5, 0, 80, 0);
            extraLeft.to(w, SHRINE, .7f, -6.2f, 5, 0, 80, 0);
        } else {
            extraRight.to(guard, OPEN, 4, -4.7f, 6, -9, 0, 4);
            extraLeft.to(guard, OPEN, 4, -4.7f, 6, -9, 0, 4);
            extraRight.to(dash + flinch, CLAW, 8, -8, -4, -131, 0, 0);
            extraLeft.to(dash + flinch, CLAW, 8, -7, -4, -135, 0, 0);
        }
    }
}
