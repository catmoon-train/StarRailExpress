package org.agmas.noellesroles.game.roles.shinjuku.client;

import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuDomainRenderer.Frame;

import static org.agmas.noellesroles.game.roles.shinjuku.client.DomainMesh.*;

/** 结界分水岭与失守破口；所有动画按场内刻或压力进度采样，不累计帧粒子。 */
final class DomainFracture {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int INK = 0x080412, HOT = 0xff6945, COLD = 0x68e4ff;

    static void draw(DomainMesh mesh, Frame f) {
        double span = Math.sqrt(1 - f.cut() * f.cut());
        if (span > .001 && f.alpha() > 0) {
            seam(mesh, f, span);
            slivers(mesh, f, span);
            if (f.stress() > 0) cracks(mesh, f, span);
        }
        if (f.shatter() < 1) scatter(mesh, f, f.shatter(), f.brokenCut());
        if (f.collapse() > 0) scatter(mesh, f, f.collapse(), f.cut());
    }

    private static void seam(DomainMesh mesh, Frame f, double span) {
        double x = f.cut(), strength = f.alpha();
        int steps = f.low() ? 40 : 80;
        for (int j = 0; j < steps; j++) {
            double a = Math.PI * j / steps, b = Math.PI * (j + 1) / steps;
            Vec3 from = new Vec3(x, Math.sin(a) * span * .994, Math.cos(a) * span * .994);
            Vec3 to = new Vec3(x, Math.sin(b) * span * .994, Math.cos(b) * span * .994);
            Vec3 edge = to.subtract(from).cross(from).normalize();
            // 四十刻的进度从两个墙脚合向穹顶；压力清零后沿原路径退回。
            boolean filled = Math.min(j, steps - 1 - j) < f.stress() * steps * .5;
            double w = .007 + .009 * hash(j + 12);
            mesh.line(from, to, from, w * 2, tint(INK, strength * .96));
            for (int side = -1; side <= 1; side += 2) {
                Vec3 shift = edge.scale(side * w);
                mesh.line(from.add(shift), to.add(shift), from, .004, tint(side < 0 ? HOT : COLD, strength * .93));
            }
            mesh.line(from, to, from, filled ? .0075 : .002, tint(filled ? 0xffdd97 : 0xe7fbff, strength * (filled ? .98 : .82)));
            double z0 = span * (2.0 * j / steps - 1), z1 = span * (2.0 * (j + 1) / steps - 1);
            Vec3 p = new Vec3(x, .0008, z0), q = new Vec3(x, .0008, z1);
            mesh.line(p, q, UP, w * 2.7, tint(INK, strength));
            for (int side = -1; side <= 1; side += 2) {
                double d = side * w;
                Vec3 u = p.add(d, 0, 0), v = q.add(d, 0, 0);
                Vec3 tip = u.lerp(v, .3).add(d * (1 + 1.5 * hash(3 * j + side)), 0, side * w);
                mesh.tri(u, v, tip, tint(INK, strength * .82));
                mesh.line(u, tip, UP, .0028, tint(side < 0 ? HOT : COLD, strength));
            }
            mesh.line(p, q, UP, .0036, tint(0xffefd7, strength));
        }
    }

    private static void slivers(DomainMesh mesh, Frame f, double span) {
        double mass = Math.abs(f.motion()), dir = Math.signum(f.motion());
        for (int i = 1; i <= (f.low() ? 20 : 74); i++) {
            double t = (hash(i + 14) + f.time() * .031) % 1;
            double z = (hash(i + 213) * 2 - 1) * span * .95;
            double dx = (hash(i + 82) - .5) * .041;
            double glint = f.alpha() * Math.sin(t * Math.PI) * (f.quiet() ? .42 : .8);
            Vec3 p = new Vec3(f.cut() + t * (dx + f.motion() * .109), .001 + (.019 + .046 * mass) * t, z);
            int rgb = (dir == 0 ? dx : dir) > 0 ? HOT : COLD;
            Vec3 a = p.add(dx, .006, .008), b = p.add(dx * .6, -.001, -.012);
            mesh.tri(p, a, b, tint(rgb, glint * .57));
            mesh.line(a, b, p.subtract(f.eye()), .0016, tint(0xdffaff, glint));
            if (mass > .05) {
                // 推进的刃口带走镜片，落败一侧的星屑反向冲回。
                Vec3 star = p.add(dir * (.1 - t * .16) * mass, .005, 0);
                mesh.line(star, star.add(.043 * dir * mass, .001, 0), UP, .0026, tint(dir > 0 ? COLD : HOT, glint * mass));
            }
        }
    }

    private static void cracks(DomainMesh mesh, Frame f, double span) {
        int rays = f.low() ? 9 : 18;
        double strength = f.alpha() * smooth(f.stress() * 9);
        int side = f.weak();
        double lift = Math.min(.46, .52 * span);
        Vec3 origin = new Vec3(side * Math.sqrt(1 - lift * lift), lift, 0);
        Vec3 up = new Vec3(-side * lift, Math.abs(origin.x), 0);
        for (int i = 0; i < rays; i++) {
            double angle = (i + hash(i + 16) * .55) * Math.PI * 2 / rays;
            double length = (.66 + hash(i + 32) * .85) * span;
            double extent = 12 * clamp((f.stress() - .22 * hash(i)) * 1.23);
            Vec3 p = origin.scale(.992);
            for (int j = 0; j < extent; j++) {
                double r = (j + 1) * length / 12;
                double a = angle + (hash(21 * i + j) - .5) * .22;
                Vec3 tangent = up.scale(Math.sin(a)).add(0, 0, Math.cos(a));
                Vec3 q = origin.scale(Math.cos(r)).add(tangent.scale(Math.sin(r))).scale(.992);
                if (q.y < .003 || (q.x - f.cut()) * side < .003) break;
                q = p.lerp(q, Math.min(1, extent - j));
                double w = .002 + .009 * (1 - j / 12.0) * (.25 + f.stress());
                mesh.line(p, q, p, w * 1.9, tint(INK, strength));
                mesh.line(p, q, p, w * .51, tint(side < 0 ? COLD : HOT, strength));
                mesh.line(p, q, p, .0018, tint(0xfff8de, strength * (f.quiet() ? .55 : 1)));
                if (j % 3 == 1) {
                    Vec3 spur = q.add(p.cross(tangent).scale(.074 * smooth(extent - j - .5))).normalize().scale(.992);
                    if (spur.y > 0 && (spur.x - f.cut()) * side > 0) {
                        mesh.tri(p, q, spur, tint(INK, strength * .42));
                        mesh.line(q, spur, p, .0032, tint(0xffe6cc, strength * .91));
                    }
                }
                p = q;
            }
        }
    }

    private static void scatter(DomainMesh mesh, Frame f, double progress, double cut) {
        boolean duel = f.shatter() < 1;
        for (int i = 1; i <= (f.low() ? 42 : 170); i++) {
            double t = clamp(progress * 1.53 - hash(i) * .52);
            if (t <= 0 || t >= 1) continue;
            double x = duel ? cut + (f.cut() - cut) * hash(i + 313) : 2 * hash(i + 313) - 1;
            double a = .16 + hash(i + 55) * 2.82, r = Math.sqrt(1 - x * x);
            Vec3 origin = new Vec3(x, r * Math.sin(a), r * Math.cos(a));
            Vec3 p = origin.scale(.971 - .28 * t).add(0, -.38 * t * t, 0);
            if (p.y < .01 || p.distanceToSqr(f.eye()) < .042) continue;
            double size = (.014 + .059 * hash(i + 732)) * (1 - t);
            Vec3 b = p.add(origin.cross(UP).normalize().scale(size));
            Vec3 c = p.add(Math.sin(t * 9) * size, size * 1.29, -size * hash(i));
            double alpha = Math.sin(t * Math.PI) * (f.quiet() ? .44 : .82);
            mesh.tri(p, b, c, tint(x < cut ? 0x8e2228 : 0x234d93, alpha));
            mesh.line(c, p, origin, .0028, tint(x < cut ? HOT : COLD, alpha));
        }
    }
}
