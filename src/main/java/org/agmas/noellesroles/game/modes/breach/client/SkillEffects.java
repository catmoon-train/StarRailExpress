package org.agmas.noellesroles.game.modes.breach.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.breach.BreachDevices;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Phase;
import org.agmas.noellesroles.game.modes.breach.SkillStock;
import org.agmas.noellesroles.game.modes.breach.SkillStock.Skill;

import java.util.ArrayList;
import java.util.List;

/** 技能投影使用正常深度测试，不穿墙标记命中者。角色色表示来源，断续红线表示敌方边界。 */
public final class SkillEffects {
    private static final Skill[] SKILLS = Skill.values();
    private static final int[] COLORS = new int[SKILLS.length];
    private static final List<Cue> ACTIVE = new ArrayList<>();
    private static CompoundTag snapshot;
    private static List<BreachDevices.View> devices = List.of();
    private static final int FRIEND = 0xff7affde, ENEMY = 0xffff5a56;
    private static final float TAU = (float)(2*Math.PI);

    private record Cue(Skill skill, Vec3 at, int team, float yaw, boolean warning, int round, long start, int life) {}

    private SkillEffects() {}

    static int color(Skill skill) { return COLORS[skill.ordinal()]; }

    static void clear() {
        ACTIVE.clear();
        snapshot = null;
        devices = List.of();
    }

    private static boolean live() {
        return BreachClient.active() && (BreachClient.phase() == Phase.LIVE || BreachClient.phase() == Phase.ARMED);
    }

    public static void register() {
        for (Agent agent : Agent.values()) for (Skill s : agent.skills) COLORS[s.ordinal()] = agent.color;
        CustomParticleHandlers.register(SkillStock.FX_ID, (level, at, life, params) -> {
            if (!live() || params.length != 4 || life < 1 || life > 32) return;
            int index = (int)params[0], team = (int)params[1];
            if (index < 0 || index >= SKILLS.length || !Float.isFinite(params[2])) return;
            Skill s = SKILLS[index];
            boolean warning = params[3] != 0;
            // 覆盖丝阵续期及同一点的预警，消磁按区域消除尚未结束的敌方投影。
            ACTIVE.removeIf(c -> (c.warning && c.team == team && c.skill == s && c.at.equals(at))
                    || (s == Skill.RESET && c.team != team && (c.warning || c.skill == Skill.PULL)
                    && at.distanceToSqr(c.at) <= s.radius()*s.radius()));
            if (ACTIVE.size() >= 48) ACTIVE.removeFirst();
            ACTIVE.add(new Cue(s, at, team, params[2], warning, BreachClient.state.getInt("round"), level.getGameTime(), life));
            if (warning && s != Skill.TRAP) {
                float pitch = switch (s) {
                    case ECLIPSE -> 1.9f;
                    case SONAR -> 1.4f;
                    case SILENCE -> .65f;
                    default -> 1;
                };
                level.playLocalSound(at.x, at.y, at.z, SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, .55f, pitch, false);
            }
        });
    }

    static void render(WorldRenderContext ctx, RenderType material) {
        var mc = Minecraft.getInstance();
        if (!live() || mc.level == null || mc.player == null) {
            clear();
            return;
        }
        int round = BreachClient.state.getInt("round");
        long now = mc.level.getGameTime();
        ACTIVE.removeIf(c -> c.round != round || now < c.start || now - c.start >= c.life);
        // 一次同步只解码一次，绘制帧只读快照，不在本地模拟装置存亡。
        if (snapshot != BreachClient.state) {
            snapshot = BreachClient.state;
            devices = BreachDevices.read(snapshot);
        }
        var pose = ctx.matrixStack();
        if (ACTIVE.isEmpty() && devices.isEmpty() || pose == null || ctx.consumers() == null) return;
        var out = ctx.consumers().getBuffer(material);
        var eye = ctx.camera().getPosition();
        int team = BreachClient.lineup.getCompound(mc.player.getStringUUID()).getInt("team");
        float partial = ctx.tickCounter().getGameTimeDeltaPartialTick(false);
        for (var cue : ACTIVE) {
            if (eye.distanceToSqr(cue.at) > 48*48) continue;
            pose.pushPose();
            pose.translate(cue.at.x-eye.x, cue.at.y-eye.y+.045, cue.at.z-eye.z);
            if (cue.yaw != 0) pose.mulPose(Axis.YP.rotationDegrees(-cue.yaw));
            float t = Math.min(1, (now - cue.start + partial) / cue.life);
            new Glyph(out, pose.last()).draw(cue, team == cue.team, t);
            if (cue.skill == Skill.PULL || cue.warning && (cue.skill == Skill.SONAR
                    || cue.skill == Skill.FREEZE || cue.skill == Skill.SILENCE)) {
                TacticalGear.field(pose, out, cue.skill, now % 3600 + partial, t);
            }
            pose.popPose();
        }
        for (var device : devices) {
            double distance = device.a().distanceToSqr(eye);
            if (distance > 52*52 || device.life() <= 0) continue;
            pose.pushPose();
            pose.translate(device.a().x-eye.x, device.a().y-eye.y, device.a().z-eye.z);
            Glyph glyph = new Glyph(out, pose.last());
            float dx = (float)(device.b().x-device.a().x), dz = (float)(device.b().z-device.a().z);
            boolean ally = device.team() == team;
            int edge = ally ? FRIEND : ENEMY;
            float pulse = (device.life() % 20) / 20f;
            TacticalGear.deployed(pose, out, device, dx, dz, edge, now % 3600 + partial, distance < 24*24);
            switch (device.kind()) {
                case TETHER -> {
                    int ink = ally ? 0xff65ffdc : 0xffff648d;
                    glyph.stroke(0, 0, dx, dz, .025f, .065f, ink);
                    glyph.stroke(0, 0, dx, dz, .05f, .018f, edge);
                    glyph.crown(.16f, .26f, 4, ink, 0);
                }
                case SENSOR -> {
                    int ink = ally ? 0xff79adff : 0xffffce72;
                    glyph.ring(1.25f, .04f, .037f, ink, 0, 0);
                    glyph.ring(.7f + pulse * .7f, .06f, .023f, ink, 0, 0);
                    glyph.cross(.3f, .07f, ink, true);
                    glyph.crown(.22f, .48f, 4, edge, 0);
                }
                case BARRIER, WARD -> {
                    int ink = device.kind() == BreachDevices.Kind.WARD ? 0xff65ffdc : 0xffff85b6;
                    float height = (float)device.height();
                    glyph.wallFrame(dx, dz, height, ink, edge);
                    if (device.kind() == BreachDevices.Kind.WARD) {
                        glyph.cross(.55f, .07f, ink, false);
                        glyph.ring(1.2f + pulse * .4f, .05f, .035f, ink, 0, 0);
                    }
                }
                case HEAL -> {
                    int ink = ally ? 0xff65ffdc : 0xffff8c78;
                    glyph.ring(1.1f + pulse * .45f, .05f, .04f, ink, 0, 0);
                    glyph.ring(2.1f, .03f, .025f, ink, 3, 0);
                    glyph.cross(.52f, .1f, ink, false);
                }
            }
            pose.popPose();
        }
    }

    private record Glyph(VertexConsumer out, PoseStack.Pose pose) {
        void draw(Cue cue, boolean ally, float t) {
            Skill s = cue.skill;
            int ink = COLORS[s.ordinal()], edge = ally ? FRIEND : ENEMY;
            float r = s.radius() + (s == Skill.FREEZE && ally ? 1 : 0);
            float w = .022f + .055f*(1-t), spread = r*(1-(1-t)*(1-t));
            if (r > 0) ring(r, .01f, .045f, edge, ally ? 0 : 2, 0);
            if (cue.warning && s != Skill.TRAP) {
                // 收圈倒计时，不因预警进度改变实际边界。
                ring(r*(1-t), .07f, .085f, ink, 0, 0);
                crown(.34f, .75f*(1-t), 4, edge, t*TAU);
                if (s == Skill.ECLIPSE) ring(.4f, 0, .09f, ink, 3, t*TAU);
                if (s == Skill.SILENCE) cross(.48f, .11f, ink, true);
                if (s == Skill.SONAR) ring(.65f, t, .04f, ink, 0, 0);
                if (s == Skill.FREEZE) spokes(6, .2f, 1, 0, 0, ink);
                return;
            }
            switch (s) {
                case DASH, SLIDE, SPRINT -> {
                    float reach = s == Skill.DASH ? 3.5f : s == Skill.SLIDE ? 2.3f : 1.5f;
                    float y = s == Skill.DASH ? .4f : .04f;
                    for (int i = -1; i <= 1; i += 2) {
                        if (s != Skill.SPRINT) stroke(i*.27f, t*reach, i*.27f, reach, y, w, ink);
                        if (s != Skill.SLIDE) for (int j = 0; j < 3; j++) {
                            float z = .3f + j*.45f + t*reach*.6f;
                            stroke(i*.32f, z, 0, z+.25f, y+.02f, w, j == 1 ? edge : ink);
                        }
                    }
                }
                case UPDRAFT -> {
                    ring(.72f-.35f*t, 2*t, w, ink, 0, 0);
                    crown(.44f, 1.8f*t, 6, edge, t*TAU);
                }
                case TAILWIND -> spokes(10, spread*.55f, spread, .2f, .18f, ink);
                case SCAN -> {
                    ring(spread, .18f, .085f, ink, 0, 0);
                    ring(spread*.55f, .22f, w, ink, 2, 0);
                }
                case SONAR -> {
                    ring(spread, .04f, w, ink, 0, 0);
                    for (int i = 0; i < 3; i++) ring(.5f+t, t+i*.24f, w, ink, 0, 0);
                }
                case JAM -> {
                    ring(r-spread, .1f, w, ink, 2, t);
                    spokes(8, 1.2f, .35f, t, -.3f, ink);
                }
                case FREEZE -> {
                    spokes(6, .15f, spread, 0, 0, ink);
                    crown(spread, .7f*(1-t), 6, ink, 0);
                }
                case SHELL -> crown(.53f, 1.15f*t, 8, ink, t*.5f);
                case CHILL -> {
                    ring(spread, .19f, w, ink, 3, t);
                    crown(spread, .45f, 12, ink, t);
                }
                case HEAL -> {
                    cross(.65f, .22f, ink, false);
                    ring(spread, .05f, w, ink, 0, 0);
                }
                case SEED -> {
                    cross(.38f, .13f, ink, false);
                    crown(.32f+t*.45f, t, 5, ink, t);
                }
                case CLEANSE -> {
                    ring(r*.6f, t, w, ink, 3, -t);
                    ring(r*.3f, t*.6f, w, ink, 3, t);
                }
                case ARC -> {
                    spokes(9, .12f, r*.48f, t, .32f, ink);
                    spokes(9, r*.48f, r, t+.32f, -.32f, ink);
                }
                case FADE -> {
                    ring(.92f*(1-t), t, w, ink, 2, t*TAU);
                    ring(.61f*(1-t), .25f+t, w, edge, 3, -t*TAU);
                }
                case ECLIPSE -> ring(spread, 0, w, ink, 3, t);
                case PLATE -> crown(spread, .4f, 8, ink, 0);
                case FORTIFY -> {
                    crown(.58f, .9f, 4, ink, 0);
                    ring(.58f, .9f*t, .09f, ink, 0, 0);
                }
                case REPEL -> spokes(12, spread*.75f, spread, 0, 0, ink);
                case SILENCE -> {
                    cross(spread*.68f, w, ink, true);
                    ring(spread, .16f, w, ink, 3, t);
                }
                case PING -> spokes(4, .2f, spread, 0, 0, ink);
                case RESET -> {
                    ring(r-spread, .28f, .1f, ink, 3, -t*TAU);
                    cross(.85f, w, edge, true);
                }
                case TRAP, SNARE, THREAD -> {
                    float size = s == Skill.THREAD ? spread : cue.warning ? .58f : r-spread;
                    spokes(6, size, size, s == Skill.SNARE ? t*TAU : 0, TAU/3, ink);
                    if (s == Skill.TRAP) crown(.18f, .12f, 4, edge, t*TAU);
                    if (s == Skill.THREAD) ring(size, t*.8f, w, ink, 2, t);
                }
                case PULL -> {
                    float inward = 1 - (t*4 % 1);
                    ring(r*inward, .1f, .065f, ink, 3, t*TAU);
                    spokes(6, r*inward, .3f, t*TAU, .54f, ink);
                }
                case ORBIT -> spokes(10, r*.82f, r*.82f, t*TAU, .4f, ink);
                case DOME, CURTAIN -> { } // 实体烟幕由 SmokeRenderer 按比赛快照绘制。
            }
        }

        void cross(float radius, float width, int color, boolean diagonal) {
            float d = diagonal ? radius : 0;
            stroke(-radius, -d, radius, d, .05f, width, color);
            stroke(d, -radius, -d, radius, .05f, width, color);
        }

        void spokes(int count, float start, float end, float turn, float bend, int color) {
            for (int i = 0; i < count; i++) {
                float a = turn + TAU*i/count;
                stroke(start*cos(a), start*sin(a), end*cos(a+bend), end*sin(a+bend), .06f, .045f, color);
            }
        }

        void crown(float r, float height, int count, int color, float turn) {
            for (int i = 0; i < count; i++) {
                float a = turn + TAU*i/count;
                float x = cos(a)*r, z = sin(a)*r, dx = sin(a)*.06f, dz = -cos(a)*.06f;
                vertex(x-dx, 0, z-dz, color);
                vertex(x+dx, 0, z+dz, color);
                vertex(x+dx*.3f, height, z+dz*.3f, color);
                vertex(x-dx*.3f, height, z-dz*.3f, color);
            }
        }

        void ring(float r, float y, float width, int color, int dash, float turn) {
            int count = r > 8 ? 64 : r > 2 ? 40 : 20;
            for (int i = 0; i < count; i++) {
                if (dash != 0 && i % dash == 0) continue;
                float a = turn + TAU*i/count, b = turn + TAU*(i+1)/count;
                stroke(r*cos(a), r*sin(a), r*cos(b), r*sin(b), y, width, color);
            }
        }

        void stroke(float x, float z, float x2, float z2, float y, float width, int color) {
            float dx = x2-x, dz = z2-z;
            float len = (float)Math.sqrt(dx*dx + dz*dz);
            if (len < .001f) return;
            float u = dz*width/(2*len), v = -dx*width/(2*len);
            vertex(x-u, y, z-v, color);
            vertex(x+u, y, z+v, color);
            vertex(x2+u, y, z2+v, color);
            vertex(x2-u, y, z2-v, color);
        }
        void wallFrame(float dx, float dz, float height, int ink, int edge) {
            stroke(0, 0, dx, dz, height, .06f, edge);
            stroke(0, 0, dx, dz, .05f, .045f, ink);
            float midH = height * .5f;
            stroke(0, 0, dx, dz, midH, .028f, ink);
            float len = (float)Math.sqrt(dx*dx + dz*dz);
            int cols = Math.max(2, (int)Math.ceil(len / .7f));
            for (int i = 1; i < cols; i++) post(dx * i / cols, dz * i / cols, height, ink);
        }
        void post(float x, float z, float height, int color) {
            vertex(x - .028f, 0, z, color);
            vertex(x + .028f, 0, z, color);
            vertex(x + .028f, height, z, color);
            vertex(x - .028f, height, z, color);
        }
        void vertex(float x, float y, float z, int color) {
            out.addVertex(pose, x, y, z).setColor(color).setUv(.5f, .5f)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
        }
        private static float cos(float a) { return net.minecraft.util.Mth.cos(a); }
        private static float sin(float a) { return net.minecraft.util.Mth.sin(a); }
    }
}
