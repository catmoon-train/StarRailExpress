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
import io.wifi.utils.SreI18n;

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
            sendState(player, session, SreI18n.tr("sre.auto.748ec1aa8b01") + session.mapId);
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
        MapEditorFlow.run(level, requester, SreI18n.tr("sre.auto.834fd3741972") + rawMapId, () -> {
            String id = MapPackageRepository.normalizeMapId(rawMapId);
            if (isEditing(level)) throw new IllegalStateException(SreI18n.tr("sre.auto.69e466874921"));
            Path file = draftFile(level.getServer(), id);
            if (restoreExistingDraft && customOrigin == null && Files.isRegularFile(file)) {
                return MapAsyncExecutor.supplyAsync(() -> {
                    try { return MapEditSession.loadDraftFrom(file); }
                    catch (IOException e) { throw new IllegalStateException(SreI18n.tr("sre.auto.2d8ce7a3e395"), e); }
                }).thenApplyAsync(session -> {
                    validateDraft(level, id, session);
                    MapEditorSafety.enter(level, requester, session,
                            s -> activateSession(level, s, SreI18n.tr("sre.auto.d72200c82bf1") + id), false);
                    return OperationResult.ok(id, SreI18n.tr("sre.auto.d72200c82bf1") + id, 0);
                }, level.getServer());
            }
            return MapEditorFlow.edit(level, requester, id, customOrigin, policy);
        });
    }

    private static void validateDraft(ServerLevel level, String id, MapEditSession session) {
        if (session == null || !id.equals(session.mapId)) throw new IllegalStateException(SreI18n.tr("sre.auto.74757112e39a"));
        var box = MapEditorSafety.requireTerrain(session, level);
        if (!box.equals(MapEditorSafety.requirePlacedTerrain(level, id))
                || !MapPlacementRegistry.findOverlaps(session.terrainDimension, id, AABB.of(box)).isEmpty())
            throw new IllegalStateException(SreI18n.tr("sre.auto.9525f8c64488"));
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
        return MapEditorFlow.run(level, player, SreI18n.tr("sre.auto.6915448635ad") + id,
                () -> saveTerrain(level, MapPackageRepository.normalizeMapId(id)));
    }

    private static CompletableFuture<OperationResult> saveTerrain(ServerLevel level, String id) {
        var session = getSession(level);
        if (session != null && id.equals(session.mapId)) return saveSession(level, session, id, false, "");
        var box = MapEditorSafety.requirePlacedTerrain(level, id);
        if (Files.exists(draftFile(level.getServer(), id)))
            throw new IllegalStateException(SreI18n.tr("sre.auto.d0305febdbd4"));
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
            throw new IllegalStateException(SreI18n.tr("sre.auto.b6099e9ce68c"));
    }

    private static CompletableFuture<OperationResult> capture(ServerLevel level, BoundingBox box,
            MapPackageManifest manifest, boolean overwrite, boolean global) {
        MapTerrain.check(level, box);
        return FastMapPaster.captureRegionAsync(level, box).thenCompose(payload -> {
            if (payload.isEmpty()) throw new IllegalStateException(SreI18n.tr("sre.auto.0c04cb31c7c7"));
            return MapPackageRepository.savePackageAsync(level.getServer(), manifest, payload, overwrite, false, global);
        });
    }

    public static CompletableFuture<Boolean> clearPlacedMapAsync(ServerLevel level, ServerPlayer player, String id, boolean saveFirst) {
        return MapEditorFlow.run(level, player, SreI18n.tr("sre.auto.ea9751311a20") + id,
                () -> clearTerrain(level, MapPackageRepository.normalizeMapId(id), saveFirst)).thenApply(OperationResult::success);
    }

    static CompletableFuture<OperationResult> clearTerrain(ServerLevel level, String id, boolean saveFirst) {
        var box = MapEditorSafety.requirePlacedTerrain(level, id);
        var session = getSession(level);
        boolean active = session != null && id.equals(session.mapId);
        if (active && !box.equals(MapEditorSafety.requireTerrain(session, level)))
            throw new IllegalStateException(SreI18n.tr("sre.auto.e9e0648f2da9"));
        var prep = saveFirst ? saveTerrain(level, id) : completedFuture(OperationResult.ok(id, "", 0));
        return prep.thenComposeAsync(result -> {
            if (!result.success()) return completedFuture(result);
            if (!box.equals(MapEditorSafety.requirePlacedTerrain(level, id)))
                throw new IllegalStateException(SreI18n.tr("sre.auto.abc511428fa5"));
            return FastMapPaster.clearRegionAsync(level, box, true).thenApplyAsync(stats -> {
                if (stats == null) throw new IllegalStateException(SreI18n.tr("sre.auto.fdfa975f54e4"));
                MapPlacementRegistry.unregister(level.getServer(), level.dimension().location().toString(), id);
                if (active) finishEdit(level, false);
                else deleteDraftAsync(level.getServer(), id);
                if (MapPackageLoader.activeState(level).filter(s -> id.equals(s.mapId())).isPresent())
                    MapPackageLoader.clearDimension(level);
                return OperationResult.ok(id, SreI18n.tr("sre.auto.77f774702a34") + id + SreI18n.tr("sre.auto.0c7000a5dccc") + stats.blocksChanged() + SreI18n.tr("sre.auto.8c2e33c8c2f5"), 0);
            }, level.getServer());
        }, level.getServer());
    }

    static void activateSession(ServerLevel level, MapEditSession session, String message) {
        ACTIVE_SESSIONS.put(level.dimension(), session);
        persistAsync(level.getServer(), session, level.dimension().location().toString());
        broadcastState(level, session, message);
    }

    public static void stopEdit(ServerLevel level, ServerPlayer requester, boolean keepDraftOnDisk) {
        if (isBusy(level)) { notifyError(requester, SreI18n.tr("sre.auto.fe3e9f4f6c0c")); return; }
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
        broadcastInactive(level, keepDraftOnDisk ? SreI18n.tr("sre.auto.90bad53b8e76") : SreI18n.tr("sre.auto.476910c71c65"));
    }

    public static void saveAndPack(ServerLevel level, ServerPlayer requester, String overrideMapId, boolean alsoGlobal) {
        requestSave(level, requester, overrideMapId, alsoGlobal, "");
    }

    private static void requestSave(ServerLevel level, ServerPlayer requester, String target, boolean global, String next) {
        MapEditorFlow.run(level, requester, SreI18n.tr("sre.auto.54ecf64dcad3"), () -> {
            var session = getSession(level);
            if (session == null) throw new IllegalStateException(SreI18n.tr("sre.auto.e2401f252c81"));
            String id = target == null || target.isBlank() ? session.mapId : MapPackageRepository.normalizeMapId(target);
            return saveSession(level, session, id, global, next);
        });
    }

    private static CompletableFuture<OperationResult> saveSession(ServerLevel level, MapEditSession session,
            String id, boolean global, String next) {
        var box = MapEditorSafety.requireTerrain(session, level);
        if (!box.equals(MapEditorSafety.requirePlacedTerrain(level, session.mapId)))
            throw new IllegalStateException(SreI18n.tr("sre.auto.d55bfe22a1fd"));
        int revision = session.revision;
        boolean sameId = id.equals(session.mapId);
        MapPackageManifest worldSnapshot = session.draft.copy();
        worldSnapshot.id = id;
        worldSnapshot.coordinateSpace = MapPackageManifest.CoordinateSpace.WORLD;
        worldSnapshot.defaultOrigin = session.terrainOrigin;
        final MapPackageManifest local = worldSnapshot.toLocalSpace(session.terrainOrigin.toBlockPos()).ensureDefaults();
        if (!sameId && (MapPackageRepository.hasPackage(level.getServer(), id) || Files.exists(draftFile(level.getServer(), id))))
            throw new IllegalStateException(SreI18n.tr("sre.auto.01719aa490a1"));
        return capture(level, box, local, sameId, global).thenApplyAsync(result -> {
            if (!result.success()) return result;
            pushMapListToEditors(level);
            if (!sameId) return result;
            if (getSession(level) != session || !session.acknowledgeSave(revision))
                return OperationResult.fail(id, SreI18n.tr("sre.auto.47c6d97ed323"));
            MapPlacementRegistry.markDirty(level.getServer(), session.terrainDimension, id, false);
            persistAsync(level.getServer(), session, session.terrainDimension);
            broadcastState(level, session, result.message());
            if ("apply".equals(next)) {
                if (!MapPackageLoader.tryLoadPackageConfigSync(level, id, session.terrainOrigin.toBlockPos()))
                    return OperationResult.fail(id, SreI18n.tr("sre.auto.d7d594d99366"));
                MapPackageRepository.syncVoteEntry(level.getServer(), local);
                applyDraftToLiveWorldComponent(level, session);
                return OperationResult.ok(id, SreI18n.tr("sre.auto.2480bd7b8787") + id + SreI18n.tr("sre.auto.452e7c81d818"), result.bytes());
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
        MapEditorFlow.run(level, player, SreI18n.tr("sre.auto.3a263520fd7e"), () -> {
            var session = getSession(level);
            if (session == null) throw new IllegalStateException(SreI18n.tr("sre.auto.1b8f1cbbd12f"));
            var box = MapEditorSafety.requireTerrain(session, level);
            int revision = session.revision;
            return MapEditorFlow.readPackage(level, session.mapId).thenComposeAsync(pkg -> {
                requireSameSize(pkg, box);
                if (!box.equals(MapEditorSafety.requirePlacedTerrain(level, session.mapId)))
                    throw new IllegalStateException(SreI18n.tr("sre.auto.ef3073bdd011"));
                return FastMapPaster.pastePayloadAsync(level, pkg.blocks(), session.terrainOrigin.toBlockPos(), true);
            }, level.getServer()).thenApplyAsync(stats -> {
                if (stats == null || getSession(level) != session || session.revision != revision)
                    throw new IllegalStateException(SreI18n.tr("sre.auto.8e43defee306"));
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
                    broadcastState(level, session, SreI18n.tr("sre.auto.2dddb355b6cb"));
                }
                return OperationResult.ok(session.mapId, SreI18n.tr("sre.auto.26b9a3d60101") + session.mapId + SreI18n.tr("sre.auto.851fe28658ad"), 0);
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
            notifyError(player, SreI18n.tr("sre.auto.a04c1bf9ab56"));
            MapEditorSafety.broadcast(level, player, true, SreI18n.tr("sre.auto.a04c1bf9ab56"));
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
            case CREATE_NEW_MAP -> MapEditorFlow.run(level, player, SreI18n.tr("sre.auto.d72565a45466"), () -> {
                String id = MapPackageRepository.normalizeMapId(action.targetId());
                if (isEditing(level) || Files.exists(draftFile(level.getServer(), id)))
                    throw new IllegalStateException(SreI18n.tr("sre.auto.3f8d0ea4c009"));
                return completedFuture(MapEditorSafety.createNew(level, player, id,
                        BlockPos.containing(action.x(), action.y(), action.z()), s -> activateSession(level, s, SreI18n.tr("sre.auto.e794c358ec34") + id)));
            });
            case STOP_EDIT -> stopEdit(level, player, action.intParam() != 0);
            case STOP_EDIT_AND_CLEAR -> {
                MapEditSession s = ACTIVE_SESSIONS.get(level.dimension());
                if (s != null) {
                    clearPlacedMapAsync(level, player, s.mapId, action.intParam() == 1);
                } else {
                    notifyInfo(player, SreI18n.tr("sre.auto.92f0712c9d06"));
                    MapEditorSafety.broadcast(level, player, false, SreI18n.tr("sre.auto.92f0712c9d06"));
                }
            }
            case GIVE_EDITOR_WAND -> {
                if (player.gameMode.getGameModeForPlayer() != GameType.CREATIVE) {
                    player.setGameMode(GameType.CREATIVE);
                }
                giveEditorWandIfMissing(player);
                notifySuccess(player, SreI18n.tr("sre.auto.883e9a4dcbbb"));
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
            case CLEANUP_LEGACY_DATA -> MapEditorFlow.run(level, player, SreI18n.tr("sre.auto.9ce27b1e0b24"), () ->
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
                MapEditorFlow.run(level, player, SreI18n.tr("sre.auto.d7af13bac2d5"), () ->
                        MapPackageRepository.importPackageAsync(level.getServer(), action.paramA(), action.targetId(),
                                customOrigin, null, level.dimension().location().toString(), overwrite))
                        .thenAccept(result -> { if (result.success()) pushMapListToEditors(level); });
            }
            case MIGRATE_LEGACY -> MapEditorFlow.run(level, player, SreI18n.tr("sre.auto.6f185ef4aae2"), () ->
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
                    String msg = SreI18n.tr("sre.auto.e2f7a45098f4");
                    notifyError(player, msg);
                    MapEditorSafety.broadcast(level, player, false, msg);
                    return;
                }
                boolean random = "random".equalsIgnoreCase(action.paramA());
                boolean ok = random ? MapManager.loadRandomMap(level) : MapManager.loadMap(level, action.targetId());
                if (ok) {
                    String activeName = AreasWorldComponent.KEY.get(level).mapName;
                    String msg = random ? (SreI18n.tr("sre.auto.25a75f58cee1") + activeName) : (SreI18n.tr("sre.auto.8ab5e25b16da") + activeName);
                    notifySuccess(player, msg);
                    MapEditorSafety.broadcast(level, player, false, msg);
                } else {
                    String msg = SreI18n.tr("sre.auto.3b6210d9e553") + action.targetId();
                    notifyError(player, msg);
                    MapEditorSafety.broadcast(level, player, false, msg);
                }
            }
            default -> handleSessionAction(level, player, action);
        }
    }

    private static void exportMap(ServerLevel level, ServerPlayer player, String mapId, boolean global, boolean overwrite) {
        MapEditorFlow.run(level, player, SreI18n.tr("sre.auto.071477c43804") + mapId, () -> {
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
        String message = error != null ? error.getMessage() : result == null ? SreI18n.tr("sre.auto.5fa802bef51f") : result.message();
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
            notifyError(player, SreI18n.tr("sre.auto.d246c13b0031"));
            MapEditorSafety.broadcast(level, player, false, SreI18n.tr("sre.auto.d246c13b0031"));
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
                session.pushManifestUndo(SreI18n.tr("sre.auto.8d619edb0ffa"));
                int roomId = action.intParam() > 0 ? action.intParam() : nextFreeRoomId(session.draft);
                session.draft.roomPositions.put(roomId, new MapPackageManifest.Vec3Data(action.x(), action.y(), action.z()));
                if (roomId > session.draft.roomCount) session.draft.roomCount = roomId;
                session.selectedId = "room:" + roomId;
                feedback = SreI18n.tr("sre.auto.7802fa636564") + roomId;
            }
            case REMOVE_ROOM -> {
                int roomId = action.intParam();
                if (session.draft.roomPositions.containsKey(roomId)) {
                    session.pushManifestUndo(SreI18n.tr("sre.auto.7cefbd6fceb0") + roomId);
                    session.draft.roomPositions.remove(roomId);
                    feedback = SreI18n.tr("sre.auto.11f86f3b8ffe") + roomId;
                }
            }
            case SET_ROOM_COUNT -> {
                session.pushManifestUndo(SreI18n.tr("sre.auto.dc178982134c"));
                session.draft.roomCount = Math.max(1, action.intParam());
                feedback = SreI18n.tr("sre.auto.526002fc3e82") + session.draft.roomCount;
            }
            case ADD_TASK -> {
                session.pushManifestUndo(SreI18n.tr("sre.auto.e7916955b56b"));
                MapPackageManifest.TaskPointEntry tp = new MapPackageManifest.TaskPointEntry(
                        (int) Math.floor(action.x()), (int) Math.floor(action.y()), (int) Math.floor(action.z()),
                        Math.max(1, action.intParam()), action.paramA(), true);
                tp.minigameId = action.paramB();
                session.draft.taskPoints.add(tp);
                session.selectedId = "task:" + (session.draft.taskPoints.size() - 1);
                feedback = SreI18n.tr("sre.auto.938697189a77") + tp.taskType + ")";
            }
            case UPDATE_TASK -> {
                int idx = parseSuffixIndex(action.targetId(), "task:");
                if (idx >= 0 && idx < session.draft.taskPoints.size()) {
                    session.pushManifestUndo(SreI18n.tr("sre.auto.41e5d2ac5f6b") + idx);
                    MapPackageManifest.TaskPointEntry tp = session.draft.taskPoints.get(idx);
                    tp.x = (int) Math.floor(action.x());
                    tp.y = (int) Math.floor(action.y());
                    tp.z = (int) Math.floor(action.z());
                    if (action.intParam() > 0) tp.taskType = action.intParam();
                    if (!action.paramA().isEmpty()) tp.label = action.paramA();
                    if (!action.paramB().isEmpty()) tp.minigameId = action.paramB();
                    tp.custom = true;
                    feedback = SreI18n.tr("sre.auto.57d2e231e190") + idx;
                }
            }
            case REMOVE_TASK -> {
                int idx = parseSuffixIndex(action.targetId(), "task:");
                if (idx >= 0 && idx < session.draft.taskPoints.size()) {
                    session.pushManifestUndo(SreI18n.tr("sre.auto.aa46d4a313ad") + idx);
                    session.draft.taskPoints.remove(idx);
                    session.selectedId = "area:playArea";
                    feedback = SreI18n.tr("sre.auto.5ff257715f80") + idx;
                }
            }
            case RESCAN_TASKS -> {
                session.pushManifestUndo(SreI18n.tr("sre.auto.cafc0424cb57"));
                rescanIntoSession(level, session, action.intParam() != 0);
                feedback = SreI18n.tr("sre.auto.e7bb77fb2fc6") + session.draft.taskPoints.size() + SreI18n.tr("sre.auto.03431d4e5b27") + session.draft.resetPoints.size();
            }
            case ADD_WAYPOINT -> {
                session.pushManifestUndo(SreI18n.tr("sre.auto.2727f0c68792"));
                String name = action.paramA().isBlank() ? (SreI18n.tr("sre.auto.33a83cbac913") + (session.draft.waypoints.size() + 1)) : action.paramA();
                int color = action.intParam() == 0 ? 0xFFD4AF37 : action.intParam();
                session.draft.waypoints.add(new MapPackageManifest.WaypointEntry(
                        name, (int) Math.floor(action.x()), (int) Math.floor(action.y()), (int) Math.floor(action.z()), color));
                session.selectedId = "waypoint:" + (session.draft.waypoints.size() - 1);
                feedback = SreI18n.tr("sre.auto.c6ba437eb306") + name;
            }
            case REMOVE_WAYPOINT -> {
                int idx = parseSuffixIndex(action.targetId(), "waypoint:");
                if (idx >= 0 && idx < session.draft.waypoints.size()) {
                    session.pushManifestUndo(SreI18n.tr("sre.auto.18c8de2fdfab") + idx);
                    session.draft.waypoints.remove(idx);
                    session.selectedId = "area:playArea";
                    feedback = SreI18n.tr("sre.auto.50903543dc36") + idx;
                }
            }
            case UPDATE_VOTE_META -> {
                session.pushManifestUndo(SreI18n.tr("sre.auto.d800134c0bd6"));
                if (!action.paramA().isBlank()) session.draft.vote.displayName = action.paramA();
                session.draft.vote.description = action.paramB();
                session.draft.vote.minCount = (int) action.x();
                session.draft.vote.maxCount = (int) action.y();
                session.draft.vote.canSelect = action.intParam() != 0;
                feedback = SreI18n.tr("sre.auto.a87312e7cda7");
            }
            case SET_BLOCK_SEL -> {
                BlockPos p = BlockPos.containing(action.x(), action.y(), action.z());
                if (action.intParam() == 1) session.selPos1 = p;
                else session.selPos2 = p;
                session.touch();
                feedback = SreI18n.tr("sre.auto.7620108f1af1") + (action.intParam() == 1 ? "Pos1" : "Pos2") + ": " + p.toShortString();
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
                        feedback = SreI18n.tr("sre.auto.19e2cb4b5eee") + overlaps.stream()
                                .map(r -> r.mapId).collect(java.util.stream.Collectors.joining(", "));
                        break;
                    }
                    session.pushManifestUndo(SreI18n.tr("sre.auto.838c4ca4bfbf"));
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
                    feedback = String.format(Locale.ROOT, SreI18n.tr("sre.auto.d3ff63ba047c"),
                            bb.getXSpan(), bb.getYSpan(), bb.getZSpan());
                } else {
                    feedback = SreI18n.tr("sre.auto.3b7afc9c1741");
                }
            }
            case REVERT_BLOCKS -> {
                restoreSaved(level, player, false);
                return;
            }
            case TELEPORT_TO -> {
                if ("session:home".equals(action.targetId())) {
                    MapEditorSafety.teleportEditorToMap(level, player, session);
                    feedback = SreI18n.tr("sre.auto.a4232f60fb1f") + session.mapId;
                } else {
                    player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                    player.fallDistance = 0f;
                    player.teleportTo(level, action.x(), action.y(), action.z(), action.yaw(), action.pitch());
                    feedback = String.format(Locale.ROOT, SreI18n.tr("sre.auto.0b2e47c55fbf"), action.x(), action.y(), action.z());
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
            session.pushManifestUndo(SreI18n.tr("sre.auto.1f8e754b1faf"));
            session.draft.spectatorSpawnPos.x = x;
            session.draft.spectatorSpawnPos.y = y;
            session.draft.spectatorSpawnPos.z = z;
            return SreI18n.tr("sre.auto.0203b41acc01");
        }
        if ("point:meeting".equals(targetId)) {
            session.pushManifestUndo(SreI18n.tr("sre.auto.a68614194612"));
            session.draft.settings.meetingPosition = new AreasSettingUtils.StoreableVec3(x, y, z);
            return SreI18n.tr("sre.auto.1399b402003d");
        }
        if ("point:halloweenNpc".equals(targetId)) {
            session.pushManifestUndo(SreI18n.tr("sre.auto.9e988f0bcfa7"));
            session.draft.settings.halloweenNpcSpawnPos = new AreasSettingUtils.StoreableBlockPos(
                    (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
            return SreI18n.tr("sre.auto.a330a41e7e27");
        }
        if (targetId.startsWith("room:")) {
            int roomId = parseSuffixIndex(targetId, "room:");
            if (roomId >= 0) {
                session.pushManifestUndo(SreI18n.tr("sre.auto.19cc024e137e") + roomId);
                session.draft.roomPositions.put(roomId, new MapPackageManifest.Vec3Data(x, y, z));
                return SreI18n.tr("sre.auto.9dc02d5826e7") + roomId;
            }
        }
        if (targetId.startsWith("task:")) {
            int idx = parseSuffixIndex(targetId, "task:");
            if (idx >= 0 && idx < session.draft.taskPoints.size()) {
                session.pushManifestUndo(SreI18n.tr("sre.auto.b45646e8eedf") + idx);
                MapPackageManifest.TaskPointEntry tp = session.draft.taskPoints.get(idx);
                tp.x = (int) Math.floor(x);
                tp.y = (int) Math.floor(y);
                tp.z = (int) Math.floor(z);
                tp.custom = true;
                return SreI18n.tr("sre.auto.3bd6e1109a9a") + idx;
            }
        }
        if (targetId.startsWith("waypoint:")) {
            int idx = parseSuffixIndex(targetId, "waypoint:");
            if (idx >= 0 && idx < session.draft.waypoints.size()) {
                session.pushManifestUndo(SreI18n.tr("sre.auto.84f815e5014a") + idx);
                MapPackageManifest.WaypointEntry wp = session.draft.waypoints.get(idx);
                wp.x = (int) Math.floor(x);
                wp.y = (int) Math.floor(y);
                wp.z = (int) Math.floor(z);
                return SreI18n.tr("sre.auto.05bc6dabb4d0") + wp.name;
            }
        }
        return SreI18n.tr("sre.auto.64c219b6fec3") + targetId;
    }

    private static String applySetOrientedPoint(MapEditSession session, String targetId,
                                                double x, double y, double z, float yaw, float pitch) {
        if ("point:spectatorSpawn".equals(targetId)) {
            session.pushManifestUndo(SreI18n.tr("sre.auto.2b03c5b3eb3d"));
            session.draft.spectatorSpawnPos = new MapPackageManifest.OrientedPos(x, y, z, yaw, pitch);
            return SreI18n.tr("sre.auto.d82c81f3a445");
        }
        return applyMovePoint(session, targetId, x, y, z);
    }

    private static String applySetArea(MapEditSession session, String targetId,
                                       double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        MapPackageManifest.BoxData box = new MapPackageManifest.BoxData(minX, minY, minZ, maxX, maxY, maxZ);
        session.pushManifestUndo(SreI18n.tr("sre.auto.a10e0179ba05") + targetId);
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
                return SreI18n.tr("sre.auto.134eaf8d5bc7") + targetId;
            }
        }
        return SreI18n.tr("sre.auto.c92ccde80708") + targetId;
    }

    private static String applyMoveArea(MapEditSession session, String targetId, double dx, double dy, double dz) {
        MapPackageManifest.BoxData cur = switch (targetId) {
            case "area:playArea" -> session.draft.playArea;
            case "area:resetPasteArea" -> session.draft.resetPasteArea;
            case "area:resetTemplateArea" -> session.draft.resetTemplateArea;
            case "area:sceneArea" -> session.draft.sceneArea;
            default -> null;
        };
        if (cur == null) return SreI18n.tr("sre.auto.caa880861ffd") + targetId;
        return applySetArea(session, targetId,
                cur.minX + dx, cur.minY + dy, cur.minZ + dz,
                cur.maxX + dx, cur.maxY + dy, cur.maxZ + dz);
    }

    private static String applySetOrigin(MapEditSession session, BlockPos newOrigin, boolean shiftAllCoords) {
        session.pushManifestUndo(SreI18n.tr("sre.auto.bc418623c3f9"));
        if (shiftAllCoords) {
            MapPackageManifest local = session.toLocalManifestForSave();
            session.origin = newOrigin.immutable();
            session.draft = local.resolveToWorld(session.origin);
            return SreI18n.tr("sre.auto.a297a351f0b4") + newOrigin.toShortString();
        } else {
            session.origin = newOrigin.immutable();
            session.draft.defaultOrigin = MapPackageManifest.IntPos.from(session.origin);
            return SreI18n.tr("sre.auto.5676df93944d") + newOrigin.toShortString();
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
        if (box == null) return SreI18n.tr("sre.auto.3b7afc9c1741");
        if (!insideTerrain(level, session, box)) return SreI18n.tr("sre.auto.d0b4c88a9eb6");
        try { MapTerrain.checkOutsideLobby(level, box); } catch (RuntimeException e) { return e.getMessage(); }
        long vol = (long) box.getXSpan() * box.getYSpan() * box.getZSpan();
        if (vol > MAX_REGION_OP_BLOCKS) return SreI18n.tr("sre.auto.afae1f430fc2") + MAX_REGION_OP_BLOCKS + SreI18n.tr("sre.auto.752cb30b3b43");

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
        session.pushBlockUndo(changes, SreI18n.tr("sre.auto.6cf9dbcafb65") + blockSpec);
        return SreI18n.tr("sre.auto.e7e41b11c29b") + changes.size() + SreI18n.tr("sre.auto.8c18b1bc7a95") + blockSpec;
    }

    private static String performBlockReplace(ServerLevel level, MapEditSession session, String fromSpec, String toSpec) {
        BoundingBox box = selectionBox(session);
        if (box == null) return SreI18n.tr("sre.auto.3b7afc9c1741");
        if (!insideTerrain(level, session, box)) return SreI18n.tr("sre.auto.d0b4c88a9eb6");
        try { MapTerrain.checkOutsideLobby(level, box); } catch (RuntimeException e) { return e.getMessage(); }
        long vol = (long) box.getXSpan() * box.getYSpan() * box.getZSpan();
        if (vol > MAX_REGION_OP_BLOCKS) return SreI18n.tr("sre.auto.afae1f430fc2") + MAX_REGION_OP_BLOCKS + SreI18n.tr("sre.auto.f89c3afb4836");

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
        session.pushBlockUndo(changes, SreI18n.tr("sre.auto.b373841ee19e") + fromSpec + " -> " + toSpec);
        return SreI18n.tr("sre.auto.b0871f51cd01") + changes.size() + SreI18n.tr("sre.auto.8c2e33c8c2f5");
    }

    private static String performBlockCopy(ServerLevel level, MapEditSession session) {
        BoundingBox box = selectionBox(session);
        if (box == null) return SreI18n.tr("sre.auto.3b7afc9c1741");
        if (!insideTerrain(level, session, box)) return SreI18n.tr("sre.auto.d0b4c88a9eb6");
        long vol = (long) box.getXSpan() * box.getYSpan() * box.getZSpan();
        if (vol > MAX_REGION_OP_BLOCKS) return SreI18n.tr("sre.auto.afae1f430fc2") + MAX_REGION_OP_BLOCKS + SreI18n.tr("sre.auto.f89c3afb4836");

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
        return String.format(Locale.ROOT, SreI18n.tr("sre.auto.2600d055c7f6"), box.getXSpan(), box.getYSpan(), box.getZSpan());
    }

    private static String performBlockPaste(ServerLevel level, MapEditSession session, BlockPos target) {
        MapBlockPayload clip = session.blockClipboard;
        if (clip == null) return SreI18n.tr("sre.auto.110d0d6fe6cb");
        if (clip.volume() > MAX_REGION_OP_BLOCKS) return SreI18n.tr("sre.auto.2ea9a2cbaa49");
        BoundingBox pasteBox;
        try { pasteBox = MapTerrain.bounds(target, clip.sizeX, clip.sizeY, clip.sizeZ); }
        catch (RuntimeException error) { return SreI18n.tr("sre.auto.62d9bf84705e"); }
        BoundingBox terrain = MapEditorSafety.requireTerrain(session, level);
        if (!terrain.isInside(new BlockPos(pasteBox.minX(), pasteBox.minY(), pasteBox.minZ()))
                || !terrain.isInside(new BlockPos(pasteBox.maxX(), pasteBox.maxY(), pasteBox.maxZ())))
            return SreI18n.tr("sre.auto.0506d82e48de");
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
        session.pushBlockUndo(changes, SreI18n.tr("sre.auto.ffcc2efe3329"));
        return SreI18n.tr("sre.auto.a93c82bb81e7") + changes.size() + SreI18n.tr("sre.auto.29cc6f913ebe") + target.toShortString();
    }

    // ======================== Undo / Redo Execution ========================

    private static String performUndo(ServerLevel level, MapEditSession session) {
        MapEditSession.UndoStep step = session.popUndo();
        if (step == null) return SreI18n.tr("sre.auto.6b117f68cf9f");
        if (step instanceof MapEditSession.ManifestUndoStep m) {
            session.pushRedo(new MapEditSession.ManifestUndoStep(session.draft.copy(), session.origin, m.description()));
            session.draft = m.before().copy();
            session.origin = m.beforeOrigin();
            session.dirtyMeta = true;
            session.touch();
            return SreI18n.tr("sre.auto.50639bcca711") + m.description();
        } else if (step instanceof MapEditSession.BlockUndoStep b) {
            applyBlockRecords(level, b.changes(), true);
            session.pushRedo(b);
            session.touch();
            return SreI18n.tr("sre.auto.d7d1c81f3740") + b.description();
        }
        return "";
    }

    private static String performRedo(ServerLevel level, MapEditSession session) {
        MapEditSession.UndoStep step = session.popRedo();
        if (step == null) return SreI18n.tr("sre.auto.401a93a46161");
        if (step instanceof MapEditSession.ManifestUndoStep m) {
            session.pushUndoRaw(new MapEditSession.ManifestUndoStep(session.draft.copy(), session.origin, m.description()));
            session.draft = m.before().copy();
            session.origin = m.beforeOrigin();
            session.dirtyMeta = true;
            session.touch();
            return SreI18n.tr("sre.auto.c86d56625c0e") + m.description();
        } else if (step instanceof MapEditSession.BlockUndoStep b) {
            applyBlockRecords(level, b.changes(), false);
            session.pushUndoRaw(b);
            session.touch();
            return SreI18n.tr("sre.auto.21203447bce8") + b.description();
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
        MapEditorFlow.run(level, requester, SreI18n.tr("sre.auto.22b96065521c") + rawMapId, () -> {
            if (isEditing(level)) throw new IllegalStateException(SreI18n.tr("sre.auto.a25d3e9ff018"));
            String id = MapPackageRepository.normalizeMapId(rawMapId);
            if (pasteBlocks) return MapEditorFlow.place(level, requester, id, customOrigin, false, policy);
            return MapPackageLoader.loadMapAsync(level, id, customOrigin, false, true)
                    .thenApply(r -> new OperationResult(r.success(), id, r.message(), 0));
        });
    }
}
