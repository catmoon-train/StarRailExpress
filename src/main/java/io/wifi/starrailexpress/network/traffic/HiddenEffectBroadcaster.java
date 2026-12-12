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

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 隐藏信息载体药水效果的源头驱动同步器：仅在状态变更、追踪开始与稳态保活时定向发包。 */
public final class HiddenEffectBroadcaster {

    public enum Category {
        GENERAL,
        VOICE
    }

    static final class RegisteredEffect {
        final Holder<MobEffect> effect;
        volatile Category category;
        @Nullable
        volatile Map<UUID, Boolean> legacyPresenceMap;

        RegisteredEffect(Holder<MobEffect> effect, Category category, @Nullable Map<UUID, Boolean> legacyPresenceMap) {
            this.effect = effect;
            this.category = category;
            this.legacyPresenceMap = legacyPresenceMap;
        }
    }

    static final class SyncedEntry {
        final int entityId;
        final int amplifier;
        final long lastSentTick;

        SyncedEntry(int entityId, int amplifier, long lastSentTick) {
            this.entityId = entityId;
            this.amplifier = amplifier;
            this.lastSentTick = lastSentTick;
        }
    }

    interface SubjectAdapter<P> {
        UUID uuid(P subject);

        int entityId(P subject);

        @Nullable
        MobEffectInstance getEffect(P subject, Holder<MobEffect> effect);

        void broadcastUpdate(P subject, Holder<MobEffect> effect, int entityId, int amplifier, int durationTicks);

        void broadcastRemove(P subject, Holder<MobEffect> effect, int entityId);
    }

    private static final Map<Holder<MobEffect>, RegisteredEffect> REGISTERED = new ConcurrentHashMap<>();
    private static final StateTracker DEFAULT_TRACKER = new StateTracker();

    private static final SubjectAdapter<ServerPlayer> SERVER_ADAPTER = new SubjectAdapter<>() {
        @Override
        public UUID uuid(ServerPlayer subject) {
            return subject.getUUID();
        }

        @Override
        public int entityId(ServerPlayer subject) {
            return subject.getId();
        }

        @Override
        public @Nullable MobEffectInstance getEffect(ServerPlayer subject, Holder<MobEffect> effect) {
            return subject.getEffect(effect);
        }

        @Override
        public void broadcastUpdate(ServerPlayer subject, Holder<MobEffect> effect, int entityId, int amplifier, int durationTicks) {
            MobEffectInstance hidden = new MobEffectInstance(effect, durationTicks, amplifier, false, false, false);
            broadcastToTrackers(subject, new ClientboundUpdateMobEffectPacket(entityId, hidden, false));
        }

        @Override
        public void broadcastRemove(ServerPlayer subject, Holder<MobEffect> effect, int entityId) {
            broadcastToTrackers(subject, new ClientboundRemoveMobEffectPacket(entityId, effect));
        }
    };

    private HiddenEffectBroadcaster() {
    }

    public static void register(Holder<MobEffect> effect, Category category) {
        register(effect, category, null);
    }

    public static void register(Holder<MobEffect> effect, Category category, @Nullable Map<UUID, Boolean> legacyPresenceMap) {
        if (effect == null || category == null) {
            return;
        }
        RegisteredEffect existing = REGISTERED.get(effect);
        if (existing == null) {
            RegisteredEffect created = new RegisteredEffect(effect, category, legacyPresenceMap);
            existing = REGISTERED.putIfAbsent(effect, created);
        }
        if (existing != null) {
            if (legacyPresenceMap != null && existing.legacyPresenceMap == null) {
                existing.legacyPresenceMap = legacyPresenceMap;
            }
            if (category == Category.VOICE) {
                existing.category = Category.VOICE;
            }
        }
    }

    public static boolean isRegistered(Holder<MobEffect> effect) {
        return effect != null && REGISTERED.containsKey(effect);
    }

    public static void tick(MinecraftServer server) {
        if (server == null || REGISTERED.isEmpty()) {
            return;
        }
        int generalInterval = TrafficOptimization.effectSyncIntervalTicks();
        int generalDuration = TrafficOptimization.effectSyncDurationTicks(generalInterval);
        int voiceInterval = TrafficOptimization.voiceEffectIntervalTicks();
        int voiceDuration = TrafficOptimization.effectSyncDurationTicks(voiceInterval);

        DEFAULT_TRACKER.tick(
                server.getPlayerList().getPlayers(),
                REGISTERED.values(),
                SERVER_ADAPTER,
                server.getTickCount(),
                generalInterval,
                generalDuration,
                voiceInterval,
                voiceDuration);
    }

    public static void onStartTracking(Entity trackedEntity, ServerPlayer viewer) {
        if (!(trackedEntity instanceof ServerPlayer target) || viewer == null || target == viewer || viewer.hasDisconnected()) {
            return;
        }
        if (REGISTERED.isEmpty()) {
            return;
        }
        int generalDuration = TrafficOptimization.effectSyncDurationTicks(TrafficOptimization.effectSyncIntervalTicks());
        int voiceDuration = TrafficOptimization.effectSyncDurationTicks(TrafficOptimization.voiceEffectIntervalTicks());
        sendTrackingSnapshot(
                target.getId(),
                target.getActiveEffectsMap(),
                REGISTERED,
                generalDuration,
                voiceDuration,
                viewer.connection::send);
    }

    static void sendTrackingSnapshot(
            int targetEntityId,
            Map<Holder<MobEffect>, MobEffectInstance> activeEffects,
            Map<Holder<MobEffect>, RegisteredEffect> registered,
            int generalDuration,
            int voiceDuration,
            java.util.function.Consumer<Packet<?>> packetConsumer) {
        for (Map.Entry<Holder<MobEffect>, MobEffectInstance> entry : activeEffects.entrySet()) {
            RegisteredEffect reg = registered.get(entry.getKey());
            if (reg == null) {
                continue;
            }
            int duration = reg.category == Category.VOICE ? voiceDuration : generalDuration;
            MobEffectInstance hidden = new MobEffectInstance(
                    reg.effect, duration, entry.getValue().getAmplifier(), false, false, false);
            packetConsumer.accept(new ClientboundUpdateMobEffectPacket(targetEntityId, hidden, false));
        }
    }

    public static void onPlayerDisconnect(ServerPlayer player) {
        if (player == null) {
            return;
        }
        DEFAULT_TRACKER.onDisconnect(player.getUUID(), REGISTERED.values());
    }

    public static void clear() {
        DEFAULT_TRACKER.clear(REGISTERED.values());
    }

    private static void broadcastToTrackers(ServerPlayer subject, Packet<?> packet) {
        Collection<ServerPlayer> trackers;
        try {
            trackers = PlayerLookup.tracking(subject);
        } catch (Throwable ignored) {
            return;
        }
        for (ServerPlayer viewer : trackers) {
            if (viewer == null || viewer == subject || viewer.hasDisconnected()) {
                continue;
            }
            viewer.connection.send(packet);
        }
    }

    static final class StateTracker {
        private final Map<UUID, Map<Holder<MobEffect>, SyncedEntry>> activeState = new HashMap<>();

        <P> void tick(
                List<P> players,
                Collection<RegisteredEffect> registered,
                SubjectAdapter<P> adapter,
                long nowTick,
                int generalInterval,
                int generalDuration,
                int voiceInterval,
                int voiceDuration) {
            if (players.isEmpty()) {
                clear(registered);
                return;
            }

            Set<UUID> onlineUuids = new HashSet<>(players.size() * 2);
            for (P player : players) {
                UUID uuid = adapter.uuid(player);
                int entityId = adapter.entityId(player);
                onlineUuids.add(uuid);

                Map<Holder<MobEffect>, SyncedEntry> prev = activeState.get(uuid);
                for (RegisteredEffect reg : registered) {
                    MobEffectInstance current = adapter.getEffect(player, reg.effect);
                    SyncedEntry prevEntry = prev == null ? null : prev.get(reg.effect);

                    if (current != null) {
                        int amplifier = current.getAmplifier();
                        int interval = reg.category == Category.VOICE ? voiceInterval : generalInterval;
                        int duration = reg.category == Category.VOICE ? voiceDuration : generalDuration;
                        boolean changed = prevEntry == null
                                || prevEntry.entityId != entityId
                                || prevEntry.amplifier != amplifier;
                        boolean keepaliveDue = prevEntry != null
                                && (nowTick < prevEntry.lastSentTick || nowTick - prevEntry.lastSentTick >= interval);

                        if (changed || keepaliveDue) {
                            adapter.broadcastUpdate(player, reg.effect, entityId, amplifier, duration);
                            if (prev == null) {
                                prev = new HashMap<>();
                                activeState.put(uuid, prev);
                            }
                            prev.put(reg.effect, new SyncedEntry(entityId, amplifier, nowTick));
                        }
                        if (reg.legacyPresenceMap != null) {
                            reg.legacyPresenceMap.put(uuid, Boolean.TRUE);
                        }
                    } else if (prevEntry != null) {
                        adapter.broadcastRemove(player, reg.effect, prevEntry.entityId);
                        prev.remove(reg.effect);
                        if (prev.isEmpty()) {
                            activeState.remove(uuid);
                            prev = null;
                        }
                        if (reg.legacyPresenceMap != null) {
                            reg.legacyPresenceMap.remove(uuid);
                        }
                    }
                }
            }

            // 清理未通过断线回调移除的离线玩家残留状态
            if (activeState.size() > onlineUuids.size() || !activeState.isEmpty()) {
                Iterator<UUID> it = activeState.keySet().iterator();
                while (it.hasNext()) {
                    UUID uuid = it.next();
                    if (!onlineUuids.contains(uuid)) {
                        it.remove();
                        clearLegacyFor(uuid, registered);
                    }
                }
            }
        }

        void onDisconnect(UUID uuid, Collection<RegisteredEffect> registered) {
            activeState.remove(uuid);
            clearLegacyFor(uuid, registered);
        }

        void clear(Collection<RegisteredEffect> registered) {
            activeState.clear();
            for (RegisteredEffect reg : registered) {
                if (reg.legacyPresenceMap != null) {
                    reg.legacyPresenceMap.clear();
                }
            }
        }

        private static void clearLegacyFor(UUID uuid, Collection<RegisteredEffect> registered) {
            for (RegisteredEffect reg : registered) {
                if (reg.legacyPresenceMap != null) {
                    reg.legacyPresenceMap.remove(uuid);
                }
            }
        }
    }
}
