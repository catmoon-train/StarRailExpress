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
import java.util.concurrent.CompletableFuture;
import io.wifi.starrailexpress.mapsystem.MapPackageRepository.OperationResult;
import static java.util.concurrent.CompletableFuture.completedFuture;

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
    public static boolean isBusy(ServerLevel level) { return MapOperationLock.isBusy(level); }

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
                ResourceKey<Level> dimension = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                        net.minecraft.resources.ResourceLocation.parse(idx.dimension));
                ServerLevel restoredLevel = server.getLevel(dimension);
                if (restoredLevel == null || restored.terrainDimension == null
                        || !restored.terrainDimension.equals(idx.dimension)
                        || !restored.terrainDimension.equals(dimension.location().toString())) {
                    SRE.LOGGER.warn("[MapEditor] Saved map edit dimension is unavailable or mismatched; draft kept inactive");
                    return;
                }
                try { validateDraft(restoredLevel, restored.mapId, restored); }
                catch (RuntimeException error) {
                    SRE.LOGGER.warn("[MapEditor] Saved map draft failed terrain validation; draft kept inactive", error);
                    return;
                }
                ACTIVE_SESSIONS.put(dimension, restored);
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

        BoundingBox terrain;
        try { terrain = MapEditorSafety.requireTerrain(session, level); }
        catch (RuntimeException ignored) { return; }
        if (terrain.isInside(pos)) {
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
        MapEditorFlow.run(level, requester, "正在读取地图 " + rawMapId, () -> {
            String id = MapPackageRepository.normalizeMapId(rawMapId);
            if (isEditing(level)) throw new IllegalStateException("请先退出当前编辑会话");
            Path file = draftFile(level.getServer(), id);
            if (restoreExistingDraft && customOrigin == null && Files.isRegularFile(file)) {
                return MapAsyncExecutor.supplyAsync(() -> {
                    try { return MapEditSession.loadDraftFrom(file); }
                    catch (IOException e) { throw new IllegalStateException("读取草稿失败", e); }
                }).thenApplyAsync(session -> {
                    validateDraft(level, id, session);
                    MapEditorSafety.enter(level, requester, session,
                            s -> activateSession(level, s, "已恢复草稿 " + id), false);
                    return OperationResult.ok(id, "已恢复草稿 " + id, 0);
                }, level.getServer());
            }
            return MapEditorFlow.edit(level, requester, id, customOrigin, policy);
        });
    }

    private static void validateDraft(ServerLevel level, String id, MapEditSession session) {
        if (session == null || !id.equals(session.mapId)) throw new IllegalStateException("草稿损坏或 ID 不匹配");
        var box = MapEditorSafety.requireTerrain(session, level);
        if (!box.equals(MapEditorSafety.requirePlacedTerrain(level, id))
                || !MapPlacementRegistry.findOverlaps(session.terrainDimension, id, AABB.of(box)).isEmpty())
            throw new IllegalStateException("草稿地形与当前登记不一致或已被占用，请核实后重新打开地图包");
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

    public static CompletableFuture<OperationResult> savePlacedMapAsync(ServerLevel level, ServerPlayer player, String id) {
        return MapEditorFlow.run(level, player, "正在保存 " + id,
                () -> saveTerrain(level, MapPackageRepository.normalizeMapId(id)));
    }

    private static CompletableFuture<OperationResult> saveTerrain(ServerLevel level, String id) {
        var session = getSession(level);
        if (session != null && id.equals(session.mapId)) return saveSession(level, session, id, false, "");
        var box = MapEditorSafety.requirePlacedTerrain(level, id);
        if (Files.exists(draftFile(level.getServer(), id)))
            throw new IllegalStateException("该地图有保留的草稿，请恢复编辑后保存");
        return MapEditorFlow.readPackage(level, id).thenComposeAsync(pkg -> {
            requireSameSize(pkg, box);
            return capture(level, box, pkg.manifest().copy(), true, false);
        }, level.getServer()).thenApplyAsync(result -> {
            if (result.success()) MapPlacementRegistry.markDirty(level.getServer(), level.dimension().location().toString(), id, false);
            return result;
        }, level.getServer());
    }

    private static void requireSameSize(MapPackageCodec.MapPackage pkg, BoundingBox box) {
        var blocks = pkg.blocks();
        if (blocks.sizeX != box.getXSpan() || blocks.sizeY != box.getYSpan() || blocks.sizeZ != box.getZSpan())
            throw new IllegalStateException("地图包尺寸与已登记地形不一致");
    }

    private static CompletableFuture<OperationResult> capture(ServerLevel level, BoundingBox box,
            MapPackageManifest manifest, boolean overwrite, boolean global) {
        MapTerrain.check(level, box);
        return FastMapPaster.captureRegionAsync(level, box).thenCompose(payload -> {
            if (payload.isEmpty()) throw new IllegalStateException("捕获区域没有方块，未写入地图包");
            return MapPackageRepository.savePackageAsync(level.getServer(), manifest, payload, overwrite, false, global);
        });
    }

    public static CompletableFuture<Boolean> clearPlacedMapAsync(ServerLevel level, ServerPlayer player, String id, boolean saveFirst) {
        return MapEditorFlow.run(level, player, "准备清除 " + id,
                () -> clearTerrain(level, MapPackageRepository.normalizeMapId(id), saveFirst)).thenApply(OperationResult::success);
    }

    static CompletableFuture<OperationResult> clearTerrain(ServerLevel level, String id, boolean saveFirst) {
        var box = MapEditorSafety.requirePlacedTerrain(level, id);
        var session = getSession(level);
        boolean active = session != null && id.equals(session.mapId);
        if (active && !box.equals(MapEditorSafety.requireTerrain(session, level)))
            throw new IllegalStateException("草稿与登记范围不符，未清理");
        var prep = saveFirst ? saveTerrain(level, id) : completedFuture(OperationResult.ok(id, "", 0));
        return prep.thenComposeAsync(result -> {
            if (!result.success()) return completedFuture(result);
            if (!box.equals(MapEditorSafety.requirePlacedTerrain(level, id)))
                throw new IllegalStateException("地形登记已变化，未清理");
            return FastMapPaster.clearRegionAsync(level, box, true).thenApplyAsync(stats -> {
                if (stats == null) throw new IllegalStateException("清理未完成");
                MapPlacementRegistry.unregister(level.getServer(), level.dimension().location().toString(), id);
                if (active) finishEdit(level, false);
                else deleteDraftAsync(level.getServer(), id);
                if (MapPackageLoader.activeState(level).filter(s -> id.equals(s.mapId())).isPresent())
                    MapPackageLoader.clearDimension(level);
                return OperationResult.ok(id, "已清除 " + id + " 的 " + stats.blocksChanged() + " 个方块", 0);
            }, level.getServer());
        }, level.getServer());
    }

    static void activateSession(ServerLevel level, MapEditSession session, String message) {
        ACTIVE_SESSIONS.put(level.dimension(), session);
        persistAsync(level.getServer(), session, level.dimension().location().toString());
        broadcastState(level, session, message);
    }

    public static void stopEdit(ServerLevel level, ServerPlayer requester, boolean keepDraftOnDisk) {
        if (isBusy(level)) { notifyError(requester, "请等待地图操作完成"); return; }
        finishEdit(level, keepDraftOnDisk);
    }

    private static void finishEdit(ServerLevel level, boolean keepDraftOnDisk) {
        MapEditSession session = ACTIVE_SESSIONS.remove(level.dimension());
        PENDING_AUTOSAVE_AT.remove(level.dimension());
        PENDING_BLOCK_SYNC_AT.remove(level.dimension());
        if (session == null) return;
        MapEditorSafety.returnPlayer(level, session);
        if (keepDraftOnDisk) {
            persistAsync(level.getServer(), session, null);
        } else {
            deleteDraftAsync(level.getServer(), session.mapId);
        }
        clearActiveIndexAsync(level.getServer());
        broadcastInactive(level, keepDraftOnDisk ? "已退出编辑模式（未提交草稿已保留）" : "已退出编辑模式");
    }

    public static void saveAndPack(ServerLevel level, ServerPlayer requester, String overrideMapId, boolean alsoGlobal) {
        requestSave(level, requester, overrideMapId, alsoGlobal, "");
    }

    private static void requestSave(ServerLevel level, ServerPlayer requester, String target, boolean global, String next) {
        MapEditorFlow.run(level, requester, "正在保存地图包", () -> {
            var session = getSession(level);
            if (session == null) throw new IllegalStateException("请先进入地图编辑模式");
            String id = target == null || target.isBlank() ? session.mapId : MapPackageRepository.normalizeMapId(target);
            return saveSession(level, session, id, global, next);
        });
    }

    private static CompletableFuture<OperationResult> saveSession(ServerLevel level, MapEditSession session,
            String id, boolean global, String next) {
        var box = MapEditorSafety.requireTerrain(session, level);
        if (!box.equals(MapEditorSafety.requirePlacedTerrain(level, session.mapId)))
            throw new IllegalStateException("编辑区与登记地形不一致，已停止保存");
        int revision = session.revision;
        boolean sameId = id.equals(session.mapId);
        MapPackageManifest worldSnapshot = session.draft.copy();
        worldSnapshot.id = id;
        worldSnapshot.coordinateSpace = MapPackageManifest.CoordinateSpace.WORLD;
        worldSnapshot.defaultOrigin = session.terrainOrigin;
        final MapPackageManifest local = worldSnapshot.toLocalSpace(session.terrainOrigin.toBlockPos()).ensureDefaults();
        if (!sameId && (MapPackageRepository.hasPackage(level.getServer(), id) || Files.exists(draftFile(level.getServer(), id))))
            throw new IllegalStateException("另存为目标已存在");
        return capture(level, box, local, sameId, global).thenApplyAsync(result -> {
            if (!result.success()) return result;
            pushMapListToEditors(level);
            if (!sameId) return result;
            if (getSession(level) != session || !session.acknowledgeSave(revision))
                return OperationResult.fail(id, "已保存先前版本，但编辑区又有变动，请重新保存；未执行后续操作");
            MapPlacementRegistry.markDirty(level.getServer(), session.terrainDimension, id, false);
            persistAsync(level.getServer(), session, session.terrainDimension);
            broadcastState(level, session, result.message());
            if ("apply".equals(next)) {
                if (!MapPackageLoader.tryLoadPackageConfigSync(level, id, session.terrainOrigin.toBlockPos()))
                    return OperationResult.fail(id, "地图包已保存，但未能应用");
                MapPackageRepository.syncVoteEntry(level.getServer(), local);
                applyDraftToLiveWorldComponent(level, session);
                return OperationResult.ok(id, "已保存并应用 " + id + "；编辑会话仍保持开启", result.bytes());
            }
            if ("exit".equals(next)) finishEdit(level, false);
            return result;
        }, level.getServer());
    }

    public static void discardDraft(ServerLevel level, ServerPlayer requester, boolean alsoRevertBlocks) {
        if (alsoRevertBlocks) restoreSaved(level, requester, true);
        else stopEdit(level, requester, false);
    }

    private static void restoreSaved(ServerLevel level, ServerPlayer player, boolean discard) {
        MapEditorFlow.run(level, player, "正在还原已保存的方块", () -> {
            var session = getSession(level);
            if (session == null) throw new IllegalStateException("请先进入编辑模式");
            var box = MapEditorSafety.requireTerrain(session, level);
            int revision = session.revision;
            return MapEditorFlow.readPackage(level, session.mapId).thenComposeAsync(pkg -> {
                requireSameSize(pkg, box);
                if (!box.equals(MapEditorSafety.requirePlacedTerrain(level, session.mapId)))
                    throw new IllegalStateException("地图登记范围不符，未还原");
                return FastMapPaster.pastePayloadAsync(level, pkg.blocks(), session.terrainOrigin.toBlockPos(), true);
            }, level.getServer()).thenApplyAsync(stats -> {
                if (stats == null || getSession(level) != session || session.revision != revision)
                    throw new IllegalStateException("还原未完成或期间发生修改，已保留草稿");
                if (discard) {
                    MapPackageCodec.MapPackage saved = MapEditorFlow.readPackage(level, session.mapId).join();
                    MapPackageLoader.applyManifestToWorld(level, saved, session.terrainOrigin.toBlockPos());
                }
                session.dirtyBlocks = false;
                session.dirtyBlockCount = 0;
                session.touch();
                if (discard) finishEdit(level, false);
                else {
                    scheduleAutosave(level);
                    broadcastState(level, session, "已还原方块，保留配置草稿");
                }
                return OperationResult.ok(session.mapId, "已还原 " + session.mapId + " 的方块", 0);
            }, level.getServer());
        });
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
        if (isBusy(level) && action.action() != MapEditorNetwork.ActionType.REQUEST_STATE
                && action.action() != MapEditorNetwork.ActionType.REQUEST_MAP_LIST) {
            notifyError(player, "地图操作正在进行，请稍后重试");
            MapEditorSafety.broadcast(level, player, true, "地图操作正在进行，请稍后重试");
            return;
        }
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
            case CREATE_NEW_MAP -> MapEditorFlow.run(level, player, "正在新建地图草稿", () -> {
                String id = MapPackageRepository.normalizeMapId(action.targetId());
                if (isEditing(level) || Files.exists(draftFile(level.getServer(), id)))
                    throw new IllegalStateException("已有编辑会话或同名草稿");
                return completedFuture(MapEditorSafety.createNew(level, player, id,
                        BlockPos.containing(action.x(), action.y(), action.z()), s -> activateSession(level, s, "已新建 " + id)));
            });
            case STOP_EDIT -> stopEdit(level, player, action.intParam() != 0);
            case STOP_EDIT_AND_CLEAR -> {
                MapEditSession s = ACTIVE_SESSIONS.get(level.dimension());
                if (s != null) {
                    clearPlacedMapAsync(level, player, s.mapId, action.intParam() == 1);
                } else {
                    notifyInfo(player, "当前未处于地图编辑模式");
                    MapEditorSafety.broadcast(level, player, false, "当前未处于地图编辑模式");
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
                if (action.intParam() == 1) {
                    startEdit(level, player, action.targetId(), targetOrigin, false, p);
                } else {
                    loadMapWithOverlapGuard(level, player, action.targetId(), targetOrigin, true, p);
                }
            }
            case CLEAR_PLACED_MAP -> clearPlacedMapAsync(level, player, action.targetId(), action.intParam() == 1);
            case SAVE_PLACED_MAP -> savePlacedMapAsync(level, player, action.targetId());
            case CLEANUP_LEGACY_DATA -> MapEditorFlow.run(level, player, "正在清理旧版资料", () ->
                    MapPackageRepository.cleanupLegacyFilesAsync(level.getServer(), action.targetId()))
                    .thenAccept(result -> { if (result.success()) pushMapListToEditors(level); });
            case SAVE_AND_PACK -> requestSave(level, player, action.targetId(), action.intParam() == 1, action.paramA());
            case DISCARD_DRAFT -> discardDraft(level, player, action.intParam() == 1);
            case LOAD_MAP_AT -> {
                BlockPos origin = action.intParam() == 1
                        ? BlockPos.containing(action.x(), action.y(), action.z()) : null;
                boolean paste = !"config_only".equals(action.paramA());
                loadMapWithOverlapGuard(level, player, action.targetId(), origin, paste, ConflictPolicy.PROMPT);
            }
            case EXPORT_MAP -> exportMap(level, player, action.targetId(), action.intParam() == 1, "force".equalsIgnoreCase(action.paramB()));
            case PREVIEW_IMPORT -> MapPackageRepository.previewImportAsync(level.getServer(), action.paramA())
                    .whenComplete((res, err) -> level.getServer().execute(() -> sendOperationResult(player, res, err)));
            case IMPORT_MAP -> {
                BlockPos customOrigin = action.intParam() == 1
                        ? BlockPos.containing(action.x(), action.y(), action.z()) : null;
                boolean overwrite = "force".equalsIgnoreCase(action.paramB());
                MapEditorFlow.run(level, player, "正在导入地图包", () ->
                        MapPackageRepository.importPackageAsync(level.getServer(), action.paramA(), action.targetId(), customOrigin, overwrite))
                        .thenAccept(result -> { if (result.success()) pushMapListToEditors(level); });
            }
            case MIGRATE_LEGACY -> MapEditorFlow.run(level, player, "正在迁移旧版地图", () ->
                    MapPackageRepository.migrateLegacyMapAsync(level, action.targetId(), true))
                    .thenAccept(result -> { if (result.success()) pushMapListToEditors(level); });
            case TP_MAP_REGION -> {
                var res = io.wifi.starrailexpress.content.command.SwitchMapCommand.teleportToMapRegion(
                        level, player, action.targetId(), action.paramA());
                if (res.success()) notifySuccess(player, res.message());
                else notifyError(player, res.message());
                MapEditorSafety.broadcast(level, player, false, res.message());
            }
            case SWITCH_ACTIVE_MAP -> {
                if (GameUtils.isStartingGame || SREGameWorldComponent.KEY.get(level).isRunning()) {
                    String msg = "对局正在进行中，无法切换地图";
                    notifyError(player, msg);
                    MapEditorSafety.broadcast(level, player, false, msg);
                    return;
                }
                boolean random = "random".equalsIgnoreCase(action.paramA());
                boolean ok = random ? MapManager.loadRandomMap(level) : MapManager.loadMap(level, action.targetId());
                if (ok) {
                    String activeName = AreasWorldComponent.KEY.get(level).mapName;
                    String msg = random ? ("已随机切换当前对局地图为：" + activeName) : ("已切换当前对局地图为：" + activeName);
                    notifySuccess(player, msg);
                    MapEditorSafety.broadcast(level, player, false, msg);
                } else {
                    String msg = "切换地图失败：" + action.targetId();
                    notifyError(player, msg);
                    MapEditorSafety.broadcast(level, player, false, msg);
                }
            }
            default -> handleSessionAction(level, player, action);
        }
    }

    private static void exportMap(ServerLevel level, ServerPlayer player, String mapId, boolean global, boolean overwrite) {
        MapEditorFlow.run(level, player, "正在导出 " + mapId, () -> {
            MapEditSession session = getSession(level);
            CompletableFuture<OperationResult> saved = session != null && session.mapId.equals(mapId)
                    ? saveSession(level, session, mapId, false, "")
                    : completedFuture(OperationResult.ok(mapId, "", 0));
            return saved.thenCompose(result -> result.success()
                    ? MapPackageRepository.exportPackageAsync(level.getServer(), mapId, global, overwrite)
                    : completedFuture(result));
        });
    }

    private static void sendOperationResult(ServerPlayer player, OperationResult result, Throwable error) {
        String message = error != null ? error.getMessage() : result == null ? "操作失败" : result.message();
        if (error != null || result == null || !result.success()) notifyError(player, message);
        else notifySuccess(player, message);
        if (player != null && !player.isRemoved()) {
            MapEditorSafety.broadcast(player.serverLevel(), player, false, message);
        }
    }

    private static void handleSessionAction(ServerLevel level, ServerPlayer player,
                                            MapEditorNetwork.MapEditorActionC2SPayload action) {
        MapEditSession session = ACTIVE_SESSIONS.get(level.dimension());
        if (session == null) {
            notifyError(player, "请先开启地图编辑模式");
            MapEditorSafety.broadcast(level, player, false, "请先开启地图编辑模式");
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
                    BoundingBox bb = BoundingBox.fromCorners(session.selPos1, session.selPos2);
                    String dim = level.dimension().location().toString();
                    try {
                        MapTerrain.checkOutsideLobby(level, bb);
                    } catch (RuntimeException error) {
                        feedback = error.getMessage();
                        break;
                    }
                    var overlaps = MapPlacementRegistry.findOverlaps(dim, session.mapId, AABB.of(bb));
                    if (!overlaps.isEmpty()) {
                        feedback = "选区与已登记地图重叠：" + overlaps.stream()
                                .map(r -> r.mapId).collect(java.util.stream.Collectors.joining(", "));
                        break;
                    }
                    session.pushManifestUndo("同步选区到地图范围");
                    session.bindTerrain(dim, bb);
                    session.origin = new BlockPos(bb.minX(), bb.minY(), bb.minZ());
                    session.draft.defaultOrigin = MapPackageManifest.IntPos.from(session.origin);
                    session.draft.blockSize = new MapPackageManifest.IntPos(bb.getXSpan(), bb.getYSpan(), bb.getZSpan());
                    session.draft.resetPasteArea = new MapPackageManifest.BoxData(
                            bb.minX(), bb.minY(), bb.minZ(), bb.maxX(), bb.maxY(), bb.maxZ());
                    session.draft.playArea = session.draft.resetPasteArea.copy();
                    session.draft.resetTemplateArea = session.draft.resetPasteArea.copy();
                    session.dirtyBlocks = true;
                    AABB conflictBounds = MapPlacementRegistry.computeWorldBounds(session.draft, session.origin)
                            .minmax(AABB.of(bb));
                    MapPlacementRegistry.registerExact(level.getServer(), dim, session.mapId, session.origin,
                            conflictBounds, bb, true, false);
                    feedback = String.format(Locale.ROOT, "已将选区设为地图范围 (%dx%dx%d)",
                            bb.getXSpan(), bb.getYSpan(), bb.getZSpan());
                } else {
                    feedback = "请先设置方块选区 Pos1 与 Pos2";
                }
            }
            case REVERT_BLOCKS -> {
                restoreSaved(level, player, false);
                return;
            }
            case TELEPORT_TO -> {
                if ("session:home".equals(action.targetId())) {
                    MapEditorSafety.teleportEditorToMap(level, player, session);
                    feedback = "已传送回地图编辑区 " + session.mapId;
                } else {
                    player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                    player.fallDistance = 0f;
                    player.teleportTo(level, action.x(), action.y(), action.z(), action.yaw(), action.pitch());
                    feedback = String.format(Locale.ROOT, "已传送至 (%.1f, %.1f, %.1f)", action.x(), action.y(), action.z());
                }
            }
            default -> {
            }
        }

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

    private static boolean insideTerrain(ServerLevel level, MapEditSession session, BoundingBox box) {
        var terrain = MapEditorSafety.requireTerrain(session, level);
        return terrain.isInside(new BlockPos(box.minX(), box.minY(), box.minZ()))
                && terrain.isInside(new BlockPos(box.maxX(), box.maxY(), box.maxZ()));
    }

    private static String performBlockFill(ServerLevel level, MapEditSession session, String blockSpec) {
        BoundingBox box = selectionBox(session);
        if (box == null) return "请先设置方块选区 Pos1 与 Pos2";
        if (!insideTerrain(level, session, box)) return "方块选区超出当前地图地形范围";
        try { MapTerrain.checkOutsideLobby(level, box); } catch (RuntimeException e) { return e.getMessage(); }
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
        if (!insideTerrain(level, session, box)) return "方块选区超出当前地图地形范围";
        try { MapTerrain.checkOutsideLobby(level, box); } catch (RuntimeException e) { return e.getMessage(); }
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
        if (!insideTerrain(level, session, box)) return "方块选区超出当前地图地形范围";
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
        BoundingBox pasteBox;
        try { pasteBox = MapTerrain.bounds(target, clip.sizeX, clip.sizeY, clip.sizeZ); }
        catch (RuntimeException error) { return "粘贴范围无效"; }
        BoundingBox terrain = MapEditorSafety.requireTerrain(session, level);
        if (!terrain.isInside(new BlockPos(pasteBox.minX(), pasteBox.minY(), pasteBox.minZ()))
                || !terrain.isInside(new BlockPos(pasteBox.maxX(), pasteBox.maxY(), pasteBox.maxZ())))
            return "粘贴范围超出当前地图地形";
        try { MapTerrain.checkOutsideLobby(level, pasteBox); } catch (RuntimeException e) { return e.getMessage(); }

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
        String prevMapName = areas.mapName;
        String prevDisplayName = areas.mapDisplayName;
        String prevDescription = areas.mapDescription;
        var prevSettings = areas.areasSettings;
        var prevSpectatorSpawn = areas.getSpectatorSpawnPos();
        var prevPlayOffset = areas.getPlayAreaOffset();
        var prevPlayArea = areas.getPlayArea();
        var prevResetPasteArea = areas.getResetPasteArea();
        var prevResetTemplateArea = areas.getResetTemplateArea();
        int prevRoomCount = areas.getRoomCount();
        Map<Integer, net.minecraft.world.phys.Vec3> prevRooms = new HashMap<>(areas.getRoomPositions());
        var prevSceneArea = areas.getSceneArea();
        boolean prevSceneAreaConfigured = areas.isSceneAreaConfigured();
        List<String> prevAvailableMinigameIds = new ArrayList<>(areas.availableMinigameIds);
        List<String> prevSabotageMinigameIds = new ArrayList<>(areas.sabotageMinigameIds);
        List<BlockPos> prevResetPoints = new ArrayList<>(GameUtils.resetPoints);
        Map<BlockPos, Integer> prevTaskBlocks = GameUtils.taskBlocks == null ? null : new HashMap<>(GameUtils.taskBlocks);

        try {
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
            session.draft.npcSpawns.clear();
            session.draft.npcSpawns.addAll(net.exmo.sre.npc.runtime.NpcMapScanner.scanWorldAreas(level, areas));
        } finally {
            areas.mapName = prevMapName;
            areas.mapDisplayName = prevDisplayName;
            areas.mapDescription = prevDescription;
            areas.areasSettings = prevSettings;
            areas.setSpectatorSpawnPos(prevSpectatorSpawn);
            areas.setPlayAreaOffset(prevPlayOffset);
            areas.setPlayArea(prevPlayArea);
            areas.setResetPasteArea(prevResetPasteArea);
            areas.setResetTemplateArea(prevResetTemplateArea);
            areas.setRoomCount(prevRoomCount);
            areas.getRoomPositions().clear();
            areas.getRoomPositions().putAll(prevRooms);
            areas.setSceneArea(prevSceneArea);
            areas.setSceneAreaConfigured(prevSceneAreaConfigured);
            areas.availableMinigameIds.clear();
            areas.availableMinigameIds.addAll(prevAvailableMinigameIds);
            areas.sabotageMinigameIds.clear();
            areas.sabotageMinigameIds.addAll(prevSabotageMinigameIds);
            GameUtils.resetPoints.clear();
            GameUtils.resetPoints.addAll(prevResetPoints);
            if (prevTaskBlocks != null) {
                if (GameUtils.taskBlocks == null) GameUtils.taskBlocks = new HashMap<>();
                GameUtils.taskBlocks.clear();
                GameUtils.taskBlocks.putAll(prevTaskBlocks);
            }
            areas.sync();
        }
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
        MapEditorFlow.run(level, requester, "正在应用地图 " + rawMapId, () -> {
            if (isEditing(level)) throw new IllegalStateException("请先退出编辑模式");
            String id = MapPackageRepository.normalizeMapId(rawMapId);
            if (pasteBlocks) return MapEditorFlow.place(level, requester, id, customOrigin, false, policy);
            return MapPackageLoader.loadMapAsync(level, id, customOrigin, false, true)
                    .thenApply(r -> new OperationResult(r.success(), id, r.message(), 0));
        });
    }
}
