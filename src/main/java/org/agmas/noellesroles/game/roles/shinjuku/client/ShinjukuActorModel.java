package org.agmas.noellesroles.game.roles.shinjuku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuActorMesh.Section;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuActorMesh.Tile;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuActorPose.Hand;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuActorPose.Sign;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static net.minecraft.util.Mth.lerp;
import static org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuActorPose.Sign.*;

/** 脚底为原点，向前为 -Z，右侧为 +X。第三人称骨长、近景手模统一使用模型像素。 */
final class ShinjukuActorModel {
    private static final Tile SKIN = new Tile(224, 0, 32, 64), HAIR = new Tile(96, 0, 32, 64),
            ROOT = new Tile(192, 0, 32, 64), CLOTH = new Tile(0, 128, 32, 64),
            BLACK = new Tile(192, 160, 32, 32), GOLD = new Tile(224, 128, 32, 32),
            DIGIT = new Tile(192, 128, 16, 32);
    private static final ShinjukuActorMesh FACE = face(0, 0), EVOLVED = face(128, 0),
            BLINK = face(128, 192), EVOLVED_BLINK = face(192, 192),
            CROWN = new ShinjukuActorMesh(ROOT, new Section(4.9f, 6, 5.6f),
                    new Section(5.9f, 6.7f, 6.3f), new Section(6.6f, 4.9f, 4.5f)),
            LOCK = ShinjukuActorMesh.rooted(HAIR, new Section(0, 1, 1), new Section(.48f, .8f, .65f, .08f),
                    new Section(1, .035f, .035f, .32f)),
            EAR = column(SKIN, .72f), NECK = column(SKIN, 1),
            SHOULDER = new ShinjukuActorMesh(new Tile(64, 192, 32, 64),
                    new Section(-.55f, .52f, .5f), new Section(-.08f, 1, 1),
                    new Section(.29f, .91f, .89f), new Section(.55f, .42f, .48f)),
            LAPEL = column(new Tile(0, 128, 24, 47), .78f),
            COAT = torso(new Tile(0, 64, 64, 64), CLOTH, new Tile(64, 64, 64, 64)),
            INCARNATE = torso(new Tile(128, 64, 64, 64), SKIN, new Tile(0, 192, 64, 64)),
            COLLAR = column(new Tile(192, 64, 64, 32), .92f), BELT = column(new Tile(192, 96, 64, 32), 1.04f),
            HEM = column(new Tile(96, 192, 32, 64), 1.28f), KNOT = column(new Tile(160, 160, 32, 32), .88f),
            TRIM = column(BLACK, 1), SLEEVE = limb(CLOTH, .97f), BICEPS = limb(new Tile(64, 192, 32, 64), .78f),
            FOREARM = limb(new Tile(32, 128, 32, 64), .65f), THIGH = limb(new Tile(64, 128, 32, 64), 1.08f),
            SHIN = limb(new Tile(96, 128, 32, 64), .7f),
            SHOE = new ShinjukuActorMesh(new Tile(128, 128, 32, 64), new Section(-1.32f, 3.2f, 4.6f, -.7f),
                    new Section(-.6f, 3.32f, 4.72f, -.7f), new Section(.78f, 2.9f, 3, 0)),
            PALM = new ShinjukuActorMesh(SKIN, SKIN, new Tile(160, 128, 32, 32),
                    new Section(-.32f, 1.6f, 1.45f), new Section(.75f, 2.2f, 1.28f), new Section(1.86f, 2.32f, 1.06f)),
            FINGER = ShinjukuActorMesh.rooted(DIGIT, new Section(-.5f, .94f, .94f), new Section(.5f, 1, 1)),
            TIP = new ShinjukuActorMesh(DIGIT, DIGIT, new Tile(208, 128, 16, 32),
                    new Section(-.5f, 1, 1), new Section(.31f, .93f, .91f), new Section(.5f, .61f, .62f)),
            RIM = column(GOLD, 1), BEAD = new ShinjukuActorMesh(GOLD, new Section(-.5f, .48f, .48f),
                    new Section(0, 1, 1), new Section(.5f, .48f, .48f));

    private static ShinjukuActorMesh face(int u, int v) {
        return new ShinjukuActorMesh(new Tile(u, v, 64, 64), new Tile(64, 0, 32, 64), ROOT,
                new Section(0, 3.2f, 3.9f, -.8f), new Section(.78f, 4.93f, 5.3f, -.24f),
                new Section(2.36f, 6.05f, 5.99f), new Section(4.65f, 6.29f, 5.95f),
                new Section(6, 5.82f, 5.5f));
    }

    private static ShinjukuActorMesh torso(Tile front, Tile side, Tile back) {
        return new ShinjukuActorMesh(front, side, back, new Section(-.4f, 6.5f, 4.1f),
                new Section(3, 6.15f, 3.86f), new Section(7.7f, 8.25f, 4.7f, -.17f),
                new Section(9.2f, 7.7f, 4.2f), new Section(9.9f, 4.6f, 3.5f));
    }

    private static ShinjukuActorMesh column(Tile tile, float width) {
        return new ShinjukuActorMesh(tile, new Section(-.5f, width, width), new Section(.5f, 1, 1));
    }

    private static ShinjukuActorMesh limb(Tile tile, float cuff) {
        return new ShinjukuActorMesh(tile, new Section(-.5f, cuff, cuff), new Section(.13f, 1.06f, 1.07f),
                new Section(.41f, 1, 1), new Section(.5f, .78f, .78f));
    }

    private final PoseStack stack;
    private final VertexConsumer out;
    private final ShinjukuActorPose pose;
    private final int light, overlay;
    private final boolean sukuna;

    ShinjukuActorModel(PoseStack stack, VertexConsumer out, int light, ShinjukuActorPose pose) {
        this.stack = stack;
        this.out = out;
        this.pose = pose;
        this.light = light;
        this.overlay = pose.flinch > .68f ? OverlayTexture.pack(0f, true) : OverlayTexture.NO_OVERLAY;
        this.sukuna = pose.actor.sukuna();
    }

    void body(float yaw, float pitch) {
        if (pose.collapse > 0 || pose.launch > 0) {
            stack.translate(0, (sukuna ? 5.5f : 5f) * pose.collapse + pose.launch, 4.3f * pose.collapse);
            stack.mulPose(Axis.XP.rotationDegrees(88 * pose.collapse));
        }
        float hips = 12.8f - pose.dip;
        stack.translate(0, hips, -pose.lunge);
        leg(1, hips);
        leg(-1, hips);
        stack.pushPose();
        stack.mulPose(Axis.ZP.rotationDegrees(pose.tilt));
        stack.mulPose(Axis.XP.rotationDegrees(-pose.lean));
        stack.mulPose(Axis.YP.rotationDegrees(pose.twist));
        costume();
        stack.pushPose();
        stack.translate(0, 10.1f, -.17f);
        stack.mulPose(Axis.YP.rotationDegrees(-yaw - .8f * pose.twist));
        stack.mulPose(Axis.XP.rotationDegrees(.78f * pose.lean - Mth.clamp(pitch, -46, 45) - pose.head));
        head();
        stack.popPose();
        stack.translate(0, 8.35f, 0);
        arm(pose.right);
        arm(pose.left);
        if (pose.four) {
            arm(pose.extraRight);
            arm(pose.extraLeft);
        }
        stack.popPose();
        if (sukuna) wheel();
    }

    private void costume() {
        stack.pushPose();
        if (pose.four) stack.scale(1.13f, 1, 1.09f);
        draw(pose.four ? INCARNATE : COAT);
        part(NECK, 0, 9.96f, 0, 3.2f, 2.5f, 3.15f);
        if (!sukuna) {
            part(COLLAR, 0, 9.26f, .09f, 5.63f, 2.09f, 5.34f);
            part(TRIM, 0, 10.28f, .09f, 5.69f, .21f, 5.42f);
            // 斜襟高领的包边和立扣随躯干一起转动。
            bone(TRIM, new Vector3f(-2.12f, 10.15f, -2.65f), new Vector3f(.7f, 8.52f, -2.46f), .19f);
            part(BEAD, -1.59f, 9.64f, -2.68f, .41f, .41f, .24f);
        } else if (!pose.four) {
            for (int s = -1; s <= 1; s += 2) {
                stack.pushPose();
                stack.translate(s * 2.32f, -.68f, 1.25f);
                stack.mulPose(Axis.ZP.rotationDegrees(s * (7 + 4 * pose.stride)));
                stack.mulPose(Axis.XP.rotationDegrees(-16 - 34 * pose.walk - 32 * pose.dash));
                part(HEM, 0, -3.1f, 0, 3.85f, 6.9f, .62f);
                stack.popPose();
            }
        }
        part(BELT, 0, .35f, 0, 7.23f, 2.05f, 4.62f);
        part(KNOT, -1.65f, .42f, -2.37f, 1.4f, 1, .76f);
        if (sukuna && !pose.four) {
            // 两片衣襟顺胸口收拢，外层比内层稍高，防止互相穿插闪烁。
            bone(LAPEL, new Vector3f(-2.32f, 9.38f, -1.95f), new Vector3f(.22f, 5.86f, -2.13f), .48f);
            bone(TRIM, new Vector3f(2.18f, 9.45f, -2.19f), new Vector3f(-1.6f, 1.53f, -2.18f), .31f);
        }
        stack.pushPose();
        stack.translate(-1.65f, .3f, -2.45f);
        stack.mulPose(Axis.ZP.rotationDegrees(-15 - 8 * pose.stride));
        stack.mulPose(Axis.XP.rotationDegrees(-20 * pose.dash));
        part(KNOT, 0, -1.84f, 0, .76f, 3.65f, .28f);
        stack.popPose();
        stack.popPose();
    }

    private void head() {
        boolean shut = pose.collapse > .3f || pose.flinch > .6f || (pose.actor.pose() == 0 && pose.time % 87 < 2);
        boolean changed = pose.actor.evolved();
        int faceLight = LightTexture.pack(Math.max(10, LightTexture.block(light)), LightTexture.sky(light));
        if (!sukuna) {
            GojoHead.draw(stack, out, faceLight, overlay, shut, changed, pose);
            return;
        }
        ShinjukuActorMesh face = shut ? (changed ? EVOLVED_BLINK : BLINK) : (changed ? EVOLVED : FACE);
        face.draw(stack.last(), out, faceLight, overlay, -1);
        draw(CROWN);
        for (int s = -1; s <= 1; s += 2) {
            part(EAR, 3 * s, 2.6f, -.2f, .78f, 1.64f, 1.05f);
            lock(2.77f * s, 5, -1.4f, 1.35f, 2.9f, -155, 9 * s);
            lock(2.44f * s, 4.9f, 1.7f, 2, 3.65f, 148, 14 * s);
        }
        // 发根、额前碎发、后枕分层；偏分和错开的发梢避免正面呈一排等高锯齿。
        float bend = 1.7f * pose.breath + 12 * pose.dash + 5 * pose.flinch;
        for (int i = -3; i <= 3; i++) {
            float outside = Math.abs(i) / 3f;
            float sweep = (i % 2 == 0 ? 5 : -5);
            float height = 3.54f - .98f * outside + .024f * sweep;
            lock(i * .83f, 5.38f, -1.95f, 1.85f, height,
                    28 + sweep + bend, -i * 13 - 3);
            lock(i * .85f, 5.55f, .12f, 1.83f, height + .42f,
                    23 + bend - sweep, -i * 17 - 9);
            if (Math.abs(i) == 3) {
                float fringe = 1.17f + outside * 1.28f + (i == -1 ? .85f : 0);
                lock(i * .89f, 5.95f, -2.86f, 1.26f, fringe, -164 + sweep * .45f, 18 - i * 6);
            }
        }
        for (int i = -2; i <= 2; i++) {
            lock(i * 1.12f, 4.8f, 2.1f, 2.1f, 2.76f, 56 + bend, -i * 24);
            lock(i * 1.14f, 4.2f, 2.34f, 1.75f, 2.25f, 123 + bend, i * 14);
        }
    }

    private void lock(float x, float y, float z, float size, float length, float pitch, float roll) {
        stack.pushPose();
        stack.translate(x, y, z);
        stack.mulPose(Axis.ZP.rotationDegrees(roll));
        stack.mulPose(Axis.XP.rotationDegrees(pitch));
        stack.scale(size, length, size);
        draw(LOCK);
        stack.popPose();
    }

    /** 八柄法轮的转速和外缘三枚嵌珠分别表示适应速度与已完成次数。 */
    private void wheel() {
        int stage = pose.actor.adaptation();
        stack.pushPose();
        stack.translate(-.12f * pose.tilt, 20.7f + .28f * pose.breath - 2 * pose.dash, -.17f * pose.lean);
        stack.mulPose(Axis.XP.rotationDegrees(-72));
        stack.pushPose();
        stack.mulPose(Axis.ZP.rotationDegrees(pose.time * (1.3f + .8f * stage)
                + (pose.actor.pose() == 12 ? 12 * pose.age : 0)));
        part(BEAD, 0, 0, 0, 1.8f, 1.8f, 1.3f);
        for (int i = 0; i < 8; i++) {
            part(RIM, 0, 2.15f, 0, .36f, 4.2f, .32f);
            part(RIM, 0, 4.77f, 0, .54f, 1.25f, .55f);
            part(BEAD, 0, 5.41f, 0, .94f, .96f, .95f);
            for (int j = 0; j < 3; j++) {
                stack.mulPose(Axis.ZP.rotationDegrees(15));
                part(RIM, 0, 4.1f, 0, 1.22f, .48f, .52f);
            }
        }
        stack.popPose();
        for (int i = 0; i < 3; i++) {
            stack.pushPose();
            stack.translate(1.35f * (i - 1), 4, -.76f);
            stack.scale(1.08f, 1, 1.06f);
            BEAD.draw(stack.last(), out, i < stage ? LightTexture.FULL_BRIGHT : light, overlay,
                    i < stage ? 0xFFFFF8D1 : 0xFF493854);
            stack.popPose();
        }
        stack.popPose();
    }

    /** 两节等长骨的弯曲平面由肘或膝的朝向确定；关节与两端重合，出招时不会断开。 */
    private static Vector3f joint(Vector3f start, Vector3f end, Vector3f pole, float length) {
        Vector3f axis = new Vector3f(end).sub(start);
        float sq = axis.lengthSquared();
        pole.fma(-pole.dot(axis) / Math.max(.001f, sq), axis);
        float offset = Mth.sqrt(Math.max(0, length * length - .25f * sq) / Math.max(.001f, pole.lengthSquared()));
        return axis.mul(.5f).add(start).fma(offset, pole);
    }

    private void leg(int side, float hips) {
        float stride = side * pose.stride;
        float lift = Math.max(0, Mth.cos(pose.step) * side) * pose.walk * 2.64f;
        Vector3f hip = new Vector3f(side * 1.85f, 0, 0);
        Vector3f foot = new Vector3f(side * (2.65f + .4f * pose.guard), 1.32f + lift - hips,
                side * 1.1f + 4.5f * stride + pose.lunge);
        if (side > 0) {
            foot.lerp(new Vector3f(2, -3, -3.6f), pose.knee);
            foot.lerp(new Vector3f(-.6f, 4.6f, -11.2f), pose.kick);
            foot.lerp(new Vector3f(2.75f, -6.2f, 8.4f), pose.dash);
        } else {
            foot.lerp(new Vector3f(-2, -7, -4.7f), pose.dash);
        }
        Vector3f knee = joint(hip, foot, new Vector3f(side * .24f, .28f, -1), 5.92f);
        bone(THIGH, hip, knee, 3.81f);
        bone(SHIN, knee, foot, 3.58f);
        stack.pushPose();
        stack.translate(foot.x, foot.y, foot.z);
        stack.mulPose(Axis.YP.rotationDegrees(-side * 9));
        if (side > 0) stack.mulPose(Axis.XP.rotationDegrees(54 * pose.kick - 32 * pose.knee - 40 * pose.dash));
        draw(SHOE);
        stack.popPose();
    }

    private void arm(Hand hand) {
        int side = hand.side;
        Vector3f shoulder = new Vector3f(side * (hand.lower ? 3.65f : pose.four ? 4.98f : 4.54f),
                hand.lower ? -4 : 0, hand.lower ? .95f : 0);
        Vector3f wrist = new Vector3f(side * hand.out, hand.up, -hand.reach);
        Vector3f pole = new Vector3f(side * (hand.lower ? 1 : .48f), -.98f, .45f);
        Vector3f elbow = joint(shoulder, wrist, pole, hand.lower ? 4.85f : 5.3f);
        if (hand.elbow > 0) elbow.lerp(new Vector3f(side * 6.3f, .75f, -5.3f), hand.elbow);
        bone(pose.four ? BICEPS : SLEEVE, shoulder, elbow, hand.lower ? 2.8f : 3.32f);
        if (pose.four) {
            float size = hand.lower ? 2.95f : 3.62f;
            part(SHOULDER, shoulder.x - side * .43f, shoulder.y, shoulder.z, size, size, size);
        }
        bone(FOREARM, elbow, wrist, hand.lower ? 2.41f : 2.75f);
        palm(hand, wrist, hand.lower ? .93f : 1);
    }

    void hands() {
        if (pose.four) {
            nearArm(pose.extraRight);
            nearArm(pose.extraLeft);
        }
        nearArm(pose.right);
        nearArm(pose.left);
        if (pose.knee + pose.kick > .02f) {
            float raise = Math.max(pose.knee, pose.kick);
            Vector3f knee = new Vector3f(2.2f, -12 + 6 * raise, -9);
            Vector3f foot = new Vector3f(1, -13 + 10 * pose.kick, -9 - 5 * pose.kick);
            bone(THIGH, new Vector3f(3.2f, -12, -3), knee, 3.7f);
            bone(SHIN, knee, foot, 3.56f);
            stack.pushPose();
            stack.translate(foot.x, foot.y, foot.z);
            stack.mulPose(Axis.XP.rotationDegrees(51 * pose.kick));
            draw(SHOE);
            stack.popPose();
        }
    }

    /** 近景肘部固定在画面下沿之外，沿用同一手腕轨迹、翻腕和逐指关节，不影响瞄准。 */
    private void nearArm(Hand h) {
        float depth = 9 + Math.max(0, h.reach) * .63f;
        float move = h.sign == SHRINE ? 0 : .061f * pose.twist * Math.max(0, h.reach) / 9;
        float x = h.side * h.out - move;
        float y = -4.65f + h.up * .39f + .16f * pose.stride * h.side - .42f * pose.flinch;
        if (h.lower) {
            y = -7.8f + .12f * h.out + .2f * pose.breath;
            depth += 1.28f;
        }
        Vector3f wrist = new Vector3f(x, y, -depth);
        Vector3f elbow = new Vector3f(h.side * (h.lower ? 12 : 9.25f), -9.5f, -3.8f);
        if (h.elbow > 0) elbow.lerp(new Vector3f(-2.2f, -3, -13), h.elbow);
        float width = h.lower ? 2.52f : 3.02f;
        bone(FOREARM, elbow, wrist, width);
        // 贴合前臂锥度的双咒环 / 袖口折边，不随手指弯曲。
        Vector3f axis = new Vector3f(wrist).sub(elbow);
        if (axis.lengthSquared() > .001f) {
            stack.pushPose();
            stack.translate(wrist.x, wrist.y, wrist.z);
            stack.mulPose(new Quaternionf().rotationTo(0, -1, 0, axis.x, axis.y, axis.z));
            float taper = .65f + .41f * 1.55f / ((axis.length() + .93f) * .63f);
            float band = width * (taper + .05f);
            part(TRIM, 0, 1.05f, 0, band, sukuna ? .29f : .52f, band);
            if (sukuna) part(TRIM, 0, 1.72f, 0, band + .15f, .15f, band + .15f);
            stack.popPose();
        }
        if (h.elbow > 0) bone(pose.four ? BICEPS : SLEEVE, new Vector3f(-10, -11, -3.8f), elbow, 3.34f);
        palm(h, wrist, h.lower ? .92f : 1.13f);
    }

    private void palm(Hand h, Vector3f wrist, float size) {
        stack.pushPose();
        stack.translate(wrist.x, wrist.y, wrist.z);
        stack.mulPose(Axis.YP.rotationDegrees(h.side * h.yaw));
        stack.mulPose(Axis.XP.rotationDegrees(h.pitch));
        stack.mulPose(Axis.ZP.rotationDegrees(h.side * h.roll));
        stack.scale(size, size, size);
        draw(PALM);
        for (int i = 0; i < 4; i++) finger(h.side, h.sign, i);
        stack.translate(-h.side * .95f, .58f, -.18f);
        boolean tucked = h.sign == FIST || h.sign == CROSS || h.sign == POINT || h.sign == BLADE;
        stack.mulPose(Axis.ZP.rotationDegrees(h.side * (tucked ? -26 : 39)));
        stack.mulPose(Axis.XP.rotationDegrees(tucked ? -64 : -22));
        part(FINGER, 0, .41f, 0, .72f, 1, .7f);
        stack.translate(0, .82f, 0);
        stack.mulPose(Axis.ZP.rotationDegrees(-h.side * (h.sign == PINCH ? 98 : tucked ? 52 : 32)));
        part(TIP, 0, .39f, 0, .67f, .91f, .64f);
        stack.popPose();
    }

    private void finger(int side, Sign sign, int i) {
        float curl = switch (sign) {
            case OPEN -> .04f;
            case CLAW -> .41f + .055f * i;
            case POINT -> i == 0 ? 0 : 1;
            case BLADE, CROSS -> i < 2 ? 0 : 1;
            case SHRINE -> i == 0 || i == 3 ? 0 : .84f;
            case PINCH -> i == 0 ? .55f : .14f * i;
            case BOW -> i == 0 || i == 1 ? .09f : .79f;
            case SHADOW -> i == 0 || i == 3 ? .06f : .91f;
            case FIST -> 1;
        };
        float spread = switch (sign) {
            case OPEN, CLAW, SHADOW -> (1.5f - i) * 7;
            case CROSS -> i == 0 ? -19 : i == 1 ? 17 : 0;
            case PINCH -> i == 0 ? 24 : -6;
            case BOW -> i == 0 ? 14 : i == 1 ? -12 : 0;
            default -> 0;
        };
        float length = switch (i) { case 0 -> 1.96f; case 1 -> 2.2f; case 2 -> 2; default -> 1.59f; };
        stack.pushPose();
        stack.translate(side * (i - 1.5f) * .58f, i == 3 ? 1.58f : 1.73f, .03f);
        stack.mulPose(Axis.ZP.rotationDegrees(side * spread));
        float cross = sign == CROSS && i < 2 ? (i == 0 ? 13 : -12) : 0;
        stack.mulPose(Axis.XP.rotationDegrees(cross - 78 * curl));
        part(FINGER, 0, .224f * length, 0, .58f, .54f * length, .61f);
        stack.translate(0, .44f * length, 0);
        stack.mulPose(Axis.XP.rotationDegrees(-76 * curl));
        part(FINGER, 0, .15f * length, 0, .52f, .39f * length, .54f);
        stack.translate(0, .3f * length, 0);
        stack.mulPose(Axis.XP.rotationDegrees(-6 - 39 * curl));
        part(TIP, 0, .13f * length, 0, .47f, .34f * length, .49f);
        stack.popPose();
    }

    private void bone(ShinjukuActorMesh mesh, Vector3f start, Vector3f end, float width) {
        Vector3f delta = new Vector3f(end).sub(start);
        float length = delta.length();
        if (length < .001f) return;
        stack.pushPose();
        stack.translate(lerp(.5f, start.x, end.x), lerp(.5f, start.y, end.y), lerp(.5f, start.z, end.z));
        stack.mulPose(new Quaternionf().rotationTo(0, -1, 0, delta.x, delta.y, delta.z));
        stack.scale(width, length + .93f, width);
        draw(mesh);
        stack.popPose();
    }

    private void part(ShinjukuActorMesh mesh, float x, float y, float z, float w, float h, float d) {
        stack.pushPose();
        stack.translate(x, y, z);
        stack.scale(w, h, d);
        draw(mesh);
        stack.popPose();
    }

    private void draw(ShinjukuActorMesh mesh) {
        mesh.draw(stack.last(), out, light, overlay, -1);
    }
}
