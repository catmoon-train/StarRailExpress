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

package io.wifi.starrailexpress.client.stats;

import io.wifi.starrailexpress.network.PlayerStatsSyncPayload;
import io.wifi.starrailexpress.stats.PlayerStats;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientPlayerStatsCache {
    private static final Map<UUID, CachedEntry> STATS = new ConcurrentHashMap<>();

    private ClientPlayerStatsCache() {
    }

    public static PlayerStats getOrEmpty(UUID playerUuid) {
        return STATS.computeIfAbsent(playerUuid, CachedEntry::new).stats;
    }

    public static void update(PlayerStatsSyncPayload payload) {
        if (payload == null || payload.playerUuid() == null) {
            return;
        }
        CachedEntry entry = STATS.computeIfAbsent(payload.playerUuid(), CachedEntry::new);
        if (entry.updatedAt > payload.updatedAt() && payload.updatedAt() > 0L) {
            return;
        }
        payload.applyTo(entry.stats);
        entry.updatedAt = Math.max(0L, payload.updatedAt());
        entry.lastSyncedMs = System.currentTimeMillis();
    }

    public static long getUpdatedAt(UUID playerUuid) {
        CachedEntry entry = playerUuid == null ? null : STATS.get(playerUuid);
        return entry == null ? -1L : entry.updatedAt;
    }

    public static boolean hasSnapshot(UUID playerUuid) {
        return getUpdatedAt(playerUuid) >= 0L;
    }

    public static boolean wasRecentlySynced(UUID playerUuid, long windowMs) {
        CachedEntry entry = playerUuid == null ? null : STATS.get(playerUuid);
        return entry != null && entry.updatedAt >= 0L
                && (System.currentTimeMillis() - entry.lastSyncedMs) < windowMs;
    }

    public static void clear() {
        STATS.clear();
    }

    private static final class CachedEntry {
        private final PlayerStats stats;
        private volatile long updatedAt = -1L;
        private volatile long lastSyncedMs = 0L;

        private CachedEntry(UUID playerUuid) {
            this.stats = new PlayerStats(playerUuid);
        }
    }
}
