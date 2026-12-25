package org.agmas.noellesroles.game.roles.shinjuku.client;

import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.motion.fx.FxMesh;
import org.agmas.noellesroles.client.motion.fx.FxParticles;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet.Actor;

import static org.agmas.noellesroles.game.roles.shinjuku.client.DomainMesh.*;

/** 所有传入坐标已减去相机位置。刀面而非单条射线承担正视可读性。 */
final class TechniqueMesh {
    private static final Vec3 UP = new Vec3(0, 1, 0), X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1);
    private static final int RED = 0xff173e, BLUE = 0x159fff, CYAN = 0x67faff, PURPLE = 0xb551ff, INK = 0x100416;
    private static final double TAU = Math.PI * 2;
    private final FxMesh mesh;
    private final double time;
    private final boolean low, quiet;

    TechniqueMesh(FxMesh mesh, double time, boolean low, boolean quiet) {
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

    /** 相邻截面共边，刃背的墨色、朱红折面和白芯一次扫出；不再逐段画等宽发光线。 */
    private void blade(Vec3 p, Vec3 along, Vec3 edge, Vec3 depth, double span, double width, double strength, int color) {
        if (strength < .015 || span <= .01) return;
        int pieces = low ? 16 : 36;
        double glow = quiet ? .15 : .48;
        int[] shades = {color, tint(color,glow*strength), tint(INK,.96*strength), tint(0x57011c,.96*strength),
                tint(color,strength), tint(0xffb599,strength), tint(0xfff9e8,strength), tint(color,.91*strength), color};
        Vec3[] prev = new Vec3[9], row = new Vec3[9];
        for (int i=0; i<=pieces; i++) {
            double x = 2.0*i/pieces-1, bow=1-x*x, w=width*bow*(1+.32*x);
            Vec3 pt = p.add(along.scale(x*span)).add(edge.scale(span*(.18-.53*x*x)))
                    .add(depth.scale(span*(.03-.31*x*x)));
            double notch = .12*Math.sin(16*x + time*.53) + .16*hash(i*53);
            Vec3 sweep = edge.scale(w).add(depth.scale(w*.52));
            row[0] = pt.subtract(sweep.scale(3.2));
            row[1] = pt.subtract(sweep.scale(1.7+notch));
            row[2] = pt.subtract(sweep.scale(1.59+notch));
            row[3] = pt.subtract(sweep.scale(.85+notch));
            row[4] = pt.subtract(sweep.scale(.52));
            row[5] = pt.subtract(sweep.scale(.16));
            row[6] = pt.add(sweep.scale(.065));
            row[7] = pt.add(sweep.scale(.21));
            row[8] = pt.add(sweep.scale(quiet ? .51 : 1.56));
            if (i>0) {
                for (int j=low?1:0;j<(low?7:8);j++) {
                    mesh.tri(prev[j],row[j],row[j+1],shades[j],shades[j],shades[j+1]);
                    mesh.tri(prev[j],row[j+1],prev[j+1],shades[j],shades[j+1],shades[j+1]);
                }
                if (!low && i%3 != 0) {
                    Vec3 tail = row[2].subtract(sweep.scale(.4+hash(i)*1.54)).subtract(along.scale(span*.16));
                    mesh.tri(prev[2],row[2],tail,tint(color,.87*strength),tint(0xff8041,strength),color);
                }
            }
            Vec3[] swap=prev;prev=row;row=swap;
        }
    }

    /** 刀尖的十字星和沿切线甩出的碎屑，避免把整条斩线刷成白块。 */
    private void glint(Vec3 p, Vec3 along, Vec3 edge, double r, double alpha, int color) {
        if (low || r <= 0 || alpha <= .015) return;
        for (int i=0;i<4;i++) {
            Vec3 u = polar(along,edge,i*Math.PI/2);
            Vec3 v = polar(along,edge,(i+1)*Math.PI/2).scale(.105*r);
            Vec3 tip = p.add(u.scale((i%2==0 ? 1.5 : .62)*r));
            mesh.tri(p.add(v),p.subtract(v),tip,tint(0xfff2dd,alpha),tint(0xfff2dd,alpha),color);
        }
    }

    void slash(Vec3 from, Vec3 to, double age, double flight, boolean net, boolean train) {
        double distance = from.distanceTo(to);
        if (distance < .02) return;
        Vec3 d = to.subtract(from).normalize(), side = cross(d), up = side.cross(d);
        double roll = net ? .84 : -.49;
        double reach = train ? .61 : 1;
        int waves = net ? 3 : 1;
        for (int n = 0; n < waves; n++) {
            double length = net ? flight * .29 : flight;
            double elapsed = age - (net ? flight * .36 * n : 0);
            if (elapsed < 0) continue;
            double phase = clamp(elapsed / length);
            // 连斩只保留短暂余像，不让上一组刃面盖住下一次切入。
            double fade = 1 - smooth((elapsed - length) / (net && n < 2 ? 2.4 : net ? 6 : train ? 5 : 8));
            Vec3 tip = from.lerp(to, Math.min(1, Math.max(1.4/distance, phase)));
            double alpha = (quiet ? .76 : 1) * fade * smooth((tip.length()-.37)/1.22);
            if (alpha < .015) continue;
            double angle = (n==1 ? -roll : roll + .185*n) + .24*(phase-.5);
            Vec3 along = polar(side, up, angle), edge = along.cross(d);
            double span = reach * (net ? 1.88 : 2.52) * (.76 + .24*smooth(phase*3));
            span = Math.min(span, tip.length()*.71 + .58);
            double width = reach * (net ? .17 : .245) * (.48 + .52*fade);
            blade(tip,along,edge,d,span,width,alpha,n==1?0xff5526:RED);
            if (net) {
                // 单条主刃带两条细切痕。第二拍交叉，最后一拍横向收束。
                for (int j=-1; j<=1; j+=2) {
                    Vec3 center = tip.add(edge.scale(j*.66)).subtract(d.scale(.27));
                    blade(center,along,edge,d,span*.74,width*.24,alpha*.61,RED);
                }
            } else {
                glint(tip.add(edge.scale(span*.18)),along,edge,width*2,alpha,RED);
            }
            // 侧视的飞行尾迹只延伸最近几格，不跨越整条街。
            int trails = mesh.particles.take(low ? 2 : net ? 3 : 6, tip.length());
            for (int j=0; j<trails; j++) {
                double x = hash(13*j+27*n)*1.84-.92;
                Vec3 head = tip.add(along.scale(x*span)).add(edge.scale((.16-.53*x*x)*span))
                        .subtract(d.scale(x*x*.29*span));
                Vec3 tail = head.subtract(d.scale(Math.min(distance*phase, (.34+hash(j+27)) * span * 1.33)));
                Vec3 wing = edge.scale(width*(.05+.18*hash(j+67)));
                mesh.tri(tail,head.add(wing),head.subtract(wing),RED,tint(RED,alpha),tint(0xffd2a9,alpha));
            }
        }
    }

    void worldCut(Vec3 a, Vec3 b, double floor, double age, double flight) {
        Vec3 d = b.subtract(a).normalize(), side = cross(d), up = side.cross(d);
        double progress = smooth(age / flight), split = smooth((age-flight+1.5)/2.5);
        double fade = 1-smooth((age-flight)/9), crack = split*fade;
        if (fade < .015 || d.lengthSqr() < .01) return;
        Vec3 base = new Vec3(a.x, floor, a.z), end = new Vec3(b.x, floor, b.z);
        double alpha = fade*(quiet?.69:1);
        // 细预警线 → 两侧刃口分离。裂缝内壁保持黑色，沿两端收尖。
        int pieces = low ? 12 : 32;
        for (int sign : new int[]{-1,1}) {
            Vec3 offset = side.scale(.52*sign);
            Vec3 ground = base;
            for (int j=1;j<=12;j++) {
                double k=j/12.0, taper=Math.sin(k*Math.PI);
                Vec3 next=base.lerp(end,k).add(offset.scale(taper*(.65+.35*hash(j+56))));
                stroke(ground,next,.018+.037*taper,RED,.66*alpha);
                ground=next;
            }
            Vec3 prev = a, lip = a;
            for (int i=1;i<=pieces;i++) {
                double u = (double)i/pieces, taper = Math.sin(Math.PI*u);
                double jag = hash(i+sign*313);
                Vec3 at = a.lerp(b,u);
                Vec3 rim = at.add(up.scale(sign*(.024 + (.32+.27*jag)*taper*crack)));
                mesh.quad(prev,at,rim,lip,tint(0x09030f,alpha));
                stroke(lip,rim,.033+.062*crack,sign>0 ? RED : 0xff683c,alpha);
                if (crack > .025 && jag>.46) {
                    Vec3 shard = rim.add(up.scale(sign*crack*(.14+.64*hash(i+8))))
                            .add(d.scale(.38*sign)).add(side.scale((hash(i+47)-.5)*.82));
                    mesh.tri(lip,rim,shard,tint(0x1c001b,crack),tint(RED,crack),0xff5c51);
                }
                lip = rim; prev = at;
            }
        }
        if (crack > .01) {
            Vec3 slash = polar(up,side,.36), tip = a.lerp(b,.76);
            blade(tip,slash,slash.cross(d),d,3.24*split,.47,crack,RED);
            glint(tip,slash,slash.cross(d),1.25,crack,RED);
        } else {
            glint(a.lerp(b,progress),up,side,.48,alpha,RED);
        }
    }

    void wound(Vec3 center, Vec3 direction, double k, boolean heavy) {
        Vec3 d = center.lengthSqr() < .25 ? direction : center.normalize();
        Vec3 u = cross(d), v = u.cross(d);
        double span = (heavy ? 2.36 : 1.41) * (.53 + .58*Math.sqrt(k));
        double alpha = (1-smooth(k))*(quiet?.7:1);
        Vec3 edge = polar(u,v,.74), second = polar(u,v,-.82);
        blade(center.subtract(d.cross(edge).scale(.14*span)),edge,d.cross(edge),d,span,.22,alpha,RED);
        if (heavy || k>.12) blade(center.subtract(d.cross(second).scale(.1*span)),second,d.cross(second),d,span*.76,.135,alpha,0xff5a30);
        glint(center,u,v,.93,alpha,RED);
    }

    private record Flame(int ink, int shell, int hot, int core) {}
    private static final Flame SCARLET = new Flame(0x630425, 0xff1037, 0xff6924, 0xffefb2);
    private static final Flame AZURE = new Flame(0x101465, 0x1265ff, 0x0ee0ff, 0xdeffff);

    void aura(Vec3 feet, Actor actor, boolean firstPerson) {
        aura(feet, actor, firstPerson, true);
    }

    /** 焰幕放在人物背光侧，让实体深度自然裁出轮廓。贴脸时淡出，第一人称只剩足边的低焰。 */
    void aura(Vec3 feet, Actor actor, boolean firstPerson, boolean grounded) {
        double distance = feet.length();
        if (distance >= 100) return;
        // 特写后才点燃双焰，处决时负方的焰心随倒地动作向脚边收拢。
        double age = actor.age() + time - Math.floor(time);
        double life = switch (actor.pose()) {
            case ShinjukuNet.INTRO_POSE -> smooth((age - 34) / 10);
            case ShinjukuNet.FALL -> 1 - smooth((age - ShinjukuNet.FINISH_HIT) / 11);
            default -> 1;
        };
        if (life <= .01) return;
        boolean red = actor.sukuna(), sparse = low || distance > 34;
        Flame fire = red ? SCARLET : AZURE;
        double cast = actor.held() >= 0 || actor.pose() == 20 ? 1 : switch (actor.pose()) {
            case 7, 11, 15 -> .65;
            default -> 0;
        };
        boolean staged = actor.pose() == ShinjukuNet.INTRO_POSE || actor.pose() == ShinjukuNet.EXECUTE || actor.pose() == ShinjukuNet.FALL;
        double fuel = (.66 + .16 * clamp(actor.energy() / 300.0) + .22 * cast) * life;
        double seed = TAU * hash(actor.id() * 31);
        double clock = time * (red ? .36 : .29) * (quiet ? .66 : 1);
        double alpha = life * (quiet ? .62 : 1) * (1 - smooth((distance - 75) / 25));
        if (!staged) alpha *= .36 + .46 * cast;
        double visible = firstPerson ? 0 : smooth((feet.add(0, 1.2, 0).length() - .54) / 1.12);
        double ankle = alpha * (.29 + .71 * visible);
        if (grounded) footprint(feet.add(0, .036, 0), fire, clock + seed, fuel, ankle, sparse);

        Vec3 away = new Vec3(feet.x, 0, feet.z).normalize();
        if (away.lengthSqr() < .1) away = Z;
        Vec3 side = away.cross(UP);
        if (visible > .01) {
            double heat = alpha * visible;
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 out = side.scale(sign);
                Vec3 rear = feet.add(away.scale(.24));
                double phase = seed + sign * 2.07;
                double swell = Math.sin(clock * .69 + phase);
                double flick = Math.sin(clock * .94 - phase * 1.7);
                // 先画向外分叉的焰舌，再用贴身主焰收住根部。两侧波峰错开，不做整圈同步缩放。
                if (!sparse && (staged || cast > .5)) {
                    tongue(rear.add(out.scale(.39)).add(0, .16 * life, 0), out, (.69 + .2 * flick) * life,
                            .14 * fuel, .43 * fuel, clock, phase + 4, 8, fire, .77 * heat);
                    tongue(rear.add(out.scale(.37)).add(0, 1.26 * life, 0), out, (.87 - .17 * swell + .13 * cast) * life,
                            .15 * fuel, .29 * fuel, clock, phase + 1.6, 9, fire, .8 * heat);
                }
                tongue(rear.add(out.scale(.28)).add(0, .58 * life, 0), out, (1.09 + .26 * swell + .18 * cast) * life,
                        .2 * fuel, .48 * fuel, clock, phase - 1, sparse ? 6 : 12, fire, .86 * heat);
                tongue(feet.add(out.scale(.18)).add(0, .04, 0), out, (1.14 - .24 * flick + .14 * cast) * life,
                        .26 * fuel, .51 * fuel, clock, phase + 2.7, sparse ? 6 : 12, fire, .86 * heat);
                if (staged || cast > .5) tongue(rear.add(out.scale(.14)).add(0,.03,0), out,
                        (1.98 + .22*swell + .13*flick + .24*cast)*life, .29*fuel, .28*fuel,
                        clock, phase, sparse ? 10 : 20, fire, .82*heat);
            }
            embers(feet, side, away, fire, clock, seed, fuel, heat, sparse);
        }

        // 短焰在脚踝前后错落，抬头或平视时不会扫过第一人称镜头。
        int count = firstPerson ? 0 : sparse ? 2 : 4;
        for (int i = 0; i < count; i++) {
            double a = i * TAU / count + seed + clock * (red ? .09 : -.08);
            Vec3 axis = polar(X, Z, a);
            double h = (.42 + .15 * Math.sin(clock + i * 3.8)) * fuel;
            tongue(feet.add(axis.scale(.41 * fuel)).add(0, .04, 0), axis.cross(UP), h,
                    .15 * fuel, red ? .15 : -.15, clock, seed + i * 2.4, sparse ? 4 : 7, fire, .66 * ankle);
        }
    }

    /** 相位沿高度上行；轮廓、焰心、白芯各自收尖。相邻色块共享边，避免叠透明片把火焰糊成一团。 */
    private void tongue(Vec3 root, Vec3 out, double height, double width, double spread, double clock,
                        double phase, int steps, Flame fire, double alpha) {
        int rim = tint(fire.ink, alpha * .91), shell = tint(fire.shell, alpha), hot = tint(fire.hot, alpha);
        int[] bands = {rim, shell, hot, tint(fire.core, alpha), hot, shell, rim};
        int glow = tint(fire.shell, alpha * (quiet ? .21 : .43));
        boolean feather = !low && steps > 6;
        Vec3[] prev = new Vec3[10], row = new Vec3[10];
        double end = .73 + .11 * Math.sin(clock * .81 + phase);
        double heart = .41 + .13 * Math.cos(clock - phase);
        for (int i = 0; i <= steps; i++) {
            double u = (double) i / steps;
            double wave = clock + phase - u * (5.6 + 3.4 * height);
            double curl = Math.sin(wave) + .41 * Math.sin(wave * 1.73 - phase);
            double drift = spread * u * (2 - u) + width * curl * (.09 + .57 * u);
            Vec3 p = root.add(0, u * height, 0).add(out.scale(drift));
            double w = width * (1 - u) * (.17 + .36 * smooth(u * 9) + .75 * smooth(u * 5) + .83 * u)
                    * (1 + .17 * Math.sin(wave - .81) + .09 * Math.cos(wave * 1.52));
            double center = -.09 + .15 * Math.sin(wave + .78);
            double inner = .61 * smooth((end - u) / .29);
            double light = .24 * smooth((heart - u) / .21);
            double spark = center + .17 * Math.cos(wave * 1.3) * inner;
            row[1] = p.subtract(out.scale(w));
            row[2] = p.subtract(out.scale(.91 * w));
            row[3] = p.add(out.scale((center - inner) * w));
            row[4] = inner == 0 ? row[3] : p.add(out.scale((spark - light) * w));
            row[5] = light == 0 ? row[4] : p.add(out.scale((spark + light) * w));
            row[6] = inner == 0 ? row[3] : p.add(out.scale((center + inner) * w));
            row[7] = p.add(out.scale(.87 * w));
            row[8] = p.add(out.scale(w));
            if (feather) {
                Vec3 reach = out.scale(w * 1.84);
                row[0] = p.subtract(reach);
                row[9] = p.add(reach);
            }
            if (i > 0) {
                for (int j = 1; j <= 7; j++) {
                    if (row[j] == row[j+1] && prev[j] == prev[j+1]) continue;
                    mesh.quad(prev[j], prev[j+1], row[j+1], row[j], bands[j-1]);
                }
                if (feather) {
                    mesh.tri(prev[1], row[1], prev[0], glow, glow, fire.shell);
                    mesh.tri(prev[0], row[1], row[0], fire.shell, glow, fire.shell);
                    mesh.tri(prev[8], row[8], prev[9], glow, glow, fire.shell);
                    mesh.tri(prev[9], row[8], row[9], fire.shell, glow, fire.shell);
                }
            }
            Vec3[] swap = prev; prev = row; row = swap;
        }
    }

    private void embers(Vec3 feet, Vec3 side, Vec3 away, Flame fire, double clock, double phase,
                        double fuel, double alpha, boolean sparse) {
        int count = mesh.particles.take(sparse ? 5 : 15,feet.length());
        for (int i = 0; i < count; i++) {
            double seed = hash(i + 89);
            double life = (hash(i + 11) + clock * (.09 + .074 * seed) + phase) % 1;
            double fade = smooth(life * 6) * smooth((1 - life) * 3.4);
            Vec3 out = i % 2 == 0 ? side : side.reverse();
            double drift = (.53 + seed * .37 + life * .28 + .11 * Math.sin(clock + i)) * fuel;
            Vec3 base = feet.add(out.scale(drift)).add(away.scale(hash(i + 49) - .46))
                    .add(0, .19 + .81 * hash(i + 32) + life * 2.03, 0);
            double size = (.55 + hash(i + 205) * .64) * fade;
            if (i % 3 == 0) {
                tongue(base, out, .31 * size, .052 * size, -.07 * size, clock, phase + i, 5, fire, alpha * fade);
            } else {
                Vec3 mid = base.add(0, .047 * size, 0), w = out.scale(.024 * size);
                Vec3 tip = base.add(0, .16 * size, 0).add(out.scale(.061 * size * Math.sin(clock + i)));
                int bright = tint(fire.core, alpha * fade);
                mesh.tri(base, mid.add(w), mid.subtract(w), tint(fire.hot, alpha * fade), bright, bright);
                mesh.tri(tip, mid.add(w), mid.subtract(w), fire.shell, bright, bright);
            }
        }
    }

    private void footprint(Vec3 at, Flame fire, double clock, double fuel, double alpha, boolean sparse) {
        Vec3 last = null, inner = null;
        int n = sparse ? 14 : 32;
        for (int i = 0; i <= n; i++) {
            double a = TAU * i / n;
            double r = fuel * (1.34 + .11 * Math.sin(a * 5 - clock) + .08 * Math.cos(a * 3 + clock * .55));
            Vec3 radial = polar(X, Z, a).scale(r);
            Vec3 p = at.add(radial), q = at.add(radial.scale(.63));
            if (last != null) {
                mesh.tri(at, last, p, tint(fire.shell, alpha * .85), fire.shell, fire.shell);
                mesh.tri(at, inner, q, tint(fire.core, alpha * .9), fire.hot, fire.hot);
            }
            last = p; inner = q;
        }
    }

    /** 一个明确主体 + 一个有方向的运动层，不靠多层同心圆分辨招式。 */
    void sphere(Vec3 p, Vec3 direction, int kind, double r, double strength, boolean charged) {
        if (strength <= .01 || r < .002 || p.length() <= r*.86) return;
        boolean blue = kind == 16, purple = kind == 18;
        int hue = blue ? BLUE : purple ? PURPLE : RED;
        double alpha = strength * smooth((p.length()/r-.86)/1.26) * (quiet ? .58 : .96);
        Vec3 normal = p.normalize(), x = cross(normal), y = normal.cross(x);
        double angle = time * (quiet ? .068 : .125);
        if (blue) {
            // 两股错位的引力弧，远端宽、近端收进暗核。
            for (int i=0; i<2; i++) {
                Vec3 a = polar(x,y,.32), b = normal.cross(a).scale(.58);
                mesh.arc(p,a,b,r*(charged?2.34:1.87),r*.15,-angle+i*Math.PI,2.61,tint(CYAN,alpha*.76));
            }
        } else if (purple) {
            mesh.arc(p,x,y,r*1.48,r*.19,angle,2.85,tint(0xff387c,alpha));
            mesh.arc(p,x,y,r*1.48,r*.19,angle+Math.PI,2.85,tint(0x538aff,alpha));
        } else {
            double wave = (time*.084)%1;
            Vec3 axis = direction.lengthSqr()<.5 ? normal : direction.normalize();
            Vec3 side = cross(axis), up = axis.cross(side);
            Vec3 back = p.subtract(axis.scale(wave*r*1.6));
            for (int i=0; i<3; i++) mesh.arc(back,side,up,r*(1.1+wave*1.18),r*.16,
                    .14+i*TAU/3,1.84,tint(RED,alpha*(1-wave)));
        }
        mesh.core(blue ? FxMesh.Core.WELL : purple ? FxMesh.Core.CONFLUENCE : FxMesh.Core.SUN, p,r,hue,strength);
        if (charged && !low && strength>.5) {
            Vec3 dir = polar(x,y,blue ? -angle : angle);
            glint(p.add(dir.scale(r*.89)),dir,normal.cross(dir),r*.64,alpha,hue);
        }
    }

    /** 共边色带沿真实飞行方向拖尾，侧视有纵深，正面留出准星。 */
    void wake(Vec3 a, Vec3 p, Vec3 d, int kind, double radius, boolean charged) {
        double len = Math.min(p.distanceTo(a),radius*(charged?7:5));
        if (len<.05 || d.lengthSqr()<.5) return;
        Vec3 side=cross(d), up=d.cross(side);
        int steps = low?7:16;
        for (int i=0; i<2; i++) {
            int c = switch (kind) {
                case 13 -> i==0 ? 0xff6419 : 0xffce45;
                case 16 -> CYAN;
                case 17 -> RED;
                default -> i==0 ? 0x688cff : 0xff428c;
            };
            Vec3 left=null, right=null;
            int last=0;
            for (int j=0; j<=steps; j++) {
                double u=(double)j/steps, phase=i*Math.PI+time*.14+u*(kind==18?5.1:2.6);
                Vec3 out=polar(side,up,phase);
                Vec3 at=p.subtract(d.scale(len*u)).add(out.scale(radius*(kind==16?.38+u*.87:1-u*.85)));
                Vec3 wing=out.scale(radius*(i==0?.21:.14)*(1-u));
                Vec3 l=at.subtract(wing), h=at.add(wing);
                int color=tint(c,(quiet?.44:.87)*(1-u)*smooth((at.length()-.53)*1.4));
                if (j>0) {
                    mesh.tri(left,right,h,last,last,color);
                    mesh.tri(left,h,l,last,color,color);
                }
                left=l; right=h; last=color;
            }
        }
    }

    private static final Flame INFERNO = new Flame(0x4c081a, 0xff3413, 0xff8927, 0xfff1a0);

    void detonate(Vec3 p, double k, double radius, int color, boolean fire, boolean inward, boolean purple) {
        double u = inward ? 1-k : k, size = radius*Math.sqrt(u), fade = 1-smooth(k);
        if (purple) sphere(p,UP,18,1.3*(1-k),fade,true);
        else if (fire) mesh.core(FxMesh.Core.CINDER,p.add(0,size*.17,0),Math.min(size,2.1)*fade,color,fade);
        double alpha = fade * (quiet ? .49 : .88);
        for (int i=0; i<3; i++) {
            double phase = i*TAU/3 + u*.63;
            mesh.arc(p,X,Z,size,.07+size*.07,phase,2.07,tint(color,alpha));
            mesh.arc(p,X,Z,size,.024+size*.016,phase,1.56,tint(0xfff4de,alpha));
        }
        FxParticles.burst(mesh,FxParticles.Style.STREAK,p,u,radius*.93,color,14,23);
        if (!inward) FxParticles.burst(mesh,FxParticles.Style.PIXEL,p,k,radius*.79,color,fire?42:18,32);
        if (!fire) return;
        // 火柱沿冲击前沿分批抬起，避免一圈同高三角形遮住整个落点。
        for (int i=0; i<(low?6:13); i++) {
            double h = 5.4*Math.sin(Math.PI*smooth((k-hash(i)*.18)/.82))*(.46+.54*hash(i+6));
            if (h<.02) continue;
            Vec3 dir=polar(X,Z,i*2.39996), root=p.add(dir.scale(size*.86));
            Vec3 broad = new Vec3(root.x,0,root.z).normalize().cross(UP);
            double lean = broad.dot(dir) * 1.52;
            tongue(root,broad,h,.58+.46*hash(i+11),lean,time*.21,i*2.7,low?5:10,INFERNO,alpha);
            if (!low) tongue(root.add(dir.scale(.73)),broad,h*.62,.47,lean*.63,time*.18,i,7,INFERNO,alpha*.84);
        }
    }
}
