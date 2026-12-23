package org.agmas.noellesroles.game.roles.shinjuku.client;

import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuDomainRenderer.Frame;

import static org.agmas.noellesroles.game.roles.shinjuku.client.DomainMesh.*;

/** 地面到远景之间的三层视差：断柱和神龛、升起的路面、向着奇点内旋的星流。 */
final class DomainInterior {
    private static final Vec3 HOLE = new Vec3(.8772685, .48, 0), NORTH = new Vec3(-.48, .8772685, 0);
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final double TAU = Math.PI * 2;

    static void draw(DomainMesh mesh, Frame f) {
        if (f.alpha() < .01) return;
        if (f.cut() > -1) {
            columns(mesh, f);
            DomainShrine.draw(mesh, f);
        }
        if (f.cut() < 1) {
            stars(mesh, f);
            asphalt(mesh, f);
        }
    }

    private static void columns(DomainMesh mesh, Frame f) {
        int count = f.low() ? 16 : 32;
        for (int i = 0; i < count; i++) {
            double angle = TAU * (i + .06 + .35 * hash(i)) / count;
            double radius = .82 + hash(i + 1) * .12;
            Vec3 p = new Vec3(Math.cos(angle) * radius, .0006, Math.sin(angle) * radius);
            if (p.x > f.cut() - .04 || p.x < -.68 && Math.abs(p.z) < .33) continue;
            double alpha = f.alpha() * smooth((p.distanceTo(f.eye()) - .19) * 4) * smooth((f.cut() - p.x - .04) * 9);
            if (alpha < .01) continue;
            double h = .07 + hash(3 * i + 41) * .25;
            Vec3 lean = new Vec3(.06 * (hash(11 * i) - .5), h, .09 * (hash(13 * i) - .5));
            // 不齐的折口与中段斜切；留一道透出血色背景的空隙。
            Vec3 prev = p.add(.023, 0, 0), prevTip = prev.add(lean);
            for (int j = 1; j <= 8; j++) {
                Vec3 rim = p.add(Math.cos(j * TAU / 8) * .023, 0, Math.sin(j * TAU / 8) * .023);
                Vec3 tip = rim.add(lean).add(0, j == 8 ? 0 : .055 * hash(i * 19 + j), 0);
                Vec3 a = prev.lerp(prevTip, .55), b = rim.lerp(tip, .55);
                int color = tint(j < 5 ? 0xc4765b : 0x48212a, alpha);
                mesh.quad(prev, rim, b, a, color);
                mesh.quad(a.add(0, .009, 0), b.add(0, .009, 0), tip, prevTip, color);
                mesh.tri(prevTip, tip, p.add(lean), tint(0xffddb4, alpha));
                mesh.line(a, b, UP, .004, tint(0xff7850, alpha));
                prev = rim;
                prevTip = tip;
            }
        }
        if (f.low()) return;
        for (int i = 0; i < 82; i++) {
            double t = (hash(i + 21) + f.time() * .006) % 1;
            double a = TAU * hash(i + 47);
            Vec3 p = new Vec3(.83 * Math.cos(a) + .019 * Math.sin(t * 7), t * .46, .83 * Math.sin(a));
            if (p.x >= f.cut() || p.distanceToSqr(f.eye()) < .025) continue;
            double alpha = f.alpha() * Math.sin(Math.PI * t) * (f.quiet() ? .3 : .63);
            mesh.line(p, p.add(.004, .011, 0), f.eye().subtract(p), .0023, tint(0xff9a59, alpha));
        }
    }

    private static Vec3 orbit(double radius, double angle, double layer) {
        return HOLE.add(NORTH.scale(radius * Math.sin(angle))).add(0, 0, radius * Math.cos(angle)).normalize().scale(layer);
    }

    private static void stars(DomainMesh mesh, Frame f) {
        int count = f.low() ? 65 : 240;
        double strength = f.alpha() * (f.quiet() ? .58 : 1);
        for (int i = 1; i <= count; i++) {
            double t = (hash(i + 21) + f.time() * (.006 + hash(i) * .012)) % 1;
            double angle = i * 2.39996323 + .95 * t * t;
            double r = .146 + (1 - t) * (1.3 + .82 * hash(i + 87));
            double layer = .72 + .26 * hash(i + 634);
            Vec3 p = orbit(r, angle, layer);
            if (p.x < f.cut() || p.y < .025 || p.distanceToSqr(f.eye()) < .031) continue;
            Vec3 end = orbit(r + .108 * hash(i + 33), angle - .044 * t, layer);
            if (end.x < f.cut() || end.y < .005) continue;
            double alpha = strength * Math.sin(Math.PI * t) * smooth((p.x - f.cut()) * 10);
            Vec3 n = p.subtract(f.eye());
            mesh.line(p, end, n, .0036, tint(0x288bfc, alpha * .31));
            mesh.line(p, end, n, .0011, tint(i % 3 == 0 ? 0x75baff : 0xccfbff, alpha * .9));
            if (i % 5 == 0) {
                mesh.line(p.add(0, -.006, 0), p.add(0, .006, 0), n, .0014, tint(0xf5ffff, alpha));
                mesh.line(p.add(0, 0, -.003), p.add(0, 0, .003), n, .0012, tint(0x80eaff, alpha));
            }
        }
        // 错开前后两圈掠过暗核的弧线，中心留黑。
        for (int band = 0; band < (f.low() ? 1 : 4); band++) {
            double base = band * 1.56 - f.time() * (.013 + band * .003);
            double radius = .144 + .008 * band * band;
            for (int i = 0; i < 25; i++) {
                Vec3 p = orbit(radius, base + i * .109, .973 - .023 * band);
                Vec3 q = orbit(radius, base + (i + 1) * .109, .973 - .023 * band);
                if (Math.min(p.x, q.x) <= f.cut()) continue;
                double alpha = strength * (1 - i / 25.0);
                mesh.line(p, q, p, .008, tint(0x7aeaff, alpha * .44));
                mesh.line(p, q, p, .0028, tint(0xe5ffff, alpha));
            }
        }
    }

    private static void asphalt(DomainMesh mesh, Frame f) {
        for (int i = 1; i <= (f.low() ? 24 : 83); i++) {
            double t = (hash(i + 174) + f.time() * .0037) % 1;
            double phi = i * 2.4 + t * .26, a = TAU * hash(i) + t * 1.3;
            double radius = .78 + hash(i + 65) * .15 - .17 * t * t;
            double w = .014 + .049 * hash(i + 9) * (1 - .54 * t);
            Vec3 p = new Vec3(Math.cos(phi) * radius, .034 + .49 * t * t, Math.sin(phi) * radius);
            if (p.x < f.cut() + 1.6 * w) continue;
            double alpha = f.alpha() * smooth(t * 8) * smooth((1 - t) * 3) * smooth((p.distanceTo(f.eye()) - .17) * 4);
            if (alpha < .01) continue;
            Vec3 u = new Vec3(Math.cos(a), .2 * Math.sin(a), Math.sin(a)).scale(w);
            Vec3 v = new Vec3(-Math.sin(a), t * .91, Math.cos(a)).scale(w * .77);
            Vec3 a0 = p.add(u), b = p.add(v), c = p.subtract(u), d = p.subtract(v.scale(.67));
            Vec3 down = new Vec3(0, -.41 * w, 0);
            mesh.quad(a0, b, b.add(down), a0.add(down), tint(0x1a356a, alpha));
            mesh.quad(b, c, c.add(down), b.add(down), tint(0x050d24, alpha));
            mesh.quad(c, d, d.add(down), c.add(down), tint(0x173055, alpha));
            mesh.quad(d, a0, a0.add(down), d.add(down), tint(0x0c204b, alpha));
            mesh.quad(a0, b, c, d, tint(i % 4 == 0 ? 0x556782 : 0x2a4262, alpha));
            mesh.line(a0, b, UP, .003, tint(0x61dbff, alpha));
            mesh.line(b, c, UP, .0017, tint(0xc9f9ff, alpha));
            if (i % 3 == 0) mesh.line(a0, c, UP, .19 * w, tint(0xa6c0d0, alpha));
        }
    }
}
