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

package io.wifi.starrailexpress.mapsystem.editor;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.AreasSettingUtils;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.MapManager;
import io.wifi.starrailexpress.game.MapResetManager;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.starrailexpress.game.data.WaypointManager;
import io.wifi.starrailexpress.mapsystem.*;
import io.wifi.starrailexpress.util.WaypointSync;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.utils.MapScanner;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务端权威的地图编辑模式管理器。
 *
 * <p>特性：
 * <ul>
 *   <li>支持随时开启/关闭编辑模式，编辑期间自动追踪世界内所有配置点位、区域、任务点与方块变更；</li>
 *   <li>支持跨服务端重启自动保留编辑状态与未提交草稿（保存于 {@code <world>/sre_map_editor/}）；</li>
 *   <li>支持点位/区域/任务/方块全流程 Undo / Redo；</li>
 *   <li>支持内置方块区域编辑（填充、替换、清空、复制、粘贴、自动贴合边界、还原回已打包方块）；</li>
 *   <li>提交保存时异步将方块 + 配置打包为紧凑 {@code .sremap} 文件并刷新缓存。</li>
 * </ul>
 */
public final class MapEditSessionManager {
    private static final String EDITOR_DIR = "sre_map_editor";
    private static final String ACTIVE_INDEX_FILE = "active_session.json";
    private static final int MAX_REGION_OP_BLOCKS = 65536;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final Map<ResourceKey<Level>, MapEditSession> ACTIVE_SESSIONS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Long> PENDING_AUTOSAVE_AT = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Long> PENDING_BLOCK_SYNC_AT = new ConcurrentHashMap<>();

    private record ActiveIndex(String mapId, String dimension) {
    }

    private MapEditSessionManager() {
    }

    public static MapEditSession getSession(ServerLevel level) {
        return ACTIVE_SESSIONS.get(level.dimension());
    }

    public static boolean isEditing(ServerLevel level) {
        return ACTIVE_SESSIONS.containsKey(level.dimension());
    }

    // ======================== Lifecycle & Restart Persistence ========================

    /** 服务器启动时自动恢复上次未结束的编辑会话（跨重启保留编辑数据）。 */
    public static void onServerStarted(MinecraftServer server) {
        ACTIVE_SESSIONS.clear();
        PENDING_AUTOSAVE_AT.clear();
        PENDING_BLOCK_SYNC_AT.clear();
        Path idxFile = editorDir(server).resolve(ACTIVE_INDEX_FILE);
        if (!Files.isRegularFile(idxFile)) {
            return;
        }
        try {
            ActiveIndex idx = GSON.fromJson(Files.readString(idxFile, StandardCharsets.UTF_8), ActiveIndex.class);
            if (idx == null || idx.mapId == null || idx.mapId.isBlank()) return;
            Path draftFile = draftFile(server, idx.mapId);
            MapEditSession restored = MapEditSession.loadDraftFrom(draftFile);
            if (restored != null) {
                ServerLevel overworld = server.overworld();
                ACTIVE_SESSIONS.put(overworld.dimension(), restored);
                applyDraftToLiveWorldComponent(overworld, restored);
                SRE.LOGGER.info("[MapEditor] Restored persistent edit session for '{}' (origin={}, dirtyMeta={}, dirtyBlocks={})",
                        restored.mapId, restored.origin.toShortString(), restored.dirtyMeta, restored.dirtyBlocks);
            }
        } catch (Exception e) {
            SRE.LOGGER.warn("[MapEditor] Failed to restore edit session on startup", e);
        }
    }

    /** 服务器关闭前立刻落盘所有活跃编辑会话，保证重启零丢失。 */
    public static void onServerStopping(MinecraftServer server) {
        for (Map.Entry<ResourceKey<Level>, MapEditSession> entry : ACTIVE_SESSIONS.entrySet()) {
            try {
                MapEditSession session = entry.getValue();
                session.saveDraftTo(draftFile(server, session.mapId));
                saveActiveIndex(server, session.mapId, entry.getKey().location().toString());
            } catch (Exception e) {
                SRE.LOGGER.error("[MapEditor] Failed to flush edit session on shutdown", e);
            }
        }
        ACTIVE_SESSIONS.clear();
        PENDING_AUTOSAVE_AT.clear();
        PENDING_BLOCK_SYNC_AT.clear();
    }

    /** 定时处理防抖自动落盘与批量方块变动同步。 */
    public static void tick(MinecraftServer server) {
        long now = System.currentTimeMillis();
        for (Map.Entry<ResourceKey<Level>, Long> entry : PENDING_AUTOSAVE_AT.entrySet()) {
            if (now >= entry.getValue()) {
                PENDING_AUTOSAVE_AT.remove(entry.getKey());
                MapEditSession session = ACTIVE_SESSIONS.get(entry.getKey());
                if (session != null) {
                    persistAsync(server, session, entry.getKey().location().toString());
                }
            }
        }
        for (Map.Entry<ResourceKey<Level>, Long> entry : PENDING_BLOCK_SYNC_AT.entrySet()) {
            if (now >= entry.getValue()) {
                PENDING_BLOCK_SYNC_AT.remove(entry.getKey());
                ServerLevel level = server.getLevel(entry.getKey());
                MapEditSession session = ACTIVE_SESSIONS.get(entry.getKey());
                if (level != null && session != null) {
                    broadcastState(level, session, "");
                }
            }
        }
    }

    /** 管理员重连或加入世界时自动恢复其客户端 3D 编辑模式视图。 */
    public static void onPlayerJoin(ServerPlayer player) {
        if (!player.hasPermissions(2)) return;
        ServerLevel level = player.serverLevel();
        MapEditSession session = ACTIVE_SESSIONS.get(level.dimension());
        if (session != null) {
            sendState(player, session, "已自动恢复上次未退出的地图编辑会话: " + session.mapId);
        }
    }

    /**
     * 监听编辑模式期间世界内的任意方块变动（创造模式搭/拆、/fill、/setblock 等），
     * 自动标记当前地图方块已修改并延迟防抖同步与落盘。
     */
    public static void onBlockChanged(ServerLevel level, BlockPos pos, BlockState previous, BlockState next) {
        if (FastMapPaster.isPastingInternal()) return;
        MapEditSession session = ACTIVE_SESSIONS.get(level.dimension());
        if (session == null) return;
        if (SREGameWorldComponent.KEY.get(level).isRunning()) return;

        AABB watchBox = computeEditWatchBounds(session);
        if (watchBox.contains(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)) {
            session.markBlockDirty(1);
            scheduleAutosave(level);
            PENDING_BLOCK_SYNC_AT.putIfAbsent(level.dimension(), System.currentTimeMillis() + 350L);
        }
    }

    // ======================== Session Start / Stop / Save / Discard ========================

    public enum ConflictPolicy {
        PROMPT,
        SAVE_AND_CLEAR_OLD,
        CLEAR_OLD_NO_SAVE,
        USE_SAFE_ORIGIN,
        FORCE
    }

    /** 进入指定地图的编辑模式（默认使用配置内坐标投放，并自动防重叠、切创造、发编辑杖）。 */
    public static void startEdit(ServerLevel level, ServerPlayer requester, String rawMapId, BlockPos customOrigin,
                                 boolean restoreExistingDraft) {
        startEdit(level, requester, rawMapId, customOrigin, restoreExistingDraft, ConflictPolicy.PROMPT);
    }

    public static void startEdit(ServerLevel level, ServerPlayer requester, String rawMapId, BlockPos customOrigin,
                                 boolean restoreExistingDraft, ConflictPolicy policy) {
        if (SREGameWorldComponent.KEY.get(level).isRunning()) {
            notifyError(requester, "对局运行中无法开启地图编辑模式");
            return;
        }
        String mapId;
        try {
            mapId = MapPackageRepository.normalizeMapId(rawMapId);
        } catch (Exception e) {
            notifyError(requester, "无效地图名: " + e.getMessage());
            return;
        }

        // 1. 若有未提交的重启保留草稿且目标原点未强制变更，直接恢复
        Path existingDraftPath = draftFile(level.getServer(), mapId);
        if (restoreExistingDraft && customOrigin == null && Files.isRegularFile(existingDraftPath)) {
            try {
                MapEditSession restored = MapEditSession.loadDraftFrom(existingDraftPath);
                if (restored != null) {
                    AABB restoredBounds = MapPlacementRegistry.computeWorldBounds(restored.draft, restored.origin);
                    if (handleConflictOrContinue(level, requester, mapId, restored.origin, restoredBounds, true, policy,
                            resolvedOrigin -> {
                                prepareEditorPlayer(level, requester, restored.draft, resolvedOrigin);
                                activateSession(level, restored, "已恢复持久化的编辑草稿: " + mapId);
                            })) {
                        return;
                    }
                    return;
                }
            } catch (Exception e) {
                SRE.LOGGER.warn("[MapEditor] Existing draft corrupted, rebuilding from map source", e);
            }
        }

        // 2. 尝试从 .sremap 异步读取并按配置原点投放进世界
        if (MapPackageRepository.hasPackage(level.getServer(), mapId)) {
            MapPackageRepository.loadPackageAsync(level.getServer(), mapId).whenComplete((opt, err) ->
                    level.getServer().execute(() -> {
                        if (err != null || opt.isEmpty()) {
                            notifyError(requester, "读取地图包失败: " + mapId);
                            return;
                        }
                        MapPackageCodec.MapPackage pkg = opt.get();
                        BlockPos targetOrigin = customOrigin != null
                                ? customOrigin.immutable()
                                : (MapPackageLoader.getCustomOriginOverride(mapId) != null
                                ? MapPackageLoader.getCustomOriginOverride(mapId)
                                : pkg.manifest().defaultOrigin.toBlockPos());
                        AABB targetBounds = MapPlacementRegistry.computeWorldBounds(pkg.manifest(), targetOrigin);

                        handleConflictOrContinue(level, requester, mapId, targetOrigin, targetBounds, true, policy,
                                finalOrigin -> deployPackageAndStartEdit(level, requester, mapId, pkg, finalOrigin));
                    }));
            return;
        }

        // 3. 旧版 JSON 或全新空白地图
        boolean loadedLegacy = MapManager.loadLegacyJsonMap(level, mapId);
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        if (!loadedLegacy) {
            areas.mapName = mapId;
            BlockPos o = customOrigin != null ? customOrigin.immutable()
                    : (requester != null ? requester.blockPosition() : new BlockPos(0, 64, 0));
            areas.setPlayArea(new AABB(o.getX(), o.getY(), o.getZ(), o.getX() + 32, o.getY() + 16, o.getZ() + 32));
            areas.setResetPasteArea(new AABB(o.getX(), o.getY(), o.getZ(), o.getX() + 32, o.getY() + 16, o.getZ() + 32));
            areas.setResetTemplateArea(new AABB(0, 0, 0, 0, 0, 0));
            areas.setSpectatorSpawnPos(new AreasWorldComponent.PosWithOrientation(o.getX() + 16.5, o.getY() + 8, o.getZ() + 16.5, 0f, 0f));
            areas.setRoomCount(1);
            areas.getRoomPositions().clear();
            areas.setRoomPosition(1, new net.minecraft.world.phys.Vec3(o.getX() + 4.5, o.getY() + 1, o.getZ() + 4.5));
        }
        MapConfig.MapEntry vote = MapManager.getVoteMapInfo(level, mapId);
        MapPackageManifest local = MapPackageManifest.fromWorldComponent(
                mapId, areas, vote, GameUtils.resetPoints, GameUtils.taskBlocks,
                WaypointManager.get(level).getWaypointsByPath(mapId));
        BlockPos origin = customOrigin != null ? customOrigin.immutable() : local.defaultOrigin.toBlockPos();
        AABB bounds = MapPlacementRegistry.computeWorldBounds(local, origin);

        handleConflictOrContinue(level, requester, mapId, origin, bounds, true, policy, finalOrigin -> {
            MapPackageManifest worldDraft = local.resolveToWorld(finalOrigin);
            MapEditSession session = new MapEditSession(mapId, finalOrigin, worldDraft);
            MapPlacementRegistry.register(level.getServer(), level.dimension().location().toString(),
                    mapId, finalOrigin, MapPlacementRegistry.computeWorldBounds(worldDraft, finalOrigin), false, false);
            prepareEditorPlayer(level, requester, worldDraft, finalOrigin);
            activateSession(level, session, (loadedLegacy ? "已从旧版配置进入编辑模式: " : "已新建地图编辑会话: ") + mapId);
        });
    }

    private static void deployPackageAndStartEdit(ServerLevel level, ServerPlayer requester, String mapId,
                                                  MapPackageCodec.MapPackage pkg, BlockPos targetOrigin) {
        MapPackageManifest worldDraft = pkg.manifest().resolveToWorld(targetOrigin);
        MapEditSession session = new MapEditSession(mapId, targetOrigin, worldDraft);
        AABB finalBounds = MapPlacementRegistry.computeWorldBounds(pkg.manifest(), targetOrigin);
        String dim = level.dimension().location().toString();

        if (pkg.hasBlocks()) {
            notifyInfo(requester, "正在将地图 " + mapId + " 投放到坐标 " + targetOrigin.toShortString() + " ...");
            FastMapPaster.pastePayloadAsync(level, pkg.blocks(), targetOrigin, true)
                    .whenComplete((stats, pasteErr) -> level.getServer().execute(() -> {
                        MapPlacementRegistry.register(level.getServer(), dim, mapId, targetOrigin, finalBounds, false, true);
                        prepareEditorPlayer(level, requester, worldDraft, targetOrigin);
                        String msg = pasteErr != null
                                ? "已进入编辑模式（方块投放失败: " + pasteErr.getMessage() + "）"
                                : String.format(Locale.ROOT,
                                "已在配置坐标 (%d,%d,%d) 放下地图 %s（变更 %d 方块, %dms），可直接使用创造模式编辑！",
                                targetOrigin.getX(), targetOrigin.getY(), targetOrigin.getZ(),
                                mapId, stats.blocksChanged(), stats.elapsedMs());
                        activateSession(level, session, msg);
                    }));
        } else {
            MapPlacementRegistry.register(level.getServer(), dim, mapId, targetOrigin, finalBounds, false, true);
            prepareEditorPlayer(level, requester, worldDraft, targetOrigin);
            activateSession(level, session, "已进入编辑模式: " + mapId + " @ " + targetOrigin.toShortString());
        }
    }

    /** 自动将编辑者切入创造模式、发放地图编辑杖并在距离过远时传送至地图内。 */
    private static void prepareEditorPlayer(ServerLevel level, ServerPlayer player, MapPackageManifest worldDraft, BlockPos origin) {
        if (player == null) return;
        if (player.gameMode.getGameModeForPlayer() != GameType.CREATIVE) {
            player.setGameMode(GameType.CREATIVE);
        }
        giveEditorWandIfMissing(player);
        // 若玩家距离地图中心超过 64 格，自动传送到地图内方便直接编辑
        AABB area = !MapPackageManifest.isDegenerate(worldDraft.playArea.toAABB())
                ? worldDraft.playArea.toAABB()
                : new AABB(origin.getX(), origin.getY(), origin.getZ(), origin.getX() + 16, origin.getY() + 8, origin.getZ() + 16);
        var center = area.getCenter();
        if (player.position().distanceToSqr(center) > 64.0 * 64.0) {
            double tx = worldDraft.spectatorSpawnPos != null && area.contains(
                    worldDraft.spectatorSpawnPos.x, worldDraft.spectatorSpawnPos.y, worldDraft.spectatorSpawnPos.z)
                    ? worldDraft.spectatorSpawnPos.x : center.x;
            double ty = worldDraft.spectatorSpawnPos != null && area.contains(
                    worldDraft.spectatorSpawnPos.x, worldDraft.spectatorSpawnPos.y, worldDraft.spectatorSpawnPos.z)
                    ? worldDraft.spectatorSpawnPos.y : Math.max(area.minY + 2, center.y);
            double tz = worldDraft.spectatorSpawnPos != null && area.contains(
                    worldDraft.spectatorSpawnPos.x, worldDraft.spectatorSpawnPos.y, worldDraft.spectatorSpawnPos.z)
                    ? worldDraft.spectatorSpawnPos.z : center.z;
            player.teleportTo(level, tx, ty, tz, player.getYRot(), player.getXRot());
        }
    }

    public static void giveEditorWandIfMissing(ServerPlayer player) {
        if (player == null) return;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).is(TMMItems.MAP_EDITOR_WAND)) {
                return;
            }
        }
        player.addItem(new ItemStack(TMMItems.MAP_EDITOR_WAND));
    }

    /**
     * 核心防重叠守卫：若目标包围盒与世界内其他已投放地图重叠，按策略阻止并下发冲突弹窗，或自动保存/清除旧地图后放行。
     */
    public static boolean handleConflictOrContinue(
            ServerLevel level,
            ServerPlayer requester,
            String targetMapId,
            BlockPos desiredOrigin,
            AABB desiredBounds,
            boolean forEditMode,
            ConflictPolicy policy,
            java.util.function.Consumer<BlockPos> onProceed) {
        String dim = level.dimension().location().toString();
        List<MapPlacementRegistry.PlacedMapRecord> conflicts = MapPlacementRegistry.findOverlaps(dim, targetMapId, desiredBounds);

        // 也检查当前正在编辑的另一张地图（防止还没注册时重叠）
        MapEditSession active = ACTIVE_SESSIONS.get(level.dimension());
        if (active != null && !active.mapId.equals(targetMapId)) {
            AABB activeBounds = MapPlacementRegistry.computeWorldBounds(active.draft, active.origin);
            if (MapPlacementRegistry.boxesOverlapInclusive(desiredBounds, activeBounds)) {
                boolean alreadyListed = conflicts.stream().anyMatch(c -> c.mapId.equals(active.mapId));
                if (!alreadyListed) {
                    List<MapPlacementRegistry.PlacedMapRecord> expanded = new ArrayList<>(conflicts);
                    expanded.add(new MapPlacementRegistry.PlacedMapRecord(
                            active.mapId, dim, active.origin, activeBounds, active.dirtyMeta || active.dirtyBlocks, true));
                    conflicts = expanded;
                }
            }
        }

        if (conflicts.isEmpty() || policy == ConflictPolicy.FORCE) {
            onProceed.accept(desiredOrigin);
            return true;
        }

        int sizeX = Math.max(16, (int) Math.ceil(desiredBounds.maxX - desiredBounds.minX) + 1);
        int sizeY = Math.max(8, (int) Math.ceil(desiredBounds.maxY - desiredBounds.minY) + 1);
        int sizeZ = Math.max(16, (int) Math.ceil(desiredBounds.maxZ - desiredBounds.minZ) + 1);
        BlockPos safeOrigin = MapPlacementRegistry.suggestSafeOrigin(dim, targetMapId, desiredOrigin, sizeX, sizeY, sizeZ, 32);

        if (policy == ConflictPolicy.USE_SAFE_ORIGIN) {
            notifyInfo(requester, "已自动避开重叠，改投放到安全坐标: " + safeOrigin.toShortString());
            onProceed.accept(safeOrigin);
            return true;
        }

        if (policy == ConflictPolicy.SAVE_AND_CLEAR_OLD || policy == ConflictPolicy.CLEAR_OLD_NO_SAVE) {
            boolean saveFirst = (policy == ConflictPolicy.SAVE_AND_CLEAR_OLD);
            clearConflictingMapsThenProceed(level, requester, conflicts, saveFirst, () -> onProceed.accept(desiredOrigin));
            return true;
        }

        // PROMPT 模式：阻止重叠，发包给工作台弹出交互式冲突解决面板 + 聊天提示
        List<String> conflictIds = conflicts.stream().map(c -> c.mapId).toList();
        String summary = String.format(Locale.ROOT,
                "坐标 (%d,%d,%d) 与已投放旧地图 [%s] 重叠！请选择保存/清除旧地图或改放安全坐标 (%d,%d,%d)。",
                desiredOrigin.getX(), desiredOrigin.getY(), desiredOrigin.getZ(),
                String.join(", ", conflictIds),
                safeOrigin.getX(), safeOrigin.getY(), safeOrigin.getZ());
        notifyError(requester, summary);
        if (requester != null) {
            ServerPlayNetworking.send(requester, new MapEditorNetwork.MapOverlapConflictS2CPayload(
                    targetMapId, desiredOrigin, safeOrigin, forEditMode, conflictIds, summary));
        }
        return false;
    }

    private static void clearConflictingMapsThenProceed(
            ServerLevel level,
            ServerPlayer requester,
            List<MapPlacementRegistry.PlacedMapRecord> conflicts,
            boolean saveFirst,
            Runnable onAllCleared) {
        java.util.concurrent.CompletableFuture<Void> chain = java.util.concurrent.CompletableFuture.completedFuture(null);
        for (MapPlacementRegistry.PlacedMapRecord conflict : conflicts) {
            chain = chain.thenCompose(ignored -> clearPlacedMapAsync(level, requester, conflict.mapId, saveFirst).thenApply(r -> null));
        }
        chain.whenComplete((ignored, err) -> level.getServer().execute(onAllCleared));
    }

    /** 保存指定已投放地图当前世界内的方块与配置到 {@code .sremap}。 */
    public static java.util.concurrent.CompletableFuture<MapPackageRepository.OperationResult> savePlacedMapAsync(
            ServerLevel level, ServerPlayer requester, String mapId) {
        MapEditSession active = ACTIVE_SESSIONS.get(level.dimension());
        if (active != null && active.mapId.equals(mapId)) {
            java.util.concurrent.CompletableFuture<MapPackageRepository.OperationResult> fut = new java.util.concurrent.CompletableFuture<>();
            AABB pasteBox = active.draft.resetPasteArea.toAABB();
            AABB capture = !MapPackageManifest.isDegenerate(pasteBox) ? pasteBox : active.draft.playArea.toAABB();
            BlockPos minP = BlockPos.containing(capture.getMinPosition());
            BlockPos maxP = BlockPos.containing(capture.getMaxPosition());
            BoundingBox box = BoundingBox.fromCorners(minP, maxP);
            active.origin = minP.immutable();
            active.draft.defaultOrigin = MapPackageManifest.IntPos.from(minP);
            rescanIntoSession(level, active, true);
            MapPackageManifest local = active.toLocalManifestForSave();
            FastMapPaster.captureRegionAsync(level, box)
                    .thenCompose(payload -> MapPackageRepository.savePackageAsync(level.getServer(), local, payload, true, true, false))
                    .whenComplete((res, err) -> {
                        if (err != null) fut.complete(MapPackageRepository.OperationResult.fail(mapId, err.getMessage()));
                        else {
                            level.getServer().execute(() -> {
                                active.dirtyMeta = false;
                                active.dirtyBlocks = false;
                                active.dirtyBlockCount = 0;
                                MapPlacementRegistry.markDirty(level.getServer(), level.dimension().location().toString(), mapId, false);
                                notifySuccess(requester, "已保存旧地图 " + mapId + ": " + res.message());
                            });
                            fut.complete(res);
                        }
                    });
            return fut;
        }
        // 若不是当前编辑会话，从已登记的摆放区域直接捕获并更新已有 .sremap（或新建）
        String dim = level.dimension().location().toString();
        MapPlacementRegistry.PlacedMapRecord rec = MapPlacementRegistry.get(dim, mapId);
        if (rec == null) {
            return java.util.concurrent.CompletableFuture.completedFuture(
                    MapPackageRepository.OperationResult.fail(mapId, "未找到已投放地图记录: " + mapId));
        }
        return MapPackageRepository.loadPackageAsync(level.getServer(), mapId).thenCompose(opt -> {
            MapPackageManifest base = opt.map(p -> p.manifest().copy()).orElseGet(() -> {
                MapPackageManifest m = new MapPackageManifest().ensureDefaults();
                m.id = mapId;
                m.defaultOrigin = MapPackageManifest.IntPos.from(rec.originPos());
                return m;
            });
            BoundingBox box = rec.blockBox();
            return FastMapPaster.captureRegionAsync(level, box)
                    .thenCompose(payload -> MapPackageRepository.savePackageAsync(level.getServer(), base, payload, true, true, false))
                    .whenComplete((res, err) -> level.getServer().execute(() -> {
                        if (res != null && res.success()) {
                            MapPlacementRegistry.markDirty(level.getServer(), dim, mapId, false);
                            notifySuccess(requester, "已保存旧地图 " + mapId + ": " + res.message());
                        }
                    }));
        });
    }

    /** 极速清除指定已投放地图在世界中的方块（可选先保存为 .sremap），并注销其占用范围与草稿。 */
    public static java.util.concurrent.CompletableFuture<Boolean> clearPlacedMapAsync(
            ServerLevel level, ServerPlayer requester, String mapId, boolean saveFirst) {
        String dim = level.dimension().location().toString();
        MapEditSession active = ACTIVE_SESSIONS.get(level.dimension());
        MapPlacementRegistry.PlacedMapRecord rec = MapPlacementRegistry.get(dim, mapId);

        BoundingBox boxToClear = null;
        if (rec != null) {
            boxToClear = rec.blockBox();
        } else if (active != null && active.mapId.equals(mapId)) {
            AABB b = MapPlacementRegistry.computeWorldBounds(active.draft, active.origin);
            boxToClear = new BoundingBox(
                    (int) Math.floor(b.minX), (int) Math.floor(b.minY), (int) Math.floor(b.minZ),
                    (int) Math.floor(b.maxX), (int) Math.floor(b.maxY), (int) Math.floor(b.maxZ));
        }

        if (boxToClear == null) {
            notifyError(requester, "未找到地图 " + mapId + " 在世界中的占用范围");
            return java.util.concurrent.CompletableFuture.completedFuture(false);
        }

        BoundingBox finalBox = boxToClear;
        java.util.concurrent.CompletableFuture<Void> prep = saveFirst
                ? savePlacedMapAsync(level, requester, mapId).thenApply(r -> null)
                : java.util.concurrent.CompletableFuture.completedFuture(null);

        return prep.thenCompose(ignored -> {
            notifyInfo(requester, "正在极速清空旧地图 " + mapId + " 的世界方块 ...");
            return FastMapPaster.clearRegionAsync(level, finalBox, true);
        }).thenApply(stats -> {
            level.getServer().execute(() -> {
                MapPlacementRegistry.unregister(level.getServer(), dim, mapId);
                if (active != null && active.mapId.equals(mapId)) {
                    ACTIVE_SESSIONS.remove(level.dimension());
                    clearActiveIndexAsync(level.getServer());
                    if (!saveFirst) deleteDraftAsync(level.getServer(), mapId);
                    broadcastInactive(level, "已清空并退出旧地图 " + mapId);
                }
                notifySuccess(requester, String.format(Locale.ROOT,
                        "已清除旧地图 %s（清空 %d 方块, 耗时 %dms）", mapId, stats.blocksChanged(), stats.elapsedMs()));
            });
            return true;
        });
    }

    private static void activateSession(ServerLevel level, MapEditSession session, String message) {
        ACTIVE_SESSIONS.put(level.dimension(), session);
        applyDraftToLiveWorldComponent(level, session);
        persistAsync(level.getServer(), session, level.dimension().location().toString());
        broadcastState(level, session, message);
    }

    public static void stopEdit(ServerLevel level, ServerPlayer requester, boolean keepDraftOnDisk) {
        MapEditSession session = ACTIVE_SESSIONS.remove(level.dimension());
        PENDING_AUTOSAVE_AT.remove(level.dimension());
        PENDING_BLOCK_SYNC_AT.remove(level.dimension());
        if (session == null) {
            notifyInfo(requester, "当前未处于地图编辑模式");
            return;
        }
        if (keepDraftOnDisk) {
            persistAsync(level.getServer(), session, null);
        } else {
            deleteDraftAsync(level.getServer(), session.mapId);
        }
        clearActiveIndexAsync(level.getServer());
        broadcastInactive(level, keepDraftOnDisk ? "已退出编辑模式（未提交草稿已保留）" : "已退出编辑模式");
    }

    /** 异步打包当前编辑会话的方块 + 配置到 {@code .sremap} 并同步至运行环境。 */
    public static void saveAndPack(ServerLevel level, ServerPlayer requester, String overrideMapId, boolean alsoGlobal) {
        MapEditSession session = ACTIVE_SESSIONS.get(level.dimension());
        if (session == null) {
            notifyError(requester, "当前未开启地图编辑模式");
            return;
        }
        if (overrideMapId != null && !overrideMapId.isBlank()) {
            try {
                session.mapId = MapPackageRepository.normalizeMapId(overrideMapId);
                session.draft.id = session.mapId;
            } catch (Exception e) {
                notifyError(requester, "地图名称无效: " + e.getMessage());
                return;
            }
        }

        applyDraftToLiveWorldComponent(level, session);
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);

        // 确定打包的方块包围盒（优先 resetPasteArea，退回 playArea）
        AABB pasteBox = session.draft.resetPasteArea.toAABB();
        AABB captureAabb = !MapPackageManifest.isDegenerate(pasteBox) ? pasteBox : session.draft.playArea.toAABB();

        if (MapPackageManifest.isDegenerate(captureAabb)) {
            MapPackageManifest localManifest = session.toLocalManifestForSave();
            MapPackageRepository.savePackageAsync(level.getServer(), localManifest, null, true, true, alsoGlobal)
                    .whenComplete((res, err) -> finishSave(level, session, requester, res, err));
            return;
        }

        BlockPos minP = BlockPos.containing(captureAabb.getMinPosition());
        BlockPos maxP = BlockPos.containing(captureAabb.getMaxPosition());
        BoundingBox box = BoundingBox.fromCorners(minP, maxP);

        // 以捕获区域最小角对齐原点，并保留手动编辑过的自定义任务点
        session.origin = minP.immutable();
        session.draft.defaultOrigin = MapPackageManifest.IntPos.from(minP);
        rescanIntoSession(level, session, true);

        MapPackageManifest localManifest = session.toLocalManifestForSave();
        localManifest.resetTemplateArea = new MapPackageManifest.BoxData(0, 0, 0,
                box.getXSpan() - 1, box.getYSpan() - 1, box.getZSpan() - 1);
        localManifest.resetPasteArea = new MapPackageManifest.BoxData(0, 0, 0,
                box.getXSpan() - 1, box.getYSpan() - 1, box.getZSpan() - 1);

        notifyInfo(requester, "正在异步捕获并压缩打包 " + session.mapId + " ...");
        FastMapPaster.captureRegionAsync(level, box)
                .thenCompose(payload -> MapPackageRepository.savePackageAsync(
                        level.getServer(), localManifest, payload, true, true, alsoGlobal))
                .whenComplete((res, err) -> finishSave(level, session, requester, res, err));
    }

    private static void finishSave(ServerLevel level, MapEditSession session, ServerPlayer requester,
                                   MapPackageRepository.OperationResult res, Throwable err) {
        level.getServer().execute(() -> {
            if (err != null || res == null || !res.success()) {
                String msg = err != null ? err.getMessage() : (res != null ? res.message() : "未知错误");
                notifyError(requester, "打包保存失败: " + msg);
                broadcastState(level, session, "保存失败: " + msg);
                return;
            }
            session.dirtyMeta = false;
            session.dirtyBlocks = false;
            session.dirtyBlockCount = 0;
            session.touch();
            MapPackageLoader.tryLoadPackageConfigSync(level, session.mapId, session.origin);
            persistAsync(level.getServer(), session, level.dimension().location().toString());
            notifySuccess(requester, res.message());
            broadcastState(level, session, res.message());
            pushMapListToEditors(level);
        });
    }

    public static void discardDraft(ServerLevel level, ServerPlayer requester, boolean alsoRevertBlocks) {
        MapEditSession session = ACTIVE_SESSIONS.get(level.dimension());
        if (session == null) {
            notifyError(requester, "当前未开启地图编辑模式");
            return;
        }
        String id = session.mapId;
        BlockPos origin = session.origin;
        deleteDraftAsync(level.getServer(), id);
        if (alsoRevertBlocks && MapPackageRepository.hasPackage(level.getServer(), id)) {
            MapPackageLoader.loadMapAsync(level, id, origin, true, true).whenComplete((r, err) ->
                    level.getServer().execute(() -> {
                        startEdit(level, requester, id, origin, false);
                    }));
        } else {
            startEdit(level, requester, id, origin, false);
        }
    }

    // ======================== Action Dispatcher ========================

    public static void handleAction(ServerPlayer player, MapEditorNetwork.MapEditorActionC2SPayload action) {
        if (player == null || !player.hasPermissions(2)) {
            if (player != null) {
                player.displayClientMessage(Component.translatable("sre.command.permission_denied")
                        .withStyle(ChatFormatting.RED), false);
            }
            return;
        }
        ServerLevel level = player.serverLevel();
        switch (action.action()) {
            case REQUEST_STATE -> {
                MapEditSession s = ACTIVE_SESSIONS.get(level.dimension());
                if (s != null) sendState(player, s, "");
                else ServerPlayNetworking.send(player, MapEditorNetwork.MapEditorStateS2CPayload.inactive(""));
            }
            case REQUEST_MAP_LIST -> MapPackageRepository.listAllMapsAsync(level.getServer())
                    .thenAccept(list -> level.getServer().execute(() ->
                            ServerPlayNetworking.send(player, new MapEditorNetwork.MapPackageListS2CPayload(list))));
            case START_EDIT -> {
                BlockPos custom = action.intParam() == 1
                        ? BlockPos.containing(action.x(), action.y(), action.z()) : null;
                startEdit(level, player, action.targetId(), custom, action.intParam() != 2);
            }
            case CREATE_NEW_MAP -> {
                BlockPos o = BlockPos.containing(action.x(), action.y(), action.z());
                startEdit(level, player, action.targetId(), o, false);
            }
            case STOP_EDIT -> stopEdit(level, player, action.intParam() != 0);
            case STOP_EDIT_AND_CLEAR -> {
                MapEditSession s = ACTIVE_SESSIONS.get(level.dimension());
                if (s != null) {
                    clearPlacedMapAsync(level, player, s.mapId, action.intParam() == 1);
                } else {
                    notifyInfo(player, "当前未处于地图编辑模式");
                }
            }
            case GIVE_EDITOR_WAND -> {
                if (player.gameMode.getGameModeForPlayer() != GameType.CREATIVE) {
                    player.setGameMode(GameType.CREATIVE);
                }
                giveEditorWandIfMissing(player);
                notifySuccess(player, "已发放地图编辑杖并切换到创造模式");
            }
            case RESOLVE_CONFLICT -> {
                ConflictPolicy p = parseConflictPolicy(action.paramA());
                BlockPos targetOrigin = BlockPos.containing(action.x(), action.y(), action.z());
                boolean forEdit = action.intParam() == 1;
                if (forEdit) {
                    startEdit(level, player, action.targetId(),
                            p == ConflictPolicy.USE_SAFE_ORIGIN ? targetOrigin : null, false, p);
                } else {
                    loadMapWithOverlapGuard(level, player, action.targetId(), targetOrigin, true, p);
                }
            }
            case CLEAR_PLACED_MAP -> clearPlacedMapAsync(level, player, action.targetId(), action.intParam() == 1);
            case SAVE_PLACED_MAP -> savePlacedMapAsync(level, player, action.targetId());
            case CLEANUP_LEGACY_DATA -> MapPackageRepository.cleanupLegacyFilesAsync(level.getServer(), action.targetId())
                    .whenComplete((res, err) -> level.getServer().execute(() -> {
                        if (err != null || !res.success()) notifyError(player, res != null ? res.message() : "清理失败");
                        else {
                            notifySuccess(player, res.message());
                            pushMapListToEditors(level);
                        }
                    }));
            case SAVE_AND_PACK -> saveAndPack(level, player, action.targetId(), action.intParam() == 1);
            case DISCARD_DRAFT -> discardDraft(level, player, action.intParam() == 1);
            case LOAD_MAP_AT -> {
                BlockPos origin = action.intParam() == 1
                        ? BlockPos.containing(action.x(), action.y(), action.z()) : null;
                boolean paste = !"config_only".equals(action.paramA());
                loadMapWithOverlapGuard(level, player, action.targetId(), origin, paste, ConflictPolicy.PROMPT);
            }
            case EXPORT_MAP -> MapPackageRepository.exportPackageAsync(level.getServer(), action.targetId(), action.intParam() == 1)
                    .whenComplete((res, err) -> level.getServer().execute(() -> {
                        if (err != null || !res.success()) notifyError(player, res != null ? res.message() : "导出失败");
                        else notifySuccess(player, res.message());
                    }));
            case IMPORT_MAP -> {
                BlockPos customOrigin = action.intParam() == 1
                        ? BlockPos.containing(action.x(), action.y(), action.z()) : null;
                boolean overwrite = "force".equalsIgnoreCase(action.paramB());
                MapPackageRepository.importPackageAsync(level.getServer(), action.paramA(), action.targetId(), customOrigin, overwrite)
                        .whenComplete((res, err) -> level.getServer().execute(() -> {
                            if (err != null || !res.success()) notifyError(player, res != null ? res.message() : "导入失败");
                            else {
                                notifySuccess(player, res.message());
                                pushMapListToEditors(level);
                            }
                        }));
            }
            case MIGRATE_LEGACY -> MapPackageRepository.migrateLegacyMapAsync(level, action.targetId(), true)
                    .whenComplete((res, err) -> level.getServer().execute(() -> {
                        if (err != null || !res.success()) notifyError(player, res != null ? res.message() : "迁移失败");
                        else {
                            notifySuccess(player, res.message());
                            pushMapListToEditors(level);
                        }
                    }));
            default -> handleSessionAction(level, player, action);
        }
    }

    private static void handleSessionAction(ServerLevel level, ServerPlayer player,
                                            MapEditorNetwork.MapEditorActionC2SPayload action) {
        MapEditSession session = ACTIVE_SESSIONS.get(level.dimension());
        if (session == null) {
            notifyError(player, "请先开启地图编辑模式");
            return;
        }
        String feedback = "";
        switch (action.action()) {
            case SELECT -> {
                session.selectedId = action.targetId();
                session.touch();
            }
            case UNDO -> feedback = performUndo(level, session);
            case REDO -> feedback = performRedo(level, session);
            case MOVE_POINT -> feedback = applyMovePoint(session, action.targetId(), action.x(), action.y(), action.z());
            case SET_ORIENTED_POINT -> feedback = applySetOrientedPoint(session, action.targetId(),
                    action.x(), action.y(), action.z(), action.yaw(), action.pitch());
            case SET_AREA -> feedback = applySetArea(session, action.targetId(),
                    action.x(), action.y(), action.z(), action.x2(), action.y2(), action.z2());
            case MOVE_AREA -> feedback = applyMoveArea(session, action.targetId(), action.x(), action.y(), action.z());
            case SET_ORIGIN -> feedback = applySetOrigin(session,
                    BlockPos.containing(action.x(), action.y(), action.z()), action.intParam() == 1);
            case ADD_ROOM -> {
                session.pushManifestUndo("添加房间出生点");
                int roomId = action.intParam() > 0 ? action.intParam() : nextFreeRoomId(session.draft);
                session.draft.roomPositions.put(roomId, new MapPackageManifest.Vec3Data(action.x(), action.y(), action.z()));
                if (roomId > session.draft.roomCount) session.draft.roomCount = roomId;
                session.selectedId = "room:" + roomId;
                feedback = "已添加房间 #" + roomId;
            }
            case REMOVE_ROOM -> {
                int roomId = action.intParam();
                if (session.draft.roomPositions.containsKey(roomId)) {
                    session.pushManifestUndo("删除房间 #" + roomId);
                    session.draft.roomPositions.remove(roomId);
                    feedback = "已移除房间 #" + roomId;
                }
            }
            case SET_ROOM_COUNT -> {
                session.pushManifestUndo("设置房间数量");
                session.draft.roomCount = Math.max(1, action.intParam());
                feedback = "房间数量已设为 " + session.draft.roomCount;
            }
            case ADD_TASK -> {
                session.pushManifestUndo("添加任务点");
                MapPackageManifest.TaskPointEntry tp = new MapPackageManifest.TaskPointEntry(
                        (int) Math.floor(action.x()), (int) Math.floor(action.y()), (int) Math.floor(action.z()),
                        Math.max(1, action.intParam()), action.paramA(), true);
                tp.minigameId = action.paramB();
                session.draft.taskPoints.add(tp);
                session.selectedId = "task:" + (session.draft.taskPoints.size() - 1);
                feedback = "已添加自定义任务点 (类型 " + tp.taskType + ")";
            }
            case UPDATE_TASK -> {
                int idx = parseSuffixIndex(action.targetId(), "task:");
                if (idx >= 0 && idx < session.draft.taskPoints.size()) {
                    session.pushManifestUndo("修改任务点 #" + idx);
                    MapPackageManifest.TaskPointEntry tp = session.draft.taskPoints.get(idx);
                    tp.x = (int) Math.floor(action.x());
                    tp.y = (int) Math.floor(action.y());
                    tp.z = (int) Math.floor(action.z());
                    if (action.intParam() > 0) tp.taskType = action.intParam();
                    if (!action.paramA().isEmpty()) tp.label = action.paramA();
                    if (!action.paramB().isEmpty()) tp.minigameId = action.paramB();
                    tp.custom = true;
                    feedback = "已更新任务点 #" + idx;
                }
            }
            case REMOVE_TASK -> {
                int idx = parseSuffixIndex(action.targetId(), "task:");
                if (idx >= 0 && idx < session.draft.taskPoints.size()) {
                    session.pushManifestUndo("删除任务点 #" + idx);
                    session.draft.taskPoints.remove(idx);
                    session.selectedId = "area:playArea";
                    feedback = "已删除任务点 #" + idx;
                }
            }
            case RESCAN_TASKS -> {
                session.pushManifestUndo("重新扫描任务与重置点");
                rescanIntoSession(level, session, action.intParam() != 0);
                feedback = "重新扫描完成：任务点 " + session.draft.taskPoints.size() + "，重置点 " + session.draft.resetPoints.size();
            }
            case ADD_WAYPOINT -> {
                session.pushManifestUndo("添加路径点");
                String name = action.paramA().isBlank() ? ("标点" + (session.draft.waypoints.size() + 1)) : action.paramA();
                int color = action.intParam() == 0 ? 0xFFD4AF37 : action.intParam();
                session.draft.waypoints.add(new MapPackageManifest.WaypointEntry(
                        name, (int) Math.floor(action.x()), (int) Math.floor(action.y()), (int) Math.floor(action.z()), color));
                session.selectedId = "waypoint:" + (session.draft.waypoints.size() - 1);
                feedback = "已添加路径点: " + name;
            }
            case REMOVE_WAYPOINT -> {
                int idx = parseSuffixIndex(action.targetId(), "waypoint:");
                if (idx >= 0 && idx < session.draft.waypoints.size()) {
                    session.pushManifestUndo("删除路径点 #" + idx);
                    session.draft.waypoints.remove(idx);
                    session.selectedId = "area:playArea";
                    feedback = "已删除路径点 #" + idx;
                }
            }
            case UPDATE_VOTE_META -> {
                session.pushManifestUndo("修改地图展示/投票信息");
                if (!action.paramA().isBlank()) session.draft.vote.displayName = action.paramA();
                session.draft.vote.description = action.paramB();
                session.draft.vote.minCount = (int) action.x();
                session.draft.vote.maxCount = (int) action.y();
                session.draft.vote.canSelect = action.intParam() != 0;
                feedback = "已更新地图元数据";
            }
            case SET_BLOCK_SEL -> {
                BlockPos p = BlockPos.containing(action.x(), action.y(), action.z());
                if (action.intParam() == 1) session.selPos1 = p;
                else session.selPos2 = p;
                session.touch();
                feedback = "已设置方块选区角点 " + (action.intParam() == 1 ? "Pos1" : "Pos2") + ": " + p.toShortString();
            }
            case BLOCK_FILL -> feedback = performBlockFill(level, session, action.paramA());
            case BLOCK_REPLACE -> feedback = performBlockReplace(level, session, action.paramA(), action.paramB());
            case BLOCK_CLEAR -> feedback = performBlockFill(level, session, "minecraft:air");
            case BLOCK_COPY -> feedback = performBlockCopy(level, session);
            case BLOCK_PASTE -> feedback = performBlockPaste(level, session, BlockPos.containing(action.x(), action.y(), action.z()));
            case EXPAND_PASTE_BOUNDS -> {
                if (session.selPos1 != null && session.selPos2 != null) {
                    session.pushManifestUndo("同步选区到地图范围");
                    BoundingBox bb = BoundingBox.fromCorners(session.selPos1, session.selPos2);
                    session.draft.resetPasteArea = new MapPackageManifest.BoxData(
                            bb.minX(), bb.minY(), bb.minZ(), bb.maxX(), bb.maxY(), bb.maxZ());
                    session.draft.playArea = session.draft.resetPasteArea.copy();
                    session.origin = new BlockPos(bb.minX(), bb.minY(), bb.minZ());
                    feedback = "已将选区应用为地图打包/游玩范围";
                } else {
                    feedback = "请先设置方块选区 Pos1 与 Pos2";
                }
            }
            case REVERT_BLOCKS -> {
                if (MapPackageRepository.hasPackage(level.getServer(), session.mapId)) {
                    MapPackageLoader.loadMapAsync(level, session.mapId, session.origin, true, true)
                            .whenComplete((r, err) -> level.getServer().execute(() -> {
                                session.dirtyBlocks = false;
                                session.dirtyBlockCount = 0;
                                session.touch();
                                broadcastState(level, session, "已从已打包 .sremap 还原地图方块");
                            }));
                    return;
                } else {
                    feedback = "尚无已打包的 .sremap 可供还原";
                }
            }
            case TELEPORT_TO -> {
                player.teleportTo(level, action.x(), action.y(), action.z(), action.yaw(), action.pitch());
                feedback = String.format(Locale.ROOT, "已传送至 (%.1f, %.1f, %.1f)", action.x(), action.y(), action.z());
            }
            default -> {
            }
        }

        applyDraftToLiveWorldComponent(level, session);
        scheduleAutosave(level);
        broadcastState(level, session, feedback);
    }

    // ======================== Point / Area / Origin Mutations ========================

    private static String applyMovePoint(MapEditSession session, String targetId, double x, double y, double z) {
        if ("point:spectatorSpawn".equals(targetId)) {
            session.pushManifestUndo("移动旁观者出生点");
            session.draft.spectatorSpawnPos.x = x;
            session.draft.spectatorSpawnPos.y = y;
            session.draft.spectatorSpawnPos.z = z;
            return "已移动旁观者出生点";
        }
        if ("point:meeting".equals(targetId)) {
            session.pushManifestUndo("移动会议点");
            session.draft.settings.meetingPosition = new AreasSettingUtils.StoreableVec3(x, y, z);
            return "已移动会议集合点";
        }
        if ("point:halloweenNpc".equals(targetId)) {
            session.pushManifestUndo("移动活动 NPC 出生点");
            session.draft.settings.halloweenNpcSpawnPos = new AreasSettingUtils.StoreableBlockPos(
                    (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
            return "已移动活动 NPC 坐标";
        }
        if (targetId.startsWith("room:")) {
            int roomId = parseSuffixIndex(targetId, "room:");
            if (roomId >= 0) {
                session.pushManifestUndo("移动房间 #" + roomId);
                session.draft.roomPositions.put(roomId, new MapPackageManifest.Vec3Data(x, y, z));
                return "已移动房间 #" + roomId;
            }
        }
        if (targetId.startsWith("task:")) {
            int idx = parseSuffixIndex(targetId, "task:");
            if (idx >= 0 && idx < session.draft.taskPoints.size()) {
                session.pushManifestUndo("移动任务点 #" + idx);
                MapPackageManifest.TaskPointEntry tp = session.draft.taskPoints.get(idx);
                tp.x = (int) Math.floor(x);
                tp.y = (int) Math.floor(y);
                tp.z = (int) Math.floor(z);
                tp.custom = true;
                return "已移动任务点 #" + idx;
            }
        }
        if (targetId.startsWith("waypoint:")) {
            int idx = parseSuffixIndex(targetId, "waypoint:");
            if (idx >= 0 && idx < session.draft.waypoints.size()) {
                session.pushManifestUndo("移动路径点 #" + idx);
                MapPackageManifest.WaypointEntry wp = session.draft.waypoints.get(idx);
                wp.x = (int) Math.floor(x);
                wp.y = (int) Math.floor(y);
                wp.z = (int) Math.floor(z);
                return "已移动路径点: " + wp.name;
            }
        }
        return "未知点位对象: " + targetId;
    }

    private static String applySetOrientedPoint(MapEditSession session, String targetId,
                                                double x, double y, double z, float yaw, float pitch) {
        if ("point:spectatorSpawn".equals(targetId)) {
            session.pushManifestUndo("调整旁观者出生点朝向");
            session.draft.spectatorSpawnPos = new MapPackageManifest.OrientedPos(x, y, z, yaw, pitch);
            return "已更新旁观者出生点与朝向";
        }
        return applyMovePoint(session, targetId, x, y, z);
    }

    private static String applySetArea(MapEditSession session, String targetId,
                                       double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        MapPackageManifest.BoxData box = new MapPackageManifest.BoxData(minX, minY, minZ, maxX, maxY, maxZ);
        session.pushManifestUndo("缩放区域 " + targetId);
        switch (targetId) {
            case "area:playArea" -> session.draft.playArea = box;
            case "area:resetPasteArea" -> session.draft.resetPasteArea = box;
            case "area:resetTemplateArea" -> session.draft.resetTemplateArea = box;
            case "area:sceneArea" -> {
                session.draft.sceneArea = box;
                session.draft.sceneAreaConfigured = true;
            }
            case "area:meetingChairScanBox" -> {
                double mx = session.draft.settings.meetingPosition.x;
                double my = session.draft.settings.meetingPosition.y;
                double mz = session.draft.settings.meetingPosition.z;
                session.draft.settings.meetingChairScanBox = new AreasSettingUtils.StoreableAABB(
                        box.minX - mx, box.minY - my, box.minZ - mz,
                        box.maxX - mx, box.maxY - my, box.maxZ - mz);
            }
            default -> {
                return "不支持编辑的区域: " + targetId;
            }
        }
        return "已更新区域范围: " + targetId;
    }

    private static String applyMoveArea(MapEditSession session, String targetId, double dx, double dy, double dz) {
        MapPackageManifest.BoxData cur = switch (targetId) {
            case "area:playArea" -> session.draft.playArea;
            case "area:resetPasteArea" -> session.draft.resetPasteArea;
            case "area:resetTemplateArea" -> session.draft.resetTemplateArea;
            case "area:sceneArea" -> session.draft.sceneArea;
            default -> null;
        };
        if (cur == null) return "未知区域: " + targetId;
        return applySetArea(session, targetId,
                cur.minX + dx, cur.minY + dy, cur.minZ + dz,
                cur.maxX + dx, cur.maxY + dy, cur.maxZ + dz);
    }

    private static String applySetOrigin(MapEditSession session, BlockPos newOrigin, boolean shiftAllCoords) {
        session.pushManifestUndo("设置地图原点");
        if (shiftAllCoords) {
            MapPackageManifest local = session.toLocalManifestForSave();
            session.origin = newOrigin.immutable();
            session.draft = local.resolveToWorld(session.origin);
            return "已整体平移地图坐标到新原点 " + newOrigin.toShortString();
        } else {
            session.origin = newOrigin.immutable();
            session.draft.defaultOrigin = MapPackageManifest.IntPos.from(session.origin);
            return "已更新地图锚点原点为 " + newOrigin.toShortString();
        }
    }

    // ======================== Block Region Tools (with Undo/Redo) ========================

    private static String performBlockFill(ServerLevel level, MapEditSession session, String blockSpec) {
        BoundingBox box = selectionBox(session);
        if (box == null) return "请先设置方块选区 Pos1 与 Pos2";
        long vol = (long) box.getXSpan() * box.getYSpan() * box.getZSpan();
        if (vol > MAX_REGION_OP_BLOCKS) return "选区过大（上限 " + MAX_REGION_OP_BLOCKS + " 方块），请缩小范围";

        BlockState targetState = BlockStateSerializer.decode(blockSpec);
        List<MapEditSession.BlockChangeRecord> changes = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = box.minY(); y <= box.maxY(); y++) {
            for (int x = box.minX(); x <= box.maxX(); x++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    pos.set(x, y, z);
                    BlockState prev = level.getBlockState(pos);
                    if (prev == targetState) continue;
                    CompoundTag prevBe = captureBE(level, pos);
                    level.setBlock(pos, targetState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    changes.add(new MapEditSession.BlockChangeRecord(
                            x, y, z, BlockStateSerializer.encode(prev), prevBe, blockSpec, null));
                }
            }
        }
        session.pushBlockUndo(changes, "填充方块 " + blockSpec);
        return "已填充 " + changes.size() + " 个方块为 " + blockSpec;
    }

    private static String performBlockReplace(ServerLevel level, MapEditSession session, String fromSpec, String toSpec) {
        BoundingBox box = selectionBox(session);
        if (box == null) return "请先设置方块选区 Pos1 与 Pos2";
        long vol = (long) box.getXSpan() * box.getYSpan() * box.getZSpan();
        if (vol > MAX_REGION_OP_BLOCKS) return "选区过大（上限 " + MAX_REGION_OP_BLOCKS + " 方块）";

        BlockState fromState = BlockStateSerializer.decode(fromSpec);
        BlockState toState = BlockStateSerializer.decode(toSpec);
        boolean matchBlockOnly = !fromSpec.contains("[");
        List<MapEditSession.BlockChangeRecord> changes = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = box.minY(); y <= box.maxY(); y++) {
            for (int x = box.minX(); x <= box.maxX(); x++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    pos.set(x, y, z);
                    BlockState prev = level.getBlockState(pos);
                    boolean matches = matchBlockOnly ? prev.is(fromState.getBlock()) : prev.equals(fromState);
                    if (!matches || prev.equals(toState)) continue;
                    CompoundTag prevBe = captureBE(level, pos);
                    level.setBlock(pos, toState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    changes.add(new MapEditSession.BlockChangeRecord(
                            x, y, z, BlockStateSerializer.encode(prev), prevBe, toSpec, null));
                }
            }
        }
        session.pushBlockUndo(changes, "替换方块 " + fromSpec + " -> " + toSpec);
        return "已替换 " + changes.size() + " 个方块";
    }

    private static String performBlockCopy(ServerLevel level, MapEditSession session) {
        BoundingBox box = selectionBox(session);
        if (box == null) return "请先设置方块选区 Pos1 与 Pos2";
        long vol = (long) box.getXSpan() * box.getYSpan() * box.getZSpan();
        if (vol > MAX_REGION_OP_BLOCKS) return "选区过大（上限 " + MAX_REGION_OP_BLOCKS + " 方块）";

        MapBlockPayload.Builder builder = new MapBlockPayload.Builder(box.getXSpan(), box.getYSpan(), box.getZSpan());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = box.minY(); y <= box.maxY(); y++) {
            for (int x = box.minX(); x <= box.maxX(); x++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    pos.set(x, y, z);
                    BlockState st = level.getBlockState(pos);
                    if (!st.isAir()) {
                        builder.setBlock(x - box.minX(), y - box.minY(), z - box.minZ(), BlockStateSerializer.encode(st));
                    }
                    CompoundTag be = captureBE(level, pos);
                    if (be != null) {
                        builder.addBlockEntity(x - box.minX(), y - box.minY(), z - box.minZ(), be);
                    }
                }
            }
        }
        session.blockClipboard = builder.build();
        session.touch();
        return String.format(Locale.ROOT, "已复制选区 (%dx%dx%d)", box.getXSpan(), box.getYSpan(), box.getZSpan());
    }

    private static String performBlockPaste(ServerLevel level, MapEditSession session, BlockPos target) {
        MapBlockPayload clip = session.blockClipboard;
        if (clip == null) return "剪贴板为空，请先复制选区";
        if (clip.volume() > MAX_REGION_OP_BLOCKS) return "剪贴板体积超限";

        BlockState[] palette = clip.resolvePalette();
        Map<Long, MapBlockPayload.BlockEntityEntry> beMap = new HashMap<>();
        for (MapBlockPayload.BlockEntityEntry be : clip.blockEntities) {
            beMap.put(BlockPos.asLong(be.lx(), be.ly(), be.lz()), be);
        }

        // 先构建段索引
        Map<Long, MapBlockPayload.Section> secMap = new HashMap<>();
        for (MapBlockPayload.Section s : clip.sections) {
            long k = ((long) (s.sx & 0xFFFFF) << 40) | ((long) (s.sz & 0xFFFFF) << 20) | (s.sy & 0xFFFFFL);
            secMap.put(k, s);
        }

        List<MapEditSession.BlockChangeRecord> changes = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int ly = 0; ly < clip.sizeY; ly++) {
            for (int lx = 0; lx < clip.sizeX; lx++) {
                for (int lz = 0; lz < clip.sizeZ; lz++) {
                    long sk = ((long) ((lx >> 4) & 0xFFFFF) << 40) | ((long) ((lz >> 4) & 0xFFFFF) << 20) | ((ly >> 4) & 0xFFFFFL);
                    MapBlockPayload.Section sec = secMap.get(sk);
                    int pIdx = sec == null ? 0 : sec.paletteIndexAt(lx & 15, ly & 15, lz & 15);
                    BlockState next = (pIdx >= 0 && pIdx < palette.length) ? palette[pIdx] : Blocks.AIR.defaultBlockState();

                    pos.set(target.getX() + lx, target.getY() + ly, target.getZ() + lz);
                    BlockState prev = level.getBlockState(pos);
                    CompoundTag prevBe = captureBE(level, pos);
                    MapBlockPayload.BlockEntityEntry nextBeEntry = beMap.get(BlockPos.asLong(lx, ly, lz));
                    if (prev == next && nextBeEntry == null && prevBe == null) continue;

                    level.setBlock(pos, next, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    CompoundTag nextBeTag = null;
                    if (nextBeEntry != null) {
                        nextBeTag = nextBeEntry.nbt().copy();
                        restoreBE(level, pos.immutable(), nextBeTag);
                    }
                    changes.add(new MapEditSession.BlockChangeRecord(
                            pos.getX(), pos.getY(), pos.getZ(),
                            BlockStateSerializer.encode(prev), prevBe,
                            BlockStateSerializer.encode(next), nextBeTag));
                }
            }
        }
        session.pushBlockUndo(changes, "粘贴剪贴板方块");
        return "已粘贴 " + changes.size() + " 个方块到 " + target.toShortString();
    }

    // ======================== Undo / Redo Execution ========================

    private static String performUndo(ServerLevel level, MapEditSession session) {
        MapEditSession.UndoStep step = session.popUndo();
        if (step == null) return "没有可撤回的操作";
        if (step instanceof MapEditSession.ManifestUndoStep m) {
            session.pushRedo(new MapEditSession.ManifestUndoStep(session.draft.copy(), session.origin, m.description()));
            session.draft = m.before().copy();
            session.origin = m.beforeOrigin();
            session.dirtyMeta = true;
            session.touch();
            return "已撤回: " + m.description();
        } else if (step instanceof MapEditSession.BlockUndoStep b) {
            applyBlockRecords(level, b.changes(), true);
            session.pushRedo(b);
            session.touch();
            return "已撤回方块编辑: " + b.description();
        }
        return "";
    }

    private static String performRedo(ServerLevel level, MapEditSession session) {
        MapEditSession.UndoStep step = session.popRedo();
        if (step == null) return "没有可重做的操作";
        if (step instanceof MapEditSession.ManifestUndoStep m) {
            session.pushUndoRaw(new MapEditSession.ManifestUndoStep(session.draft.copy(), session.origin, m.description()));
            session.draft = m.before().copy();
            session.origin = m.beforeOrigin();
            session.dirtyMeta = true;
            session.touch();
            return "已重做: " + m.description();
        } else if (step instanceof MapEditSession.BlockUndoStep b) {
            applyBlockRecords(level, b.changes(), false);
            session.pushUndoRaw(b);
            session.touch();
            return "已重做方块编辑: " + b.description();
        }
        return "";
    }

    private static void applyBlockRecords(ServerLevel level, List<MapEditSession.BlockChangeRecord> records, boolean revert) {
        for (int i = records.size() - 1; i >= 0; i--) {
            MapEditSession.BlockChangeRecord rec = records.get(revert ? i : (records.size() - 1 - i));
            BlockPos pos = new BlockPos(rec.x(), rec.y(), rec.z());
            BlockState st = BlockStateSerializer.decode(revert ? rec.beforeSpec() : rec.afterSpec());
            level.setBlock(pos, st, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            CompoundTag tag = revert ? rec.beforeBE() : rec.afterBE();
            if (tag != null) {
                restoreBE(level, pos, tag);
            }
        }
    }

    // ======================== Scanning & Sync Helpers ========================

    private static void rescanIntoSession(ServerLevel level, MapEditSession session, boolean keepCustomTasks) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        applyDraftToLiveWorldComponent(level, session);

        List<MapPackageManifest.TaskPointEntry> keptCustom = new ArrayList<>();
        if (keepCustomTasks) {
            for (MapPackageManifest.TaskPointEntry tp : session.draft.taskPoints) {
                if (tp.custom) keptCustom.add(tp.copy());
            }
        }

        if (!areas.areasSettings.noReset) {
            MapResetManager.scanArea(level, areas);
            MapScanner.scanAllTaskBlocks(level);
        }

        session.draft.resetPoints.clear();
        for (BlockPos rp : GameUtils.resetPoints) {
            session.draft.resetPoints.add(MapPackageManifest.IntPos.from(rp));
        }
        session.draft.taskPoints.clear();
        for (Map.Entry<BlockPos, Integer> entry : GameUtils.taskBlocks.entrySet()) {
            BlockPos p = entry.getKey();
            session.draft.taskPoints.add(new MapPackageManifest.TaskPointEntry(
                    p.getX(), p.getY(), p.getZ(), entry.getValue(), "", false));
        }
        for (MapPackageManifest.TaskPointEntry custom : keptCustom) {
            session.draft.taskPoints.removeIf(t -> !t.custom && t.x == custom.x && t.y == custom.y && t.z == custom.z);
            session.draft.taskPoints.add(custom);
        }
        session.draft.availableMinigameIds.clear();
        session.draft.availableMinigameIds.addAll(areas.availableMinigameIds);
        session.draft.sabotageMinigameIds.clear();
        session.draft.sabotageMinigameIds.addAll(areas.sabotageMinigameIds);
    }

    private static void applyDraftToLiveWorldComponent(ServerLevel level, MapEditSession session) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        MapPackageManifest d = session.draft;
        areas.mapName = session.mapId;
        areas.mapDisplayName = !d.vote.displayName.isBlank() ? d.vote.displayName : session.mapId;
        areas.mapDescription = d.vote.description;
        areas.areasSettings = d.settings;
        areas.setSpectatorSpawnPos(d.spectatorSpawnPos.toPosWithOrientation());
        areas.setPlayAreaOffset(d.playAreaOffset.toVec3());
        areas.setPlayArea(d.playArea.toAABB());
        areas.setResetPasteArea(d.resetPasteArea.toAABB());
        areas.setResetTemplateArea(d.resetTemplateArea.toAABB());
        areas.setRoomCount(Math.max(1, d.roomCount));
        areas.getRoomPositions().clear();
        for (Map.Entry<Integer, MapPackageManifest.Vec3Data> e : d.roomPositions.entrySet()) {
            if (e.getValue() != null) areas.getRoomPositions().put(e.getKey(), e.getValue().toVec3());
        }
        if (d.sceneAreaConfigured) {
            areas.setSceneArea(d.sceneArea.toAABB());
            areas.setSceneAreaConfigured(true);
        }
        MapPackageLoader.applyPointsFromManifest(level, areas, d);
        areas.sync();
    }

    private static void sendState(ServerPlayer player, MapEditSession session, String statusMsg) {
        MapPackageManifest.IntPos clipSize = session.blockClipboard != null
                ? new MapPackageManifest.IntPos(session.blockClipboard.sizeX, session.blockClipboard.sizeY, session.blockClipboard.sizeZ)
                : new MapPackageManifest.IntPos(0, 0, 0);
        String json = MapPackageManifest.toJson(session.draft);
        ServerPlayNetworking.send(player, new MapEditorNetwork.MapEditorStateS2CPayload(
                true,
                session.mapId,
                session.draft.vote.displayName,
                session.origin,
                session.dirtyMeta,
                session.dirtyBlocks,
                session.dirtyBlockCount,
                session.revision,
                session.undoCount(),
                session.redoCount(),
                session.selectedId,
                session.selPos1,
                session.selPos2,
                session.blockClipboard != null,
                clipSize.x, clipSize.y, clipSize.z,
                json,
                statusMsg == null ? "" : statusMsg));
    }

    private static void broadcastState(ServerLevel level, MapEditSession session, String statusMsg) {
        for (ServerPlayer p : level.players()) {
            if (p.hasPermissions(2)) {
                sendState(p, session, statusMsg);
            }
        }
    }

    private static void broadcastInactive(ServerLevel level, String statusMsg) {
        var payload = MapEditorNetwork.MapEditorStateS2CPayload.inactive(statusMsg);
        for (ServerPlayer p : level.players()) {
            if (p.hasPermissions(2)) {
                ServerPlayNetworking.send(p, payload);
            }
        }
    }

    private static void pushMapListToEditors(ServerLevel level) {
        MapPackageRepository.listAllMapsAsync(level.getServer()).thenAccept(list ->
                level.getServer().execute(() -> {
                    var payload = new MapEditorNetwork.MapPackageListS2CPayload(list);
                    for (ServerPlayer p : level.players()) {
                        if (p.hasPermissions(2)) {
                            ServerPlayNetworking.send(p, payload);
                        }
                    }
                }));
    }

    private static void scheduleAutosave(ServerLevel level) {
        PENDING_AUTOSAVE_AT.put(level.dimension(), System.currentTimeMillis() + 1500L);
    }

    private static void persistAsync(MinecraftServer server, MapEditSession session, String activeDimension) {
        MapEditSession.PersistedState snapshot = session.toPersistedState();
        String mapId = session.mapId;
        MapAsyncExecutor.runAsync(() -> {
            try {
                Path file = draftFile(server, mapId);
                MapPackageRepository.writeAtomic(file, GSON.toJson(snapshot).getBytes(StandardCharsets.UTF_8));
                if (activeDimension != null) {
                    saveActiveIndex(server, mapId, activeDimension);
                }
            } catch (Exception e) {
                SRE.LOGGER.error("[MapEditor] Failed to persist edit draft '{}'", mapId, e);
            }
        });
    }

    private static void saveActiveIndex(MinecraftServer server, String mapId, String dimension) throws IOException {
        Path idx = editorDir(server).resolve(ACTIVE_INDEX_FILE);
        MapPackageRepository.writeAtomic(idx, GSON.toJson(new ActiveIndex(mapId, dimension)).getBytes(StandardCharsets.UTF_8));
    }

    private static void clearActiveIndexAsync(MinecraftServer server) {
        MapAsyncExecutor.runAsync(() -> {
            try {
                Files.deleteIfExists(editorDir(server).resolve(ACTIVE_INDEX_FILE));
            } catch (IOException ignored) {
            }
        });
    }

    private static void deleteDraftAsync(MinecraftServer server, String mapId) {
        MapAsyncExecutor.runAsync(() -> {
            try {
                Files.deleteIfExists(draftFile(server, mapId));
            } catch (IOException ignored) {
            }
        });
    }

    private static Path editorDir(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(EDITOR_DIR).toAbsolutePath().normalize();
    }

    private static Path draftFile(MinecraftServer server, String mapId) {
        String safe = mapId.replace('/', '_').replace('\\', '_');
        return editorDir(server).resolve("sessions").resolve(safe + ".draft.json");
    }

    private static AABB computeEditWatchBounds(MapEditSession session) {
        AABB paste = session.draft.resetPasteArea.toAABB();
        AABB play = session.draft.playArea.toAABB();
        if (!MapPackageManifest.isDegenerate(paste) && !MapPackageManifest.isDegenerate(play)) {
            return paste.minmax(play).inflate(2.0);
        }
        if (!MapPackageManifest.isDegenerate(paste)) return paste.inflate(2.0);
        return play.inflate(2.0);
    }

    private static BoundingBox selectionBox(MapEditSession session) {
        if (session.selPos1 == null || session.selPos2 == null) return null;
        return BoundingBox.fromCorners(session.selPos1, session.selPos2);
    }

    private static CompoundTag captureBE(ServerLevel level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return null;
        CompoundTag tag = be.saveWithFullMetadata(level.registryAccess());
        tag.remove("x");
        tag.remove("y");
        tag.remove("z");
        return tag;
    }

    private static void restoreBE(ServerLevel level, BlockPos pos, CompoundTag baseTag) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return;
        CompoundTag tag = baseTag.copy();
        tag.putInt("x", pos.getX());
        tag.putInt("y", pos.getY());
        tag.putInt("z", pos.getZ());
        be.loadWithComponents(tag, level.registryAccess());
        be.setChanged();
    }

    private static int parseSuffixIndex(String id, String prefix) {
        if (id == null || !id.startsWith(prefix)) return -1;
        try {
            return Integer.parseInt(id.substring(prefix.length()));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static int nextFreeRoomId(MapPackageManifest m) {
        int id = 1;
        while (m.roomPositions.containsKey(id)) id++;
        return id;
    }

    private static void notifyInfo(ServerPlayer p, String msg) {
        if (p != null) p.displayClientMessage(Component.literal("[MapEditor] " + msg).withStyle(ChatFormatting.AQUA), false);
    }

    private static void notifySuccess(ServerPlayer p, String msg) {
        if (p != null) p.displayClientMessage(Component.literal("[MapEditor] " + msg).withStyle(ChatFormatting.GREEN), false);
    }

    private static void notifyError(ServerPlayer p, String msg) {
        if (p != null) p.displayClientMessage(Component.literal("[MapEditor] " + msg).withStyle(ChatFormatting.RED), false);
    }

    public static ConflictPolicy parseConflictPolicy(String raw) {
        if (raw == null || raw.isBlank()) return ConflictPolicy.PROMPT;
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "SAVE_AND_CLEAR", "SAVE_AND_CLEAR_OLD", "SAVE_CLEAR_OLD" -> ConflictPolicy.SAVE_AND_CLEAR_OLD;
            case "CLEAR_NO_SAVE", "CLEAR_OLD_NO_SAVE", "CLEAR_OLD" -> ConflictPolicy.CLEAR_OLD_NO_SAVE;
            case "USE_SAFE_ORIGIN", "SAFE_POS", "SAFE" -> ConflictPolicy.USE_SAFE_ORIGIN;
            case "FORCE", "OVERWRITE" -> ConflictPolicy.FORCE;
            default -> ConflictPolicy.PROMPT;
        };
    }

    /** 带重叠防护的定点加载地图（投放方块前先检查是否与世界内其他旧地图重叠）。 */
    public static void loadMapWithOverlapGuard(ServerLevel level, ServerPlayer requester, String rawMapId,
                                               BlockPos customOrigin, boolean pasteBlocks, ConflictPolicy policy) {
        if (!pasteBlocks || !MapPackageRepository.hasPackage(level.getServer(), rawMapId)) {
            MapPackageLoader.loadMapAsync(level, rawMapId, customOrigin, pasteBlocks, true)
                    .whenComplete((res, err) -> level.getServer().execute(() -> {
                        if (err != null || !res.success()) notifyError(requester, err != null ? err.getMessage() : res.message());
                        else notifySuccess(requester, res.message());
                    }));
            return;
        }
        String mapId = MapPackageRepository.normalizeMapId(rawMapId);
        MapPackageRepository.loadPackageAsync(level.getServer(), mapId).whenComplete((opt, err) ->
                level.getServer().execute(() -> {
                    if (err != null || opt.isEmpty()) {
                        notifyError(requester, "无法读取地图包: " + mapId);
                        return;
                    }
                    var pkg = opt.get();
                    BlockPos origin = customOrigin != null ? customOrigin.immutable() : pkg.manifest().defaultOrigin.toBlockPos();
                    AABB bounds = MapPlacementRegistry.computeWorldBounds(pkg.manifest(), origin);
                    handleConflictOrContinue(level, requester, mapId, origin, bounds, false, policy, finalOrigin ->
                            MapPackageLoader.loadMapAsync(level, mapId, finalOrigin, true, true)
                                    .whenComplete((res, loadErr) -> level.getServer().execute(() -> {
                                        if (loadErr != null || !res.success()) {
                                            notifyError(requester, loadErr != null ? loadErr.getMessage() : res.message());
                                        } else {
                                            notifySuccess(requester, res.message());
                                        }
                                    })));
                }));
    }
}
