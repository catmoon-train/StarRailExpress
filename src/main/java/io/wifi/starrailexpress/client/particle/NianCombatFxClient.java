package io.wifi.starrailexpress.client.particle;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.cinematic.CinematicFeelClient;
import io.wifi.starrailexpress.client.gui.CrosshairRenderer;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import io.wifi.starrailexpress.client.particle.NianEffects.Kind;
import io.wifi.starrailexpress.event.client.ClientGameplayEvents;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianCombatFx;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianCombatFx.Impact;
import io.wifi.starrailexpress.game.modes.funny.nianshou.SRENianShouGameMode;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 世界特效允许旁观；第一人称表现只响应当前对局本人收到的私包。 */
public final class NianCombatFxClient {
    private static final List<Effect> ACTIVE = new ArrayList<>();
    private static final List<Bloom> BLOOMS = new ArrayList<>();
    private static final Map<Integer, Long> BASHES = new HashMap<>();
    private static final Map<Integer, Long> LIGHT_HITS = new HashMap<>();
    private static final NianImpactState LOCAL = new NianImpactState();
    private static ClientLevel world;
    private static long roundStart;
    private static Player viewer;
    private static SRERole viewerRole;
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
        CustomParticleHandlers.register(NianCombatFx.id("fired"), (level, at, ticks, p) -> {
            Minecraft client = Minecraft.getInstance();
            if (p.length == 1 && receive(client, level, p[0], Impact.SHOT, false)
                    && client.player.getMainHandItem().is(TMMItems.NIAN_FIREWORK_GUN)
                    && firstPerson(client) && CinematicFeelClient.isCameraMotionAllowed()) LOCAL.fired(Util.getMillis());
        });
        CustomParticleHandlers.register(NianCombatFx.id("hit"), (level, at, ticks, p) -> contact(level, at, p, false));
        CustomParticleHandlers.register(NianCombatFx.id("hurt"), (level, at, ticks, p) -> contact(level, at, p, true));
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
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
            if (viewer == null || viewer != player) return fov;
            Minecraft client = Minecraft.getInstance();
            if (!current(client) || !canPunch(client)) return fov;
            return fov + LOCAL.fov(Util.getMillis()) * client.options.fovEffectScale().get();
        });
    }

    private static void bind(ClientLevel level) {
        long start = level == null ? 0 : SREGameTimeComponent.KEY.get(level).getStartWorldTick();
        if (world == level && roundStart == start) return;
        world = level;
        roundStart = start;
        ACTIVE.clear();
        BLOOMS.clear();
        BASHES.clear();
        LIGHT_HITS.clear();
        clearLocal();
    }

    private static void clearLocal() {
        viewer = null;
        viewerRole = null;
        LOCAL.clear();
    }

    public static int recoilAge(Player player) {
        if (viewer == null || viewer != player) return -1;
        int age = LOCAL.recoilAge(Util.getMillis());
        return age >= 0 && current(Minecraft.getInstance()) && CinematicFeelClient.isCameraMotionAllowed() ? age : -1;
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
        var game = SREGameWorldComponent.KEY.get(world);
        var clock = SREGameTimeComponent.KEY.get(world);
        if (!(game.getGameMode() instanceof SRENianShouGameMode) || clock.getStartWorldTick() != roundStart) {
            bind(null);
            return;
        }
        if (viewer != null) {
            LOCAL.tick(Util.getMillis());
            if (!client.player.getMainHandItem().is(TMMItems.NIAN_FIREWORK_GUN)) LOCAL.cancelRecoil();
            if (LOCAL.empty() || !current(client)) clearLocal();
        }
        boolean playing = game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE;
        if (!playing) {
            ACTIVE.clear();
            BASHES.clear();
            LIGHT_HITS.clear();
        } else if (!BASHES.isEmpty() || !LIGHT_HITS.isEmpty()) {
            long now = clock.getTicksFromGameStart();
            BASHES.values().removeIf(t -> now < t || now - t >= 6);
            LIGHT_HITS.values().removeIf(t -> now < t || now - t >= 10);
        }
        // 允许最后一发烟花在进入结算时播放完；同帧命中不同年兽不可互相覆盖。
        if (!client.isPaused() && (!playing || !clock.isTimeFrozen())) {
            ACTIVE.removeIf(Effect::tick);
            BLOOMS.removeIf(Bloom::tick);
        }
        if (ACTIVE.isEmpty() && BLOOMS.isEmpty() && BASHES.isEmpty() && LIGHT_HITS.isEmpty() && viewer == null) bind(null);
    }

    private static SRERole localRole(Minecraft client, ClientLevel level) {
        var player = client.player;
        if (level != client.level || player == null || player.level() != level || client.getCameraEntity() != player
                || !player.isAlive() || player.isSpectator() || player.isCreative() || !GameUtils.isPlayerAliveAndSurvival(player))
            return null;
        var game = SREGameWorldComponent.KEY.get(level);
        if (!(game.getGameMode() instanceof SRENianShouGameMode)
                || game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) return null;
        var role = game.getRole(player);
        return role == SpecialGameModeRoles.NIAN_BEAST || role == SpecialGameModeRoles.NIAN_HUNTER ? role : null;
    }

    private static boolean receive(Minecraft client, ClientLevel level, float id, Impact impact, boolean incoming) {
        var role = localRole(client, level);
        if (role == null || id != client.player.getId() || !impact.accepts(role == SpecialGameModeRoles.NIAN_BEAST, incoming))
            return false;
        bind(level);
        if (viewer != client.player || viewerRole != role) LOCAL.clear();
        viewer = client.player;
        viewerRole = role;
        return true;
    }

    private static boolean firstPerson(Minecraft client) {
        return client.options.getCameraType().isFirstPerson() && client.screen == null
                && !CinematicFeelClient.isSuppressedByDirector();
    }

    private static boolean current(Minecraft client) {
        return viewer != null && viewer == client.player && viewerRole == localRole(client, world)
                && roundStart == SREGameTimeComponent.KEY.get(world).getStartWorldTick() && firstPerson(client);
    }

    private static boolean canPunch(Minecraft client) {
        return client.options.fovEffectScale().get() > 0 && CinematicFeelClient.isCameraMotionAllowed();
    }

    private static void contact(ClientLevel level, Vec3 at, float[] params, boolean incoming) {
        if (params.length != 2 || !Double.isFinite(at.lengthSqr())) return;
        if (incoming && (at.y != 0 || Math.abs(at.lengthSqr() - 1) > .001)) return;
        var impact = Impact.decode(params[1]);
        Minecraft client = Minecraft.getInstance();
        if (impact == null || !receive(client, level, params[0], impact, incoming)) return;
        if (!incoming) {
            CrosshairRenderer.triggerHitmarker(false);
            if (client.options.particles().get() != ParticleStatus.MINIMAL) NianEffects.impact(level, at);
        }
        Vec3 direction = incoming ? at : at.subtract(viewer.position()).multiply(1, 0, 1).normalize();
        if (firstPerson(client)) {
            float angle = NianImpactState.angle(direction, viewer.getYRot());
            if (!LOCAL.contact(impact, incoming, angle, Util.getMillis(), canPunch(client))) return;
        } else if (incoming) return;
        // 弹着爆响、空挥风声和原版受伤声都已有各自的来源，这里每次只选一个私有重音。
        Vec3 ear = viewer.getEyePosition().add(direction.scale(1.5));
        switch (impact) {
            case CLAW -> level.playLocalSound(ear.x, ear.y, ear.z,
                    incoming ? SoundEvents.TRIDENT_HIT : SoundEvents.PLAYER_ATTACK_CRIT,
                    SoundSource.PLAYERS, incoming ? .55f : .68f, incoming ? .74f : .86f, false);
            case SHOT -> level.playLocalSound(ear.x, ear.y, ear.z,
                    incoming ? SoundEvents.FIREWORK_ROCKET_TWINKLE : SoundEvents.ARROW_HIT_PLAYER,
                    SoundSource.PLAYERS, incoming ? .3f : .46f, incoming ? 1.55f : 1.32f, false);
            case GENERIC -> level.playLocalSound(viewer.getX(), viewer.getY(), viewer.getZ(),
                    SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, .7f, .8f, false);
        }
    }

    private static void render(GuiGraphics graphics) {
        if (LOCAL.marks.isEmpty()) return;
        Minecraft client = Minecraft.getInstance();
        if (client.options.hideGui || !current(client) || OpeningPresentationCoordinator.shouldSuppressGameplayHud()
                || !ClientGameplayEvents.ALLOW_AUXILIARY_HUD.invoker().allow(client.player)) return;
        long now = Util.getMillis();
        for (var mark : LOCAL.marks) {
            if (!mark.incoming() && (!SREClientConfig.instance().crosshairConfig().showHitmarker
                    || !ClientGameplayEvents.ALLOW_CROSSHAIR_RENDER.invoker().allow(client.player))) continue;
            NianImpact.draw(graphics, graphics.guiWidth(), graphics.guiHeight(), mark.impact(), mark.incoming(),
                    mark.angle(), mark.progress(now));
        }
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
