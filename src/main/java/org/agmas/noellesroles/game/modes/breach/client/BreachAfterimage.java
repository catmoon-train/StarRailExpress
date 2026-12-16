package org.agmas.noellesroles.game.modes.breach.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Phase;

import java.util.ArrayList;
import java.util.UUID;

/** 定格于出局点的战衣投影。只保存消息快照，不追踪已切换到旁观视角的实体。 */
final class BreachAfterimage {
    private static final Agent[] AGENTS = Agent.values();
    private static final ArrayList<Echo> ECHOES = new ArrayList<>();
    private static final float LIFE = 1.12f;
    private static ClientLevel world;

    private record Echo(UUID victim, Vec3 feet, float yaw, float height, int tint, boolean head, long start) {
        float age(long now) { return (now-start)*1e-9f / LIFE; }
    }

    static void reset() {
        ECHOES.clear();
        world = null;
    }

    static void tick() {
        if (ECHOES.isEmpty()) return;
        if (world != Minecraft.getInstance().level || !BreachClient.active()
                || BreachClient.phase() == Phase.BUY || BreachClient.phase() == Phase.DRAFT) {
            reset();
            return;
        }
        long now = System.nanoTime();
        ECHOES.removeIf(e -> e.age(now) >= 1);
        if (ECHOES.isEmpty()) world = null;
    }

    static void spawn(CompoundTag tag) {
        var level = Minecraft.getInstance().level;
        int agent = tag.getInt("agent");
        if (level == null || !BreachClient.active() || !tag.hasUUID("victim") || !tag.contains("agent")
                || agent < 0 || agent >= AGENTS.length || !tag.contains("px") || !tag.contains("py") || !tag.contains("pz")) return;
        Vec3 feet = new Vec3(tag.getDouble("px"), tag.getDouble("py"), tag.getDouble("pz"));
        float yaw = tag.getFloat("yaw"), height = tag.getFloat("height");
        if (!Double.isFinite(feet.lengthSqr()) || !Float.isFinite(yaw) || !(height > 0 && height <= 4)) return;
        if (world != level) reset();
        world = level;
        UUID victim = tag.getUUID("victim");
        ECHOES.removeIf(e -> e.victim.equals(victim));
        if (ECHOES.size() >= 24) ECHOES.removeFirst();
        ECHOES.add(new Echo(victim, feet, yaw, height, AGENTS[agent].color, tag.getBoolean("head"), System.nanoTime()));
    }

    static void render(WorldRenderContext ctx) {
        if (ECHOES.isEmpty() || !BreachClient.active() || world != ctx.world()) return;
        var pose = ctx.matrixStack();
        if (pose == null || ctx.consumers() == null) return;
        Vec3 eye = ctx.camera().getPosition();
        long now = System.nanoTime();
        var out = ctx.consumers().getBuffer(RenderType.debugQuads());
        for (Echo e : ECHOES) {
            float t = e.age(now);
            if (t >= 1 || eye.distanceToSqr(e.feet) > 64*64) continue;
            // 相机仍在原身内时不画贴脸的面甲；观战切至远处队友后照常看见场内残影。
            if (ctx.camera().getEntity() != null && e.victim.equals(ctx.camera().getEntity().getUUID())
                    && !ctx.camera().isDetached()) continue;
            pose.pushPose();
            pose.translate(e.feet.x-eye.x, e.feet.y-eye.y, e.feet.z-eye.z);
            pose.mulPose(Axis.YP.rotationDegrees(-e.yaw));
            pose.scale(1, e.height/1.8f, 1);
            new Projection(pose, out, e, t).draw();
            pose.popPose();
        }
    }

    private static float ease(float x) {
        x = Mth.clamp(x, 0, 1);
        return x*x*(3-2*x);
    }

    private record Projection(PoseStack pose, VertexConsumer out, Echo echo, float t) {
        void draw() {
            float fall = ease((t-.035f)/.62f);
            float recoil = Mth.sin(Math.min(1, t*3.6f)*Mth.PI);
            int sign = (echo.victim.getLeastSignificantBits() & 1) == 0 ? 1 : -1;
            // 断环在脚下刻出落点，第二圈从受击高度弹开。头部金色，身体沿用战衣色。
            ring(.03f, .25f+.56f*ease(t*1.5f), echo.tint, 1-t, t*1.7f);
            ring((echo.head ? 1.57f : 1.1f)+.14f*recoil, .16f+.56f*ease(t*2.6f),
                    echo.head ? 0xffffce72 : echo.tint, 1-ease(t*2.4f), -t*3);
            pose.translate(0, .17f*fall, 0);
            pose.mulPose(Axis.XP.rotationDegrees(-79*fall));
            pose.mulPose(Axis.ZP.rotationDegrees(sign*6*fall));
            for (int s=-1; s<=1; s+=2) {
                pose.pushPose();
                pose.translate(.125f*s, .67f, 0);
                pose.mulPose(Axis.XP.rotationDegrees(s*sign*10*fall));
                pose.mulPose(Axis.ZP.rotationDegrees(s*(2+9*fall)));
                for (int i=0; i<4; i++) plate(0, -.58f+.166f*i, .23f, .16f, i==0 ? .31f : .25f,
                        .09f+.166f*i, s*(i+1), i==1);
                pose.popPose();
            }
            // 腰、肩和头有独立的惯性，随后自上而下逐片折散。
            pose.translate(0, .67f, 0);
            pose.mulPose(Axis.XP.rotationDegrees((echo.head ? -6 : 16)*recoil));
            pose.mulPose(Axis.YP.rotationDegrees(sign*(15*recoil+9*fall)));
            for (int i=0; i<5; i++) plate(0, .066f+i*.132f, i==0 ? .52f : .46f+.022f*i,
                    .126f, .29f, .736f+i*.132f, i+5, i==3);
            for (int s=-1; s<=1; s+=2) {
                pose.pushPose();
                pose.translate(s*.39f, .53f, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(s*(6+32*recoil+24*fall)));
                pose.mulPose(Axis.XP.rotationDegrees(-28+18*s*sign*recoil+31*fall));
                for (int i=0; i<4; i++) plate(0, .04f-.163f*i, i==0 ? .27f : .22f, .155f, .26f,
                        1.24f-i*.163f, s*(i+10), i==0);
                pose.popPose();
            }
            pose.translate(0, .66f, 0);
            pose.mulPose(Axis.XP.rotationDegrees((echo.head ? -30 : 10)*recoil+8*fall));
            for (int i=0; i<3; i++) plate(0, .08f+i*.157f, .49f, .151f, .49f,
                    1.41f+i*.157f, i+14, i==1);
        }

        private void plate(float x, float y, float width, float height, float depth, float altitude, int id, boolean trim) {
            float phase = id*2.4f;
            float start = .26f + (1-altitude/1.8f)*.37f + .035f*Mth.sin(phase);
            float dissolve = ease((t-start)/.37f);
            if (dissolve >= 1) return;
            float flash = Mth.sin(dissolve*Mth.PI);
            float size = 1-dissolve;
            pose.pushPose();
            pose.translate(x+.42f*Mth.cos(phase)*dissolve, y+.13f*dissolve, (.54f+.19f*Mth.sin(phase))*dissolve);
            pose.mulPose(Axis.YP.rotation(2.6f*dissolve*Mth.sin(phase)));
            pose.scale(size, size, size);
            int tint = id == 15 && echo.head ? 0xffffce72 : echo.tint;
            float alpha = size*(.69f-.25f*t);
            box(width, height, depth, tint, alpha, (trim ? .94f : .68f)+.27f*flash);
            if (trim) box(width+.008f, height*.29f, depth+.008f, 0xfff1ffff, .93f*size, 1);
            pose.popPose();
        }

        private void ring(float y, float radius, int tint, float opacity, float angle) {
            if (opacity <= 0) return;
            int color = shade(tint, 1, opacity*.82f);
            float inner = radius-.038f*opacity;
            for (int i=0; i<36; i++) {
                if (i%9 >= 7) continue;
                float a = angle+i*Mth.TWO_PI/36, b = a+Mth.TWO_PI/36;
                vertex(inner*Mth.cos(a), y, inner*Mth.sin(a), color);
                vertex(inner*Mth.cos(b), y, inner*Mth.sin(b), color);
                vertex(radius*Mth.cos(b), y, radius*Mth.sin(b), color);
                vertex(radius*Mth.cos(a), y, radius*Mth.sin(a), color);
            }
        }

        private void box(float w, float h, float d, int tint, float alpha, float light) {
            float x=w/2, y=h/2, z=d/2;
            int top = shade(tint, light*1.18f, alpha), front = shade(tint, light, alpha);
            int side = shade(tint, light*.72f, alpha), base = shade(tint, light*.52f, alpha);
            for (int s=-1; s<=1; s+=2) {
                vertex(-s*x,-y,s*z,front); vertex(s*x,-y,s*z,front);
                vertex(s*x,y,s*z,front); vertex(-s*x,y,s*z,front);
                vertex(s*x,-y,s*z,side); vertex(s*x,-y,-s*z,side);
                vertex(s*x,y,-s*z,side); vertex(s*x,y,s*z,side);
            }
            vertex(-x,y,z,top); vertex(x,y,z,top); vertex(x,y,-z,top); vertex(-x,y,-z,top);
            vertex(-x,-y,-z,base); vertex(x,-y,-z,base); vertex(x,-y,z,base); vertex(-x,-y,z,base);
        }

        private static int shade(int tint, float light, float alpha) {
            return (int)(255*alpha)<<24 | Math.min(255,(int)((tint>>16&255)*light))<<16
                    | Math.min(255,(int)((tint>>8&255)*light))<<8 | Math.min(255,(int)((tint&255)*light));
        }

        private void vertex(float x, float y, float z, int color) {
            out.addVertex(pose.last(), x,y,z).setColor(color);
        }
    }
}
