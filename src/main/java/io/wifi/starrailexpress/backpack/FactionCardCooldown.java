/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.backpack;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * 阵营卡使用间隔（真实墙钟，跨对局）。
 *
 * <p>
 * 固定阵营卡沿用卡种维度的「同种类使用间隔」，开关与分钟数来自 {@link SREConfig}。
 * 自定义阵营卡不再使用卡种间隔，而是按玩家 + 目标职业记录：只有本局真正成功成为
 * 该职业后才开始冷却（默认 {@value #DEFAULT_CUSTOM_CARD_COOLDOWN_MINUTES} 分钟），
 * 分不到退卡不触发；每名玩家可单独覆盖时长。
 */
public final class FactionCardCooldown {
    private FactionCardCooldown() {
    }

    /** 自定义卡成功成为目标职业后的默认冷却（分钟）。 */
    public static final int DEFAULT_CUSTOM_CARD_COOLDOWN_MINUTES = 35;

    /** 单人覆盖时允许的最大自定义卡冷却（分钟），同时是配置项上限。 */
    public static final int MAX_CUSTOM_CARD_COOLDOWN_MINUTES = 10080;

    public static long durationMs(boolean enabled, int minutes) {
        if (!enabled || minutes <= 0) {
            return 0L;
        }
        return minutes * 60_000L;
    }

    /**
     * 固定阵营卡实际生效的同种类冷却时长（毫秒）。
     * 自定义卡改走成功后按职业记录的冷却，这里始终返回 {@code 0}。
     */
    public static long durationMs(FactionCardType type, boolean enabled, int minutes) {
        if (!enabled || type == FactionCardType.CUSTOM) {
            return 0L;
        }
        return durationMs(true, minutes);
    }

    public static long remainingMs(long lastUsedAt, long now, boolean enabled, int minutes) {
        long duration = durationMs(enabled, minutes);
        if (duration <= 0L || lastUsedAt <= 0L) {
            return 0L;
        }
        return Math.max(0L, lastUsedAt + duration - now);
    }

    public static long remainingMs(BackpackState state, FactionCardType type, long now) {
        SREConfig config = SREConfig.instance();
        long duration = durationMs(type, config.enableFactionCardTypeCooldown,
                config.factionCardTypeCooldownMinutes);
        long lastUsedAt = state.lastUsedAt(type);
        if (duration <= 0L || lastUsedAt <= 0L) {
            return 0L;
        }
        return Math.max(0L, lastUsedAt + duration - now);
    }

    public static long remainingMs(BackpackState state, FactionCardType type) {
        return remainingMs(state, type, System.currentTimeMillis());
    }

    public static boolean isOnCooldown(BackpackState state, FactionCardType type) {
        return remainingMs(state, type) > 0L;
    }

    // ====================== 自定义卡：成功后按职业冷却 ======================

    /** 玩家当前实际生效的自定义卡职业冷却分钟数（个人覆盖优先，其次全局配置）。 */
    public static int effectiveCustomRoleCooldownMinutes(BackpackState state) {
        return effectiveCustomRoleCooldownMinutes(state, SREConfig.instance().customCardRoleCooldownMinutes);
    }

    /** 纯计算重载：用于单元测试与外部传入配置值。 */
    public static int effectiveCustomRoleCooldownMinutes(BackpackState state, int configuredMinutes) {
        Integer override = state == null ? null : state.customCardCooldownMinutes;
        int minutes = override != null ? override : configuredMinutes;
        return Math.max(0, Math.min(MAX_CUSTOM_CARD_COOLDOWN_MINUTES, minutes));
    }

    /** 自定义卡职业冷却时长：分钟 → 毫秒；0 表示关闭。 */
    public static long customRoleDurationMs(int minutes) {
        int effective = Math.max(0, Math.min(MAX_CUSTOM_CARD_COOLDOWN_MINUTES, minutes));
        return effective * 60_000L;
    }

    public static long customRoleRemainingMs(long lastSuccessAt, long now, int minutes) {
        long duration = customRoleDurationMs(minutes);
        if (duration <= 0L || lastSuccessAt <= 0L) {
            return 0L;
        }
        return Math.max(0L, lastSuccessAt + duration - now);
    }

    /** 该玩家某个职业因自定义卡成功兑现而剩余的冷却毫秒数；未冷却返回 {@code 0}。 */
    public static long remainingCustomRoleMs(BackpackState state, ResourceLocation roleId, long now) {
        if (roleId == null) {
            return 0L;
        }
        return remainingCustomRoleMs(state, roleId.toString(), now);
    }

    public static long remainingCustomRoleMs(BackpackState state, String roleId, long now) {
        return remainingCustomRoleMs(state, roleId, now, SREConfig.instance().customCardRoleCooldownMinutes);
    }

    /** 纯计算重载：显式传入全局配置分钟数（未设置个人覆盖时使用）。 */
    public static long remainingCustomRoleMs(BackpackState state, String roleId, long now,
            int configuredMinutes) {
        if (state == null || roleId == null || roleId.isBlank()) {
            return 0L;
        }
        int minutes = effectiveCustomRoleCooldownMinutes(state, configuredMinutes);
        return customRoleRemainingMs(state.customCardRoleLastUsedAt(roleId), now, minutes);
    }

    public static long remainingCustomRoleMs(BackpackState state, ResourceLocation roleId) {
        return remainingCustomRoleMs(state, roleId, System.currentTimeMillis());
    }

    public static long remainingCustomRoleMs(BackpackState state, String roleId) {
        return remainingCustomRoleMs(state, roleId, System.currentTimeMillis());
    }

    public static boolean isCustomRoleOnCooldown(BackpackState state, ResourceLocation roleId) {
        return remainingCustomRoleMs(state, roleId) > 0L;
    }

    /** 向上取整到秒，冷却中至少显示 1 秒。 */
    public static Remaining split(long remainingMs) {
        long totalSeconds = Math.max(1L, (remainingMs + 999L) / 1000L);
        return new Remaining(totalSeconds / 60L, totalSeconds % 60L);
    }

    public static Component formatRemaining(long remainingMs) {
        Remaining remaining = split(remainingMs);
        if (remaining.minutes() > 0L) {
            return Component.translatable("sre.duration.minutes_seconds", remaining.minutes(), remaining.seconds());
        }
        return Component.translatable("sre.duration.seconds", remaining.seconds());
    }

    public record Remaining(long minutes, long seconds) {
    }
}
