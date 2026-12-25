package org.agmas.noellesroles.game.roles.shinjuku.client;

import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet.State;

import static org.agmas.noellesroles.game.roles.shinjuku.client.DomainMesh.smooth;

/** 只为两位参战者取景。时间取自动作快照，暂停期间不自行跑完整条轨道。 */
final class ShinjukuCinema {
    private static int shot = -1, age, lastBeat = -1;
    private static boolean ownsCamera;

    private ShinjukuCinema() {}

    static void release() {
        if (ownsCamera) AdvancedCameraDirector.clearFixedOverride();
        ownsCamera = false;
        shot = lastBeat = -1;
        age = 0;
    }

    static boolean active() { return ownsCamera; }

    static float frame(float partial) { return age + partial; }

    static void tick(Minecraft mc, State s) {
        if (ShinjukuClient.watching()) {
            // 观众保留自主机位，只同步处决的时间轴和音效。
            if (s.finishing()) {
                int stamp = s.winner().age();
                age = Math.clamp(age + 1, stamp, stamp + 1);
                impact(s);
            } else { age = 0; lastBeat = -1; }
            return;
        }
        if ((!s.opening() && !s.finishing()) || AdvancedCameraDirector.isTrackActive()
                || (!ownsCamera && AdvancedCameraDirector.shouldOverride())) {
            if (ownsCamera) release();
            return;
        }
        int stamp = s.red().age();
        age = shot < 0 ? stamp : Math.clamp(age + 1, stamp, stamp + 1);
        boolean quiet = ShinjukuClient.reduceFlash();
        if (s.opening()) {
            opening(s.center(), mc.player.getId() == s.red().id(), quiet);
        } else {
            finish(s.center(), s.winner().sukuna(), quiet);
            impact(s);
        }
    }

    private static void impact(State s) {
        boolean red = s.winner().sukuna();
        if (beat(4)) ShinjukuClient.sound(red ? "guard" : "blue", .78f, .47f);
        if (beat(16)) ShinjukuClient.sound(red ? "rush" : "red", .83f, .48f);
        if (beat(23)) ShinjukuClient.sound(red ? "cleave" : "purple", 1.04f, .72f);
        if (beat(ShinjukuNet.FINISH_HIT)) ShinjukuClient.sound(red ? "world" : "burst", .91f, .86f);
        if (beat(46)) ShinjukuClient.sound("fall", 1, .58f);
        lastBeat = age;
    }

    private static boolean beat(int tick) {
        return lastBeat < tick && age >= tick && age < tick + 4;
    }

    private static void opening(Vec3 center, boolean selfRed, boolean quiet) {
        if (age < 38) {
            int side = age < 19 ? 1 : -1;
            double u = quiet ? .54 : smooth((age % 19) / 18.0);
            Vec3 actor = center.add(-12 * side, 0, 0);
            take(side == 1 ? 0 : 1, actor.add(side * (3.18 - .89 * u), 1.51 + .49 * u, 1.32 - .8 * u),
                    actor.add(.15 * side, 1.84 + .15 * u, 0), 44 - u * 5);
        } else if (age < 58) {
            double u = quiet ? .45 : smooth((age - 38) / 20.0);
            take(2, center.add(3.8 - u * 6.2, 13 - u * 8, 20 - u * 2), center.add(0, 1, 0), 65);
        } else {
            double u = quiet ? .4 : smooth((age - 58) / 15.0);
            int side = selfRed ? 1 : -1;
            take(3, center.add(-side * (15.9 - 2.8 * u), 2.52 - .6 * u, side * (1.08 - .46 * u)),
                    center.add(side * 12, 1.58, 0), 54 + 16 * u);
        }
    }

    private static void finish(Vec3 center, boolean red, boolean quiet) {
        int sign = red ? 1 : -1;
        Vec3 winner = center.add(-sign * ShinjukuNet.STAGE_X, 0, 0);
        if (age < 19) {
            double u = quiet ? .55 : smooth(age / 18.0);
            take(4, winner.add(sign * (3.12 - .49 * u), 1.45 + .38 * u, 1.62 - .77 * u),
                    winner.add(sign * .38, 1.72, 0), 48 - 7 * u);
        } else if (age < 34) {
            double u = quiet ? .48 : smooth((age - 19) / 11.0);
            double hit = quiet ? 0 : Math.max(0, 1 - Math.abs(age - ShinjukuNet.FINISH_HIT) / 3.0);
            take(5, center.add(sign * (-1.89 + u * 2.62), 1.02 + u * .51 + hit * .085, 6.45 - .63 * u),
                    center.add(sign * (.51 * u - .13), 1.28, 0), 48 + 6 * hit);
        } else if (age < 41) {
            double u = quiet ? .5 : smooth((age - 34) / 7.0);
            take(6, center.add(sign * (1.31 + 1.28*u), 1.05 + .42*u, 4.46 + u),
                    center.add(sign * (2.52 + .92*u), 1.25, 0), 44 + 8*u);
        } else {
            double u = quiet ? .6 : smooth((age - 41) / 13.0);
            take(7, center.add(sign * (2.35 - u * .94), 1.43 - u * .46, 8.65 - u * .32),
                    center.add(sign * 1.06, 1.06, 0), 45 - 2 * u);
        }
    }

    private static void take(int index, Vec3 eye, Vec3 focus, double fov) {
        Vec3 d = focus.subtract(eye);
        float yaw = (float)Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float)-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        // 切镜同时重置插值的两端，避免一帧内从一张脸穿过整条街到另一张脸。
        if (index != shot) AdvancedCameraDirector.setFixedOverride(eye, yaw, pitch, (float)fov);
        AdvancedCameraDirector.setFixedOverride(eye, yaw, pitch, (float)fov);
        shot = index;
        ownsCamera = true;
    }

    static void matte(GuiGraphics g, State s, float pt) {
        if (!ownsCamera) return;
        int w = g.guiWidth(), h = g.guiHeight(), x = w / 2;
        float t = frame(pt);
        double duration = s.opening() ? ShinjukuNet.OPENING_TICKS : ShinjukuNet.EXECUTION_TICKS;
        int bar = (int)(h * .098 * smooth(t / 4) * smooth((duration - t) / 6));
        boolean red = s.opening() ? t < 19 : s.winner().sukuna();
        int color = red ? 0xfff12649 : 0xff40d6ff;
        g.fill(0, 0, w, bar, 0xff090811);
        g.fill(0, h - bar, w, h, 0xff090811);
        var font = Minecraft.getInstance().font;
        if (s.opening() && t < 38) {
            String name = Component.translatable("announcement.star.role." + (red ? "sukuna" : "gojo")).getString();
            int width = font.width(name) + 22;
            int left = red ? 0 : w - width;
            g.fill(left, h - bar - 21, left + width, h - bar - 3, 0xe20a0913);
            g.fill(left, h - bar - 4, left + width, h - bar - 2, color);
            g.drawCenteredString(font, name, left + width / 2, h - bar - 16, 0xfff5eee5);
        } else if (bar > 11) {
            String key = s.opening() ? "title" : red ? "world" : "purple";
            g.drawCenteredString(font, Component.translatable("shinjuku." + key), x, h - bar / 2 - 4,
                    s.opening() ? 0xfff5eee5 : color);
        }
        if (!s.opening()) {
            double beat = Math.abs(t - ShinjukuNet.FINISH_HIT);
            double shade = Math.max(smooth((3 - t) / 3), smooth((t - duration + 5) / 5));
            if (beat < 1.8 && !ShinjukuClient.reduceFlash()) shade = Math.max(shade, .45 * (1 - beat / 1.8));
            if (shade > 0) g.fill(0, 0, w, h, DomainMesh.tint(0x090611, shade));
        }
    }
}
