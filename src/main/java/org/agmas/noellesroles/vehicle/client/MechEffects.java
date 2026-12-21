package org.agmas.noellesroles.vehicle.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.agmas.noellesroles.client.gunfx.WeaponTrailGeometry;
import org.agmas.noellesroles.client.gunfx.WeaponTrailImmediateDraw;
import org.agmas.noellesroles.vehicle.MechArsenal;
import org.agmas.noellesroles.vehicle.MechRocket;
import org.agmas.noellesroles.vehicle.MechWeapon;
import org.agmas.noellesroles.vehicle.Vehicles;

import java.util.ArrayDeque;

import static org.agmas.noellesroles.vehicle.MechWeapon.*;

/** 服务端给出发射点、真实截点和命中材质。弧光、曳光、冲击环和声音均从同一条事件本地展开。 */
public final class MechEffects {
    private static final MechWeapon[] WEAPONS = MechWeapon.values();
    private static final ArrayDeque<Trail> TRAILS = new ArrayDeque<>();
    private record Trail(MechWeapon weapon, Vec3 origin, Vec3 delta, Vec3[] curve, double born, int life) {}

    private MechEffects() {}

    public static void register() {
        EntityRendererRegistry.register(Vehicles.ROCKET, MechRocketRenderer::new);
        CustomParticleHandlers.register(MechArsenal.SHOT_FX, (level, at, ticks, p) -> {
            if (valid(p, 5)) shot(level, at, WEAPONS[(int) p[0]], new Vec3(p[1], p[2], p[3]), p[4] == 0 ? 1 : -1);
        });
        CustomParticleHandlers.register(MechArsenal.IMPACT_FX, (level, at, ticks, p) -> {
            if (valid(p, 2)) impact(level, at, WEAPONS[(int) p[0]], (int) p[1]);
        });
        CustomParticleHandlers.register(MechArsenal.CHARGE_FX, (level, at, ticks, p) -> {
            if (valid(p, 2)) charge(level, at, WEAPONS[(int) p[0]], p[1]);
        });
        CustomParticleHandlers.register(MechArsenal.BLAST_FX, (level, at, ticks, p) -> blast(level, at));
        WorldRenderEvents.AFTER_TRANSLUCENT.register(MechEffects::render);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> TRAILS.clear());
    }

    private static boolean valid(float[] p, int size) {
        return p.length >= size && p[0] >= 0 && p[0] < WEAPONS.length;
    }

    private static int color(MechWeapon weapon) {
        return switch (weapon) {
            case SABER -> 0x34ffab;
            case PULSE -> 0x28ccff;
            case CANNON -> 0xffaf37;
            case ROCKET -> 0xff5325;
            case BEAM -> 0xc35bff;
        };
    }

    private static int count(Vec3 at, int normal) {
        Minecraft mc = Minecraft.getInstance();
        double d = mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(at);
        if (d > 48 * 48) return 0;
        return switch (mc.options.particles().get()) {
            case MINIMAL -> 0;
            case DECREASED -> normal / 3;
            default -> d > 24 * 24 ? normal / 2 : normal;
        };
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume,
                pitch + (level.random.nextFloat() - .5f) * .09f, false);
    }

    private static void spark(Vec3 p, Vec3 motion, int rgb, float scale, int ticks) {
        var particle = Minecraft.getInstance().particleEngine.createParticle(ParticleTypes.END_ROD, p.x, p.y, p.z, 0, 0, 0);
        if (particle == null) return;
        particle.setColor((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f);
        particle.setParticleSpeed(motion.x, motion.y, motion.z);
        particle.setLifetime(ticks);
        particle.scale(scale);
    }

    private static Vec3 scatter(ClientLevel level, double radius) {
        var r = level.random;
        return new Vec3(r.triangle(0, radius), r.triangle(0, radius), r.triangle(0, radius));
    }

    private static void charge(ClientLevel level, Vec3 at, MechWeapon weapon, float amount) {
        boolean beam = weapon == BEAM;
        if (beam) sound(level, at, SoundEvents.BEACON_POWER_SELECT, .48f, .72f + amount * 1.27f);
        else sound(level, at, amount < .5f ? SoundEvents.PISTON_EXTEND : SoundEvents.IRON_TRAPDOOR_CLOSE,
                .55f, .78f + amount * .84f);
        int n = count(at, beam ? 13 : 4);
        for (int i = 0; i < n; i++) {
            Vec3 offset = scatter(level, 1).normalize().scale(beam ? .9 - .46 * amount : .16);
            spark(at.add(offset), offset.scale(beam ? -.21 : .26), color(weapon), .7f + amount, 5);
        }
    }

    private static void shot(ClientLevel level, Vec3 at, MechWeapon weapon, Vec3 delta, int hand) {
        switch (weapon) {
            case SABER -> {
                sound(level, at, SoundEvents.PLAYER_ATTACK_SWEEP, 1.3f, .68f);
                sound(level, at, SoundEvents.TRIDENT_RETURN, .84f, 1.63f);
                trail(level, weapon, at, delta, arc(level, at, delta.normalize(), hand), 10);
            }
            case PULSE -> {
                sound(level, at, SoundEvents.WIND_CHARGE_THROW, .82f, 1.69f);
                sound(level, at, SoundEvents.AMETHYST_BLOCK_HIT, .75f, 1.35f);
                trail(level, weapon, at, delta, null, 5);
            }
            case CANNON -> {
                sound(level, at, SoundEvents.FIREWORK_ROCKET_BLAST, .57f, 1.7f);
                sound(level, at, SoundEvents.CROSSBOW_SHOOT, .42f, 1.32f);
                trail(level, weapon, at, delta, null, 4);
            }
            case ROCKET -> {
                sound(level, at, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.48f, .75f);
                sound(level, at, SoundEvents.FIRECHARGE_USE, .93f, .62f);
            }
            case BEAM -> {
                sound(level, at, SoundEvents.WARDEN_SONIC_BOOM, 1.5f, 1.78f);
                sound(level, at, SoundEvents.AMETHYST_CLUSTER_BREAK, .88f, .76f);
                trail(level, weapon, at, delta, coil(delta), 9);
            }
        }
        int n = count(at, weapon == BEAM || weapon == ROCKET ? 12 : 5);
        Vec3 forward = delta.normalize();
        for (int i = 0; i < n; i++) {
            Vec3 spray = scatter(level, .14).add(forward.scale(weapon == ROCKET ? -.19 : .16));
            spark(at, spray, i == 0 ? 0xffffff : color(weapon), i == 0 ? 2.25f : 1.2f, 3 + i % 3);
            if (weapon == ROCKET || weapon == CANNON && i == 0) {
                level.addParticle(ParticleTypes.SMOKE, at.x, at.y, at.z, spray.x * .4, .04, spray.z * .4);
            }
        }
    }

    private static void impact(ClientLevel level, Vec3 at, MechWeapon weapon, int material) {
        if (material == 2) sound(level, at, SoundEvents.IRON_GOLEM_HURT, .75f, 1.45f);
        else if (material == 1) sound(level, at, SoundEvents.PLAYER_HURT, .66f, 1.18f);
        else sound(level, at, SoundEvents.METAL_HIT, .47f, 1.83f);
        int n = count(at, material == 0 ? 5 : weapon == BEAM ? 17 : 9);
        for (int i = 0; i < n; i++) {
            Vec3 v = scatter(level, material == 2 ? .46 : .27).add(0, .058, 0);
            spark(at.add(v.scale(.22)), v, i % 3 == 0 ? 0xffefce : color(weapon), 1.05f, 4 + i % 5);
            if (material == 2 && i % 2 == 0) level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                    at.x, at.y, at.z, v.x, v.y, v.z);
        }
    }

    private static void blast(ClientLevel level, Vec3 at) {
        sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), 2.45f, .83f);
        sound(level, at, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.36f, .79f);
        level.addParticle(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 0, 0, 0);
        Vec3[] ring = new Vec3[41];
        for (int i = 0; i < ring.length; i++) {
            double angle = Math.PI * 2 * i / (ring.length - 1);
            ring[i] = new Vec3(Math.cos(angle), .04, Math.sin(angle)).scale(MechRocket.RADIUS);
        }
        trail(level, ROCKET, at, Vec3.ZERO, ring, 8);
        int n = count(at, 26);
        for (int i = 0; i < n; i++) {
            Vec3 v = scatter(level, 1).normalize().scale(.2 + level.random.nextDouble() * .43).add(0, .15, 0);
            spark(at, v, i % 3 == 0 ? 0xffcd56 : color(ROCKET), 1.65f, 5 + i % 8);
            level.addParticle(ParticleTypes.FLAME, at.x, at.y, at.z, v.x * .58, v.y * .58, v.z * .58);
            if (i % 3 == 0) level.addParticle(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, v.x * .3, .21, v.z * .3);
        }
    }

    private static Vec3[] arc(ClientLevel level, Vec3 at, Vec3 aim, int hand) {
        Vec3 side = WeaponTrailGeometry.sideways(aim);
        Vec3[] points = new Vec3[27];
        for (int i = 0; i < points.length; i++) {
            double t = 2.0 * i / (points.length - 1) - 1;
            double angle = t * SABER_HALF_ANGLE * hand;
            Vec3 dir = aim.scale(Math.cos(angle)).add(side.scale(Math.sin(angle))).add(0, -.14 * t, 0);
            Vec3 tip = at.add(dir.normalize().scale(SABER.range));
            // 只裁剪显示用的弧光，命中完全以服务端事件为准。
            points[i] = level.clip(new ClipContext(at, tip, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, CollisionContext.empty())).getLocation().subtract(at);
        }
        return points;
    }

    private static Vec3[] coil(Vec3 delta) {
        Vec3 axis = delta.normalize(), side = WeaponTrailGeometry.sideways(axis), up = side.cross(axis);
        int steps = Mth.clamp((int) (delta.length() * 2), 8, 112);
        Vec3[] points = new Vec3[steps + 1];
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps, radius = Math.sin(Math.PI * t) * .17;
            points[i] = delta.scale(t).add(side.scale(Math.cos(i * .73) * radius)).add(up.scale(Math.sin(i * .73) * radius));
        }
        return points;
    }

    private static double time(ClientLevel level) {
        return level.getGameTime() + (double) Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }

    private static void trail(ClientLevel level, MechWeapon weapon, Vec3 at, Vec3 delta, Vec3[] curve, int life) {
        if (TRAILS.size() == 96) TRAILS.removeFirst();
        TRAILS.addLast(new Trail(weapon, at, delta, curve, time(level), life));
    }

    private static void render(WorldRenderContext context) {
        if (TRAILS.isEmpty() || context.matrixStack() == null) return;
        double now = time(context.world());
        TRAILS.removeIf(t -> now < t.born - 1 || now >= t.born + t.life);
        if (TRAILS.isEmpty()) return;
        Vec3 camera = context.camera().getPosition();
        PoseStack.Pose pose = context.matrixStack().last();
        // 全部轨迹共享两次带深度测试的绘制：彩色辉光和高亮内芯。
        WeaponTrailImmediateDraw.drawLines(6.8f, out -> draw(out, pose, camera, now, true));
        WeaponTrailImmediateDraw.drawLines(1.85f, out -> draw(out, pose, camera, now, false));
    }

    private static void draw(VertexConsumer out, PoseStack.Pose pose, Vec3 camera, double now, boolean glow) {
        for (Trail t : TRAILS) {
            Vec3 start = t.origin.subtract(camera);
            float age = (float) Math.max(0, (now - t.born) / t.life);
            float fade = (1 - age) * (glow ? .5f : 1);
            int rgb = color(t.weapon);
            int core = glow ? rgb : rgb | 0xbfbfbf;
            if (t.weapon == PULSE || t.weapon == CANNON) {
                double head = 1 - Math.pow(Math.max(0, .91 - age * 2.2), 2);
                double tail = Math.max(0, head - (t.weapon == PULSE ? .43 : .26) * (1 - age));
                line(out, pose, start.add(t.delta.scale(tail)), start.add(t.delta.scale(head)), core, 0, fade);
                continue;
            }
            if (t.weapon == BEAM) line(out, pose, start, start.add(t.delta), core, fade, fade);
            double scale = t.weapon == ROCKET ? 1 - .92 * Math.pow(1 - age, 3) : 1;
            for (int i = 1; i < t.curve.length; i++) {
                double step = (double) i / (t.curve.length - 1);
                if (t.weapon == SABER && (step > age * 1.95 - .32 || step < age * 2.3 - 1.3)) continue;
                Vec3 a = t.curve[i - 1].scale(scale), b = t.curve[i].scale(scale);
                float alpha = t.weapon == BEAM ? fade * .63f : fade;
                line(out, pose, start.add(a), start.add(b), t.weapon == BEAM ? rgb : core, alpha, alpha);
                if (t.weapon == SABER && glow) {
                    line(out, pose, start.add(a.scale(.87)), start.add(b.scale(.87)), rgb, fade * .65f, fade * .65f);
                    line(out, pose, start.add(b.scale(.4)), start.add(b), rgb, 0, fade * .43f);
                }
            }
        }
    }

    private static void line(VertexConsumer out, PoseStack.Pose pose, Vec3 a, Vec3 b, int rgb, float start, float end) {
        Vec3 normal = b.subtract(a).normalize();
        if (normal.lengthSqr() < .5) return;
        out.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(rgb | (int) (start * 255) << 24)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
        out.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setColor(rgb | (int) (end * 255) << 24)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
    }
}
