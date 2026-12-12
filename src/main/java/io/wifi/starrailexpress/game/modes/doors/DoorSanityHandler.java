package io.wifi.starrailexpress.game.modes.doors;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.doors.item.DoorFlashlightItem;
import io.wifi.starrailexpress.game.modes.doors.killer.DoorKillerRoles;
import io.wifi.starrailexpress.game.modes.doors.map.DoorMapManager;
import io.wifi.starrailexpress.network.TriggerScreenEdgeEffectPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Door 模式 SAN 值与精神崩溃系统：
 * - mood >= 0.70 时移速 1.0x
 * - mood < 0.70 时平滑线性衰减，mood = 0 时精确降至 0.50x（最多降低 50% 移速）
 * - 黑暗房间加速掉 SAN，<50% 暗角/幻听，<25% 体力恢复减半并向杀手暴露心跳粒子
 */
public final class DoorSanityHandler {
    public static final float SAN_SLOW_START = 0.70f;
    public static final float SAN_MIN_SPEED_MULTIPLIER = 0.50f;
    public static final float SAN_PRESSURE_THRESHOLD = 0.50f;
    public static final float SAN_PANIC_THRESHOLD = 0.25f;
    private static final float DARK_ROOM_DRAIN_PER_SECOND = 0.012f;

    private static final Map<UUID, Long> vitaminExpireTicks = new HashMap<>();

    private DoorSanityHandler() {
    }

    public static void clear() {
        vitaminExpireTicks.clear();
    }

    public static void grantVitaminBoost(UUID uuid, long expireTick) {
        if (uuid != null) {
            vitaminExpireTicks.put(uuid, expireTick);
        }
    }

    /**
     * 纯函数：计算低 SAN 移速倍率（0.50 ~ 1.00）。
     */
    public static float computeSanitySpeedMultiplier(float mood) {
        if (Float.isNaN(mood)) {
            return 1.0f;
        }
        if (mood >= SAN_SLOW_START) {
            return 1.0f;
        }
        float clamped = Mth.clamp(mood, 0.0f, SAN_SLOW_START);
        return SAN_MIN_SPEED_MULTIPLIER + (1.0f - SAN_MIN_SPEED_MULTIPLIER) * (clamped / SAN_SLOW_START);
    }

    /**
     * 供 PlayerEntityMixin 在客户端与服务端同步计算有效 SAN 移速倍率（维他命速度效果期间豁免惩罚）。
     */
    public static float getEffectiveSpeedMultiplier(Player player, float mood) {
        if (player == null) {
            return computeSanitySpeedMultiplier(mood);
        }
        if (player.hasEffect(MobEffects.MOVEMENT_SPEED)) {
            return 1.0f;
        }
        Long expire = vitaminExpireTicks.get(player.getUUID());
        if (expire != null && player.level() != null && player.level().getGameTime() < expire) {
            return 1.0f;
        }
        return computeSanitySpeedMultiplier(mood);
    }

    public static boolean hasActiveLightSource(Player player) {
        if (player == null) return false;
        return DoorFlashlightItem.isTurnedOn(player.getMainHandItem())
                || DoorFlashlightItem.isTurnedOn(player.getOffhandItem());
    }

    /**
     * 团队互助光源：自身开灯或 5.5 格内有持手电队友同行均可免除黑房 SAN 流失。
     */
    public static boolean hasActiveLightSourceOrBuddy(ServerLevel level, SREGameWorldComponent game, ServerPlayer player) {
        if (hasActiveLightSource(player)) {
            return true;
        }
        for (ServerPlayer other : level.players()) {
            if (other == player || !GameUtils.isPlayerAliveAndSurvival(other)
                    || DoorKillerRoles.isDoorKiller(game.getRole(other))) {
                continue;
            }
            if (hasActiveLightSource(other) && other.distanceToSqr(player) <= 5.5 * 5.5) {
                return true;
            }
        }
        return false;
    }

    public static void tickSecond(ServerLevel level, SREGameWorldComponent game, DoorMapManager mapManager,
                                  List<ServerPlayer> killers) {
        long gameTime = level.getGameTime();
        vitaminExpireTicks.entrySet().removeIf(e -> gameTime >= e.getValue());

        for (ServerPlayer player : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            if (DoorKillerRoles.isDoorKiller(game.getRole(player))) {
                continue;
            }
            SREPlayerMoodComponent moodComp = SREPlayerMoodComponent.KEY.get(player);
            if (moodComp == null) {
                continue;
            }

            // 黑暗房间无个人或队友光源时每秒流失 SAN
            if (mapManager.isPlayerInDarkRoom(player) && !hasActiveLightSourceOrBuddy(level, game, player)) {
                float mult = mapManager.isDarkDrainDoubled(player) ? 2.0f : 1.0f;
                moodComp.addMood(-DARK_ROOM_DRAIN_PER_SECOND * mult);
            }

            float mood = moodComp.getMood();
            if (mood < SAN_PRESSURE_THRESHOLD) {
                if ((gameTime / 20L) % 6L == 0L) {
                    ServerPlayNetworking.send(player,
                            new TriggerScreenEdgeEffectPayload(0xFF4B0082, 900, 0.38f));
                }
                if ((gameTime / 20L) % 9L == 3L && level.random.nextFloat() < 0.6f) {
                    var sound = level.random.nextBoolean() ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.AMBIENT_CAVE.value();
                    player.playNotifySound(sound, SoundSource.AMBIENT, 0.35F, 0.65F + level.random.nextFloat() * 0.3F);
                }
            }

            if (mood < SAN_PANIC_THRESHOLD && (gameTime / 20L) % 4L == 0L) {
                player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 0.6F, 0.9F);
                for (ServerPlayer killer : killers) {
                    if (killer != null && killer.distanceToSqr(player) <= 28.0 * 28.0) {
                        level.sendParticles(killer, ParticleTypes.HEART, true,
                                player.getX(), player.getY() + 1.4, player.getZ(),
                                3, 0.25, 0.3, 0.25, 0.02);
                    }
                }
            }
        }
    }
}
