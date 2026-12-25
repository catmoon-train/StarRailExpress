package org.agmas.noellesroles.game.roles.shinjuku.client;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.settlement.client.SettlementRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet.Fx;
import org.agmas.noellesroles.init.NRSounds;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

import static org.agmas.noellesroles.game.roles.shinjuku.client.DomainMesh.*;

/** 按权威端提供的线段在客户端细分。坐标先减相机再转浮点，所有招式共用一次提交。 */
final class ShinjukuEffects {
    private static final Vec3 UP = new Vec3(0,1,0), X = new Vec3(1,0,0), Z = new Vec3(0,0,1);
    private static final int BLOOD = 0xff2449, ELECTRIC = 0x41e6ff, VIOLET = 0xb038ff, BONE = 0xfff1cf;
    private static final List<Trace> LIVE = new ArrayList<>();
    private static int clock;
    private record Trace(Fx fx, int start, List<Vec3> path) {
        int lifetime() {
            return fx.ticks() + switch (fx.kind()) {
                case 9 -> 8;
                case 10 -> 6;
                case 14 -> 9;
                default -> 0;
            };
        }
    }
    private final DomainMesh mesh = new DomainMesh();
    private final boolean low = ShinjukuClient.lowFx(), soft = ShinjukuClient.reduceFlash();
    private final Vec3 eye;
    private final double t;
    private final TechniqueMesh techniques;
    private ShinjukuEffects(Vec3 eye, double t) {
        this.eye = eye; this.t = t;
        techniques = new TechniqueMesh(mesh, t, low, soft);
    }
    static void register() {
        WorldRenderEvents.BEFORE_ENTITIES.register(ShinjukuEffects::lighting);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(ShinjukuEffects::render);
    }
    static void clear() { LIVE.clear(); ShinjukuLighting.clear(); }
    static void tick() {
        clock++;
        LIVE.removeIf(e -> clock - e.start >= e.lifetime());
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        for (Trace e : LIVE) {
            if (e.path == null || clock - e.start > 7) continue;
            var actor = level.getEntity(e.fx.actor());
            if (actor == null) continue;
            double gap = actor.position().distanceToSqr(e.path.getLast());
            if (gap > .01 && gap < 36) e.path.add(actor.position());
        }
    }
    private static int baseKind(int kind) {
        return kind >= ShinjukuNet.CHARGED_BLUE && kind <= ShinjukuNet.CHARGED_PURPLE
                ? 16 + kind - ShinjukuNet.CHARGED_BLUE : kind;
    }
    static void add(Fx fx) {
        switch (baseKind(fx.kind())) {
            case ShinjukuNet.SWING -> ShinjukuClient.sound("swing", 1.05f, .29f);
            case ShinjukuNet.PURSUIT -> ShinjukuClient.sound("rush", 1.36f, .22f);
            case 7 -> ShinjukuClient.sound("rush", .98f, .48f);
            case 5 -> ShinjukuClient.sound("black", 1, .84f);
            case 9 -> ShinjukuClient.sound("cut", 1, .6f);
            case 10 -> ShinjukuClient.sound("cleave", 1, .71f);
            case 14 -> ShinjukuClient.sound("world", .94f, .76f);
            case 13 -> ShinjukuClient.sound("fire", 1, .68f);
            case ShinjukuNet.BREAK, ShinjukuNet.COLLAPSE -> ShinjukuClient.sound("fracture", .86f, .68f);
            case ShinjukuNet.CUT_HIT -> ShinjukuClient.sound("impact", 1.18f, .43f);
            case ShinjukuNet.HEAVY_HIT -> ShinjukuClient.sound("heavy", .97f, fx.ticks()>=12 ? .38f : .72f);
            case ShinjukuNet.PURPLE_NOVA, ShinjukuNet.FIRE_END, ShinjukuNet.ARROW -> ShinjukuClient.sound("burst", .88f, .73f);
            case ShinjukuNet.BLOCKED, ShinjukuNet.DEFLECT, 22 -> ShinjukuClient.sound("guard", fx.kind()==22?1.17f:.92f, fx.kind()==22?.68f:.45f);
            case ShinjukuNet.TRAIN_CUT, ShinjukuNet.TRAIN_RED -> {
                var level = Minecraft.getInstance().level;
                if (level == null) return;
                boolean cut = fx.kind() == ShinjukuNet.TRAIN_CUT;
                var sound = cut ? NRSounds.SHINJUKU_CUT : NRSounds.SHINJUKU_RED;
                Vec3 p = fx.from();
                level.playLocalSound(p.x,p.y,p.z,sound,net.minecraft.sounds.SoundSource.PLAYERS,cut?1.05f:1.9f,1,false);
            }
            case 20 -> {
                var actor = ShinjukuClient.actor(fx.actor());
                ShinjukuClient.sound(actor != null && actor.sukuna()?"shrine":"void",1,.85f);
            }
            case 18, ShinjukuNet.MERGE -> ShinjukuClient.sound("purple", .96f, .71f);
            case 16, 17 -> ShinjukuClient.sound(fx.kind()==16?"blue":"red", 1, .56f);
            case ShinjukuNet.BLUE_END, ShinjukuNet.RED_END, ShinjukuNet.PURPLE_END -> ShinjukuClient.sound("burst", 1.19f, .43f);
            case 12, ShinjukuNet.CLASH -> ShinjukuClient.sound("heavy", .76f, .66f);
            case ShinjukuNet.IMPACT -> ShinjukuClient.sound("impact", 1, .58f);
        }
        if (fx.kind()==ShinjukuNet.CLASH || fx.kind()==ShinjukuNet.COLLAPSE) LIVE.clear();
        int stop = switch (fx.kind()) {
            case ShinjukuNet.ARROW, ShinjukuNet.FIRE_END -> 13;
            case ShinjukuNet.GATHER -> 16;
            case ShinjukuNet.MERGE, ShinjukuNet.RED_END -> 17;
            case ShinjukuNet.PURPLE_END -> 18;
            case ShinjukuNet.BLUE_END -> ShinjukuNet.GATHER;
            default -> -1;
        };
        if (stop >= 0) LIVE.removeIf(e -> e.fx.actor() == fx.actor() && (baseKind(e.fx.kind()) == stop
                || fx.kind() == ShinjukuNet.MERGE && e.fx.kind() == ShinjukuNet.GATHER));
        if (fx.kind() >= 30 && fx.kind() <= 33 || fx.kind()==ShinjukuNet.COLLAPSE || fx.ticks()<=0) return;
        if (LIVE.size() >= 48) LIVE.removeFirst();
        List<Vec3> path = null;
        if (fx.kind() == 7 && ShinjukuClient.scene() != null) {
            path = new ArrayList<>(8);
            path.add(fx.from());
        }
        LIVE.add(new Trace(fx,clock,path));
    }
    private static void lighting(WorldRenderContext c) {
        var s = ShinjukuClient.scene();
        if (s == null || s.time() < 0) {
            ShinjukuLighting.clear();
            return;
        }
        if (!s.finishing() && LIVE.isEmpty() && !ShinjukuLighting.fading()) return;
        float partial = c.tickCounter().getGameTimeDeltaPartialTick(false);
        double now = (double) clock + partial;
        var lights = new ShinjukuLighting(c, partial);
        if (s.finishing()) {
            lights.finale(s, ShinjukuCinema.frame(partial));
        } else for (Trace trace : LIVE) {
            lights.sample(trace.fx, baseKind(trace.fx.kind()), Math.max(0, now - trace.start), trace.lifetime());
        }
        lights.draw(now, s.center().y);
    }
    private static void render(WorldRenderContext c) {
        var s = ShinjukuClient.scene();
        boolean finishing = s != null && s.finishing();
        boolean border = !finishing && s != null && s.safe() < ShinjukuNet.ARENA_RADIUS && (s.phase() < 2 || s.phase() == 4);
        boolean actors = s != null && (s.time() >= 0 || s.opening());
        Vec3 marker = s == null ? ShinjukuHud.guidedBody() : null;
        if (!actors && LIVE.isEmpty() && marker == null) return;
        var projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        var sort = RenderSystem.getVertexSorting();
        try (SettlementRenderState ignored = new SettlementRenderState()) {
            RenderSystem.getModelViewStack().pushMatrix();
            try {
                RenderSystem.getModelViewStack().set(c.positionMatrix());
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setProjectionMatrix(c.projectionMatrix(), sort);
                RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc(); RenderSystem.disableCull();
                RenderSystem.enableDepthTest(); RenderSystem.depthMask(false); RenderSystem.setShaderColor(1,1,1,1);
                var scene = new ShinjukuEffects(c.camera().getPosition(), (double) clock + c.tickCounter().getGameTimeDeltaPartialTick(false));
                if (actors && !finishing && s.phase() < 2) scene.perimeter(s.center().subtract(scene.eye));
                if (border) {
                    var at = s.center().subtract(scene.eye);
                    scene.ring(at.add(0,.1,0),X,Z,s.safe(),.16,0xd7ff5f25);
                    for(int i=0;i<60;i++) {
                        var base=at.add(radial(X,Z,i*Math.PI/30).scale(s.safe()));
                        scene.ray(base,base.add(0,1+.7*Math.sin(i+scene.t*.12),0),.035,0x88ff5522);
                    }
                }
                if (actors) {
                    scene.aura(c, s.red(), finishing);
                    scene.aura(c, s.blue(), finishing);
                }
                if (finishing) {
                    ShinjukuFinale.draw(scene.mesh, s.center().subtract(scene.eye), s.winner().sukuna(),
                            ShinjukuCinema.frame((float)(scene.t - clock)), scene.low, scene.soft);
                } else {
                    for (Trace trace : LIVE) {
                        double age = Math.max(0, scene.t - trace.start);
                        if (trace.path != null) scene.wake(trace, clamp(age / trace.fx.ticks()));
                        else scene.draw(trace.fx, age);
                    }
                }
                scene.mesh.flush();
                if (marker != null) {
                    RenderSystem.disableDepthTest();
                    Vec3 offset = marker.subtract(scene.eye);
                    // 只沿视线等比拉近整组标识，避免短视距的远裁面吞掉车尾的菱形；距离读数仍取真实位置。
                    if (offset.lengthSqr() > 24 * 24) {
                        RenderSystem.getModelViewStack().scale((float)(24 / offset.length()));
                        RenderSystem.applyModelViewMatrix();
                    }
                    bodyMarker(offset, scene.t).flush();
                }
            } finally {
                RenderSystem.setProjectionMatrix(projection,sort);
                RenderSystem.getModelViewStack().popMatrix(); RenderSystem.applyModelViewMatrix();
            }
        }
    }
    /** 实体未追踪或被距离剔除时也画出地标。按视距放宽线条，不依赖描边后处理。 */
    private static DomainMesh bodyMarker(Vec3 at, double time) {
        var m = new DomainMesh();
        double scale = Math.clamp(at.length() / 13, 1, 12);
        Vec3 normal = at.normalize();
        Vec3 side = tangent(normal), up = side.cross(normal);
        Vec3 pin = at.add(0, 1.08 + .09 * Math.sin(time * .14), 0);
        Vec3 horizontal = side.scale(.21 * scale), vertical = up.scale(.32 * scale);
        Vec3[] points = {pin.add(vertical), pin.add(horizontal), pin.subtract(vertical), pin.subtract(horizontal)};
        for (int i = 0; i < 4; i++) {
            Vec3 a = points[i], b = points[(i+1)%4];
            m.tri(pin, a, b, 0x9949caff);
            m.line(a, b, normal, .105 * scale, 0xe3022350);
            m.line(a, b, normal, .048 * scale, 0xff85faff);
        }
        Vec3 floor = at.add(0,.12,0);
        m.line(floor, points[2], normal, .038, 0xff46cfff);
        for (int i=0; i<24; i++) {
            Vec3 a = floor.add(radial(X,Z,i*Math.PI/12).scale(.65));
            Vec3 b = floor.add(radial(X,Z,(i+1)*Math.PI/12).scale(.65));
            m.line(a,b,UP,.065,0xd755dfff);
        }
        return m;
    }

    private void aura(WorldRenderContext c, ShinjukuNet.Actor actor, boolean finishing) {
        var feed = ShinjukuClient.view();
        var entity = feed == null ? c.world().getEntity(actor.id())
                : c.world().getPlayerByUUID(actor.sukuna() ? feed.redPlayer() : feed.bluePlayer());
        if (entity == null || entity.isSpectator()) return;
        Vec3 at = entity.getPosition((float)(t-clock)).subtract(eye);
        boolean self = entity == c.camera().getEntity() && !c.camera().isDetached();
        techniques.aura(at, actor, self, entity.onGround());
        if (finishing) return;
        if (actor.pose() == 11 || actor.pose() == 15 || actor.pose() == 6) {
            double r = (actor.pose() == 15 ? 1.13 : .79) * (self ? 1 : 1.2);
            int color = actor.sukuna() ? BLOOD : ELECTRIC;
            for (int i=0; i<3; i++) {
                Vec3 axis=radial(X,Z,i*1.05+t*.065);
                ring(at.add(0, self ? .34 : 1.18, 0), axis, radial(axis.cross(UP), UP, self ? .12 : .93),
                        r,.023,tint(color, (self ? .37 : .72) * (soft ? .64 : 1)));
            }
        }
    }
    private static Vec3 radial(Vec3 u,Vec3 v,double a) { return u.scale(Math.cos(a)).add(v.scale(Math.sin(a))); }
    private static Vec3 tangent(Vec3 direction) { return direction.cross(Math.abs(direction.y)>.94?X:UP).normalize(); }
    private void ray(Vec3 a, Vec3 b, double w, int c) {
        Vec3 face = a.add(b).normalize();
        if (face.cross(a.subtract(b)).lengthSqr()<1e-8) face = UP;
        mesh.line(a,b,face,w,c);
    }
    private void ring(Vec3 p, Vec3 u, Vec3 v, double r, double width, int color) {
        int n = low?24:48;
        Vec3 last = u;
        for (int i=1;i<=n;i++) {
            Vec3 next = radial(u,v,i*Math.PI*2/n);
            mesh.quad(p.add(last.scale(r)),p.add(next.scale(r)),p.add(next.scale(r+width)),p.add(last.scale(r+width)),color);
            last=next;
        }
    }
    private void orb(Vec3 p, double r, int color, double alpha) {
        Vec3 normal=p.normalize(), u=tangent(normal), v=normal.cross(u);
        if (p.length()<r*.9) return;
        int n=low?14:32;
        for(int i=0;i<n;i++) {
            double a=2*Math.PI*i/n, b=2*Math.PI*(i+1)/n;
            Vec3 l=radial(u,v,a), q=radial(u,v,b);
            mesh.tri(p,p.add(l.scale(r*.55)),p.add(q.scale(r*.55)),tint(soft?color:0xfffaff,.93*alpha));
            mesh.quad(p.add(l.scale(.53*r)),p.add(q.scale(.53*r)),p.add(q.scale(r)),p.add(l.scale(r)),tint(color,alpha*.95));
            double outer=r*(1.28+.5*hash(i));
            mesh.tri(p.add(l.scale(r)),p.add(q.scale(r)),p.add(l.scale(outer)),tint(color,.46*alpha));
        }
        for (int i=0;i<(low?2:5);i++) {
            Vec3 dir=radial(u,v,i*1.25+t*.071), other=normal.cross(dir);
            ring(p,dir,radial(other,normal,.5+i*.53),r*(1.12+.09*i),.02+r*.044,tint(i%2==0?color:0xfffffe,.68*alpha));
        }
    }
    private void sparks(Vec3 p, double k, double r, int color, boolean lightning) {
        for (int i=0;i<(low?10:28);i++) {
            double a=i*2.39996;
            Vec3 dir=new Vec3(Math.sin(a),hash(77+i)*2-1,Math.cos(a)).normalize();
            double len=r*(.3+.7*hash(i+81))*Math.sqrt(k);
            Vec3 end=p.add(dir.scale(len)), start=p.add(dir.scale(len*(lightning?.1:.56)));
            if (lightning) {
                Vec3 middle=start.lerp(end,.6).add(tangent(dir).scale((hash(i+11)-.5)*len*.6));
                ray(start,middle,.12,tint(0x140514,1-k)); ray(middle,end,.083,tint(0x140514,1-k));
                ray(start,middle,.04,tint(color,1-k)); ray(middle,end,.025,tint(color,1-k));
            } else ray(start,end,.014+.05*(1-k),tint(i%3==0?BONE:color,1-k));
        }
    }
    /** 只有贴近外墙时显出眼前一小段咒纹，避免用整圈光幕挡住城市。 */
    private void perimeter(Vec3 center) {
        double r = ShinjukuNet.ARENA_RADIUS - .85;
        double alpha = clamp((center.horizontalDistance() - r + 10) / 9) * (soft ? .36 : .68);
        if (alpha <= 0) return;
        double facing = Math.atan2(-center.z, -center.x);
        for (int i=-14; i<14; i++) {
            Vec3 a = center.add(radial(X,Z,facing+i/r).scale(r));
            Vec3 b = center.add(radial(X,Z,facing+(i+1)/r).scale(r));
            double fade = alpha * (1 - Math.abs(i+.5)/14);
            ray(a.add(0,.08,0), b.add(0,.08,0), .05, tint(0xffd37d,fade));
            double h = .75 + .22*Math.sin(i*.5+t*.11);
            Vec3 mid = a.lerp(b,.5).add(0,h,0);
            ray(a,mid,.023,tint(VIOLET,fade));
            ray(mid,b,.023,tint(ELECTRIC,fade));
            if (!low && i%3==0) ray(a,a.add(0,h+1.5,0),.022,tint(BONE,fade*.56));
        }
    }

    /** 按真实移动采样连缀轨迹，受击停步或急转不会继续画到预测终点。 */
    private void wake(Trace trace, double k) {
        var actor = ShinjukuClient.actor(trace.fx.actor());
        if (actor == null) return;
        boolean red = actor.sukuna();
        int hue = red ? BLOOD : ELECTRIC;
        double fade = (1-k*k) * (soft ? .46 : .88);
        Vec3 start = trace.path.getFirst().subtract(eye);
        ring(start.add(0,.06,0),X,Z,.25+1.65*Math.sqrt(k),.055,tint(hue,fade));
        for (int i=1; i<trace.path.size(); i++) {
            Vec3 a = trace.path.get(i-1).subtract(eye), b = trace.path.get(i).subtract(eye);
            Vec3 axis = b.subtract(a).normalize(), side = tangent(axis);
            double intensity = fade * i / trace.path.size();
            for (int j=0; j<(low?4:10); j++) {
                double sign = (j&1)==0 ? 1 : -1;
                double height = .14 + 1.38*hash(18+j);
                double width = sign*(.28 + .42*hash(42+j));
                Vec3 tail = a.add(side.scale(width)).add(0,height,0);
                Vec3 tip = b.add(side.scale(width*.92)).add(0,height+.08*sign,0);
                ray(tail,tip,.105,tint(red ? 0x220416 : 0x235fff,intensity));
                ray(tail,tip,.043,tint(hue,intensity));
                if (!low) ray(tail,tip,.012,tint(BONE,intensity));
            }
            if ((i&1)==0 && b.lengthSqr()>2) {
                Vec3 core = b.add(0,1,0);
                if (red) {
                    Vec3 blade = side.scale(1.08).add(0,(i%4==0 ? .72 : -.72),0);
                    mesh.tri(core.subtract(blade),core.add(blade),core.subtract(axis.scale(.7)),
                            tint(BLOOD,0),tint(BLOOD,0),tint(BLOOD,intensity));
                    ray(core.subtract(blade),core.add(blade),.04,tint(BONE,intensity));
                } else {
                    ring(core,side,UP,.3+.77*k,.045,tint(ELECTRIC,intensity));
                    ring(core,side,UP,.2+.63*k,.021,tint(0xe1faff,intensity));
                }
            }
        }
    }

    private void draw(Fx fx,double age) {
        double k=clamp(age/fx.ticks());
        Vec3 a=fx.from().subtract(eye), b=fx.to().subtract(eye), d=b.subtract(a).normalize();
        Vec3 side=tangent(d),up=side.cross(d), p=a.lerp(b,k);
        int kind=baseKind(fx.kind());
        boolean charged = kind != fx.kind();
        var actor=ShinjukuClient.actor(fx.actor());
        int color=actor!=null && actor.sukuna()?BLOOD:ELECTRIC;
        switch(kind) {
            case ShinjukuNet.SWING, ShinjukuNet.PURSUIT -> {
                boolean chase = kind == ShinjukuNet.PURSUIT;
                Vec3 front = a.lerp(b,smooth(k*1.7));
                for (int i=0; i<(chase?8:4); i++) {
                    double sign = (i&1)==0 ? 1 : -1;
                    Vec3 slip = side.scale(sign*(.34+.28*hash(i+7))).add(0,
                            chase ? .22+hash(i)*.97 : -.36+.59*hash(i+17), 0);
                    Vec3 tip = front.add(slip).add(d.scale(.28));
                    Vec3 tail = a.lerp(front,k*k).add(slip.scale(1.12));
                    Vec3 spread = up.scale((chase?.088:.046)*(1-k));
                    mesh.tri(tail,tip.add(spread),tip.subtract(spread),color,tint(color,.78*(1-k)),tint(BONE,1-k));
                }
                if (chase) ring(a.add(0,.06,0),X,Z,.16+.74*Math.sqrt(k),.054,tint(color,1-k));
            }
            case 1,2,3,4 -> {
                double roll = switch (kind) { case 1 -> .48; case 2 -> -.61; case 3 -> 1.46; default -> -.24; };
                Vec3 axis = radial(side, up, roll);
                Vec3 start = a.lerp(b, .37).add(axis.scale(.69 * (1-k)));
                Vec3 mid = start.lerp(b,.54).add(axis.scale(.17*(1-k)));
                Vec3 pen = d.cross(axis).scale((kind==4?.23:.15)*(1-k));
                mesh.tri(start,mid.add(pen),mid.subtract(pen),color,tint(color,.81*(1-k)),tint(color,.81*(1-k)));
                mesh.tri(b,mid.add(pen),mid.subtract(pen),tint(BONE,1-k),tint(color,.81*(1-k)),tint(color,.81*(1-k)));
                ray(mid,b,.046,tint(BONE,1-k));
                if (kind>=3) ring(b,side,up,(kind==4?1.5:.92)*Math.sqrt(k),.056,tint(color,1-k));
            }
            case 22, ShinjukuNet.BLOCKED, ShinjukuNet.DEFLECT -> {
                Vec3 at = kind == ShinjukuNet.BLOCKED ? b : a;
                int hue = kind == 22 ? 0xffca55 : kind == ShinjukuNet.DEFLECT ? ELECTRIC : 0xe0edff;
                sparks(at,k,kind==22?2.1:1.22,hue,false);
                for(int i=0;i<3;i++) ring(at,side,up,.15+.87*k+i*.12,.036,tint(hue,1-k));
                if (kind==22) {
                    for (int i=0;i<6;i++) {
                        Vec3 spoke = radial(side,up,i*Math.PI/3+k*.63);
                        ray(at.add(spoke.scale(.32+k)),at.add(spoke.scale(.63+1.53*k)),.065,tint(hue,1-k));
                    }
                }
            }
            case ShinjukuNet.IMPACT, ShinjukuNet.HEAVY_HIT, ShinjukuNet.CUT_HIT -> {
                boolean heavy = fx.ticks()>=9;
                // 受击包带的是受击者编号；火花使用攻击方颜色。
                int hue = actor != null && actor.sukuna() ? ELECTRIC : BLOOD;
                sparks(b,k,heavy?2.85:1.34,hue,heavy);
                ring(b,side,up,.18+(heavy?1.75:1.07)*Math.sqrt(k),.057,tint(BONE,1-k));
                if (kind==ShinjukuNet.CUT_HIT && b.lengthSqr()>1.1) techniques.wound(b,d,k,heavy);
            }
            case 5 -> {
                sparks(b,k,4.4,BLOOD,true);
                ring(b,side,up,3*k,.16,tint(0x0b0510,1-k));
                ring(b,side,up,3*k+.16,.05,tint(BLOOD,1-k));
            }
            case ShinjukuNet.BRAKE -> {
                Vec3 foot = a.add(0,.07,0);
                double fade = (1-k)*(soft?.45:.9);
                ring(foot,X,Z,.27+1.75*Math.sqrt(k),.07,tint(color,fade));
                for (int i=0;i<(low?6:16);i++) {
                    Vec3 dir = radial(d,side,(hash(i+9)-.5)*2.9);
                    Vec3 tip = foot.add(dir.scale((.45+hash(i+2)*1.8)*Math.sqrt(k)))
                            .add(0,Math.sin(k*Math.PI)*(.14+.52*hash(i)),0);
                    ray(foot.lerp(tip,.57),tip,.047,tint(i%3==0?BONE:color,fade));
                }
            }
            case 7 -> {
                Vec3 end = a.lerp(b, smooth(k*1.7));
                for(int i=0;i<(low?6:14);i++) {
                    Vec3 shift=side.scale((hash(488+i)-.5)*1.33).add(0,.12+hash(i+4)*1.52,0);
                    Vec3 tip=end.add(shift);
                    Vec3 tail=a.lerp(end,clamp(k*1.2-.27)).add(shift.scale(.79));
                    ray(tail,tip,.092,tint(color,(1-k)*.69));
                    ray(tail,tip,.018,tint(BONE,(1-k)*.84));
                }
                ring(a.add(0,.08,0),X,Z,1.44*Math.sqrt(k),.05,tint(color,1-k));
            }
            case 8,15,19,20 -> {
                var level=Minecraft.getInstance().level;
                EntityPoint point = follow(fx,level);
                if(point==null || actor==null || kind!=20 && actor.held()<0 && kind!=8) break;
                Vec3 at=point.pos;
                if(kind==8) color=0x65efbd;
                // 近镜把蓄力环留在腰下，术式核心避开准星；远镜与放大后的肩线、身高对齐。
                double far = smooth((at.add(0, 1.2, 0).length() - .6) / 1.2);
                double height = .81 + 1.54 * far;
                double intensity = (.52 + .48 * far) * (soft ? .66 : 1);
                for(int i=0;i<(low?2:5);i++) {
                    double h=(k*2+i*.23)%1;
                    ring(at.add(0,h*height,0),X,Z,(kind==20?2.45:1.12)*(1-h*.4),.024,tint(color,Math.sin(h*Math.PI)*.65*intensity));
                }
                if (kind==19) {
                    Vec3 core=at.add(0,1.2 + .34 * far,0).add(point.look.scale(.95 + .19 * far));
                    if (actor.sukuna()) {
                        orb(core,.07+.23*k,actor.held()==4?BLOOD:0xff8022,.89*intensity);
                        ray(core,core.add(point.look.scale(1.54*k)),.085,tint(BONE,k*intensity));
                    } else techniques.sphere(core,point.look,15+actor.held(),.08+.21*k,.82*intensity,false);
                } else if (kind==8) {
                    for (int j=0;j<8;j++) {
                        double phase=(j*.143+k)%1;
                        Vec3 cross=at.add(radial(X,Z,j*2.4+t*.08).scale(.6)).add(0,phase*height,0);
                        ray(cross.add(0,-.13,0),cross.add(0,.13,0),.036,tint(0x97ffdb,1-phase));
                        ray(cross.add(-.1,0,0),cross.add(.1,0,0),.036,tint(0x97ffdb,1-phase));
                    }
                } else if(kind==20) {
                    ring(at.add(0,.07,0),X,Z,2.8+4.5*smooth(k),.1,tint(color,1-k));
                    for(int j=0;j<12;j++) {
                        Vec3 foot=at.add(radial(X,Z,j*Math.PI/6).scale(2.8+4.5*smooth(k)));
                        ray(foot,foot.add(0,1+5*k,0),.077,tint(color,1-k));
                    }
                }
            }
            case 9,10,ShinjukuNet.TRAIN_CUT -> techniques.slash(a,b,age,kind==ShinjukuNet.TRAIN_CUT?2:fx.ticks(),
                    kind==10,kind==ShinjukuNet.TRAIN_CUT);
            case 14 -> {
                var s=ShinjukuClient.scene();
                if (s!=null) techniques.worldCut(a,b,s.center().y-eye.y+.065,age,fx.ticks());
            }
            case ShinjukuNet.CLASH,ShinjukuNet.BREAK -> {
                var s=ShinjukuClient.scene();
                if(s==null) break;
                double radius=s.radius()*smooth(k);
                ring(a.add(0,.08,0),X,Z,radius,.13,tint(color,1-k));
                if(kind==ShinjukuNet.BREAK) sparks(a.add(0,2,0),k,s.radius(),color,true);
            }
            case 12 -> shikigami(b,k,d);
            case 13 -> {
                techniques.wake(a,p,d,13,.65,true);
                for(int wing : new int[]{-1,1}) {
                    Vec3 tip=p.add(d.scale(.64)), base=p.subtract(d.scale(1.35));
                    mesh.tri(tip,base.add(side.scale(.55*wing)),p.subtract(d.scale(.74)),0xeeff821e);
                    ray(tip,base.add(side.scale(.55*wing)),.065,0xfffff1af);
                }
                for(int i=0;i<8;i++) {
                    Vec3 start=p.subtract(d.scale(3.2)).add(radial(side,up,t*.36+i*.79).scale(.31));
                    ray(start,p,.09,tint(i%2==0?0xff4a0b:0xffbd30,.9));
                }
                ray(p.subtract(d.scale(2.4)),p.add(d.scale(.3)),.14,0xffffffb9);orb(p,.25,0xff6a00,1);
            }
            case 16,17,18,ShinjukuNet.TRAIN_RED -> {
                boolean train=kind==ShinjukuNet.TRAIN_RED;
                int ball=train?17:kind;
                double r=train?.3:(kind==18?.89:.46)*(charged?1.25:1);
                if (train) p=a.lerp(b,clamp(age/3));
                techniques.wake(a,p,d,ball,r,charged);
                techniques.sphere(p,d,ball,r,train?1-smooth((age-3)/4):1,charged);
                if (kind==18) sparks(p,.49,charged?3.26:2.1,VIOLET,true);
                if (train && age>3) sparks(b,(age-3)/4,1.35,BLOOD,false);
            }
            case ShinjukuNet.GATHER -> {
                techniques.sphere(b,UP,16,.57+.06*Math.sin(t*.55),1,true);
                for(int j=0;j<3;j++) {
                    double u=(t*.053+j/3.0)%1;
                    ring(b,X,Z,4.5*(1-u),.054,tint(ELECTRIC,.57*Math.sin(u*Math.PI)));
                }
            }
            case ShinjukuNet.MERGE -> {
                Vec3 apart=radial(X,Z,k*8).scale(1.95*(1-k));
                techniques.sphere(b.add(apart),d,17,.5,1-k,false);
                techniques.sphere(b.subtract(apart),d,16,.5,1-k,false);
                techniques.sphere(b,d,18,1.02*k,k,true);
                ring(b.add(0,-.8,0),X,Z,6.5,.1,0xc7ef92ff);
            }
            case ShinjukuNet.ARROW, ShinjukuNet.BURST, ShinjukuNet.BLUE_END, ShinjukuNet.RED_END,
                    ShinjukuNet.PURPLE_END, ShinjukuNet.PURPLE_NOVA, ShinjukuNet.FIRE_END -> {
                boolean fire=kind==ShinjukuNet.ARROW, inward=kind==ShinjukuNet.BLUE_END;
                boolean nova=kind==ShinjukuNet.PURPLE_NOVA;
                boolean purple=nova || kind==ShinjukuNet.PURPLE_END;
                color=fire || kind==ShinjukuNet.FIRE_END ? 0xff6821 : purple ? VIOLET : inward ? ELECTRIC : BLOOD;
                double radius=fire?15:nova?6.5:inward?5:purple?4:2.8;
                double u=inward?1-k:k;
                sparks(b,u,radius,color,purple);
                if(purple) techniques.sphere(b,d,18,1.3*(1-k),1-k,true);
                for(int i=0;i<4;i++) ring(b.add(0,.26*i,0),X,Z,radius*Math.sqrt(u)*(1-i*.08),.17,tint(color,.78*(1-k)));
                if(d.lengthSqr()>.01) ring(b,side,up,radius*.72*Math.sqrt(u),.084,tint(BONE,1-k));
                if(fire) for(int i=0;i<32;i++) {
                    Vec3 start=b.add(radial(X,Z,i*Math.PI/16).scale(13*Math.sqrt(k)));
                    mesh.tri(start,start.add(X),start.add(0,Math.sin(k*Math.PI)*(3+7*hash(i)),0),tint(i%2==0?0xff5511:0xffcd39,.64*(1-k)));
                }
            }
        }
    }
    private record EntityPoint(Vec3 pos, Vec3 look) {}
    private EntityPoint follow(Fx fx,net.minecraft.client.multiplayer.ClientLevel world) {
        if(world==null || world.getEntity(fx.actor())==null) return null;
        var e=world.getEntity(fx.actor());
        return new EntityPoint(e.getPosition((float)(t-clock)).subtract(eye),e.getLookAngle());
    }
    // 固定预警落点：骨铠从影子中升起，轮转八辐，右臂沿弧线劈向圆心。
    private void shikigami(Vec3 b,double k,Vec3 dir) {
        Vec3 facing=dir.multiply(1,0,1).normalize();
        if(facing.lengthSqr()<.1) facing=Z;
        Vec3 side=facing.cross(UP);
        Vec3 floor=b.add(0,-.94,0), waist=floor.subtract(facing.scale(1.85)).add(0,1.7*smooth(k*3),0);
        Vec3 skull=waist.add(0,1.5,0).add(facing.scale(.55*k));
        ring(floor,X,Z,2.8,.09,0xedffbe5a); ring(floor,X,Z,2.8*(1-k),.04,0xd5fffcda);
        for (int i=0;i<8;i++) {
            Vec3 spoke=radial(X,Z,i*Math.PI/4+k*.6);
            Vec3 end=floor.add(spoke.scale(2.73));
            ray(floor.add(spoke.scale(1.95)),end,.044,tint(0xffba46,1-k));
            mesh.tri(end,end.add(spoke.cross(UP).scale(.22)),end.add(0,1.55*smooth(k*2),0),
                    tint(0x9a351c,.8),tint(0xffb44c,.76),0xffec9b);
        }
        Vec3 wheel=skull.add(0,.85,0);
        ring(wheel,side,UP,.79,.08,0xffd9a64c);
        for(int i=0;i<8;i++) {
            var end=wheel.add(radial(side,UP,i*Math.PI/4+k*3).scale(.84));
            ray(wheel,end,.047,0xffc28f50);orb(end,.1,0xffea9f,1);
        }
        ray(waist,skull,.72,0xffcec9b5);orb(skull,.31,BONE,.98);
        for(int sign:new int[]{-1,1}) {
            Vec3 hip=waist.add(side.scale(.27*sign)), knee=hip.add(facing.scale(.5)).add(0,-.8,0);
            ray(hip,knee,.42,0xff403446);ray(knee,waist.add(side.scale(.68*sign)).add(0,-1.62,0),.3,0xff302538);
            Vec3 shoulder=skull.add(side.scale(.76*sign)).add(0,-.44,0);
            ray(skull.add(0,-.38,0),shoulder,.42,0xffefe8cc);
            double swing=sign<0?-.95:1.7-2.85*smooth((k-.55)/.45);
            Vec3 arm=radial(facing,UP,swing),elbow=shoulder.add(arm.scale(.9)).add(side.scale(.3*sign));
            Vec3 hand=elbow.add(arm.scale(1.08));
            ray(shoulder,elbow,.37,0xffd2c8bc);ray(elbow,hand,.32,0xfffff4d5);
            if(sign>0) {
                Vec3 point = hand.add(arm.scale(1.65));
                mesh.tri(hand.add(side.scale(.2)),hand.subtract(side.scale(.2)),point,0xffeefffe);
                if (k>.55) {
                    Vec3 last=point;
                    for (int j=1;j<=10;j++) {
                        Vec3 next=shoulder.add(side.scale(.3)).add(radial(facing,UP,swing+j*.155).scale(3.63));
                        ray(last,next,.22,tint(0xffa12a,.35*(1-j*.09)));
                        ray(last,next,.066,tint(BONE,1-j*.09));
                        last=next;
                    }
                }
            }
            for(int i=0;i<3;i++) ray(skull.add(0,-i*.12,0),skull.add(side.scale(sign*(.96-i*.15))).add(0,.58-i*.3,0),.14,0xfffcf6e8);
        }
    }
}
