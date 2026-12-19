package org.agmas.noellesroles.game.modes.breach.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.modes.breach.BreachDevices;
import org.agmas.noellesroles.game.modes.breach.SkillStock.Skill;

/** 掌心为原点，前方为负 Z；握把上方的功能组件在两个视角和场上共用。 */
final class TacticalGear {
    private static final RenderType MATERIAL = RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath(
            "starrailexpress", "textures/entity/disguise/disguise_skin_white.png"));
    private static final int BLACK = 0xff101925, RUBBER = 0xff223143, METAL = 0xff506580,
            RIM = 0xff9cb3c4, CERAMIC = 0xffdfeef6, GOLD = 0xffd59149;
    private static final float[] COS = new float[9], SIN = new float[9];
    static {
        for (int i = 0; i <= 8; i++) {
            COS[i] = Mth.cos((i + .5f) * Mth.PI / 4);
            SIN[i] = Mth.sin((i + .5f) * Mth.PI / 4);
        }
    }

    private final PoseStack ps;
    private final VertexConsumer out;
    private final int light, tint, shell, glow;
    private final float time, power, wave;

    private TacticalGear(PoseStack ps, VertexConsumer out, int light, int tint, float time, float power) {
        this.ps = ps;
        this.out = out;
        this.light = light;
        this.tint = tint;
        this.shell = FastColor.ARGB32.lerp(.37f, RUBBER, tint);
        this.time = time;
        this.wave = .5f + .5f * Mth.sin(time * .22f);
        this.power = Math.min(power, 1);
        this.glow = FastColor.ARGB32.lerp(.13f * wave + .76f * this.power, tint, 0xffffffff);
    }

    static TacticalGear held(PoseStack ps, MultiBufferSource buffers, int light, Skill skill, float time, float power) {
        return new TacticalGear(ps, buffers.getBuffer(MATERIAL), light, SkillEffects.color(skill), time, power);
    }

    // 护臂以腕关节为轴，不继承手掌扭转，避免套筒扫进镜头。
    void sleeve() {
        joint(0, -.5f, .65f);
        roll(34);
        pitch(-47);
        box(RUBBER, 0,-6,0, 4.7f,11,4.5f);
        box(METAL, 0,-4,.1f, 4.95f,4,4.85f);
        box(BLACK, 0,-2.2f,0, 5.1f,.85f,5);
        box(tint, 0,-2.2f,0, 5.15f,.21f,5.05f);
        box(shell, -2.4f,-5.7f,0, .65f,5,3.4f);
        for (int i = 0; i < 3; i++) box(i == 0 ? glow : RIM, -2.76f,-4-i,0, .14f,.34f,2.1f);
        end();
    }

    void hand(float open, boolean support) {
        box(RUBBER, 1.1f,0,.48f, 2.15f,3.7f,2.9f);
        box(METAL, 2.15f,.16f,.65f, .5f,3.2f,2.35f);
        box(BLACK, .07f,0,1.14f, 2.75f,3.45f,1.34f);
        for (int i = 0; i < 4; i++) {
            float y = 1.34f - i * .87f;
            float extend = support && i == 0 ? 1 : open;
            joint(1.25f, y, -.68f);
            yaw(-62 * extend);
            box(RUBBER, -.83f,0,-.54f, 2.36f,.79f,1.13f);
            box(i == 0 ? shell : METAL, -.92f,0,-1.1f, 1.15f,.64f,.25f);
            joint(-1.66f,0,-.6f);
            yaw(75 - 58 * extend);
            box(BLACK, -.78f,0,0, 1.65f,.75f,.9f);
            box(RIM, -1.21f,0,-.42f, .54f,.52f,.15f);
            end();
            end();
        }
        joint(-.56f, .16f, 1.37f);
        roll(32 + 34 * open);
        box(METAL, 0,.78f,0, 1.24f,2.23f,1.08f);
        box(RUBBER, 0,1.95f,-.32f, 1.15f,1.17f,1.44f);
        box(shell, 0,1.99f,.41f, .83f,.68f,.19f);
        end();
    }

    void equipment(Skill skill, float release) {
        if (release >= 1) return;
        ps.pushPose();
        if (release > 0) {
            ps.translate(0, release * 3, -release * 8);
            pitch(-85 * release);
            float size = 1 - .85f * release;
            ps.scale(size, size, size);
        }
        box(BLACK, 0,0,0, 1.7f,4.64f,1.76f);
        box(shell, 0,-2.26f,0, 2.28f,.59f,2.36f);
        box(tint, 0,-2.57f,0, 1.65f,.16f,1.72f);
        box(METAL, 0,2.17f,0, 2.5f,.69f,2.4f);
        box(glow, 0,2.19f,1.22f, 1.33f,.25f,.15f);
        ps.translate(0, 2.45f, 0);
        switch (skill) {
            case DASH -> dash();
            case UPDRAFT -> updraft();
            case TAILWIND -> tailwind();
            case SCAN -> scan();
            case SONAR -> sonar();
            case JAM -> jam();
            case FREEZE -> freeze();
            case SHELL -> shell();
            case CHILL -> chill();
            case HEAL -> heal();
            case SEED -> seed();
            case CLEANSE -> cleanse();
            case SPRINT -> sprint();
            case SLIDE -> slide();
            case ARC -> arc();
            case DOME -> dome();
            case FADE -> fade();
            case ECLIPSE -> eclipse();
            case PLATE -> plate();
            case FORTIFY -> fortify();
            case REPEL -> repel();
            case SILENCE -> silence();
            case PING -> ping();
            case RESET -> reset();
            case TRAP -> trap();
            case SNARE -> sensor();
            case THREAD -> thread();
            case CURTAIN -> curtain();
            case PULL -> pull();
            case ORBIT -> orbit();
        }
        ps.popPose();
    }

    // 气流：双矢量喷管、竖轴升力扇、五叶导流梳。
    private void dash() {
        box(shell, 0,.7f,-1, 3.5f,1.7f,6);
        for (int s = -1; s <= 1; s += 2) {
            joint(s * 1.36f, 1, 0);
            yaw(-s * (8 + 18 * power));
            pitch(90);
            drum(BLACK, -.6f, 1.27f, 5.9f);
            drum(METAL, 1.67f, 1.45f, 1.4f);
            drum(RIM, 2.43f, 1.37f, .24f);
            drum(tint, 2.6f, 1.02f, .22f);
            drum(glow, 2.77f + power, .62f, .35f + 2 * power);
            end();
        }
        box(CERAMIC, 0,2.05f,-2.3f, .86f,1.25f,3.6f);
        for (int i = 0; i < 3; i++) box(i < power * 3 ? glow : METAL, 0,2.72f,-1-i, .64f,.13f,.4f);
    }

    private void updraft() {
        drum(METAL, .4f, 1.47f, 1);
        ring(shell, 1.17f, 3.13f, .65f, 1.35f);
        ring(tint, 1.92f, 3.12f, .54f, .17f);
        joint(0, 1.33f + power, 0);
        yaw(time * 8 + power * 270);
        for (int i = 0; i < 5; i++) {
            yaw(72);
            joint(1.51f, 0, 0);
            pitch(20 + power * 28);
            box(CERAMIC, 0,0,0, 2,.29f,1.08f);
            box(glow, .81f,.16f,0, .31f,.14f,1);
            end();
        }
        drum(BLACK, 0, .89f, 1.6f);
        drum(glow, .86f, .54f, .35f);
        end();
    }

    private void tailwind() {
        box(METAL, 0,.55f,0, 3.8f,1.3f,2);
        for (int i = -2; i <= 2; i++) {
            joint(i * .61f, .76f, -.19f * i);
            roll(-i * (10 + 23 * power));
            pitch(-23);
            float h = 4.8f - .63f * Math.abs(i);
            box(shell, 0,h/2,0, .69f,h,1.22f);
            box(CERAMIC, 0,h-.62f,0, .78f,1.1f,1.35f);
            box(glow, 0,h*.4f,.64f, .34f,h*.71f,.13f);
            end();
        }
        lens(0,.61f,1, .64f);
    }

    // 回波：雷达终端、叠片声标、错相干扰阵列。
    private void scan() {
        pitch(-20 - 8 * power);
        box(RIM, 0,2.02f,0, 6.31f,4.42f,1.31f);
        box(BLACK, 0,2.07f,.68f, 5.88f,3.87f,.31f);
        joint(-.85f, 2, .96f);
        pitch(90);
        ring(shell, 0, 1.69f, .15f, .15f);
        ring(METAL, 0, .89f, .13f, .15f);
        yaw(time * 7 + power * 180);
        box(glow, .8f,.13f,0, 1.69f,.11f,.17f);
        end();
        for (int i = 0; i < 4; i++) box(i < 2 + power * 2 ? tint : METAL, 1.85f,1+i*.61f,.92f, 1.23f,.32f,.19f);
        box(shell, 2.54f,4.67f,0, .52f,1.49f,.62f);
        box(glow, 2.54f,5.52f,0, .4f,.29f,.48f);
    }

    private void sonar() {
        drum(shell, .51f, 2.13f, 1.2f);
        drum(BLACK, 2.45f, .85f, 4.1f);
        for (int i = 0; i < 4; i++) {
            float y = 1.42f + i * (.69f + .32f * power);
            drum(i % 2 == 0 ? RIM : METAL, y, 1.96f - .21f * i, .41f);
            drum(glow, y + .25f, 1.57f - .21f * i, .15f);
        }
        drum(tint, 4.46f + power, .57f, 1.1f + power);
        lens(0,.57f,1.93f,.58f);
    }

    private void jam() {
        box(RUBBER, 0,.96f,0, 4.71f,2.16f,2.85f);
        for (int i = -1; i <= 1; i++) {
            float signal = Mth.sin(.51f * time + i * 2);
            joint(i * 1.5f, 1.94f, 0);
            roll(-i * (11 + 22 * power));
            box(shell, 0,.57f,0, 1,1.28f,1);
            box(RIM, 0,1.65f,0, .32f,2.61f + signal,.32f);
            box(glow, 0,3 + signal * .5f,0, .62f,.68f,.62f);
            end();
            for (int j = 0; j < 3; j++) box(j < signal + 1.3f + power ? tint : METAL,
                    1.4f * i,.44f + .52f * j,1.46f, .97f,.26f,.18f);
        }
    }

    // 霜核：六棱低温瓶、闭合鳞甲、散冷风口。
    private void freeze() {
        drum(METAL, .43f, 2.06f, 1);
        drum(tint, 2.38f, 1.51f, 3.2f);
        drum(CERAMIC, 4, 1.78f, .69f);
        drum(BLACK, 4.57f, .89f, .58f);
        box(glow, 0,4.98f,0, 1.45f,.3f,.69f);
        for (int i = 0; i < 6; i++) {
            yaw(60);
            joint(1.69f, .76f, 0);
            roll(-7 - 39 * power);
            box(shell, 0,1.49f,0, .42f,3.23f,.66f);
            box(glow, .24f,2.75f,0, .13f,1.17f,.37f);
            end();
        }
    }

    private void shell() {
        drum(BLACK, .41f, 1.98f, 1);
        drum(glow, 2.02f, 1.32f, 3.15f);
        for (int i = 0; i < 6; i++) {
            yaw(60);
            joint(1.66f, .62f, 0);
            roll(-32 + 34 * power);
            box(i % 2 == 0 ? CERAMIC : shell, 0,1.55f,0, .55f,3.4f,1.66f);
            box(METAL, .34f,1.1f,0, .23f,1.84f,1.04f);
            box(tint, .38f,2.56f,0, .16f,.32f,1.32f);
            roll(29);
            box(RIM, 1.53f,3.2f,0, .53f,1.15f,1.1f);
            end();
        }
    }

    private void chill() {
        box(shell, 0,1,-.6f, 3.44f,2.21f,4.94f);
        box(CERAMIC, 0,2.17f,-.57f, 3.74f,.55f,4.63f);
        for (int i = -2; i <= 2; i++) {
            joint(i * .62f, 1.23f, -2.47f);
            yaw(-i * (9 + power * 13));
            box(RIM, 0,0,-1.44f, .55f,1.67f,3.33f);
            box(glow, 0,0,-3.19f, .39f,1.37f,.27f);
            end();
            box(i == 0 ? glow : METAL, 0,2.5f,i*.74f-.45f, 2.2f,.18f,.32f);
        }
        lens(0,1.11f,1.95f,.87f);
    }

    // 花期：双管注药泵、花瓣式医疗站、旋流滤芯。
    private void heal() {
        box(CERAMIC, 0,1.89f,0, 3.4f,4,2.3f);
        box(shell, 0,1.97f,1.21f, 2.95f,3.41f,.33f);
        cross(0,2,1.45f,2.31f);
        for (int s = -1; s <= 1; s += 2) {
            joint(s * 2.22f,0,0);
            drum(BLACK, 2, .76f, 4.15f);
            drum(tint, 1.78f - power, .86f, 2.76f - 2 * power);
            drum(RIM, 3.7f - power, .91f, .55f);
            end();
        }
        box(METAL, 0,4.28f - power,0, 5.16f,.42f,1.2f);
        box(glow, 0,4.64f - power,0, 1.73f,.39f,.8f);
    }

    private void seed() {
        drum(METAL, .42f, 1.84f, .99f);
        drum(tint, 1.89f, 1.2f, 2.44f);
        drum(CERAMIC, 3.14f, 1.39f, .61f);
        for (int i = 0; i < 5; i++) {
            yaw(72);
            joint(1.6f,.65f,0);
            roll(-14 - power * 68 - wave * 4);
            box(shell, 0,1.39f,0, .57f,2.79f,1.77f);
            box(CERAMIC, 0,2.86f,0, .61f,.74f,1.22f);
            box(glow, .32f,1.6f,0, .14f,1.8f,.43f);
            end();
        }
        joint(0, 3.5f, 0);
        pitch(-90);
        cross(0,0,0,1.9f);
        end();
    }

    private void cleanse() {
        drum(CERAMIC, .47f, 1.86f, 1.12f);
        drum(glow, 2.49f, .9f, 3.42f);
        drum(shell, 4.26f, 1.34f, .68f);
        for (int i = 0; i < 3; i++) {
            joint(0, 1.48f + i * 1.03f, 0);
            yaw(time * 5 + i * 51 + power * 180);
            roll(17 + power * 21);
            ring(i == 1 ? tint : RIM, 0, 2.06f + .35f * power, .45f, .32f);
            end();
        }
    }

    // 伏电：串联电池、滑轨锁靴、放电叉。
    private void sprint() {
        box(BLACK, 0,1.3f,-1, 2.81f,2.82f,5.4f);
        for (int s = -1; s <= 1; s += 2) {
            joint(s * 1.5f,1.42f,-1);
            pitch(90);
            drum(GOLD, 0, 1.05f, 4.55f);
            for (int i = -1; i <= 1; i++) drum(i == 0 ? tint : RUBBER, i * 1.5f, 1.15f, .67f);
            drum(glow, 2.3f, .68f, .36f);
            end();
            joint(s * .49f,2.77f,-1);
            yaw(s * (23 + power * 22));
            box(tint, 0,0,0, .47f,.34f,2.94f);
            end();
        }
        box(shell, 0,1.28f,1.94f, 1.7f,2.13f,.68f);
        box(glow, 0,1.45f - power,2.37f, 1.21f,.47f,.37f);
    }

    private void slide() {
        box(METAL, 0,.45f,-.56f, 4.86f,1.04f,4.11f);
        for (int s = -1; s <= 1; s += 2) {
            joint(s * (1.72f + power),1,-1 - 1.52f * power);
            box(shell, 0,0,0, 1.42f,1.76f,7.54f);
            box(tint, 0,.91f,0, .53f,.21f,6.34f);
            box(BLACK, 0,0,3.62f, 1.54f,1.83f,.73f);
            box(glow, 0,0,4.02f, 1.05f,.82f,.17f);
            pitch(-28);
            box(RIM, 0,2.29f,-3.91f, 1.19f,.51f,2.33f);
            end();
        }
        for (int i = 0; i < 4; i++) box(GOLD, 0,1,-2 + i, 2.29f,.25f,.31f);
    }

    private void arc() {
        box(METAL, 0,.86f,-.72f, 4.52f,1.78f,3.22f);
        for (int s = -1; s <= 1; s += 2) {
            joint(s * 1.65f, 1.16f, -1.75f);
            yaw(s * (4 + power * 9));
            pitch(-90);
            drum(GOLD, 2, .61f, 5.66f);
            for (int i = 0; i < 4; i++) drum(i % 2 == 0 ? tint : BLACK, i * .73f, .88f, .49f);
            drum(glow, 4.6f, .83f, .65f);
            end();
        }
        for (int i = -1; i <= 1; i++) {
            joint(i * .63f, 1.36f, -6.25f + .23f * Mth.sin(time * 2 + i));
            roll((i == 0 ? -1 : 1) * 35);
            box(glow, 0,0,0, .98f,.12f + .31f * power,.23f);
            end();
        }
        lens(0,.97f,.91f,.74f);
    }

    // 蜃景：穹顶投影仪、折叠棱镜、偏心遮光盘。
    private void dome() {
        drum(BLACK, .51f, 2.57f, 1.13f);
        ring(RIM, 1.17f, 2.77f, .6f, .43f);
        for (int i = 0; i < 4; i++) {
            float y = 1.53f + i * (.48f + .34f * power);
            drum(i == 3 ? glow : shell, y, 2.26f - i * i * .17f, .49f);
            ring(tint, y + .21f, 2.34f - i * i * .17f, .29f, .16f);
        }
        yaw(4 * time);
        for (int i = 0; i < 3; i++) {
            yaw(120);
            box(METAL, 2.48f,1.14f,0, .71f,1.62f,.95f);
            box(glow, 2.51f,2,0, .66f,.28f,.73f);
        }
    }

    private void fade() {
        box(METAL, 0,.33f,0, 3.98f,.87f,2.07f);
        for (int i = -1; i <= 1; i++) {
            joint(i * 1.33f, .57f, 0);
            yaw(i * 33 + 90 * power + 7 * wave);
            roll(-i * 13);
            float h = i == 0 ? 5.1f : 3.94f;
            box(BLACK, 0,h/2,0, 1.46f,h,.94f);
            box(shell, 0,h/2,.47f, 1.23f,h-.32f,.24f);
            box(glow, 0,.39f + wave * (h - .74f),.62f, 1.19f,.29f,.13f);
            box(RIM, 0,h,0, 1.56f,.32f,1.15f);
            end();
        }
    }

    private void eclipse() {
        box(RUBBER, 0,.75f,0, 2.29f,1.68f,1.76f);
        joint(0, 2.81f, 0);
        pitch(90);
        ring(RIM, 0, 2.76f, .45f, .89f);
        drum(tint, 0, 2.41f, .57f);
        yaw(time * 2);
        ps.translate(1.33f * (1 - power), .55f, 0);
        drum(BLACK, 0, 2.02f, .41f);
        drum(shell, .22f, .89f, .21f);
        drum(glow, .38f, .29f, .23f);
        end();
    }

    // 锚卫：伸缩甲片、城垛发生器、直线冲锤。
    private void plate() {
        box(RUBBER, 0,1.65f,0, 3.14f,3.5f,1.45f);
        for (int s = -1; s <= 1; s += 2) {
            joint(s * (1.18f + power), 0, 0);
            yaw(-s * 21);
            for (int i = 0; i < 3; i++) {
                float y = .52f + i * (1.14f + .34f * power);
                box(i == 1 ? shell : RIM, 0,y,i*.28f, 1.84f+i*.41f,1.31f,1.36f);
                box(tint, s * .52f,y,i*.28f+.7f, .74f,.22f,.15f);
            }
            end();
        }
        joint(0, 2.24f, 1.35f);
        roll(45);
        box(BLACK, 0,0,0, 1.62f,1.62f,.42f);
        box(glow, 0,0,.27f, .94f,.94f,.3f);
        end();
    }

    private void fortify() {
        box(METAL, 0,.43f,0, 5.72f,1.12f,2.26f);
        for (int i = -1; i <= 1; i++) {
            float h = (i == 0 ? 2.47f : 3.58f) + 1.69f * power;
            joint(i * 1.94f, .73f, 0);
            box(shell, 0,h/2,0, 1.66f,h,1.75f);
            box(RIM, 0,h,0, 1.84f,.69f,2.04f);
            box(glow, 0,h*.5f,.9f, .44f,h*.76f,.19f);
            end();
        }
        for (int s = -1; s <= 1; s += 2) box(GOLD, 2.53f*s,.42f,1.16f, .36f,.64f,.19f);
    }

    private void repel() {
        joint(0, 1.67f, 0);
        pitch(-90);
        drum(METAL, 0, 1.79f, 3.44f);
        drum(BLACK, 2.36f + power, 1.26f, 2.86f + 2 * power);
        for (int i = 0; i < 3; i++) drum(tint, 1.8f+i*(.45f+power*.62f), 1.55f,.26f);
        drum(shell, 3.57f + 2 * power, 2.76f, 1.36f);
        ring(RIM, 4.25f + 2 * power, 2.84f, .72f, .39f);
        drum(glow, 4.31f + 2 * power, 1.62f, .33f);
        drum(GOLD, -1.76f, 1.25f, .37f);
        drum(glow, -2, .73f, .23f);
        end();
    }

    // 脉冲：消声闸、测向准星、反转磁轭。
    private void silence() {
        drum(BLACK, 2.16f, 1.48f, 4.46f);
        drum(RIM, .37f, 1.72f, .67f);
        drum(shell, 4.31f, 1.64f, .61f);
        for (int i = 0; i < 4; i++) drum(tint, 1.12f + i * .79f, 1.6f, .25f);
        for (int s = -1; s <= 1; s += 2) {
            joint(0, 2.4f, 0);
            yaw(s * (54 - power * 38));
            box(METAL, 0,0,1.64f, 1.51f,3.58f,.54f);
            roll(s * 31);
            box(glow, 0,0,1.94f, .32f,1.68f,.17f);
            end();
        }
    }

    private void ping() {
        box(METAL, 0,.48f,0, 4.42f,1.04f,2.61f);
        joint(0, 2.36f, 0);
        pitch(90);
        ring(shell, 0, 2.33f, .51f, .82f);
        yaw(45 * power);
        for (int i = 0; i < 4; i++) {
            yaw(90);
            box(RIM, 2.1f,0,0, 1.32f,1.03f,.53f);
            box(glow, 1.28f-.67f*power,.23f,0, 1.07f,.32f,.23f);
        }
        drum(tint, 0, .27f + .12f * wave, .64f);
        end();
        box(RIM, -2,1.86f,-.66f, .29f,3.74f,.29f);
        box(glow, -2,3.9f,-.66f, .44f,.46f,.44f);
    }

    private void reset() {
        box(BLACK, 0,.71f,0, 5.11f,1.61f,2.03f);
        for (int s = -1; s <= 1; s += 2) {
            joint(2 * s, .72f, 0);
            roll(s * (8 + 14 * power));
            drum(METAL, 1.81f, .84f, 3.78f);
            for (int i = 0; i < 4; i++) drum(GOLD, .9f+i*.51f, .99f, .32f);
            drum(s == 1 ? CERAMIC : tint, 3.59f, .93f, .71f);
            end();
        }
        joint(0,2.51f,0);
        roll(-time * 7 - 270 * power);
        box(shell, 0,0,0, 1.96f,1.96f,1.55f);
        cross(0,0,.83f,1.56f);
        end();
    }

    // 丝阵：绞盘、三足巡扫探头、对开线匣。
    private void trap() {
        drum(METAL, .29f, 2.29f, .72f);
        drum(BLACK, 1.41f, 1.66f, 1.75f);
        for (int i = 0; i < 3; i++) drum(tint, .94f+i*.49f, 1.76f, .2f);
        drum(shell, 2.55f, 2.28f, .74f);
        yaw(time * 4 + 210 * power);
        for (int i = 0; i < 3; i++) {
            yaw(120);
            box(RIM, 1.32f,2.96f,0, 1.5f,.32f,.59f);
            box(glow, 1.93f,3.12f,0, .52f,.39f,.47f);
        }
        drum(BLACK, 3, .75f, .43f);
    }

    private void sensor() {
        drum(RUBBER, 1.29f, 1.16f, 2.61f);
        for (int i = 0; i < 3; i++) {
            yaw(120);
            joint(1.11f, 1.36f, 0);
            roll(21 + power * 38);
            box(RIM, 0,-.68f,0, .59f,2.47f,.91f);
            box(shell, 0,-1.9f,0, .85f,.69f,1.11f);
            end();
        }
        drum(tint, 2.32f, 1.31f, .34f);
        yaw(time * 3 + power * 119);
        box(shell, 0,3.36f,0, 3.37f,1.89f,2.57f);
        box(RIM, 0,4.32f,0, 3.56f,.29f,2.71f);
        lens(0,3.4f,1.32f,.94f);
        lens(0,3.4f,-1.32f,.58f);
    }

    private void thread() {
        box(BLACK, 0,.51f,0, 5.12f,1.19f,1.9f);
        for (int s = -1; s <= 1; s += 2) {
            joint(s * (1.65f + 1.72f * power), 0, 0);
            drum(shell, 2.05f, 1, 4.32f);
            drum(RIM, 4.19f, 1.18f, .62f);
            for (int i = 0; i < 4; i++) drum(tint, 1.03f+i*.76f, 1.06f, .29f);
            end();
        }
        for (int i = 0; i < 4; i++) box(glow, 0,1.03f+i*.76f,0, 3.32f + power * 3.45f,.11f,.12f);
    }

    // 涡流：雾帘排管、引力抓爪、双轴轨道仪。
    private void curtain() {
        box(METAL, 0,.79f,0, 5.77f,1.68f,1.94f);
        for (int i = -2; i <= 2; i++) {
            joint(i * (1.2f + .54f * power), 1.25f, 0);
            float h = 2.86f + .55f * Mth.sin(time * .28f + i);
            drum(shell, h/2, .59f, h);
            drum(RIM, h, .64f, .46f);
            drum(glow, h + .34f + power * .5f, .38f, .45f + power);
            box(tint, 0,h*.5f,.59f, .28f,h*.69f,.14f);
            end();
        }
        box(BLACK, 0,.7f,1, 4.33f,.68f,.21f);
        box(glow, 3.32f * wave - 1.66f,.72f,1.14f, .73f,.4f,.17f);
    }

    private void pull() {
        drum(METAL, .36f, 1.87f, .86f);
        joint(0, 2.58f + .42f * wave - power, 0);
        yaw(time * 5);
        roll(45);
        box(glow, 0,0,0, 1.54f,1.54f,1.54f);
        end();
        for (int i = 0; i < 4; i++) {
            yaw(90);
            joint(1.37f, .51f, 0);
            roll(-27 + 27 * power);
            box(shell, 0,1.4f,0, .76f,3,1.21f);
            box(tint, .4f,1.51f,0, .16f,1.88f,.41f);
            joint(0, 2.79f, 0);
            roll(59 + 31 * power);
            box(RIM, 0,.65f,0, .64f,1.76f,.85f);
            end();
            end();
        }
    }

    // 短时力场和预警用真实施法点，不从本地视线猜测落点。
    static void field(PoseStack ps, VertexConsumer out, Skill skill, float time, float progress) {
        float power = skill == Skill.PULL ? .5f + .5f * Mth.sin(progress * 8 * Mth.PI) : progress;
        TacticalGear gear = new TacticalGear(ps, out, LightTexture.FULL_BRIGHT, SkillEffects.color(skill), time, power);
        ps.pushPose();
        float scale = .092f * Math.min(1, 12 * (1 - progress));
        ps.scale(scale, scale, scale);
        gear.yaw(360 * progress);
        switch (skill) {
            case SONAR -> gear.sonar();
            case SILENCE -> gear.silence();
            case FREEZE -> gear.freeze();
            case PULL -> gear.pull();
            default -> { }
        }
        ps.popPose();
    }

    private void orbit() {
        drum(RUBBER, .85f, .81f, 1.88f);
        joint(0, 2.74f, 0);
        yaw(time * 4 + power * 144);
        roll(32 + power * 40);
        ring(shell, 0, 2.81f, .54f, .51f);
        box(glow, 2.52f,0,0, .98f,.94f,.91f);
        pitch(69 + 26 * wave);
        ring(tint, 0, 2, .35f, .39f);
        box(RIM, 0,0,-1.78f, .78f,.86f,.83f);
        drum(glow, 0, .86f, 1.64f);
        end();
    }

    // 设备坐标已含布设高度。横跨两锚点的装置统一将本地 X 轴对齐线段。
    static void deployed(PoseStack ps, VertexConsumer out, BreachDevices.View device, float dx, float dz,
                         int edge, float time, boolean near) {
        float pulse = .5f + .5f * Mth.sin(time * .34f);
        int color = device.cooldown() > 0 ? FastColor.ARGB32.lerp(.49f, edge, METAL) : edge;
        TacticalGear gear = new TacticalGear(ps, out, LightTexture.FULL_BRIGHT, color, time, .73f + .27f * pulse);
        ps.pushPose();
        if (dx != 0 || dz != 0) ps.mulPose(Axis.YP.rotation((float)-Math.atan2(dz, dx)));
        switch (device.kind()) {
            case HEAL, SENSOR -> {
                boolean medical = device.kind() == BreachDevices.Kind.HEAL;
                ps.translate(0, medical ? -.30f : -.35f, 0);
                ps.scale(.115f, .115f, .115f);
                gear.drum(BLACK, .57f, 2.39f, 1.14f);
                gear.drum(edge, 1.07f, 2.41f, .18f);
                ps.translate(0, 1.25f, 0);
                if (near) {
                    if (medical) gear.seed(); else gear.sensor();
                } else gear.drum(gear.shell, 1.55f, 1.44f, 3.2f);
                if (medical) {
                    gear.yaw(time * 2);
                    gear.cross(0, 4.95f + pulse * .6f, 0, 2.3f);
                }
            }
            case TETHER, BARRIER, WARD -> {
                float length = Mth.sqrt(dx * dx + dz * dz);
                boolean ward = device.kind() == BreachDevices.Kind.WARD;
                boolean trap = device.kind() == BreachDevices.Kind.TETHER;
                float height = ward ? 3 : (float)device.height();
                for (int i = 0; i < 2; i++) {
                    float x = i == 0 ? 0 : length;
                    if (trap) {
                        gear.joint(x, -.21f, 0);
                        ps.scale(.084f, .084f, .084f);
                        if (near) gear.trap(); else gear.drum(edge, 1.5f, 2.1f, 3);
                        gear.end();
                        continue;
                    }
                    if (ward) x += i == 0 ? -.52f : .52f;
                    float base = ward ? 0 : -.55f;
                    gear.box(RUBBER, x,(height+base)/2,0, .21f,height-base,.29f);
                    gear.box(gear.shell, x,base+.29f,0, .41f,.6f,.49f);
                    gear.box(METAL, x,height,0, .35f,.32f,.43f);
                    gear.box(edge, x,height+.17f,0, .26f,.11f,.34f);
                    if (near) {
                        for (int j = 0; j < 4; j++) gear.box(gear.glow, x,.32f + j * .72f,0, .26f,.14f,.34f);
                        gear.box(gear.glow, x,height * pulse,0, .32f,.19f,.39f);
                    }
                }
                if (ward) {
                    gear.box(gear.shell, length/2,3.04f,0, length+1,.13f,.42f);
                    for (int s = -1; s <= 1; s += 2) {
                        gear.box(BLACK, length/2,1.55f,s*.516f, .89f,1.08f,.09f);
                        gear.cross(length/2,1.55f,s*.58f,.71f);
                    }
                } else gear.box(METAL, length/2,height,0, length,.08f,.09f);
            }
        }
        ps.popPose();
    }

    private void lens(float x, float y, float z, float radius) {
        joint(x, y, z);
        pitch(z > 0 ? 90 : -90);
        drum(BLACK, 0, radius, .48f);
        drum(tint, .26f, radius * .75f, .16f);
        drum(glow, .42f, radius * (.32f + .19f * wave), .22f);
        end();
    }

    private void cross(float x, float y, float z, float width) {
        box(glow, x,y,z, width,width*.31f,width*.13f);
        box(glow, x,y,z, width*.31f,width,width*.15f);
    }

    private void joint(float x, float y, float z) { ps.pushPose(); ps.translate(x, y, z); }
    private void end() { ps.popPose(); }
    private void yaw(float degrees) { ps.mulPose(Axis.YP.rotationDegrees(degrees)); }
    private void roll(float degrees) { ps.mulPose(Axis.ZP.rotationDegrees(degrees)); }
    private void pitch(float degrees) { ps.mulPose(Axis.XP.rotationDegrees(degrees)); }

    // 共用白色材质，以面法线区分实体各面。八棱柱和环直接写入同一批次，不为每个切面分配矩阵。
    private void drum(int c, float y, float radius, float h) { ring(c, y, radius, radius, h); }

    private void ring(int c, float y, float radius, float width, float h) {
        float inner = radius - width, top = y + h / 2, low = y - h / 2;
        for (int i = 0; i < 8; i++) {
            float x = COS[i], z = SIN[i], u = COS[i + 1], v = SIN[i + 1];
            float nx = (x + u) * .5411961f, nz = (z + v) * .5411961f;
            face(c, nx,0,nz, x*radius,low,z*radius, 0,h,0, (u-x)*radius,0,(v-z)*radius);
            if (inner > 0) face(c, -nx,0,-nz, x*inner,low,z*inner, (u-x)*inner,0,(v-z)*inner, 0,h,0);
            for (int sign = -1; sign <= 1; sign += 2) {
                float cap = sign > 0 ? top : low;
                vertex(c, x*radius,cap,z*radius, 0,sign,0);
                vertex(c, x*inner,cap,z*inner, 0,sign,0);
                vertex(c, u*inner,cap,v*inner, 0,sign,0);
                vertex(c, u*radius,cap,v*radius, 0,sign,0);
            }
        }
    }

    private void box(int c, float x, float y, float z, float w, float h, float d) {
        x -= w/2; y -= h/2; z -= d/2;
        face(c, 1,0,0, x+w,y,z, 0,h,0, 0,0,d);
        face(c, -1,0,0, x,y,z, 0,0,d, 0,h,0);
        face(c, 0,1,0, x,y+h,z, 0,0,d, w,0,0);
        face(c, 0,-1,0, x,y,z, w,0,0, 0,0,d);
        face(c, 0,0,1, x,y,z+d, w,0,0, 0,h,0);
        face(c, 0,0,-1, x,y,z, 0,h,0, w,0,0);
    }

    private void face(int c, float nx, float ny, float nz, float x, float y, float z,
                      float ax, float ay, float az, float bx, float by, float bz) {
        vertex(c, x,y,z, nx,ny,nz);
        vertex(c, x+ax,y+ay,z+az, nx,ny,nz);
        vertex(c, x+ax+bx,y+ay+by,z+az+bz, nx,ny,nz);
        vertex(c, x+bx,y+by,z+bz, nx,ny,nz);
    }

    private void vertex(int c, float x, float y, float z, float nx, float ny, float nz) {
        PoseStack.Pose pose = ps.last();
        out.addVertex(pose, x,y,z).setColor(c).setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(c == tint || c == glow ? LightTexture.FULL_BRIGHT : light).setNormal(pose, nx,ny,nz);
    }
}
