package org.agmas.noellesroles.game.roles.shinjuku.client;

import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet;

import static org.agmas.noellesroles.game.roles.shinjuku.client.DomainMesh.*;

/** 负方已经由裁判锁定。这一击只有画面，既不产生投射物也不再次结算伤害。 */
final class ShinjukuFinale {
    private ShinjukuFinale() {}

    static void draw(DomainMesh m, Vec3 center, boolean red, double t, boolean low, boolean quiet) {
        var fx = new TechniqueMesh(m, t, low, quiet);
        Vec3 dir = new Vec3(red ? 1 : -1, 0, 0);
        Vec3 start = center.add(dir.scale(.68 - ShinjukuNet.STAGE_X)).add(0, red ? 1.31 : 1.39, 0);
        Vec3 target = center.add(dir.scale(ShinjukuNet.STAGE_X)).add(0, 1.27, 0);
        double impact = t - ShinjukuNet.FINISH_HIT;
        double wind = smooth((t - 3) / 16) * (1 - smooth((t - 22) / 5));
        if (red) {
            for (int i = 0; i < 3; i++) {
                double length = (.33 + i * .28) * wind;
                Vec3 mark = start.add(0, .24 - i * .16, 0);
                Vec3 edge = new Vec3(0, .43, 1).scale(length);
                m.line(mark.subtract(edge), mark.add(edge), dir, .059, tint(0xec052f, wind));
                m.line(mark.subtract(edge), mark.add(edge), dir, .016, tint(0xffefce, wind));
            }
            if (impact >= -7 && impact < 9) fx.worldCut(start, target, center.y + .04, impact + 7, 7);
            if (impact >= 0 && impact < 11) fx.wound(target, dir, impact / 11, true);
        } else {
            Vec3 shift = new Vec3(0, .12, .56).scale(1 - smooth((t - 8) / 12));
            double power = smooth(t / 9) * (1 - smooth((t - 16) / 5));
            fx.sphere(start.add(shift), dir, 16, .17, power, false);
            fx.sphere(start.subtract(shift), dir, 17, .17, power, false);
            double release = clamp((impact + 6) / 6);
            Vec3 point = start.lerp(target, release);
            double radius = .12 + .34 * smooth((t - 15) / 9) + 1.14 * smooth(impact / 7);
            double alpha = smooth((t - 14) / 7) * (1 - smooth(impact / 10));
            if (impact > -6 && impact < 3) fx.wake(start, point, dir, 18, .58, true);
            fx.sphere(point, dir, 18, radius, alpha, true);
        }
        if (impact < 0 || impact >= 17) return;
        double k = impact / 17, fade = (1 - k) * (quiet ? .42 : 1);
        int color = red ? 0xff163c : 0xb150ff;
        // 以接触点为原点拉出不等长的墨线，让近景和侧景都看得到命中方向。
        for (int i = 0; i < (low ? 16 : 42); i++) {
            double theta = i * 2.39996, span = (1.3 + 3.2 * hash(i + 28)) * Math.sqrt(k);
            Vec3 axis = new Vec3((hash(i) - .42) * 1.9, Math.sin(theta), Math.cos(theta));
            Vec3 tip = target.add(axis.scale(span));
            Vec3 root = target.add(axis.scale(span * (.23 + .75 * k)));
            Vec3 edge = axis.cross(target).normalize().scale(.11 * (1-k));
            m.tri(tip, root.add(edge), root.subtract(edge), color, tint(color, fade), tint(color, fade));
            m.line(root, tip, target.normalize(), .027, tint(0xfff3d9, fade));
        }
    }
}
