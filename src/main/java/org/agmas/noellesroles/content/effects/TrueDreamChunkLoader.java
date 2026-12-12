package org.agmas.noellesroles.content.effects;

import io.wifi.starrailexpress.mixin.server.ChunkMapInvoker;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 参照监控摄像头方案，为梦境化身所在远端区块挂载非持久化票据并实时并入玩家追踪视图。
 */
public final class TrueDreamChunkLoader {
    private static final int FOCUS_RADIUS_CHUNKS = 3;
    private static final int MAX_OFFSET_FROM_BODY_CHUNKS = 20;

    private static final TicketType<ChunkPos> TICKET = TicketType.create(
            "noellesroles_true_dream", Comparator.comparingLong(ChunkPos::toLong));

    private static final class TrackedState {
        final ResourceKey<Level> dimension;
        ChunkPos center;
        Set<ChunkPos> chunks;

        TrackedState(ResourceKey<Level> dimension, ChunkPos center, Set<ChunkPos> chunks) {
            this.dimension = dimension;
            this.center = center;
            this.chunks = chunks;
        }
    }

    private static final Map<ResourceLocation, Map<Long, Integer>> PINNED_COUNTS = new HashMap<>();
    private static final Map<UUID, TrackedState> TRACKED = new HashMap<>();

    private TrueDreamChunkLoader() {
    }

    public static void updateFocus(ServerLevel level, ServerPlayer player, ChunkPos rawCenter) {
        if (level == null || player == null || rawCenter == null) {
            return;
        }
        ChunkPos bodyChunk = player.chunkPosition();
        int clampedX = Mth.clamp(rawCenter.x, bodyChunk.x - MAX_OFFSET_FROM_BODY_CHUNKS,
                bodyChunk.x + MAX_OFFSET_FROM_BODY_CHUNKS);
        int clampedZ = Mth.clamp(rawCenter.z, bodyChunk.z - MAX_OFFSET_FROM_BODY_CHUNKS,
                bodyChunk.z + MAX_OFFSET_FROM_BODY_CHUNKS);
        ChunkPos focus = new ChunkPos(clampedX, clampedZ);

        TrackedState existing = TRACKED.get(player.getUUID());
        if (existing != null && existing.dimension == level.dimension() && existing.center.equals(focus)
                && player.getChunkTrackingView() instanceof TrueDreamChunkTrackingView) {
            return;
        }

        Set<ChunkPos> wanted = new HashSet<>((FOCUS_RADIUS_CHUNKS * 2 + 1) * (FOCUS_RADIUS_CHUNKS * 2 + 1));
        for (int dx = -FOCUS_RADIUS_CHUNKS; dx <= FOCUS_RADIUS_CHUNKS; dx++) {
            for (int dz = -FOCUS_RADIUS_CHUNKS; dz <= FOCUS_RADIUS_CHUNKS; dz++) {
                wanted.add(new ChunkPos(focus.x + dx, focus.z + dz));
            }
        }

        ResourceLocation dimId = level.dimension().location();
        Map<Long, Integer> counts = PINNED_COUNTS.computeIfAbsent(dimId, k -> new HashMap<>());

        Set<ChunkPos> oldChunks = existing != null && existing.dimension == level.dimension()
                ? existing.chunks
                : Set.of();

        for (ChunkPos pos : wanted) {
            if (!oldChunks.contains(pos)) {
                addRef(level, counts, pos);
            }
        }
        for (ChunkPos pos : oldChunks) {
            if (!wanted.contains(pos)) {
                releaseRef(level, counts, pos);
            }
        }
        if (existing != null && existing.dimension != level.dimension()) {
            ServerLevel prevLevel = level.getServer().getLevel(existing.dimension);
            if (prevLevel != null) {
                Map<Long, Integer> prevCounts = PINNED_COUNTS.get(existing.dimension.location());
                if (prevCounts != null) {
                    for (ChunkPos pos : existing.chunks) {
                        releaseRef(prevLevel, prevCounts, pos);
                    }
                }
            }
        }

        TRACKED.put(player.getUUID(), new TrackedState(level.dimension(), focus, wanted));

        ChunkTrackingView base = player.getChunkTrackingView();
        if (base instanceof TrueDreamChunkTrackingView wrapper) {
            base = wrapper.delegate();
        }
        ChunkMap chunkMap = ((ServerChunkCache) level.getChunkSource()).chunkMap;
        ((ChunkMapInvoker) chunkMap).sre$applyChunkTrackingView(
                player, new TrueDreamChunkTrackingView(base, wanted));
    }

    public static void untrackPlayer(ServerPlayer player) {
        if (player == null) {
            return;
        }
        TrackedState removed = TRACKED.remove(player.getUUID());
        if (removed != null) {
            ServerLevel targetLevel = player.getServer() == null ? null : player.getServer().getLevel(removed.dimension);
            if (targetLevel != null) {
                Map<Long, Integer> counts = PINNED_COUNTS.get(removed.dimension.location());
                if (counts != null) {
                    for (ChunkPos pos : removed.chunks) {
                        releaseRef(targetLevel, counts, pos);
                    }
                }
            }
        }
        if (player.getChunkTrackingView() instanceof TrueDreamChunkTrackingView wrapper) {
            ChunkMap chunkMap = ((ServerChunkCache) player.serverLevel().getChunkSource()).chunkMap;
            ((ChunkMapInvoker) chunkMap).sre$applyChunkTrackingView(player, wrapper.delegate());
        }
    }

    public static void releaseLevel(ServerLevel level) {
        if (level == null) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            untrackPlayer(player);
        }
        Map<Long, Integer> counts = PINNED_COUNTS.remove(level.dimension().location());
        if (counts != null) {
            for (Long packed : counts.keySet()) {
                ChunkPos pos = new ChunkPos(packed);
                level.getChunkSource().removeRegionTicket(TICKET, pos, 0, pos);
            }
        }
    }

    public static void releaseAll(MinecraftServer server) {
        if (server != null) {
            for (ServerLevel level : server.getAllLevels()) {
                releaseLevel(level);
            }
        }
        PINNED_COUNTS.clear();
        TRACKED.clear();
    }

    private static void addRef(ServerLevel level, Map<Long, Integer> counts, ChunkPos pos) {
        long packed = pos.toLong();
        int next = counts.getOrDefault(packed, 0) + 1;
        counts.put(packed, next);
        if (next == 1) {
            level.getChunkSource().addRegionTicket(TICKET, pos, 0, pos);
        }
    }

    private static void releaseRef(ServerLevel level, Map<Long, Integer> counts, ChunkPos pos) {
        long packed = pos.toLong();
        Integer cur = counts.get(packed);
        if (cur == null) {
            return;
        }
        if (cur <= 1) {
            counts.remove(packed);
            level.getChunkSource().removeRegionTicket(TICKET, pos, 0, pos);
        } else {
            counts.put(packed, cur - 1);
        }
    }
}
