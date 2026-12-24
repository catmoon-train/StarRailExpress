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
            // 三道掌纹从指尖向外卷开，最后收束到同一个斩击平面。
            for (int j=-1;j<=1;j++) {
                Vec3 last = null;
                double roll = .39 + j*.32 + smooth((t-12)/10)*.68;
                Vec3 along = new Vec3(0, Math.sin(roll), Math.cos(roll));
                Vec3 edge = dir.cross(along);
                for (int i=0;i<=18;i++) {
                    double u=i/9.0-1;
                    Vec3 pt = start.add(along.scale(u*(.49+.15*j)*wind))
                            .add(edge.scale((j*.16+.21*u*u-.14)*wind)).add(dir.scale(.11*(1-u*u)));
                    if (last != null) {
                        double w = (.035 + .063*(1-u*u))*wind;
                        m.line(last,pt,dir,w,tint(0xfa042c,.77*wind));
                        m.line(last,pt,dir,w*.27,tint(0xffefce,wind));
                    }
                    last=pt;
                }
            }
            if (t>=23 && impact<1) fx.slash(start,target,t-23,7,false,true);
            if (impact >= -7 && impact < 9) fx.worldCut(start, target, center.y + .04, impact + 7, 7);
            if (impact >= 0 && impact < 11) fx.wound(target, dir, impact / 11, true);
            if (impact >= 3 && impact < 14) {
                for (int i=-1;i<=1;i++) {
                    double slice = smooth((impact-4-i)/3), fade = 1-smooth((impact-7-i)/6);
                    Vec3 mark = target.add(0,.29*i,.44);
                    Vec3 last = null;
                    for (int j=0; j<=18; j++) {
                        double x = j/9.0-1, taper=1-x*x;
                        Vec3 p = mark.add(dir.scale((1.29+.27*i)*slice*x)).add(0, (.39*x+.18*taper)*slice, 0);
                        if (last!=null) {
                            double w = (.022+.092*taper)*fade;
                            m.line(last,p,new Vec3(0,0,1),w,tint(0xff133e,.85*slice*fade));
                            m.line(last,p,new Vec3(0,0,1),w*.32,tint(0xffffe7,slice*fade));
                        }
                        last=p;
                    }
                }
            }
        } else {
            double phase = -.38 + 2.72*smooth((t-10)/11);
            double spread = .58*(1-smooth((t-9)/12));
            Vec3 shift = new Vec3(0, .41*Math.sin(phase), Math.cos(phase)).scale(spread);
            double power = smooth(t / 9) * (1 - smooth((t - 16) / 5));
            fx.sphere(start.add(shift), dir, 16, .17, power, false);
            fx.sphere(start.subtract(shift), dir, 17, .17, power, false);
            double release = smooth((impact + 6) / 6);
            Vec3 point = start.lerp(target, release);
            double radius = .12 + .4*smooth((t-15)/9) + 1.16*smooth(impact/5);
            double alpha = smooth((t-14)/7) * (1-smooth(impact/9));
            if (impact > -6 && impact < 3) fx.wake(start, point, dir, 18, .58, true);
            fx.sphere(point, dir, 18, radius, alpha, true);
            if (impact>=0 && impact<13) {
                double life = impact/13;
                for (int ring=0;ring<2;ring++) {
                    double r = (.19+Math.sqrt(life)*(2.62-.67*ring));
                    for (int i=0;i<48;i++) {
                        if (i%8==0) continue;
                        double a = Math.PI*i/24 + life*(ring==1?-2:2), b=a+Math.PI/24;
                        Vec3 u = dir.scale(.4+.45*ring).add(0,0,ring==1?.6:-.92);
                        Vec3 left=target.add(u.scale(Math.cos(a)*r)).add(0,Math.sin(a)*r,0);
                        Vec3 right=target.add(u.scale(Math.cos(b)*r)).add(0,Math.sin(b)*r,0);
                        m.line(left,right,target.normalize(),.072*(1-life),tint(ring==0?0x7cceff:0xff5bb8,1-life));
                    }
                }
            }
        }
        if (t>=45) {
            // 冲击落在后背实际着地处，地面碎片有自己的弹起、下落轨迹。
            double age = clamp((t-45)/8);
            Vec3 point = target.add(dir.scale(1.54)).add(0,-1.22,0);
            for (int i=0;i<(low?12:30);i++) {
                double angle = i*2.39996, wave = Math.sin(age*Math.PI);
                Vec3 rad = new Vec3(Math.cos(angle),0,Math.sin(angle));
                Vec3 p = point.add(rad.scale((.49+hash(i+2)*1.63)*Math.sqrt(age)));
                Vec3 wing = new Vec3(-rad.z,0,rad.x).scale(.12*(1-age));
                Vec3 shard = p.add(rad.scale(.17)).add(0,wave*(.06+.4*hash(117+i)),0);
                m.tri(p.add(wing),p.subtract(wing),shard,tint(0x242135,1-age),tint(0x878597,1-age),
                        tint(red?0xff543a:0xa575ff,wave));
            }
        }
        if (impact < 0 || impact >= 17) return;
        double k = impact / 17, fade = (1 - k) * (quiet ? .42 : 1);
        int color = red ? 0xff163c : 0xb150ff;
        // 以接触点为原点拉出不等长的墨线，让近景和侧景都看得到命中方向。
        for (int i = 0; i < (low ? 12 : 28); i++) {
            double theta = i * 2.39996, span = (.95 + 2.84 * hash(i + 28)) * Math.sqrt(k);
            Vec3 axis = new Vec3((hash(i) - .42) * 1.9, Math.sin(theta), Math.cos(theta));
            Vec3 tip = target.add(axis.scale(span));
            Vec3 root = target.add(axis.scale(span * (.23 + .75 * k)));
            Vec3 edge = axis.cross(target).normalize().scale(.11 * (1-k));
            m.tri(tip, root.add(edge), root.subtract(edge), color, tint(color, fade), tint(color, fade));
            m.line(root, tip, target.normalize(), .027, tint(0xfff3d9, fade));
        }
    }
}
