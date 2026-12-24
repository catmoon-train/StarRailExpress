package org.agmas.noellesroles.game.roles.shinjuku.client;

import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet.Actor;

import static org.agmas.noellesroles.game.roles.shinjuku.client.DomainMesh.*;

/** 所有传入坐标已减去相机位置。刀面而非单条射线承担正视可读性。 */
final class TechniqueMesh {
    private static final Vec3 UP = new Vec3(0, 1, 0), X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1);
    private static final int RED = 0xff173e, BLUE = 0x159fff, CYAN = 0x67faff, PURPLE = 0xb551ff, INK = 0x100416;
    private static final double TAU = Math.PI * 2;
    private final DomainMesh mesh;
    private final double time;
    private final boolean low, quiet;

    TechniqueMesh(DomainMesh mesh, double time, boolean low, boolean quiet) {
        this.mesh = mesh;
        this.time = time;
        this.low = low;
        this.quiet = quiet;
    }

    private static Vec3 cross(Vec3 v) {
        return v.cross(Math.abs(v.y) > .96 ? X : UP).normalize();
    }

    private static Vec3 polar(Vec3 u, Vec3 v, double angle) {
        return u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
    }

    /** 外层柔光、实体色带、极窄高亮芯。明亮街道上仍由暗色轮廓读出刃口。 */
    private void stroke(Vec3 a, Vec3 b, double width, int rgb, double alpha) {
        if (alpha <= .01 || width <= 0) return;
        Vec3 tangent = b.subtract(a);
        Vec3 normal = tangent.cross(a.add(b));
        if (normal.lengthSqr() < 1e-9) normal = cross(tangent.normalize());
        Vec3 n = normal.normalize().scale(width * .5);
        if (!low) {
            int glow = tint(rgb, alpha * (quiet ? .17 : .46));
            Vec3 wide = n.scale(4.2);
            feather(a, b, wide, glow, rgb);
            feather(a, b, wide.reverse(), glow, rgb);
        }
        ribbon(a, b, n, tint(rgb, alpha));
        ribbon(a, b, n.scale(.28), tint(0xfff8ef, alpha * (quiet ? .56 : .94)));
    }

    private void feather(Vec3 a, Vec3 b, Vec3 n, int solid, int clear) {
        Vec3 farA=a.add(n), farB=b.add(n);
        mesh.tri(a,b,farA,solid,solid,clear);
        mesh.tri(b,farB,farA,solid,clear,clear);
    }

    private void ribbon(Vec3 a, Vec3 b, Vec3 n, int color) {
        mesh.quad(a.subtract(n), a.add(n), b.add(n), b.subtract(n), color);
    }

    private void blade(Vec3 p, Vec3 along, Vec3 edge, Vec3 depth, double span, double width, double strength, int color) {
        if (strength < .02) return;
        int pieces = low ? 10 : 22;
        Vec3 prev = null, outer = null, inner = null;
        for (int i = 0; i <= pieces; i++) {
            double x = i * 2.0 / pieces - 1, bow = 1 - x * x;
            Vec3 pt = p.add(along.scale(x * span)).add(edge.scale((bow - .67) * span * .26))
                    .add(depth.scale((bow - 1) * span * .42));
            Vec3 back = pt.subtract(edge.scale(width * bow * 1.65));
            Vec3 rim = pt.add(edge.scale(width * bow * .64));
            if (i > 0) {
                mesh.quad(inner, back, rim, outer, tint(INK, .91 * strength));
                double pen = width * (.11 + .89 * Math.sqrt(Math.max(0, bow)));
                stroke(prev, pt, pen, color, strength);
                if (!low) mesh.line(inner, back, depth, .022, tint(color, strength * .76));
            }
            prev = pt; outer = rim; inner = back;
        }
    }

    void slash(Vec3 from, Vec3 to, double age, double flight, boolean net, boolean train) {
        double distance = from.distanceTo(to);
        if (distance < .02) return;
        Vec3 d = to.subtract(from).normalize(), side = cross(d), up = side.cross(d);
        double roll = net ? .83 : -.52;
        double reach = train ? .87 : 1;
        int waves = net ? 3 : 1;
        for (int n = 0; n < waves; n++) {
            double length = net ? flight * .29 : flight;
            double elapsed = age - (net ? flight * .36 * n : 0);
            if (elapsed < 0) continue;
            double phase = clamp(elapsed / length);
            double fade = 1 - smooth((elapsed - length) / (net ? 5.5 : 8));
            double alpha = (quiet ? .78 : 1) * fade;
            Vec3 along = polar(side, up, n == 1 ? -roll : roll + .16 * n);
            Vec3 edge = d.cross(along);
            Vec3 tip = from.lerp(to, Math.min(1, Math.max(Math.min(1, 1.8/distance), phase)));
            double span = reach * Math.min(4.05, (net ? 1.52 : 1.96) + tip.length() * .061);
            double width = reach * Math.min(.44, .22 + .006 * tip.length());
            if (net) {
                for (int j = -1; j <= 1; j++) {
                    Vec3 center = tip.add(edge.scale((j + .31*(n-1)) * .81));
                    blade(center, along, edge, d, span, width*.8, alpha, j==0 ? 0xff5035 : RED);
                }
            } else blade(tip, along, edge, d, span, width, alpha, RED);
            // 交错的飞白从起刀处延伸到刀锋。攻击者正视时也能看到弧面和两翼。
            for (int j = -1; j <= 1; j += 2) {
                Vec3 offset = along.scale(j * span * .73);
                Vec3 root = from.lerp(tip, .21).add(offset.scale(.55));
                Vec3 tail = tip.add(offset).subtract(d.scale(.22));
                Vec3 wing=edge.scale(.068);
                mesh.tri(root,tail.add(wing),tail.subtract(wing),RED,tint(RED,alpha),tint(RED,alpha));
                mesh.tri(root,tail.add(wing.scale(.23)),tail.subtract(wing.scale(.23)),0xffedd4,
                        tint(0xffedd4,alpha),tint(0xffedd4,alpha));
                if (!low) for (int i = 0; i < 6; i++) {
                    double u = (hash(i + 7*j + n*31) + .08*elapsed) % 1;
                    Vec3 a = root.lerp(tail, u).add(edge.scale((hash(117+i) - .5)*.36));
                    mesh.tri(a, a.add(edge.scale(.046)), a.add(d.scale(.52)), 0xffc381,
                            tint(0xffceb1,alpha*.94),tint(RED,alpha));
                }
            }
        }
    }

    void worldCut(Vec3 a, Vec3 b, double floor, double age, double flight) {
        Vec3 d = b.subtract(a).normalize(), side = cross(d), up = side.cross(d);
        Vec3 base = new Vec3(a.x, floor, a.z), end = new Vec3(b.x, floor, b.z);
        double progress = clamp(age/flight), open = smooth((age-flight+1.8)/2.5), fade = 1-smooth((age-flight)/9);
        double crack = open * fade;
        for (int sign : new int[]{-1,1}) {
            Vec3 offset = side.scale(.62*sign);
            stroke(base.add(offset),end.add(offset),.055,RED,fade);
            Vec3 seam = up.scale(sign * (.045 + .34*crack));
            mesh.quad(a, b, b.add(seam), a.add(seam), tint(0x060411,fade));
            stroke(a.add(seam), b.add(seam), .046+.072*crack, sign>0?RED:0xffae61,fade);
            for(int i=1; i<=8; i++) {
                Vec3 mark=base.lerp(end,i*.11).add(offset);
                stroke(mark,mark.subtract(offset.scale(.56)).add(d.scale(.44)),.07,0xff7343,fade*progress);
            }
        }
        if (crack > 0) {
            blade(a.lerp(b,.62),up,side,d,5,.46,crack,RED);
            for (int i=0;i<(low?9:27);i++) {
                Vec3 at=a.lerp(b,hash(500+i));
                Vec3 tip=at.add(up.scale((hash(i+19)-.5)*7*open)).add(d.scale(hash(i+78)*1.65));
                Vec3 fork=at.lerp(tip,.52).add(d.scale((hash(i+48)-.5)*.92));
                mesh.tri(at,at.add(d.scale(.62)),fork,tint(INK,.94*crack),tint(INK,.9*crack),0x190413);
                stroke(at,fork,.056,RED,crack);
                stroke(fork,tip,.037,0xff7f58,crack);
            }
        }
    }

    void wound(Vec3 center, Vec3 direction, double k, boolean heavy) {
        Vec3 d = center.lengthSqr() < .25 ? direction : center.normalize();
        Vec3 u = cross(d), v = u.cross(d);
        double span = (heavy ? 3.4 : 1.69) * (.65 + .54*Math.sqrt(k));
        Vec3 edge = polar(u,v,.74);
        blade(center,edge,d.cross(edge),d,span,.22,1-k,RED);
        if (heavy || k>.12) blade(center,polar(u,v,-.82),edge,d,span*.7,.135,1-k,0xff5a30);
    }

    /** 不消耗服务端粒子包。近镜保留脚下和两侧流焰，去掉穿过眼睛的部分。 */
    void aura(Vec3 feet, Actor actor, boolean firstPerson) {
        if (feet.lengthSqr()>10000) return;
        boolean red=actor.sukuna();
        int color=red?RED:BLUE, light=red?0xff9262:CYAN;
        double power=.58+.27*actor.energy()/300.0+(actor.held()>=0 || actor.pose()==20 ? .38:0);
        if (actor.pose()==7 || actor.pose()==11 || actor.pose()==15) power+=.25;
        double alpha=(firstPerson?.46:1)*(quiet?.68:1);
        int count=low?8:18;
        for(int i=0;i<count;i++) {
            double seed=hash(i+actor.id()*31), life=(seed+time*(red?.034:.024))%1;
            double angle=i*2.39996+time*(red?.049:-.054)+life*(red?.76:1.84);
            double y=life*(firstPerson?.88:2.16);
            double size=.43+seed*.26+.1*Math.sin(time*.18+i);
            double h=(.28+.5*hash(i+55))*power*(firstPerson?.55:1);
            double fade=alpha*Math.sin(Math.PI*life);
            Vec3 axis=polar(X,Z,angle), side=axis.cross(UP);
            Vec3 root=feet.add(axis.scale(size)).add(0,y,0);
            Vec3 mid=root.add(0,h*.47,0).add(side.scale(.1*Math.sin(time*.33+i)));
            Vec3 tip=root.add(0,h,0).add(side.scale(red?.16:-.29)).add(axis.scale(red?.09:-.12));
            double w=(.056+seed*.051)*power;
            Vec3 left=root.add(side.scale(w*1.9)), right=root.subtract(side.scale(w*1.9));
            mesh.tri(left,right,mid,color,color,tint(light,fade));
            mesh.tri(left,mid,tip,color,tint(color,.84*fade),color);
            mesh.tri(right,mid,tip,color,tint(color,.84*fade),color);
            stroke(root,mid,w,color,.78*fade);
            stroke(mid,tip,w*.55,light,.72*fade);
            if (!low && !firstPerson) {
                Vec3 ember=tip.add(axis.scale(.18));
                mesh.tri(ember,ember.add(side.scale(.045)),ember.add(0,.125,0),tint(light,fade));
            }
        }
        for (int band=0;band<2;band++) {
            double base=time*(red?.085:-.08)+band*Math.PI;
            Vec3 prev=null;
            for(int i=0;i<=14;i++) {
                double u=i/14.0;
                Vec3 p=feet.add(polar(X,Z,base+2.36*u).scale(.63+.11*power)).add(0,.06+u*u*(firstPerson?.28:.89),0);
                if(prev!=null) stroke(prev,p,.045,color,alpha*power*Math.sin(u*Math.PI));
                prev=p;
            }
        }
    }

    /** 苍的光丝向内卷，赫的交错冲击环向外排斥，茈保留红蓝两股螺旋。 */
    void sphere(Vec3 p, Vec3 direction, int kind, double r, double strength, boolean charged) {
        if (strength<=.01 || p.lengthSqr() < .01) return;
        boolean blue=kind==16, purple=kind==18;
        int color=blue?BLUE:purple?PURPLE:RED;
        Vec3 normal=p.normalize(), x=cross(normal), y=normal.cross(x);
        double near=clamp((p.length()/r-.75)*.53), alpha=strength*near*(quiet?.78:1);
        if (alpha<=.01) return;
        int n=low?20:42;
        // 逐层实体色形成不依赖光影包的光晕、暗核与边缘高光。
        for(int j=0;j<n;j++) {
            Vec3 l=polar(x,y,TAU*j/n), q=polar(x,y,TAU*(j+1)/n);
            for(int i=low?1:3;i>0;i--) {
                double glow=r*(1.8+i*.46);
                mesh.tri(p,p.add(l.scale(glow)),p.add(q.scale(glow)),tint(color,.67*alpha),color,color);
            }
            Vec3 a=p.add(l.scale(r)), b=p.add(q.scale(r));
            int heart=tint(blue?0x010318:0xfffbff,alpha);
            int edge=tint(blue?0x13cfff:purple?0x9a0dff:0xff123a,alpha);
            mesh.tri(p,a,b,heart,edge,edge);
            int corona=tint(blue?0x000116:purple?0xd870ff:0xff8a30,alpha);
            mesh.tri(p,p.add(l.scale(r*.68)),p.add(q.scale(r*.68)),heart,corona,corona);
            if (!blue) mesh.tri(p,p.add(l.scale(r*.36)),p.add(q.scale(r*.36)),heart);
            mesh.quad(a,b,p.add(q.scale(r*1.08)),p.add(l.scale(r*1.08)),tint(blue?0xa4ffff:0xffedde,alpha));
        }
        int arms=low?3:charged?9:6;
        for(int i=0;i<arms;i++) {
            double base=i*TAU/arms + time*(blue?-.21:.18);
            Vec3 prev=null;
            int ink=purple?(i%2==0?BLUE:RED):color;
            for(int j=0;j<=12;j++) {
                double u=j/12.0;
                double radius=r*(.63+u*(charged?1.9:1.35));
                Vec3 pt=p.add(polar(x,y,base+(blue?3.5:-2.1)*u).scale(radius))
                        .add(normal.scale(Math.sin(i+u*5)*r*.27));
                if(prev!=null)stroke(prev,pt,r*(.12-.081*u),ink,alpha*(1-u*.74));
                prev=pt;
            }
        }
        if (!blue && direction.lengthSqr()>.5) {
            Vec3 u=cross(direction),v=direction.cross(u);
            for (int ring=0;ring<(charged?3:2);ring++) {
                double q=(time*.09+ring*.37)%1, rad=r*(1.2+q*1.6);
                Vec3 center=p.subtract(direction.scale(q*r*3));
                for(int j=0;j<n;j++) {
                    if(j%6==0) continue;
                    Vec3 a=center.add(polar(u,v,TAU*j/n).scale(rad)),b=center.add(polar(u,v,TAU*(j+1)/n).scale(rad));
                    stroke(a,b,r*.075,ring==1 && purple?CYAN:color,alpha*(1-q));
                }
            }
        }
    }

    void wake(Vec3 a, Vec3 p, Vec3 d, int kind, double radius, boolean charged) {
        Vec3 side=cross(d),up=d.cross(side);
        int count=low?2:charged?6:4;
        double len=Math.min(p.distanceTo(a),radius*8);
        for (int i=0;i<count;i++) {
            int c=kind==13?i%2==0?0xff5700:0xffcc28:kind==16?CYAN:kind==17?RED:i%2==0?BLUE:RED;
            Vec3 prev=p;
            for (int j=1;j<=12;j++) {
                double u=j/12.0;
                Vec3 track=p.subtract(d.scale(len*u));
                Vec3 next=track.add(polar(side,up,i*TAU/count+time*.22+u*6.3).scale(radius*(1-u)*1.16));
                if (next.lengthSqr()>.66 && prev.lengthSqr()>.66) stroke(prev,next,radius*(.17-.11*u),c,(1-u)*.86);
                prev=next;
            }
        }
    }
}
