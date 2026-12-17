package org.agmas.noellesroles.game.dragon.weapon;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.dragon.DragonData;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.game.wallbreak.WallBreakManager;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** 少年和恶龙共用的服务端命中结算。燃烧只扣虚拟血，不点燃原版实体。 */
public final class DragonWeapons {
    private static final ResourceLocation SPEAR = Noellesroles.id("dragon_spear");
    private static final ResourceLocation FIREBALL = Noellesroles.id("dragon_fireball");
    private static final int BURN_TICKS = 15 * 20;
    private static final Map<ServerLevel, Map<ServerPlayer, Burn>> BURNS = new HashMap<>();

    private record Burn(ServerPlayer owner, long start) {}

    private DragonWeapons() {}

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(DragonWeapons::tickBurns);
        OnGameEnd.EVENT.register((level, game) -> clear(level));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> server.getAllLevels().forEach(DragonWeapons::clear));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            var burns = BURNS.get(handler.player.serverLevel());
            if (burns != null && burns.remove(handler.player) != null) {
                handler.player.removeEffect(ModEffects.DRAGON_BURN);
            }
        });
    }

    private static void clear(ServerLevel level) {
        var burns = BURNS.remove(level);
        if (burns != null) burns.keySet().forEach(target -> target.removeEffect(ModEffects.DRAGON_BURN));
        var shots = new ArrayList<DragonProjectile>();
        for (var entity : level.getAllEntities()) {
            if (entity instanceof DragonProjectile shot) shots.add(shot);
        }
        shots.forEach(DragonProjectile::discard);
        // 破墙记录由现有 LaserStrikeDirector 的结算回调统一还原。
    }

    static boolean canShoot(ServerPlayer owner, boolean fireball) {
        return !owner.isRemoved() && GameUtils.isPlayerAliveAndSurvival(owner)
                && SREGameWorldComponent.KEY.get(owner.level()).isRunning()
                && !DragonData.isSmoke(owner) && (fireball ? DragonData.isDragon(owner) : DragonData.isBoy(owner));
    }

    static boolean spear(ServerPlayer owner, boolean psycho) {
        return canShoot(owner, false) && DragonProjectile.launch(owner, false, psycho);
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
            // 重复点燃仅刷新时长，不叠加伤害；图标和粒子均可见。
            target.addEffect(new MobEffectInstance(ModEffects.DRAGON_BURN, BURN_TICKS, 0, false, true, true), owner);
            if (target.hasEffect(ModEffects.DRAGON_BURN)) {
                BURNS.computeIfAbsent(level, key -> new HashMap<>()).put(target, new Burn(owner, level.getGameTime()));
            }
        }
        // 复用破墙弹的容器、基岩保护和持久化恢复表，5 秒恢复并尝试顶出受困玩家。
        WallBreakManager.breakWalls(level, BlockPos.containing(at), 2, owner);
    }

    private static void tickBurns(ServerLevel level) {
        var burns = BURNS.get(level);
        if (burns == null) return;
        var game = SREGameWorldComponent.KEY.get(level);
        if (!game.isRunning()) {
            clear(level);
            return;
        }
        // 致死可能同步触发结算；遍历快照并在每跳前核对来源和黑烟。
        for (ServerPlayer target : new ArrayList<>(burns.keySet())) {
            if (BURNS.get(level) != burns) break;
            Burn burn = burns.get(target);
            if (burn == null) continue;
            ServerPlayer owner = burn.owner();
            long age = level.getGameTime() - burn.start();
            boolean valid = !target.isRemoved() && target.level() == level && DragonData.isEnemy(target)
                    && owner.level() == level && !owner.isRemoved() && GameUtils.isPlayerAliveAndSurvival(owner);
            // 玩家若在命中同一 tick 后于弹体更新，图标会在 age=299 到期，最后一跳仍在第 300 tick 结算。
            if (!valid || age > BURN_TICKS || (age < BURN_TICKS - 1 && !target.hasEffect(ModEffects.DRAGON_BURN))) {
                burns.remove(target);
                target.removeEffect(ModEffects.DRAGON_BURN);
                continue;
            }
            if (age > 0 && age % 20 == 0 && !DragonData.isSmoke(owner)) {
                DreamHealthComponent.KEY.get(target).hurt(owner, 1, FIREBALL);
            }
            if (age == BURN_TICKS && burns.remove(target, burn)) target.removeEffect(ModEffects.DRAGON_BURN);
        }
        if (burns.isEmpty()) BURNS.remove(level, burns);
    }
}
