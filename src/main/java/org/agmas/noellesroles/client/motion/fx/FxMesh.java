package org.agmas.noellesroles.client.motion.fx;

import net.minecraft.world.phys.Vec3;

/** 相机相对坐标，非预乘 ARGB。可直接接显卡批次，也可用顶点接收器离屏取样。 */
public abstract class FxMesh {
    public enum Core { WELL, SUN, CONFLUENCE, CINDER, ECLIPSE }
    private static final Vec3 X = new Vec3(1,0,0), UP = new Vec3(0,1,0);
    protected final boolean shaded;
    public final boolean low, quiet;
    public final double time;
    public final FxBudget particles;

    protected FxMesh(boolean shaded, boolean low, boolean quiet, double time, int budget) {
        this.shaded = shaded;
        this.low = low;
        this.quiet = quiet;
        this.time = time;
        particles = new FxBudget(budget);
    }

    protected abstract void vertex(Vec3 p, int argb, float u, float v);

    public static double clamp(double t) { return Math.clamp(t, 0, 1); }
    public static double smooth(double t) { double p = clamp(t); return p*p*(3 - 2*p); }
    public static double hash(int seed) {
        int v = seed * 0x9E3779B9;
        v = (v ^ (v >>> 16)) * 0x7feb352d;
        v = (v ^ (v >>> 15)) * 0x846ca68b;
        return ((v ^ (v >>> 16)) & 0xFFFFFF) / 16777216.0;
    }
    public static int tint(int rgb, double alpha) { return ((int)(clamp(alpha)*255 + .5) << 24) | (rgb & 0xffffff); }
    public static Vec3 perpendicular(Vec3 direction) {
        if (direction.lengthSqr() < 1e-9) return X;
        return direction.cross(Math.abs(direction.y) > .96 ? X : UP).normalize();
    }

    public void tri(Vec3 a, Vec3 b, Vec3 c, int color) {
        if ((color >>> 24) != 0) tri(a,b,c,color,color,color);
    }
    public void tri(Vec3 a, Vec3 b, Vec3 c, int ca, int cb, int cc) {
        vertex(a, ca, 0, 0); vertex(b, cb, 0, 0); vertex(c, cc, 0, 0);
    }
    public void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
        tri(a,b,c,color); tri(c,d,a,color);
    }
    public void line(Vec3 a, Vec3 b, Vec3 normal, double width, int color) {
        Vec3 offset = b.subtract(a).cross(normal).normalize().scale(width * .5);
        quad(a.subtract(offset), a.add(offset), b.add(offset), b.subtract(offset), color);
    }

    /** 连续共边的笔触，起止收尖。两个基向量可不等长，便于做椭圆冲击波。 */
    public void arc(Vec3 p, Vec3 x, Vec3 y, double radius, double width, double angle, double sweep, int argb) {
        if (width <= 0 || radius <= 0 || argb >>> 24 == 0) return;
        int n = Math.clamp((int)(Math.abs(sweep) * (low ? 4 : 8)), 5, 64);
        Vec3 a = null, b = null;
        for (int i = 0; i <= n; i++) {
            double u = (double)i/n, t = angle + sweep*u;
            Vec3 dir = x.scale(Math.cos(t)).add(y.scale(Math.sin(t)));
            double w = width * Math.sin(u * Math.PI) * (1.45 - u);
            Vec3 c = p.add(dir.scale(radius - w)), d = p.add(dir.scale(radius));
            if (i != 0) quad(a,b,d,c,argb);
            a = c; b = d;
        }
    }

    /** 核心只覆盖局部面片，不采屏、不写深度。贴近相机时先淡出光晕再消隐。 */
    public void core(Core style, Vec3 p, double radius, int rgb, double opacity) {
        if (!(radius > .001) || p.lengthSqr() < .01) return;
        double alpha = opacity * smooth((p.length()/radius - .86)/1.26) * (quiet ? .74 : 1);
        if (alpha < .01) return;
        Vec3 normal = p.normalize(), x = perpendicular(normal), y = normal.cross(x);
        if (shaded) {
            Vec3 u = x.scale(radius*2.5), v = y.scale(radius*2.5);
            // 各材质占八个 U 单位；三角形三个顶点的材质编号相同，无需切换着色器。
            float id = 8 * (1 + style.ordinal());
            Vec3 a = p.subtract(u).subtract(v), b = p.add(u).subtract(v), c = p.add(u).add(v), d = p.subtract(u).add(v);
            int color = tint(rgb, alpha);
            vertex(a,color,id-2.5f,-2.5f); vertex(b,color,id+2.5f,-2.5f); vertex(c,color,id+2.5f,2.5f);
            vertex(c,color,id+2.5f,2.5f); vertex(d,color,id-2.5f,2.5f); vertex(a,color,id-2.5f,-2.5f);
            return;
        }
        if (style == Core.ECLIPSE) {
            Vec3 last = x.scale(radius);
            for (int i=1; i<=4; i++) {
                Vec3 next = normal.cross(last);
                tri(p,p.add(last),p.add(next),tint(0x090619,alpha));
                line(p.add(last),p.add(next),normal,radius*.12,tint(rgb,alpha));
                line(p,p.add(last.add(next).scale(.44)),normal,radius*.056,tint(0xffffff,alpha));
                last = next;
            }
            return;
        }
        boolean dark = style == Core.WELL, dual = style == Core.CONFLUENCE;
        int n = low ? 16 : 32;
        double twist = dual ? time*.12 : 0;
        Vec3 last = x.scale(radius*Math.cos(twist)).add(y.scale(radius*Math.sin(twist)));
        Vec3 inner = x.scale(radius*.48*Math.cos(twist+.86)).add(y.scale(radius*.48*Math.sin(twist+.86)));
        for (int i = 1; i <= n; i++) {
            double a = twist + i * 2*Math.PI/n;
            double width = style == Core.CINDER && (i&1)!=0 ? radius*.78 : radius;
            Vec3 next = x.scale(width*Math.cos(a)).add(y.scale(width*Math.sin(a)));
            int shade = dual ? (i > n/2 ? 0xff437f : 0x457aff) : rgb;
            int rim = tint(shade,alpha), center = tint(dark ? 0x060619 : 0xfffbea,alpha);
            tri(p,p.add(last.scale(1.96)),p.add(next.scale(1.96)),tint(shade,.56*alpha),shade,shade);
            if (dual) {
                Vec3 bend = x.scale(radius*.48*Math.cos(a+.86)).add(y.scale(radius*.48*Math.sin(a+.86)));
                int mid = tint(i > n/2 ? 0xff73cf : 0xa38cff,alpha);
                tri(p.add(last),p.add(next),p.add(inner),rim,rim,mid);
                tri(p.add(next),p.add(bend),p.add(inner),rim,mid,mid);
                tri(p,p.add(inner),p.add(bend),center,mid,mid);
                inner = bend;
            } else {
                tri(p,p.add(last),p.add(next),center,rim,rim);
                tri(p,p.add(last.scale(dark?.55:.32)),p.add(next.scale(dark?.55:.32)),center);
            }
            last = next;
        }
        arc(p,x,y,radius*1.03,radius*.11,time*.17,4.8,tint(0xfffcef,alpha));
    }
}
