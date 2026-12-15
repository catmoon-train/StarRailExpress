package org.agmas.noellesroles.content.effects;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.mixin.server.ChunkMapInvoker;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.packet.TrueDreamChunkRepairC2SPacket;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 梦境期间由原版定位视图同步缓存中心、增量收发区块，票据只覆盖该视图。 */
public final class TrueDreamChunkLoader {
    // 原版视距 2 含外围邻块，最远延伸 3 格区块，低视距客户端也能完整缓存。
    private static final int VIEW_DISTANCE = 2;
    private static final int MAX_OFFSET_CHUNKS = 20;
    // ChunkHolder.getChunkToSend 需要 BLOCK_TICKING；距离 0 只保证 FULL。
    private static final int TICKET_DISTANCE = 1;
    private static final TicketType<UUID> TICKET = TicketType.create(
            "noellesroles_true_dream", UUID::compareTo, 160);

    private record TrackedState(ServerLevel level, ChunkPos center, ChunkTrackingView view,
                                long lastRepair, long renewed) {}

    private static final Map<UUID, TrackedState> TRACKED = new HashMap<>();

    private TrueDreamChunkLoader() {}

    public static void updateFocus(ServerLevel level, ServerPlayer player, ChunkPos rawCenter) {
        if (level == null || player == null || rawCenter == null || player.serverLevel() != level) return;
        UUID id = player.getUUID();
        TrackedState old = TRACKED.get(id);
        ChunkPos focus = limitFocus(player, rawCenter);
        long now = level.getGameTime();
        if (old != null && old.level == level && old.center.equals(focus)) {
            // 强制定位和缺块重试都会重复上报中心。整块重发会清空已缓存的方块实体。
            maintainTracking(player);
            return;
        }

        ChunkTrackingView view = ChunkTrackingView.of(focus, VIEW_DISTANCE);
        if (old != null && old.level != level) releaseTickets(id, old);
        ChunkTrackingView previous = old != null && old.level == level ? old.view : ChunkTrackingView.EMPTY;
        // 以玩家为票据键，重叠视窗各自释放；跨区块仅变动边缘，不重发交集。
        ChunkTrackingView.difference(previous, view,
                pos -> level.getChunkSource().addRegionTicket(TICKET, pos, TICKET_DISTANCE, id),
                pos -> level.getChunkSource().removeRegionTicket(TICKET, pos, TICKET_DISTANCE, id));
        TRACKED.put(id, new TrackedState(level, focus, view, now, old != null && old.level == level ? old.renewed : now));
        maintainTracking(player);
    }

    /** 仅修复当前梦境视图的缺块，不允许补发请求移动视图或新增票据。 */
    public static void repairMissing(ServerPlayer player, TrueDreamChunkRepairC2SPacket request) {
        UUID id = player.getUUID();
        TrackedState state = TRACKED.get(id);
        if (state == null || state.level != player.serverLevel() || state.center.x != request.chunkX()
                || state.center.z != request.chunkZ() || !state.view.equals(player.getChunkTrackingView())) return;
        long now = state.level.getGameTime();
        if (now - state.lastRepair < 20 || request.mask() <= 0 || request.mask() > 0x1FF) return;
        if (!TrueDreamManager.isImmersed(player) && !DreamLoopManager.active(player)) return;

        TRACKED.put(id, new TrackedState(state.level, state.center, state.view, now, state.renewed));
        // 旁观切换可能重建了客户端缓存，先校正中心，再让原版队列按配额发送。
        player.connection.send(new ClientboundSetChunkCacheCenterPacket(state.center.x, state.center.z));
        var sender = player.connection.chunkSender;
        var map = state.level.getChunkSource().chunkMap;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((request.mask() & TrueDreamChunkRepairC2SPacket.bit(dx, dz)) == 0) continue;
                int x = state.center.x + dx, z = state.center.z + dz;
                long pos = ChunkPos.asLong(x, z);
                if (!state.view.contains(x, z) || sender.isPending(pos)) continue;
                var chunk = map.getChunkToSend(pos);
                if (chunk != null) sender.markChunkPendingToSend(chunk);
            }
        }
    }

    private static ChunkPos limitFocus(ServerPlayer player, ChunkPos requested) {
        // 长地图内允许跨过本体半径，区域外仍受本体或出生房间约束。
        var area = AreasWorldComponent.KEY.get(player.serverLevel()).getPlayArea();
        if (area != null && requested.x >= (Mth.floor(area.minX) >> 4)
                && requested.x <= (Mth.floor(area.maxX) >> 4)
                && requested.z >= (Mth.floor(area.minZ) >> 4)
                && requested.z <= (Mth.floor(area.maxZ) >> 4)) return requested;
        ChunkPos anchor = player.chunkPosition();
        // 死后循环可能从远离死亡点的房间开始。只允许服务端分配的房间作为第二个锚点。
        if (player.isSpectator() && DreamLoopManager.active(player)) {
            Vec3 room = GameUtils.getPlayerRoomSpawnPos(player);
            if (room != null) {
                ChunkPos spawn = new ChunkPos(BlockPos.containing(room));
                if (spawn.getChessboardDistance(requested) < anchor.getChessboardDistance(requested)) {
                    anchor = spawn;
                }
            }
        }
        return new ChunkPos(Mth.clamp(requested.x, anchor.x - MAX_OFFSET_CHUNKS, anchor.x + MAX_OFFSET_CHUNKS),
                Mth.clamp(requested.z, anchor.z - MAX_OFFSET_CHUNKS, anchor.z + MAX_OFFSET_CHUNKS));
    }

    /** 仅接管当前维度的梦境玩家；重新加入或旁观切换清空视图时才重新应用。 */
    public static boolean maintainTracking(ServerPlayer player) {
        TrackedState state = TRACKED.get(player.getUUID());
        if (state == null || state.level != player.serverLevel()) return false;
        long now = state.level.getGameTime();
        if (now - state.renewed >= 60) {
            UUID id = player.getUUID();
            if (!TrueDreamManager.isImmersed(player) && !DreamLoopManager.active(player)) {
                TRACKED.remove(id);
                releaseTickets(id, state);
                return false;
            }
            // 原版每 tick 更新玩家追踪；只续当前视窗，异常中断后票据自行过期。
            state.view.forEach(pos -> state.level.getChunkSource().addRegionTicket(TICKET, pos, TICKET_DISTANCE, id));
            TRACKED.put(id, new TrackedState(state.level, state.center, state.view, state.lastRepair, now));
        }
        if (!state.view.equals(player.getChunkTrackingView())) {
            ((ChunkMapInvoker) state.level.getChunkSource().chunkMap).sre$applyChunkTrackingView(player, state.view);
        }
        return true;
    }

    public static void untrackPlayer(ServerPlayer player) {
        if (player == null) return;
        TrackedState removed = TRACKED.remove(player.getUUID());
        if (removed == null) return;
        releaseTickets(player.getUUID(), removed);
        if (removed.level == player.serverLevel() && !player.hasDisconnected() && !player.isRemoved()) {
            // 已移除接管标记，让原版按当前本体位置和最新视距恢复缓存中心。
            ((ChunkMapInvoker) removed.level.getChunkSource().chunkMap).sre$updateChunkTracking(player);
        }
    }

    private static void releaseTickets(UUID id, TrackedState state) {
        state.view.forEach(pos -> state.level.getChunkSource().removeRegionTicket(TICKET, pos, TICKET_DISTANCE, id));
    }

    public static void releaseLevel(ServerLevel level) {
        if (level == null) return;
        for (ServerPlayer player : level.players()) {
            untrackPlayer(player);
        }
        TRACKED.entrySet().removeIf(entry -> {
            if (entry.getValue().level != level) return false;
            releaseTickets(entry.getKey(), entry.getValue());
            return true;
        });
    }

    public static void releaseAll(MinecraftServer server) {
        if (server != null) {
            for (ServerLevel level : server.getAllLevels()) releaseLevel(level);
        }
        TRACKED.forEach(TrueDreamChunkLoader::releaseTickets);
        TRACKED.clear();
    }
}
