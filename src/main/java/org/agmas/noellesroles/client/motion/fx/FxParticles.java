package org.agmas.noellesroles.client.motion.fx;

import net.minecraft.world.phys.Vec3;
import static org.agmas.noellesroles.client.motion.fx.FxMesh.*;

/** 解析式粒子：同一粒子编号在跳帧、倒放和不同画质下沿同一轨迹运动，不持有原版粒子对象。 */
public final class FxParticles {
    public enum Style { PIXEL, STREAK, LIGHTNING }
    private FxParticles() {}

    public static void burst(FxMesh mesh, Style style, Vec3 center, double progress, double radius,
                             int rgb, int count, int seed) {
        double k = clamp(progress);
        if (k <= 0 || k >= 1 || radius <= 0) return;
        int n = mesh.particles.take(mesh.low ? (count + 2)/3 : count, center.length());
        double alpha = (1 - smooth((k-.18)/.82)) * (mesh.quiet ? .56 : 1);
        for (int i = 0; i < n; i++) {
            int id = seed + i*31;
            double angle = seed*.31 + i*2.399963;
            double y = (hash(id+2) - (style == Style.PIXEL ? .15 : .5))*1.8;
            Vec3 dir = new Vec3(Math.cos(angle), y, Math.sin(angle)).normalize();
            double l = radius * (.42 + .58*hash(id+1)) * Math.sqrt(k);
            Vec3 tip = center.add(dir.scale(l));
            if (tip.lengthSqr() < .29) continue;
            double w = (.023 + .044*hash(id)) * (1 - .6*k) * Math.clamp(radius*.5,.7,2);
            int color = i%4 == 0 ? 0xfff9e2 : rgb;
            if (style == Style.PIXEL) {
                Vec3 at = tip.add(0,-radius*.39*k*k,0);
                pixel(mesh, at, w, tint(color,alpha));
            } else if (style == Style.STREAK) {
                Vec3 wing = dir.cross(tip.normalize()).scale(w);
                Vec3 base = tip.subtract(dir.scale(l*(.55-.37*k)));
                mesh.tri(base,tip.add(wing),tip.subtract(wing),rgb,tint(color,alpha),tint(color,alpha));
            } else {
                Vec3 base = center.add(dir.scale(l*k*.71));
                Vec3 elbow = base.lerp(tip,.58).add(perpendicular(dir).scale((hash(id+8)-.5)*l*.4));
                Vec3 normal = tip.normalize();
                mesh.line(base,elbow,normal,w*2.2,tint(0x16071f,alpha));
                mesh.line(elbow,tip,normal,w*1.6,tint(0x16071f,alpha));
                mesh.line(base,elbow,normal,w,tint(rgb,alpha));
                mesh.line(elbow,tip,normal,w*.62,tint(color,alpha));
            }
        }
    }

    /** 沿圆周错峰升起，不按帧发射。适合固定场地、结界和短暂的蓄力。 */
    public static void motes(FxMesh m, Vec3 p, double age, double radius, double height, int rgb, int count) {
        int n = m.particles.take(m.low ? count/3 : count, p.length());
        for (int i = 0; i < n; i++) {
            double k = (age*.051 + hash(i+32)) % 1, a = 2.399963*i + .42*k;
            double r = radius*(.72+.28*hash(i));
            Vec3 at = p.add(Math.cos(a)*r,height*k,Math.sin(a)*r);
            if (at.lengthSqr() < .4) continue;
            pixel(m,at,.018+.032*hash(i+17),tint(rgb,Math.sin(k*Math.PI)*(m.quiet?.48:.86)));
        }
    }

    private static void pixel(FxMesh m, Vec3 p, double w, int color) {
        Vec3 view = p.normalize(), x = perpendicular(view).scale(w), y = view.cross(x);
        m.quad(p.subtract(x).subtract(y),p.add(x).subtract(y),p.add(x).add(y),p.subtract(x).add(y),color);
    }
}
