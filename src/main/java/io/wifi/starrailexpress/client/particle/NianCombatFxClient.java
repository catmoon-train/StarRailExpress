package io.wifi.starrailexpress.client.particle;

import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.cinematic.CinematicFeelClient;
import io.wifi.starrailexpress.client.cinematic.CinematicSprings;
import io.wifi.starrailexpress.client.gui.CrosshairRenderer;
import io.wifi.starrailexpress.client.particle.NianEffects.Kind;
import io.wifi.starrailexpress.event.client.ClientGameplayEvents;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianCombatFx;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;

/** 只负责分发、生命周期和攻击者私有反馈；旁观者也能看见世界特效。 */
public final class NianCombatFxClient {
    private static final List<Effect> ACTIVE = new ArrayList<>();
    private static final List<Bloom> BLOOMS = new ArrayList<>();
    private static final Map<Integer, Long> BASHES = new HashMap<>();
    private static final Map<Integer, Long> LIGHT_HITS = new HashMap<>();
    private static final long PUNCH_MS = 165;
    private static ClientLevel world;
    private static long punchStart;
    private static boolean registered;

    private NianCombatFxClient() {}

    public static void register() {
        if (registered) return;
        registered = true;
        for (Kind kind : Kind.values()) {
            CustomParticleHandlers.register(NianCombatFx.id(kind.name().toLowerCase(Locale.ROOT)), (level, at, ticks, p) -> {
                if (p.length < 3 || (kind == Kind.CHARGE && p.length < 4)) return;
                bind(level);
                int owner = (int) p[2];
                ACTIVE.removeIf(fx -> fx.owner == owner && (fx.charging() || fx.kind == kind));
                ACTIVE.add(new Effect(kind, at, ticks, p));
            });
        }
        CustomParticleHandlers.register(NianCombatFx.id("stop"), (level, at, ticks, p) -> {
            if (world == level && p.length > 0) ACTIVE.removeIf(fx -> fx.owner == (int) p[0] && fx.charging());
        });
        // 枪托和受击不是技能阶段，不能经过上面会停止蓄力/突进的动作分发器。
        CustomParticleHandlers.register(NianCombatFx.id("bash"), (level, at, ticks, p) -> {
            if (p.length != 1) return;
            bind(level);
            BASHES.put((int) p[0], SREGameTimeComponent.KEY.get(level).getTicksFromGameStart());
        });
        CustomParticleHandlers.register(NianCombatFx.id("reaction"), (level, at, ticks, p) -> {
            if (p.length != 2) return;
            bind(level);
            if (p[1] < 1) LIGHT_HITS.put((int) p[0], SREGameTimeComponent.KEY.get(level).getTicksFromGameStart());
            else LIGHT_HITS.remove((int) p[0]);
        });
        CustomParticleHandlers.register(NianCombatFx.id("firework"), (level, at, ticks, p) -> {
            bind(level);
            if (BLOOMS.size() >= 12) BLOOMS.removeFirst();
            BLOOMS.add(new Bloom(at));
        });
        CustomParticleHandlers.register(NianCombatFx.id("hit"), (level, at, ticks, p) -> hit(level, at));
        ClientTickEvents.END_CLIENT_TICK.register(NianCombatFxClient::tick);
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> {
            if (world != context.world() || ACTIVE.isEmpty()) return;
            float partial = SREGameTimeComponent.KEY.get(world).isTimeFrozen() ? 0
                    : context.tickCounter().getGameTimeDeltaPartialTick(false);
            for (var fx : ACTIVE) {
                NianTrails.draw(context, fx.kind, fx.origin, fx.heading, fx.value,
                        Math.max(0, fx.age - 1) + partial);
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> bind(null));
        ClientGameplayEvents.WORLD_FOV.register((player, fov, partial) -> {
            if (punchStart == 0) return fov;
            Minecraft client = Minecraft.getInstance();
            if (client.level != world || client.player != player || !canPunch(client)) return fov;
            return fov + CinematicSprings.fovPunch(Util.getMillis() - punchStart, PUNCH_MS, -1.6f)
                    * client.options.fovEffectScale().get();
        });
    }

    private static void bind(ClientLevel level) {
        if (world == level) return;
        world = level;
        ACTIVE.clear();
        BLOOMS.clear();
        BASHES.clear();
        LIGHT_HITS.clear();
        punchStart = 0;
    }

    public static float bashAge(Player player, float partialTick) {
        if (world == null || player.level() != world || BASHES.isEmpty()) return -1;
        Long start = BASHES.get(player.getId());
        if (start == null) return -1;
        var time = SREGameTimeComponent.KEY.get(world);
        long age = time.getTicksFromGameStart() - start;
        return age < 0 || age >= 6 ? -1 : age + (time.isTimeFrozen() ? 0 : partialTick);
    }

    public static float hurtStrength(Player player) {
        return world == player.level() && LIGHT_HITS.containsKey(player.getId()) ? .35f : 1f;
    }

    private static final class Bloom {
        final Vec3 at;
        int age;
        Bloom(Vec3 at) { this.at = at; }

        boolean tick() {
            NianEffects.firework(world, at, age++);
            return age >= NianEffects.BLOOM_TICKS;
        }
    }

    private static void tick(Minecraft client) {
        if (world == null) return;
        if (world != client.level || client.player == null) {
            bind(null);
            return;
        }
        boolean playing = SREGameWorldComponent.KEY.get(world).getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE;
        if (!playing) {
            ACTIVE.clear();
            BASHES.clear();
            LIGHT_HITS.clear();
        } else if (!BASHES.isEmpty() || !LIGHT_HITS.isEmpty()) {
            long now = SREGameTimeComponent.KEY.get(world).getTicksFromGameStart();
            BASHES.values().removeIf(t -> now < t || now - t >= 6);
            LIGHT_HITS.values().removeIf(t -> now < t || now - t >= 10);
        }
        if (punchStart != 0 && Util.getMillis() - punchStart >= PUNCH_MS) punchStart = 0;
        // 允许最后一发烟花在进入结算时播放完；同帧命中不同年兽不可互相覆盖。
        if (!client.isPaused() && (!playing || !SREGameTimeComponent.KEY.get(world).isTimeFrozen())) {
            ACTIVE.removeIf(Effect::tick);
            BLOOMS.removeIf(Bloom::tick);
        }
        if (ACTIVE.isEmpty() && BLOOMS.isEmpty() && BASHES.isEmpty() && LIGHT_HITS.isEmpty() && punchStart == 0) world = null;
    }

    private static boolean controlling(Minecraft client) {
        var player = client.player;
        return player != null && player.isAlive() && !player.isSpectator() && !player.isCreative()
                && client.getCameraEntity() == player;
    }

    private static boolean canPunch(Minecraft client) {
        return controlling(client) && client.options.getCameraType().isFirstPerson()
                && client.options.fovEffectScale().get() > 0 && CinematicFeelClient.isCameraMotionAllowed();
    }

    private static void hit(ClientLevel level, Vec3 contact) {
        Minecraft client = Minecraft.getInstance();
        if (client.level != level || !controlling(client)) return;
        bind(level);
        CrosshairRenderer.triggerHitmarker(false);
        NianEffects.impact(level, contact);
        var player = client.player;
        level.playLocalSound(player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_STRONG,
                SoundSource.PLAYERS, .7f, .8f, false);
        if (canPunch(client)) punchStart = Util.getMillis();
    }

    private static final class Effect {
        final Kind kind;
        final Vec3 heading;
        final int duration, owner, value;
        Vec3 origin;
        int age;

        boolean charging() { return kind == Kind.CHARGE || kind == Kind.DASH; }

        Effect(Kind kind, Vec3 origin, int ticks, float[] params) {
            this.kind = kind;
            this.origin = origin;
            heading = new Vec3(params[0], 0, params[1]);
            owner = (int) params[2];
            value = params.length > 3 ? (int) params[3] : 0;
            duration = kind == Kind.DASH ? Math.clamp(ticks, 1, 8) : kind.ticks;
            if (kind == Kind.CHARGE) age = Math.clamp(kind.ticks - ticks, 0, kind.ticks);
        }

        boolean tick() {
            // 末帧的主轮廓需要保留到下一刻，避免冲击波在到达边缘前消失。
            if (age >= duration) return true;
            // 冲撞的第三个参数为实体编号；只跟随已同步的位移，绝不在客户端预演穿墙。
            if (kind == Kind.DASH && age > 0) {
                var beast = world.getEntity(owner);
                if (beast == null || !beast.isAlive() || beast.isSpectator()) return true;
                if (beast.position().subtract(origin).dot(heading) <= .01) return ++age >= duration;
                origin = beast.position();
            }
            NianEffects.draw(world, kind, origin, heading, value, kind == Kind.DASH ? 0 : age);
            age++;
            return false;
        }
    }
}
