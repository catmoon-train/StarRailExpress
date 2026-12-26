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

import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 场外背包数据模型（Gson POJO）。卡牌以计数形式存储，复用通行证的 {@link FactionCardType}。
 * 序列化格式与 {@code progression} 分区里的 {@code factionCards} 字节兼容，迁移值可直接搬运。
 */
public final class BackpackState {
    public Map<FactionCardType, Integer> cards = new EnumMap<>(FactionCardType.class);
    /** 一次性「移动」迁移守卫：通行证卡牌已搬入背包后置 true。 */
    public boolean migrated = false;
    /** 各阵营卡最近一次成功激活的墙钟时间（epoch ms）。用于固定阵营卡的同种类使用间隔。 */
    public Map<FactionCardType, Long> cardLastUsedAt = new EnumMap<>(FactionCardType.class);
    /**
     * 自定义卡每个目标职业最近一次<b>成功兑现</b>的墙钟时间（职业 ID → epoch ms）。
     * 只有使用自定义卡并在本局真正成为该职业后才写入；退卡不写入。
     */
    public Map<String, Long> customCardRoleLastUsedAt = new LinkedHashMap<>();
    /**
     * 玩家自定义卡职业冷却时长覆盖（分钟）。{@code null} 表示跟随全局配置
     * {@code customCardRoleCooldownMinutes}（默认 60 分钟）；{@code 0} 表示关闭该玩家的自定义卡冷却。
     */
    public Integer customCardCooldownMinutes = null;
    /**
     * 自定义阵营卡每日个人职业池的容量上限覆盖值。{@code 0} 表示跟随服务端全局配置
     * {@code customCardDailyRoleCount}；非 0 时按该玩家自己的上限生成今日职业池。
     */
    public int customCardDailyRoleCount = 0;
    /**
     * 自定义卡当日已使用次数与其所属自然日索引（{@link CustomCardRolePool#dayIndex}）。
     * 当日用满 {@code BackpackManager.CUSTOM_CARD_DAILY_NORMAL_USES} 次后，之后每次使用消耗翻倍；
     * 退卡时回滚，跨日自动归零。
     */
    public long customCardDailyUseDay = -1L;
    public int customCardDailyUseCount = 0;
    public long version;

    public static BackpackState createDefault() {
        BackpackState state = new BackpackState();
        for (FactionCardType type : FactionCardType.values()) {
            if (type != FactionCardType.NONE) {
                state.cards.put(type, 0);
            }
        }
        return state;
    }

    public BackpackState normalized() {
        if (cards == null) {
            cards = new EnumMap<>(FactionCardType.class);
        }
        for (FactionCardType type : FactionCardType.values()) {
            if (type != FactionCardType.NONE) {
                cards.putIfAbsent(type, 0);
            }
        }
        // 钳制负值
        cards.replaceAll((type, count) -> count == null ? 0 : Math.max(0, count));
        cardLastUsedAt = normalizeLastUsedAt(cardLastUsedAt);
        customCardRoleLastUsedAt = normalizeRoleLastUsedAt(customCardRoleLastUsedAt);
        if (customCardCooldownMinutes != null) {
            customCardCooldownMinutes = Math.max(0,
                    Math.min(FactionCardCooldown.MAX_CUSTOM_CARD_COOLDOWN_MINUTES, customCardCooldownMinutes));
        }
        customCardDailyRoleCount = Math.max(0, Math.min(CustomCardRolePool.MAX_SIZE, customCardDailyRoleCount));
        customCardDailyUseDay = Math.max(-1L, customCardDailyUseDay);
        customCardDailyUseCount = Math.max(0, customCardDailyUseCount);
        return this;
    }

    public long lastUsedAt(FactionCardType type) {
        if (cardLastUsedAt == null || type == null || type == FactionCardType.NONE) {
            return 0L;
        }
        Long value = cardLastUsedAt.get(type);
        return value == null ? 0L : Math.max(0L, value);
    }

    public void markUsed(FactionCardType type, long epochMs) {
        if (type == null || type == FactionCardType.NONE || epochMs <= 0L) {
            return;
        }
        if (cardLastUsedAt == null) {
            cardLastUsedAt = new EnumMap<>(FactionCardType.class);
        }
        cardLastUsedAt.put(type, epochMs);
    }

    /** 该玩家某个职业最近一次因自定义卡成功兑现而进入冷却的时间；没有记录返回 {@code 0}。 */
    public long customCardRoleLastUsedAt(String roleId) {
        if (customCardRoleLastUsedAt == null || roleId == null || roleId.isBlank()) {
            return 0L;
        }
        Long value = customCardRoleLastUsedAt.get(roleId);
        return value == null ? 0L : Math.max(0L, value);
    }

    /** 指定自然日内自定义卡已使用次数；不是该天则返回 {@code 0}。 */
    public int customCardDailyUses(long day) {
        return day >= 0L && customCardDailyUseDay == day ? Math.max(0, customCardDailyUseCount) : 0;
    }

    /** 记（{@code delta = 1}）或回滚（{@code delta = -1}）一次当日自定义卡使用，跨日自动重置；返回该日新计数。 */
    public int addCustomCardDailyUse(long day, int delta) {
        if (day < 0L || delta == 0) {
            return customCardDailyUses(day);
        }
        if (customCardDailyUseDay != day) {
            customCardDailyUseDay = day;
            customCardDailyUseCount = 0;
        }
        customCardDailyUseCount = Math.max(0, customCardDailyUseCount + delta);
        return customCardDailyUseCount;
    }

    /** 记录一次自定义卡成功兑现到具体职业。 */
    public void markCustomCardRoleUsed(String roleId, long epochMs) {
        if (roleId == null || roleId.isBlank() || epochMs <= 0L) {
            return;
        }
        if (customCardRoleLastUsedAt == null) {
            customCardRoleLastUsedAt = new LinkedHashMap<>();
        }
        customCardRoleLastUsedAt.put(roleId, epochMs);
    }

    /** 清空该玩家全部自定义卡职业冷却记录（同时清理旧版本遗留的自定义卡种时间戳），返回清除条目数。 */
    public int clearCustomCardCooldowns() {
        int cleared = customCardRoleLastUsedAt == null ? 0 : customCardRoleLastUsedAt.size();
        customCardRoleLastUsedAt = new LinkedHashMap<>();
        if (cardLastUsedAt != null) {
            cardLastUsedAt.remove(FactionCardType.CUSTOM);
        }
        return cleared;
    }

    public void copyFrom(BackpackState other) {
        this.cards = new EnumMap<>(FactionCardType.class);
        if (other.cards != null) {
            this.cards.putAll(other.cards);
        }
        this.migrated = other.migrated;
        this.version = other.version;
        this.cardLastUsedAt = other.cardLastUsedAt == null
                ? new EnumMap<>(FactionCardType.class) : new EnumMap<>(other.cardLastUsedAt);
        this.customCardRoleLastUsedAt = other.customCardRoleLastUsedAt == null
                ? new LinkedHashMap<>() : new LinkedHashMap<>(other.customCardRoleLastUsedAt);
        this.customCardCooldownMinutes = other.customCardCooldownMinutes;
        this.customCardDailyRoleCount = other.customCardDailyRoleCount;
        this.customCardDailyUseDay = other.customCardDailyUseDay;
        this.customCardDailyUseCount = other.customCardDailyUseCount;
        normalized();
    }

    private static Map<FactionCardType, Long> normalizeLastUsedAt(Map<FactionCardType, Long> raw) {
        EnumMap<FactionCardType, Long> used = new EnumMap<>(FactionCardType.class);
        if (raw == null) {
            return used;
        }
        for (Map.Entry<?, ?> entry : ((Map<?, ?>) raw).entrySet()) {
            FactionCardType type = parseType(entry.getKey());
            if (type == FactionCardType.NONE) {
                continue;
            }
            long epoch = toEpoch(entry.getValue());
            if (epoch > 0L) {
                used.put(type, epoch);
            }
        }
        return used;
    }

    private static Map<String, Long> normalizeRoleLastUsedAt(Map<?, ?> raw) {
        Map<String, Long> used = new LinkedHashMap<>();
        if (raw == null) {
            return used;
        }
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            String roleId = entry.getKey() == null ? null : String.valueOf(entry.getKey()).trim();
            if (roleId == null || roleId.isEmpty()) {
                continue;
            }
            long epoch = toEpoch(entry.getValue());
            if (epoch > 0L) {
                used.put(roleId, epoch);
            }
        }
        return used;
    }

    private static FactionCardType parseType(Object key) {
        if (key instanceof FactionCardType type) {
            return type;
        }
        if (key == null) {
            return FactionCardType.NONE;
        }
        return FactionCardType.fromString(String.valueOf(key));
    }

    private static long toEpoch(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return 0L;
    }
}
