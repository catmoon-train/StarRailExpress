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

package io.wifi.starrailexpress.network.traffic;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentProvider;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.sync.ComponentPacketWriter;
import org.ladysnake.cca.api.v3.component.sync.PlayerSyncPredicate;

import java.util.*;

/** CCA 组件同步的无损节流与尾沿补发合并器：绝不丢弃自定义 writer 或跨 provider 碰撞。 */
public final class CcaSyncCoalescer {

    static final class SyncKey {
        final Object key;
        final Object provider;
        final UUID receiverUuid;
        private final int hash;

        SyncKey(Object key, Object provider, UUID receiverUuid) {
            this.key = key;
            this.provider = provider;
            this.receiverUuid = receiverUuid;
            int h = System.identityHashCode(key);
            h = 31 * h + System.identityHashCode(provider);
            h = 31 * h + receiverUuid.hashCode();
            this.hash = h;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof SyncKey other)) {
                return false;
            }
            return this.key == other.key
                    && this.provider == other.provider
                    && this.receiverUuid.equals(other.receiverUuid);
        }

        @Override
        public int hashCode() {
            return hash;
        }
    }

    static final class PendingEntry {
        long flushAtTick;
        final Runnable flushAction;

        PendingEntry(long flushAtTick, Runnable flushAction) {
            this.flushAtTick = flushAtTick;
            this.flushAction = flushAction;
        }
    }

    private static final long PURGE_INTERVAL_TICKS = 200L;
    private static final long TICK_ROLLBACK_THRESHOLD = 12_000L;

    private final Map<SyncKey, Long> lastSentTick = new HashMap<>();
    private final Map<SyncKey, PendingEntry> pending = new LinkedHashMap<>();
    private boolean flushing;
    private long lastPurgeTick = Long.MIN_VALUE;

    @SuppressWarnings({"rawtypes", "unchecked"})
    public boolean shouldDefer(
            ComponentKey<?> key,
            ServerPlayer receiver,
            ComponentProvider provider,
            ComponentPacketWriter writer,
            PlayerSyncPredicate predicate) {
        if (flushing || key == null || receiver == null || provider == null || writer == null || predicate == null) {
            return false;
        }
        int interval = TrafficOptimization.ccaSyncIntervalTicks();
        if (interval <= 0) {
            return false;
        }
        if (receiver.hasDisconnected()) {
            return false;
        }
        MinecraftServer server = receiver.getServer();
        if (server == null || !server.isSameThread()) {
            return false;
        }
        // 自定义增量/事件 writer（非 AutoSyncedComponent 本体）不能覆盖合并，必须立即放行
        if (!(writer instanceof AutoSyncedComponent) || key.getNullable(provider) != writer) {
            return false;
        }

        long now = server.getTickCount();
        UUID receiverUuid = receiver.getUUID();
        return shouldDeferCore(key, provider, receiverUuid, now, interval, () -> {
            if (receiver.hasDisconnected()) {
                return;
            }
            if (provider instanceof Entity entity && entity.isRemoved()) {
                return;
            }
            ((ComponentKey) key).syncWith(receiver, provider, writer, predicate);
        });
    }

    boolean shouldDeferCore(
            Object key,
            Object provider,
            UUID receiverUuid,
            long nowTick,
            int interval,
            Runnable flushAction) {
        if (flushing || interval <= 0) {
            return false;
        }
        SyncKey syncKey = new SyncKey(key, provider, receiverUuid);
        Long last = lastSentTick.get(syncKey);
        if (last == null || nowTick < last || nowTick - last >= interval) {
            lastSentTick.put(syncKey, nowTick);
            pending.remove(syncKey);
            return false;
        }
        pending.put(syncKey, new PendingEntry(last + interval, flushAction));
        return true;
    }

    public void tick(MinecraftServer server) {
        if (server == null) {
            return;
        }
        tickCore(server.getTickCount(), TrafficOptimization.ccaSyncIntervalTicks());
    }

    public void flushAll(MinecraftServer server) {
        if (server == null) {
            return;
        }
        tickCore(server.getTickCount(), 0);
    }

    void tickCore(long nowTick, int interval) {
        if (!pending.isEmpty()) {
            List<Map.Entry<SyncKey, PendingEntry>> due = null;
            Iterator<Map.Entry<SyncKey, PendingEntry>> it = pending.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<SyncKey, PendingEntry> entry = it.next();
                long flushAt = entry.getValue().flushAtTick;
                if (interval <= 0 || nowTick >= flushAt || flushAt - nowTick > TICK_ROLLBACK_THRESHOLD) {
                    if (due == null) {
                        due = new ArrayList<>();
                    }
                    due.add(entry);
                    it.remove();
                }
            }
            if (due != null) {
                flushing = true;
                try {
                    for (Map.Entry<SyncKey, PendingEntry> entry : due) {
                        lastSentTick.put(entry.getKey(), nowTick);
                        entry.getValue().flushAction.run();
                    }
                } finally {
                    flushing = false;
                }
            }
        }

        if (lastPurgeTick == Long.MIN_VALUE || nowTick < lastPurgeTick || nowTick - lastPurgeTick >= PURGE_INTERVAL_TICKS) {
            lastPurgeTick = nowTick;
            if (!lastSentTick.isEmpty()) {
                long retain = Math.max(PURGE_INTERVAL_TICKS, interval * 4L);
                lastSentTick.entrySet().removeIf(entry -> {
                    long sent = entry.getValue();
                    return (nowTick < sent || nowTick - sent > retain) && !pending.containsKey(entry.getKey());
                });
            }
        }
    }

    public void onPlayerDisconnect(UUID playerUuid) {
        if (playerUuid == null) {
            return;
        }
        pending.keySet().removeIf(k -> matchesPlayer(k, playerUuid));
        lastSentTick.keySet().removeIf(k -> matchesPlayer(k, playerUuid));
    }

    private static boolean matchesPlayer(SyncKey key, UUID playerUuid) {
        if (key.receiverUuid.equals(playerUuid)) {
            return true;
        }
        return key.provider instanceof ServerPlayer sp && sp.getUUID().equals(playerUuid);
    }

    public void clear() {
        pending.clear();
        lastSentTick.clear();
        lastPurgeTick = Long.MIN_VALUE;
    }

    int pendingSize() {
        return pending.size();
    }

    int lastSentSize() {
        return lastSentTick.size();
    }
}
