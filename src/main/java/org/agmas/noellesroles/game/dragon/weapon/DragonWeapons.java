package org.agmas.noellesroles.game.dragon.weapon;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.dragon.DragonData;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** 少年和恶龙共用的服务端命中结算。燃烧与流血只扣虚拟血。 */
public final class DragonWeapons {
    private static final ResourceLocation SPEAR = Noellesroles.id("dragon_spear");
    private static final ResourceLocation FIREBALL = Noellesroles.id("dragon_fireball");
    private static final int BURN_TICKS = 15 * 20;
    private static final ResourceLocation CLAW = Noellesroles.id("dragon_claw");
    private static final int BLEED_TICKS = 20 * 20;
    /** 石矛冷却：命中目标 20 秒，未命中 5 秒；疯魔期间固定 5 秒。 */
    public static final int SPEAR_HIT_COOLDOWN_TICKS = 20 * 20;
    public static final int SPEAR_MISS_COOLDOWN_TICKS = 5 * 20;
    public static final int SPEAR_PSYCHO_COOLDOWN_TICKS = 5 * 20;
    private static final Map<ServerLevel, Map<Wound, Source>> WOUNDS = new HashMap<>();

    private record Wound(ServerPlayer target, Holder<MobEffect> effect) {}
    private record Source(ServerPlayer owner, long start, int duration, ResourceLocation reason) {}

    private DragonWeapons() {}

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(DragonWeapons::tickWounds);
        OnGameEnd.EVENT.register((level, game) -> clear(level));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> server.getAllLevels().forEach(DragonWeapons::clear));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> removeWounds(handler.player));
        OnPlayerDeath.EVENT.register((player, reason) -> {
            if (player instanceof ServerPlayer sp) removeWounds(sp);
        });
    }

    private static void removeWounds(ServerPlayer player) {
        var wounds = WOUNDS.get(player.serverLevel());
        if (wounds == null) return;
        wounds.entrySet().removeIf(entry -> {
            Wound wound = entry.getKey();
            if (wound.target() != player && entry.getValue().owner() != player) return false;
            wound.target().removeEffect(wound.effect());
            return true;
        });
    }

    private static void clear(ServerLevel level) {
        var wounds = WOUNDS.remove(level);
        if (wounds != null) wounds.keySet().forEach(wound -> wound.target().removeEffect(wound.effect()));
        var shots = new ArrayList<DragonProjectile>();
        for (var entity : level.getAllEntities()) {
            if (entity instanceof DragonProjectile shot) shots.add(shot);
        }
        shots.forEach(DragonProjectile::discard);
    }

    static boolean canShoot(ServerPlayer owner, boolean fireball) {
        return !owner.isRemoved() && GameUtils.isPlayerAliveAndSurvival(owner)
                && SREGameWorldComponent.KEY.get(owner.level()).isRunning()
                && !DragonData.isSmoke(owner) && (fireball ? DragonData.isDragon(owner) : DragonData.isBoy(owner));
    }

    static boolean spear(ServerPlayer owner, boolean psycho) {
        return canShoot(owner, false) && DragonProjectile.launch(owner, false, psycho);
    }

    /** 石矛未命中玩家就结束：未疯魔时把这次投掷的冷却从 20 秒缩短为 5 秒（自出手时刻起算）。 */
    static void spearMiss(ServerPlayer owner, long launchTick) {
        if (owner.isRemoved() || DragonData.isPsycho(owner)) return;
        int remaining = (int) Math.max(0, SPEAR_MISS_COOLDOWN_TICKS - (owner.serverLevel().getGameTime() - launchTick));
        if (remaining > 0) owner.getCooldowns().addCooldown(ModItems.DRAGON_SPEAR, remaining);
        else owner.getCooldowns().removeCooldown(ModItems.DRAGON_SPEAR);
    }

    /** 返回是否成功发射，技能仅在成功时扣除次数及冷却。 */
    public static boolean fireball(ServerPlayer owner) {
        return canShoot(owner, true) && DragonProjectile.launch(owner, true, false);
    }

    static void impact(ServerPlayer owner, boolean fireball, Vec3 at, @Nullable ServerPlayer direct) {
        if (!canShoot(owner, fireball)) return;
        ServerLevel level = owner.serverLevel();
        if (!fireball) {
            ParticleFx.sphere(level, ParticleTypes.CRIT, at, 10, 0.25, 0.08);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.9F, 0.9F);
            if (direct != null) DreamHealthComponent.KEY.get(direct).hurt(owner, 15, SPEAR);
            return;
        }
        ParticleFx.sphere(level, ParticleTypes.FLAME, at, 42, 1.25, 0.1);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.3F, 0.65F);
        if (direct != null) {
            GameUtils.killPlayer(direct, true, owner, FIREBALL);
            return;
        }

        for (ServerPlayer target : level.getEntitiesOfClass(ServerPlayer.class, new AABB(at, at).inflate(3))) {
            if (target == owner || !DragonData.isEnemy(target)
                    || target.getBoundingBox().distanceToSqr(at) > 9) continue;
            wound(owner, target, ModEffects.DRAGON_BURN, BURN_TICKS, FIREBALL);
        }
    }

    public static void bleed(ServerPlayer owner, ServerPlayer target) {
        wound(owner, target, ModEffects.DRAGON_BLEED, BLEED_TICKS, CLAW);
    }

    private static void wound(ServerPlayer owner, ServerPlayer target, Holder<MobEffect> effect,
            int duration, ResourceLocation reason) {
        target.addEffect(new MobEffectInstance(effect, duration, 0, false, true, true), owner);
        if (!target.hasEffect(effect)) return;
        var level = owner.serverLevel();
        // 同类只刷新，燃烧与流血可以独立存在。
        WOUNDS.computeIfAbsent(level, key -> new HashMap<>()).put(new Wound(target, effect),
                new Source(owner, level.getGameTime(), duration, reason));
    }

    private static void tickWounds(ServerLevel level) {
        var wounds = WOUNDS.get(level);
        if (wounds == null) return;
        var game = SREGameWorldComponent.KEY.get(level);
        if (!game.isRunning()) {
            clear(level);
            return;
        }
        // 致死可能同步触发结算；遍历快照并在每跳前核对来源和黑烟。
        for (Wound wound : new ArrayList<>(wounds.keySet())) {
            if (WOUNDS.get(level) != wounds) break;
            Source source = wounds.get(wound);
            if (source == null) continue;
            ServerPlayer target = wound.target(), owner = source.owner();
            long age = level.getGameTime() - source.start();
            boolean valid = !target.isRemoved() && target.level() == level && DragonData.isEnemy(target)
                    && owner.level() == level && !owner.isRemoved() && GameUtils.isPlayerAliveAndSurvival(owner)
                    && DragonData.isDragon(owner);
            // 命中当刻玩家后于攻击更新时，图标会比末跳早一刻到期。
            if (!valid || age > source.duration() || (age < source.duration() - 1 && !target.hasEffect(wound.effect()))) {
                wounds.remove(wound);
                target.removeEffect(wound.effect());
                continue;
            }
            if (age > 0 && age % 20 == 0 && !DragonData.isSmoke(owner)) {
                DreamHealthComponent.KEY.get(target).hurt(owner, 1, source.reason());
            }
            if (age == source.duration() && wounds.remove(wound, source)) target.removeEffect(wound.effect());
        }
        if (wounds.isEmpty()) WOUNDS.remove(level, wounds);
    }
}
