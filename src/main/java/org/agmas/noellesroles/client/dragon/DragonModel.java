package org.agmas.noellesroles.client.dragon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 烬刃龙。坐标以鞍面中心为原点，朝向 -Z，16 个造型单位为一格。 */
final class DragonModel extends DragonMesh {
    private static final int BLACK = 0x100d19, HIDE = 0x211c2b, PLATE = 0x373044, EDGE = 0x574659;
    private static final int WINE = 0x781628, RED = 0xce1928, FIRE = 0xff3921, IVORY = 0xffdebb;
    private final DragonRenderer.Flight f;
    private final boolean rider;

    DragonModel(PoseStack poses, VertexConsumer out, int light, DragonRenderer.Flight flight, boolean rider) {
        super(poses, out, light);
        this.f = flight;
        this.rider = rider;
    }

    void draw() {
        box(HIDE, 0, -8, 1, 15, 13, 26);
        box(BLACK, 0, -8.5f, -9, 17, 15, 12);
        box(PLATE, 0, -7.2f, 12, 13, 12, 9);
        box(WINE, 0, -1, 0, 12, 2, 11);
        box(BLACK, 0, -0.7f, 0, 10, 1.5f, 10);
        for (int i = 0; i < 6; i++) {
            push(0, -15.8 + i * 0.28, -12 + 4 * i);
            pitch(-10);
            box(i < 2 ? RED : WINE, 0, 0, 0, 10 - i, 2, 4.5f);
            pop();
        }
        spine(-1.5f, 7, 3.5f);
        spine(-1.5f, 12, 4.5f);
        for (int s = -1; s <= 1; s += 2) {
            for (int i = 0; i < 4; i++) {
                push(s * (7.9 - i * 0.18), -7.4, -8 + i * 5);
                pitch(-24);
                box(PLATE, 0, 0, 0, 2.5f, 7, 5);
                box(i == 0 ? RED : WINE, 0, 0, 2.3f, 2.7f, 6.2f, 1.4f);
                pop();
            }
            leg(s, false);
            leg(s, true);
            wing(s);
        }
        tail();
        neck();
    }

    private void spine(float y, float z, float size) {
        push(0, y, z);
        pitch(37);
        box(BLACK, 0, size * 0.3f, 0, size * 0.6f, size, size * 0.8f);
        box(RED, 0, size * 0.8f, 0.1f, size * 0.38f, size * 0.65f, size * 0.46f);
        pop();
    }

    private void neck() {
        push(0, -7, -13);
        // 乘客视角将颈部放平，保留两侧的翼和下方的龙首作为视角参照。
        float lift = rider ? -3 : 16 - 10 * f.speed + 5 * f.jaw + 2 * Mth.sin(f.phase);
        pitch(lift);
        for (int i = 0; i < 3; i++) {
            yaw(-5 * f.turn);
            float w = 11 - i * 1.5f;
            box(i == 1 ? HIDE : BLACK, 0, 0, -3, w, w, 8);
            box(WINE, 0, -w / 2, -3, w - 3, 1.7f, 6.4f);
            box(PLATE, 0, 0, -4.8f, w + 0.6f, w + 0.4f, 2.5f);
            box(RED, 0, 0, -5.9f, w + 0.7f, w - 1, 1);
            spine(w / 2, -3, 4 + i * 0.7f);
            move(0, 0, -6);
        }
        pitch(-lift + (rider ? -6 : f.look * 0.65f + f.jaw * 8));
        roll(f.turn * (rider ? 4 : 16));
        head();
        pop();
    }

    private void head() {
        box(HIDE, 0, 1.2f, -4, 13, 10, 11);
        box(PLATE, 0, 5.6f, -5, 9, 2.7f, 9);
        box(BLACK, 0, 1, -12, 9.5f, 4.8f, 9);
        box(PLATE, 0, 2.7f, -11, 6, 2.5f, 7);
        box(HIDE, 0, 0.7f, -16, 10, 4.4f, 3.5f);
        box(RED, 0, 6.9f, -6, 2, 1, 7);
        box(WINE, 0, 4.1f, -11, 1.4f, 0.7f, 5);
        for (int s = -1; s <= 1; s += 2) {
            // 斜切眼眶与正面延伸的眼角，左右两面均能看见竖瞳。
            push(s * 6.4, 2.2, -7.4);
            pitch(-19);
            box(BLACK, 0, 0, 0, 1.4f, 3.6f, 6);
            glow(RED, s * 0.6f, 0, -0.3f, 0.65f, 1.9f, 4.6f);
            glow(0xffb138, s * 0.92f, 0, -0.8f, 0.28f, 1.65f, 1.5f);
            box(BLACK, s * 1.08f, 0, -0.8f, 0.15f, 1.6f, 0.48f);
            glow(FIRE, -s * 0.45f, 0, -2.95f, 1.8f, 1.4f, 0.7f);
            box(PLATE, 0, 1.8f, 0, 3.1f, 1.65f, 7.7f);
            box(EDGE, s * 1.35f, 2.35f, 0, 0.6f, 0.6f, 7);
            pop();
            box(BLACK, s * 3.1f, 1.65f, -17.7f, 2.1f, 1.5f, 0.55f);
            glow(RED, s * 3.1f, 1.5f, -18, 1.2f, 0.6f, 0.2f);
            // 分叉角由黑色角座向后上方折起，嵌赤色角环。
            push(s * 4.6, 5, -2);
            yaw(s * 23);
            pitch(-34);
            box(BLACK, 0, 0, 2, 4.5f, 4.5f, 7);
            box(RED, 0, 0, 4.5f, 4.8f, 4.8f, 1.3f);
            box(PLATE, 0, 0, 7.2f, 3.2f, 3.2f, 5.2f);
            move(0, 0, 9);
            pitch(-22);
            box(EDGE, 0, 0, 2, 2, 2, 5.8f);
            box(IVORY, 0, 0, 5.8f, 1, 1, 3.6f);
            pop();
            push(s * 6, -0.6, -4);
            yaw(s * 30);
            pitch(12);
            box(PLATE, 0, 0, 2, 3.2f, 4, 8);
            box(RED, s * 1.6f, 0, 2, 0.4f, 1.3f, 7);
            box(BLACK, 0, 0, 8, 1.8f, 2.4f, 6);
            pop();
            for (int i = 0; i < 3; i++) {
                box(IVORY, s * 4.45f, -2, -15.6f + 2.6f * i, 1, i == 0 ? 3.7f : 2.4f, 1.2f);
            }
        }
        // 颌关节位于口腔后侧；蓄火时喉心沿口腔前移，不绘制弹体。
        box(WINE, 0, -1.5f, -12.8f, 7.8f, 0.65f, 8);
        push(0, -1.8, -5);
        pitch(-39 * f.jaw);
        box(HIDE, 0, -1.6f, -6, 8, 3, 12);
        box(BLACK, 0, -3, -7, 5.6f, 1.5f, 9);
        box(RED, 0, -0.1f, -6.9f, 6, 0.6f, 9.4f);
        for (int s = -1; s <= 1; s += 2) {
            box(IVORY, s * 3.55f, 0.5f, -9.2f, 0.8f, 1.8f, 1);
            box(IVORY, s * 3.55f, 0.4f, -6.4f, 0.8f, 1.5f, 1);
        }
        pop();
        if (f.jaw > 0.03f) {
            float size = 4.1f * f.jaw;
            push(0, -1.8 - size * 0.55, -9 - size * 0.8);
            roll(45);
            glow(FIRE, 0, 0, 0, size, size, size);
            glow(0xffec87, 0, 0, -size / 2, size * 0.65f, size * 0.65f, size / 2);
            pop();
        }
    }

    private void leg(int s, boolean rear) {
        push(s * (rear ? 6 : 7), -10, rear ? 11 : -10);
        roll(s * 13);
        pitch((rear ? -39 : -12) - 28 * f.speed + 5 * Mth.sin(f.phase + (rear ? 1 : 0)));
        box(PLATE, 0, -2.6f, 0, 5, 7, rear ? 7 : 5);
        box(WINE, 0, -5, 0, 5.3f, 1.4f, 5.4f);
        move(0, -5.7, 0);
        pitch(rear ? 32 : 18);
        box(BLACK, 0, -2.3f, 0, 3.8f, 5, 4);
        box(HIDE, 0, -5, -1, 5, 2.4f, 5);
        for (int i = -1; i <= 1; i++) {
            push(i * 1.8, -5.3, -2.5);
            yaw(-i * 9);
            pitch(i == 0 ? -26 : -39);
            box(EDGE, 0, 0, -1, 1.4f, 1.5f, 3);
            box(IVORY, 0, -0.3f, -2.7f, 0.85f, 1, 2);
            pop();
        }
        pop();
    }

    private void tail() {
        push(0, -7.5, 14);
        pitch(12 - f.speed * 10);
        for (int i = 0; i < 9; i++) {
            float wave = f.phase * 0.72f - i * 0.57f;
            yaw(Mth.sin(wave) * (3.6f - f.speed) - f.turn * (7 - i * 0.5f));
            pitch(Mth.cos(wave) * 2.4f - 1.5f);
            float size = 10 - 0.92f * i;
            box(i % 2 == 0 ? HIDE : BLACK, 0, 0, 2.5f, size, size, 6);
            box(i % 3 == 0 ? RED : WINE, 0, 0, 4.5f, size + 0.2f, size + 0.2f, 1);
            spine(size / 2, 2, 4.6f - i * 0.36f);
            move(0, 0, 5);
        }
        // 尾端的两枚反刃夹着灼红中脊。
        for (int s = -1; s <= 1; s += 2) {
            push(s * 0.6, 0, 0);
            yaw(s * 36);
            box(RED, 0, 0, 2, 1.7f, 1.5f, 6);
            move(0, 0, 4);
            yaw(-s * 58);
            box(PLATE, 0, 0, 3, 2, 1.4f, 7);
            pop();
        }
        box(BLACK, 0, 0, 5, 2, 2, 11);
        glow(RED, 0, 0, 7, 0.9f, 2.1f, 11);
        pop();
    }

    private void wing(int s) {
        push(7 * s, -5, -8);
        float open = f.spread * f.spread * (3 - 2 * f.spread);
        float beat = Mth.sin(f.phase) * (32 - f.speed * 19 + f.thrust * 17);
        float stroke = 9 + beat + s * f.turn * 8;
        roll(s * (rider ? stroke * 0.48f : stroke));
        // 展翼时向外伸展，加速时向后掠；腕关节比肩部滞后半拍。
        float sweep = 0.55f * (1 - open) + 0.17f * f.speed;
        float span = s * (0.38f + open * 0.62f - f.speed * 0.08f);
        float flex = -0.35f * Mth.cos(f.phase) * (1 - f.speed * 0.48f);
        Vec3 elbow = new Vec3(13 * span, 3, 4 + 13 * sweep);
        Vec3 wrist = new Vec3(29 * span, 5, -8 + 29 * sweep);
        Vec3 hip = new Vec3(0, 0, 21);
        Vec3[] fingers = {
                new Vec3(68 * span, 2 + 39 * flex, 4 + 68 * sweep),
                new Vec3(56 * span, -2 + 27 * flex, 21 + 56 * sweep),
                new Vec3(39 * span, -3 + 10 * flex, 30 + 39 * sweep),
                new Vec3(23 * span, -2, 33 + 23 * sweep),
                new Vec3(9 * span, -1, 28 + 9 * sweep), hip
        };
        web(elbow, Vec3.ZERO, hip, WINE, 32, 63.9f);
        web(wrist, elbow, hip, WINE, 32, 63.9f);
        for (int i = 0; i < fingers.length - 1; i++) {
            Vec3 a = fingers[i], b = fingers[i + 1];
            Vec3 notch = a.lerp(b, 0.5).lerp(wrist, 0.18).add(0, Mth.cos(f.phase) * 1.7, 0);
            web(wrist, a, notch, RED, 32, 48);
            web(wrist, notch, b, RED, 48, 63.9f);
            bone(BLACK, wrist, a, i == 0 ? 2.5f : 1.35f);
            bone(PLATE, wrist, wrist.lerp(a, 0.43), i == 0 ? 3 : 1.7f);
            bone(i == 0 ? IVORY : RED, a, a.lerp(wrist, -0.075), 0.95f);
        }
        bone(BLACK, wrist, hip, 1.6f);
        bone(HIDE, Vec3.ZERO, elbow, 4.7f);
        bone(BLACK, elbow, wrist, 3.8f);
        bone(RED, elbow.add(0, 1.9, 0), wrist.add(0, 1.9, 0), 0.85f);
        push(wrist.x, wrist.y, wrist.z);
        box(PLATE, 0, 0, 0, 5, 5, 5);
        pitch(26);
        box(RED, 0, 0, -3, 3, 3, 4);
        box(IVORY, 0, 0, -6, 1.6f, 1.6f, 4);
        pop();
        pop();
    }
}
