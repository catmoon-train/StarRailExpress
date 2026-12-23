package org.agmas.noellesroles.game.roles.shinjuku.client;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.settlement.client.SettlementRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet.Fx;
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
    private record Trace(Fx fx, int start) {}
    private final DomainMesh mesh = new DomainMesh();
    private final boolean low = ShinjukuClient.lowFx(), soft = ShinjukuClient.reduceFlash();
    private final Vec3 eye;
    private final double t;
    private ShinjukuEffects(Vec3 eye, double t) { this.eye = eye; this.t = t; }
    static void register() { WorldRenderEvents.AFTER_TRANSLUCENT.register(ShinjukuEffects::render); }
    static void clear() { LIVE.clear(); }
    static void tick() { clock++; LIVE.removeIf(e -> clock - e.start >= e.fx.ticks()); }
    static void add(Fx fx) {
        switch (fx.kind()) {
            case 5, ShinjukuNet.BREAK, ShinjukuNet.COLLAPSE -> ShinjukuClient.sound("fracture", fx.kind()==5?1.32f:.84f, .8f);
            case 7,9,10,14 -> ShinjukuClient.sound("cut",fx.kind()==14?.6f:1.13f,fx.kind()==7?.27f:.52f);
            case 20 -> {
                var actor = ShinjukuClient.actor(fx.actor());
                ShinjukuClient.sound(actor != null && actor.sukuna()?"shrine":"void",1,.85f);
            }
            case 18, ShinjukuNet.MERGE, ShinjukuNet.ARROW -> ShinjukuClient.sound("purple",.93f,.74f);
            case 16,17 -> ShinjukuClient.sound("void", fx.kind()==16?1.5f:.81f,.25f);
            case 12,13,22,ShinjukuNet.IMPACT,ShinjukuNet.CLASH -> ShinjukuClient.sound("impact", fx.kind()==22?1.6f:.94f,.57f);
        }
        if (fx.kind()==ShinjukuNet.CLASH || fx.kind()==ShinjukuNet.COLLAPSE) LIVE.clear();
        if (fx.kind()==ShinjukuNet.MERGE) LIVE.removeIf(e -> e.fx.kind()==ShinjukuNet.GATHER || e.fx.kind()==17);
        if (fx.kind()==ShinjukuNet.BURST || fx.kind()==ShinjukuNet.ARROW)
            LIVE.removeIf(e -> e.fx.actor()==fx.actor() && e.fx.kind()>=13 && e.fx.kind()<=18 && e.fx.kind()!=15);
        if (fx.kind()>=30 && fx.kind()<=35 || fx.kind()==ShinjukuNet.COLLAPSE || fx.ticks()<=0) return;
        if (LIVE.size() >= 48) LIVE.removeFirst();
        LIVE.add(new Trace(fx,clock));
    }
    private static void render(WorldRenderContext c) {
        var s = ShinjukuClient.state();
        boolean border = s != null && s.safe() < 34 && (s.phase() < 2 || s.phase() == 4);
        if (LIVE.isEmpty() && !border) return;
        var projection = RenderSystem.getProjectionMatrix();
        var sort = RenderSystem.getVertexSorting();
        try (SettlementRenderState ignored = new SettlementRenderState()) {
            RenderSystem.getModelViewStack().pushMatrix().set(new Matrix4f(c.positionMatrix()));
            try {
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setProjectionMatrix(c.projectionMatrix(), sort);
                RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc(); RenderSystem.disableCull();
                RenderSystem.enableDepthTest(); RenderSystem.depthMask(false); RenderSystem.setShaderColor(1,1,1,1);
                var scene = new ShinjukuEffects(c.camera().getPosition(), clock + c.tickCounter().getGameTimeDeltaPartialTick(false));
                if (border) {
                    var at = s.center().subtract(scene.eye);
                    scene.ring(at.add(0,.1,0),X,Z,s.safe(),.16,0xd7ff5f25);
                    for(int i=0;i<60;i++) {
                        var base=at.add(radial(X,Z,i*Math.PI/30).scale(s.safe()));
                        scene.ray(base,base.add(0,1+.7*Math.sin(i+scene.t*.12),0),.035,0x88ff5522);
                    }
                }
                for (Trace trace : LIVE) scene.draw(trace.fx, clamp((scene.t-trace.start)/trace.fx.ticks()));
                scene.mesh.flush();
            } finally {
                RenderSystem.setProjectionMatrix(projection,sort);
                RenderSystem.getModelViewStack().popMatrix(); RenderSystem.applyModelViewMatrix();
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
    private void draw(Fx fx,double k) {
        Vec3 a=fx.from().subtract(eye), b=fx.to().subtract(eye), d=b.subtract(a).normalize();
        Vec3 side=tangent(d),up=side.cross(d), p=a.lerp(b,k);
        int kind=fx.kind();
        var actor=ShinjukuClient.actor(fx.actor());
        int color=actor!=null && actor.sukuna()?BLOOD:ELECTRIC;
        switch(kind) {
            case 1,2,3,4,22,ShinjukuNet.IMPACT -> {
                Vec3 at = kind==22?a:b;
                sparks(at,k,kind==22?1.9:1,color,false);
                ring(at,side,up,.15+.87*k,.045,tint(BONE,1-k));
            }
            case 5 -> { sparks(b,k,4.2,BLOOD,true);ring(b,side,up,3*k,.13,tint(0x0b0510,1-k)); }
            case 7 -> {
                for(int i=0;i<9;i++) {
                    Vec3 shift=side.scale((hash(488+i)-.5)*.8).add(0,hash(i+4)*1.8,0);
                    ray(a.lerp(b,k*.7).add(shift),b.add(shift),.03,tint(color,(1-k)*.64));
                }
            }
            case 8,15,19,20 -> {
                var level=Minecraft.getInstance().level;
                EntityPoint point = follow(fx,level);
                if(point==null || actor==null || kind!=20 && actor.held()<0 && kind!=8) break;
                Vec3 at=point.pos;
                if(kind==8) color=0x65efbd;
                for(int i=0;i<(low?2:5);i++) {
                    double h=(k*2+i*.23)%1;
                    ring(at.add(0,h*2,0),X,Z,(kind==20?2.45:.95)*(1-h*.4),.024,tint(color,Math.sin(h*Math.PI)*.65));
                }
                if(kind==19) orb(at.add(0,1.18,0).add(point.look.scale(.89)),.05+.28*k,actor.sukuna()?0xff7025:actor.held()==3?VIOLET:actor.held()==2?BLOOD:ELECTRIC,.78);
            }
            case 9,10,14 -> {
                if(kind==14) {
                    double floor=ShinjukuClient.state().center().y-eye.y+.06;
                    Vec3 start=new Vec3(a.x,floor,a.z), end=new Vec3(b.x,floor,b.z);
                    ray(start,end,.19,0xa0ff1740);ray(start,end,.045,0xfffcf5bd);
                    for(int sign:new int[]{-1,1}) {
                        Vec3 shift=side.scale(sign*.68);
                        ray(start.add(shift),end.add(shift),.032,0xfaff2749);
                    }
                    double size=.016+Math.pow(k,8)*1.9;
                    mesh.quad(a.add(0,size,0),b.add(0,size,0),b.add(0,-size,0),a.add(0,-size,0),0xe405030b);
                    ray(a,b,.055,0xfffffbdb);
                } else {
                    int n=kind==9?1:7;
                    for(int i=0;i<n;i++) {
                        Vec3 tilt=radial(side,up,(i%2==0?1:-1)*.84);
                        Vec3 c=a.lerp(b,Math.min(1,k*1.2)).add(up.scale((i-n/2)*.37));
                        Vec3 l=c.add(tilt.scale(-2)), r=c.add(tilt.scale(2));
                        Vec3 back=c.subtract(d.scale(1.6));
                        mesh.tri(l,r,back,tint(0x130714,.66));
                        ray(l,r,.12,0xdfff1239);ray(l,r,.047,0xfffff8e9);
                    }
                    ray(a,p,.032,0xc0fe8e85);
                }
            }
            case 12 -> shikigami(b,k,d);
            case 13 -> {
                for(int i=0;i<8;i++) {
                    Vec3 start=p.subtract(d.scale(3.2)).add(radial(side,up,t*.36+i*.79).scale(.31));
                    ray(start,p,.09,tint(i%2==0?0xff4a0b:0xffbd30,.9));
                }
                ray(p.subtract(d.scale(2.4)),p.add(d.scale(.3)),.14,0xffffffb9);orb(p,.25,0xff6a00,1);
            }
            case 16,17,18 -> {
                color=kind==16?0x008cff:kind==17?BLOOD:VIOLET;
                double r=kind==18?1.08:.42;
                for(int i=0;i<(low?2:5);i++) {
                    Vec3 prev=p;
                    for(int j=1;j<=10;j++) {
                        Vec3 next=p.subtract(d.scale(j*r*.62)).add(radial(side,up,j*.6+i*1.3+t*.19).scale(r*(1-.055*j)));
                        ray(prev,next,.07,tint(color,.86-j*.07));prev=next;
                    }
                }
                orb(p,r,color,1);
                if(kind==18) { sparks(p,.56,2.7,0xf7a7ff,true);ray(a,p,.24,0x6ad47bff); }
            }
            case ShinjukuNet.GATHER -> { orb(b,.49+.08*Math.sin(t*.6),0x169aff,1);ring(b,X,Z,4*(1-k),.031,0xbd8aefff); }
            case ShinjukuNet.MERGE -> {
                Vec3 apart=radial(X,Z,k*8).scale(1.95*(1-k));
                orb(b.add(apart),.45,BLOOD,1);orb(b.subtract(apart),.45,ELECTRIC,1);
                orb(b,.92*k,VIOLET,k);ring(b.add(0,-.8,0),X,Z,6.5,.1,0xc7ef92ff);
            }
            case ShinjukuNet.ARROW,ShinjukuNet.BURST -> {
                boolean fire=kind==ShinjukuNet.ARROW;
                color=fire?0xff6821:fx.ticks()==18?VIOLET:color;
                double radius=fire?15:fx.ticks()==18?6.5:2;
                sparks(b,k,radius,color,false);
                for(int i=0;i<4;i++) ring(b.add(0,.4*i,0),X,Z,radius*Math.sqrt(k)*(1-i*.08),.25,tint(color,.78*(1-k)));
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
            if(sign>0) mesh.tri(hand.add(side.scale(.2)),hand.subtract(side.scale(.2)),hand.add(arm.scale(1.65)),0xffeefffe);
            for(int i=0;i<3;i++) ray(skull.add(0,-i*.12,0),skull.add(side.scale(sign*(.96-i*.15))).add(0,.58-i*.3,0),.14,0xfffcf6e8);
        }
    }
}
