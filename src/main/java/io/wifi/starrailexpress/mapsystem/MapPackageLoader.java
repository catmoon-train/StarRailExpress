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

package io.wifi.starrailexpress.mapsystem;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.MapManager;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.starrailexpress.game.data.WaypointManager;
import io.wifi.starrailexpress.network.MapIntroData;
import io.wifi.starrailexpress.scenery.network.SceneAssetNetwork;
import io.wifi.starrailexpress.scenery.server.SceneAssetServer;
import io.wifi.starrailexpress.scenery.server.SceneLibrary;
import io.wifi.starrailexpress.util.WaypointSync;
import io.wifi.starrailexpress.game.MapResetManager;
import io.wifi.starrailexpress.jiangnan.block.BoatRouteCache;
import net.minecraft.nbt.CompoundTag;
import org.agmas.noellesroles.game.train.TrainDepartureCache;
import org.agmas.noellesroles.utils.MapScannerManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.packet.ScanAllTaskPointsPayload;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 压缩地图包（{@code .sremap}）加载与运行期状态桥接器。
 *
 * <p>
 * 职责：
 * <ul>
 *   <li>把 {@link MapPackageManifest} 按指定目标坐标 {@code targetOrigin} 应用到 {@link AreasWorldComponent}、
 *       {@link GameUtils#resetPoints}、{@link GameUtils#taskBlocks} 与 {@link WaypointManager}；</li>
 *   <li>提供全异步加载（后台解压 + 调色板预解析 + 分帧极速粘贴）；</li>
 *   <li>与 {@link io.wifi.starrailexpress.game.GameLifecycle} 对接：若当前地图存在已打包的 {@code .sremap} 方块体，
 *       开局自动走 {@link FastMapPaster} 差分极速还原，否则无缝回退旧版世界模板重置流程。</li>
 * </ul>
 */
public final class MapPackageLoader {
    private static final Map<ResourceKey<Level>, ActivePackageState> ACTIVE_BY_DIM = new ConcurrentHashMap<>();
    /** 按地图 ID 记忆管理员指定的覆盖加载坐标（不改写 .sremap 文件本身也能定点投放）。 */
    private static final Map<String, BlockPos> CUSTOM_ORIGIN_OVERRIDES = new ConcurrentHashMap<>();

    public record ActivePackageState(
            String mapId,
            BlockPos appliedOrigin,
            MapPackageCodec.MapPackage pkg,
            boolean hasCustomTasks) {
    }

    public record LoadResult(boolean success, String mapId, BlockPos origin, boolean pastedBlocks,
                             FastMapPaster.PasteStats pasteStats, String message) {
        public static LoadResult fail(String mapId, String message) {
            return new LoadResult(false, mapId, BlockPos.ZERO, false, null, message);
        }
    }

    private MapPackageLoader() {
    }

    public static Optional<ActivePackageState> activeState(ServerLevel level) {
        return Optional.ofNullable(ACTIVE_BY_DIM.get(level.dimension()));
    }

    public static void clearDimension(ServerLevel level) {
        ACTIVE_BY_DIM.remove(level.dimension());
    }

    public static void clearAll() {
        ACTIVE_BY_DIM.clear();
        CUSTOM_ORIGIN_OVERRIDES.clear();
    }

    public static void setCustomOriginOverride(String mapId, BlockPos origin) {
        if (mapId == null || mapId.isBlank()) return;
        String id = MapPackageRepository.normalizeMapId(mapId);
        if (origin == null) {
            CUSTOM_ORIGIN_OVERRIDES.remove(id);
        } else {
            CUSTOM_ORIGIN_OVERRIDES.put(id, origin.immutable());
        }
    }

    public static BlockPos getCustomOriginOverride(String mapId) {
        if (mapId == null || mapId.isBlank()) return null;
        try {
            return CUSTOM_ORIGIN_OVERRIDES.get(MapPackageRepository.normalizeMapId(mapId));
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * 若当前维度已加载含任务点的 {@code .sremap} 包，直接复用包内任务点（保护编辑器手动编辑的自定义任务点）。
     */
    public static boolean hasActivePackageTasks(ServerLevel level) {
        ActivePackageState state = ACTIVE_BY_DIM.get(level.dimension());
        if (state == null || state.pkg() == null) return false;
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        if (areas.mapName == null || !areas.mapName.equals(state.mapId())) return false;
        return !state.pkg().manifest().taskPoints.isEmpty();
    }

    /**
     * 供 {@link MapManager#loadMap} 调用的快速路径：若目标地图存在 {@code .sremap}，直接从内存缓存或文件加载并应用配置。
     *
     * @return {@code true} 表示已作为 {@code .sremap} 成功加载；{@code false} 表示该地图没有 {@code .sremap}，应走旧版 JSON 路径。
     */
    public static boolean tryLoadPackageConfigSync(ServerLevel level, String mapId, BlockPos customOrigin) {
        String normalized;
        try {
            normalized = MapPackageRepository.normalizeMapId(mapId);
        } catch (Exception ignored) {
            return false;
        }
        if (!MapPackageRepository.hasPackage(level.getServer(), normalized)) {
            ACTIVE_BY_DIM.remove(level.dimension());
            return false;
        }
        Optional<MapPackageCodec.MapPackage> pkgOpt = MapPackageRepository.loadPackageSync(level.getServer(), normalized);
        if (pkgOpt.isEmpty()) {
            return false;
        }
        MapPackageCodec.MapPackage pkg = pkgOpt.get();
        BlockPos origin = resolveTargetOrigin(pkg.manifest(), customOrigin, normalized);
        if (!normalized.equals(pkg.manifest().id)) return false;
        applyManifestToWorld(level, pkg, origin);
        return true;
    }

    /**
     * 全异步加载地图（优先 {@code .sremap}，找不到则回退旧版 JSON），支持指定目标坐标并异步极速粘贴方块。
     */
    public static CompletableFuture<LoadResult> loadMapAsync(ServerLevel level, String mapId,
            BlockPos customOrigin, boolean pasteBlocks, boolean showProgress) {
        String normalized;
        try {
            normalized = MapPackageRepository.normalizeMapId(mapId);
        } catch (Exception e) {
            return CompletableFuture.completedFuture(LoadResult.fail(mapId, SreI18n.tr("sre.auto.ecabccf3c351") + e.getMessage()));
        }
        return MapPackageRepository.loadPackageAsync(level.getServer(), normalized).thenComposeAsync(pkgOpt -> {
            if (pkgOpt.isEmpty()) {
                if (MapPackageRepository.hasPackage(level.getServer(), normalized)) {
                    return CompletableFuture.completedFuture(LoadResult.fail(normalized,
                            SreI18n.tr("sre.auto.5ef803030517")));
                }
                if (pasteBlocks || customOrigin != null) return CompletableFuture.completedFuture(
                        LoadResult.fail(normalized, SreI18n.tr("sre.auto.5f5e9994f8aa")));
                if (!MapManager.loadLegacyJsonMap(level, normalized)) return CompletableFuture.completedFuture(
                        LoadResult.fail(normalized, SreI18n.tr("sre.auto.58b79834b82b") + normalized));
                clearDimension(level);
                AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
                BlockPos anchor = MapPackageManifest.pickAnchorOrigin(
                        areas.getResetPasteArea(), areas.getResetTemplateArea(), areas.getPlayArea());
                return CompletableFuture.completedFuture(new LoadResult(true, normalized, anchor, false, null,
                        SreI18n.tr("sre.auto.909c972bebd8")));
            }

            MapPackageCodec.MapPackage pkg = pkgOpt.get();
            if (!normalized.equals(pkg.manifest().id)) return CompletableFuture.completedFuture(
                    LoadResult.fail(normalized, SreI18n.tr("sre.auto.b3a14c530f23")));
            BlockPos origin = resolveTargetOrigin(pkg.manifest(), customOrigin, normalized);
            if (pasteBlocks) {
                if (!pkg.hasBlocks()) return CompletableFuture.completedFuture(LoadResult.fail(normalized, SreI18n.tr("sre.auto.d0495f2c6ce9")));
                return placePackageAsync(level, normalized, pkg, origin, showProgress);
            }
            if (customOrigin != null) return CompletableFuture.completedFuture(LoadResult.fail(normalized, SreI18n.tr("sre.auto.405b552099ae")));
            applyManifestToWorld(level, pkg, origin);
            broadcastTaskPoints(level);
            return CompletableFuture.completedFuture(new LoadResult(true, normalized, origin, false, null, SreI18n.tr("sre.auto.1ce1cf2391da") + normalized));
        }, level.getServer());
    }

    /** 对已经过冲突检查的同一份地形执行投放，粘贴完成前不提交世界配置。 */
    public static CompletableFuture<LoadResult> placePackageAsync(ServerLevel level, String id,
            MapPackageCodec.MapPackage pkg, BlockPos origin, boolean showProgress) {
        var terrain = MapTerrain.bounds(origin, pkg.blocks().sizeX, pkg.blocks().sizeY, pkg.blocks().sizeZ);
        MapTerrain.checkOutsideLobby(level, terrain);
        var bounds = MapPlacementRegistry.computeWorldBounds(pkg.manifest(), origin).minmax(AABB.of(terrain));
        return FastMapPaster.pastePayloadAsync(level, pkg.blocks(), origin, showProgress).thenApplyAsync(stats -> {
            if (stats == null) return LoadResult.fail(id, SreI18n.tr("sre.auto.f4a6189a6954"));
            applyManifestToWorld(level, pkg, origin);
            setCustomOriginOverride(id, origin.equals(pkg.manifest().defaultOrigin.toBlockPos()) ? null : origin);
            MapPlacementRegistry.registerExact(level.getServer(), level.dimension().location().toString(), id,
                    origin, bounds, terrain, false, true);
            broadcastTaskPoints(level);
            return new LoadResult(true, id, origin, true, stats, SreI18n.tr("sre.auto.51f4e6f8b7c0") + id + SreI18n.tr("sre.auto.8354e463cdba") + origin.toShortString()
                    + SreI18n.tr("sre.auto.746600f72753") + stats.blocksChanged() + SreI18n.tr("sre.auto.8c2e33c8c2f5"));
        }, level.getServer());
    }

    /**
     * 对局开局时的极速重置入口：若当前地图是含方块数据的 {@code .sremap} 包，走 {@link FastMapPaster} 差分极速粘贴。
     *
     * @return {@code true} 已接管重置并将在完成后调用 {@code trueStartGame}；{@code false} 回退旧版模板复制。
     */
    public static boolean enqueueFastPackageReset(ServerLevel level, AreasWorldComponent areas, GameMode gameMode, int time) {
        ActivePackageState state = ACTIVE_BY_DIM.get(level.dimension());
        if (state == null || state.pkg() == null || !state.pkg().hasBlocks()) {
            return false;
        }
        if (areas.mapName == null || !areas.mapName.equals(state.mapId())) {
            return false;
        }

        BlockPos origin = state.appliedOrigin();
        MapPackageCodec.MapPackage pkg = state.pkg();
        SRE.LOGGER.info("[MapSystem] Using FastMapPaster for round reset of '{}' at {}", state.mapId(), origin.toShortString());

        ServerTaskInfoClasses.ServerTaskInfo pasteTask = FastMapPaster.createQueuePasteTask(
                level, pkg.blocks(), origin, true, stats -> {
                    GameUtils.resetEntities(level);
                    SREWorldBlackoutComponent.KEY.get(level).reset();
                    // 确保重置点与任务点来自最新已应用的包清单（保留手动编辑任务点）
                    applyPointsFromManifest(level, areas, pkg.manifest().resolveToWorld(origin));
                    broadcastTaskPoints(level);
                    // 航线 / 列车出发点 / 重置点 / 任务点缓存一并刷新：开局注册直接吃缓存，不再扫全图
                    refreshMapCaches(level, areas, pkg, origin);

                    if (!GameUtils.resetPoints.isEmpty()) {
                        var resetBlockStates = new ServerTaskInfoClasses.OnlySomeBlockResetTask(
                                GameUtils.resetPoints, level, gameMode, time, areas);
                        GameUtils.serverTaskQueue.addLast(resetBlockStates);
                    } else {
                        GameUtils.serverTaskQueue.addLast(new ServerTaskInfoClasses.SchedulerTask(2, () -> {
                            GameUtils.trueStartGame(level, gameMode, time);
                        }));
                        for (ServerPlayer p : level.players()) {
                            p.displayClientMessage(Component.translatable("message.sre.starting")
                                    .withStyle(ChatFormatting.GREEN), true);
                        }
                    }
                });
        GameUtils.serverTaskQueue.add(pasteTask);
        return true;
    }

    /** 把已解析的地图包清单应用到世界组件和运行时索引。必须在服务端主线程调用。 */
    public static void applyManifestToWorld(ServerLevel level, MapPackageCodec.MapPackage pkg, BlockPos targetOrigin) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        areas.loadReadyAreaFromFile();

        MapPackageManifest worldManifest = pkg.manifest().resolveToWorld(targetOrigin);
        areas.mapName = worldManifest.id;

        MapConfig.MapEntry voteInfo = MapManager.getVoteMapInfo(level, worldManifest.id);
        if (voteInfo != null && voteInfo.displayName != null && !voteInfo.displayName.isBlank()) {
            areas.mapDisplayName = voteInfo.displayName;
            areas.mapDescription = voteInfo.description;
        } else {
            areas.mapDisplayName = !worldManifest.vote.displayName.isBlank()
                    ? worldManifest.vote.displayName : worldManifest.id;
            areas.mapDescription = worldManifest.vote.description;
        }

        areas.areasSettings = worldManifest.settings;
        areas.setSpectatorSpawnPos(worldManifest.spectatorSpawnPos.toPosWithOrientation());
        areas.setPlayAreaOffset(worldManifest.playAreaOffset.toVec3());
        areas.setPlayArea(worldManifest.playArea.toAABB());
        areas.setResetPasteArea(worldManifest.resetPasteArea.toAABB());
        areas.setResetTemplateArea(worldManifest.resetTemplateArea.toAABB());

        areas.setRoomCount(Math.max(1, worldManifest.roomCount));
        areas.getRoomPositions().clear();
        for (Map.Entry<Integer, MapPackageManifest.Vec3Data> e : worldManifest.roomPositions.entrySet()) {
            if (e.getValue() != null) {
                areas.getRoomPositions().put(e.getKey(), e.getValue().toVec3());
            }
        }

        areas.gameModes.clear();
        areas.gameModes.addAll(worldManifest.gameModes);

        // 场景配置
        if (!worldManifest.sceneId.isBlank()) {
            SceneLibrary.Result res = SceneLibrary.loadInto(level, worldManifest.sceneId);
            if (!res.success()) {
                SceneLibrary.clearScene(areas);
                areas.setSceneId(worldManifest.sceneId);
            }
        } else if (worldManifest.sceneAreaConfigured) {
            areas.setSceneId("");
            areas.setSceneArea(worldManifest.sceneArea.toAABB());
            areas.setSceneAreaConfigured(true);
            areas.setSceneScroll(AreasWorldComponent.parseScrollAxis(
                    worldManifest.sceneScroll, AreasWorldComponent.ScrollAxis.X));
            areas.setSceneDisplayOffset(worldManifest.sceneDisplayOffset.toVec3());
            areas.setSceneAssetHash(worldManifest.sceneAssetHash);
            areas.setSceneAssetRemoteUrl(worldManifest.sceneAssetRemoteUrl);
            areas.setSceneAssetTrusted(worldManifest.sceneAssetTrusted);
        } else {
            SceneLibrary.clearScene(areas);
        }

        applyPointsFromManifest(level, areas, worldManifest);

        // 同步地图自带路径点（若有）
        if (!worldManifest.waypoints.isEmpty()) {
            WaypointManager wm = WaypointManager.get(level);
            wm.removePath(worldManifest.id);
            for (MapPackageManifest.WaypointEntry wp : worldManifest.waypoints) {
                wm.addWaypoint(worldManifest.id, wp.name, new BlockPos(wp.x, wp.y, wp.z), wp.color);
            }
            WaypointSync.syncToAll(level.getServer());
        }

        areas.sync();
        SceneAssetServer.activate(level);
        SceneAssetNetwork.sendManifestToAll(level);
        MapManager.last_start_map = worldManifest.id;

        boolean hasCustomTasks = worldManifest.taskPoints.stream().anyMatch(t -> t.custom);
        ACTIVE_BY_DIM.put(level.dimension(), new ActivePackageState(worldManifest.id, targetOrigin.immutable(), pkg, hasCustomTasks));

        // 异步刷新地图介绍缓存，不卡主线程
        MapIntroData.rebuildAsync(level.getServer(), worldManifest.id);
        // 地图包加载 / 编辑器保存 / 投放粘贴完成后就把开局要用的缓存全部刷新一遍（不扫方块），
        // 这样下一局开局只读缓存即可。
        refreshMapCaches(level, areas, pkg, targetOrigin);
    }

    public static void applyPointsFromManifest(ServerLevel level, AreasWorldComponent areas, MapPackageManifest worldManifest) {
        GameUtils.resetPoints.clear();
        for (MapPackageManifest.IntPos rp : worldManifest.resetPoints) {
            GameUtils.resetPoints.add(rp.toBlockPos());
        }
        if (GameUtils.taskBlocks == null) {
            GameUtils.taskBlocks = new HashMap<>();
        }
        GameUtils.taskBlocks.clear();
        for (MapPackageManifest.TaskPointEntry tp : worldManifest.taskPoints) {
            GameUtils.taskBlocks.put(tp.toBlockPos(), tp.taskType);
        }
        areas.availableMinigameIds.clear();
        areas.availableMinigameIds.addAll(worldManifest.availableMinigameIds);
        areas.sabotageMinigameIds.clear();
        areas.sabotageMinigameIds.addAll(worldManifest.sabotageMinigameIds);
        // 破坏任务专用的小游戏不得进入普通小游戏任务池（兼容旧地图包把同一 ID 写进两份集合的情况）
        areas.availableMinigameIds.removeAll(areas.sabotageMinigameIds);
        net.exmo.sre.npc.runtime.NpcRuntimeManager.setManifestSpawns(level, worldManifest.npcSpawns);
    }

    /**
     * 把「开局要用、但不在清单里」的地图数据（乌篷船航线、列车出发点）从地图包载荷里直接收进地图扫描缓存，
     * 同时把重置点 / 任务点缓存刷新成当前世界坐标。
     *
     * <p>
     * 压缩地图包（{@code .sremap}）开局走的是 {@link FastMapPaster} 极速粘贴，既不经过
     * {@code /tmm:game scan}，也不经过旧版模板复制，所以以前从这里开局的局永远没有航线数据
     * （开局报「没有航线缓存」）、也没有列车出发点数据。方块实体的 NBT 本来就在载荷里，
     * 这里只是遍历一遍载荷的方块实体列表，几乎零开销，且完全不需要扫世界方块 / 区块。
     * 没有航线 / 出发点的地图不会往缓存文件里写这两个字段。
     * </p>
     */
    private static void refreshMapCaches(ServerLevel level, AreasWorldComponent areas,
            MapPackageCodec.MapPackage pkg, BlockPos origin) {
        if (level == null || areas == null) {
            return;
        }
        BoatRouteCache.beginCollection();
        TrainDepartureCache.beginCollection();
        MapScannerManager.beginExtraCollection(areas);
        if (pkg != null && pkg.hasBlocks() && pkg.blocks() != null && origin != null) {
            for (MapBlockPayload.BlockEntityEntry entry : pkg.blocks().blockEntities) {
                CompoundTag tag = entry.nbt();
                BlockPos worldPos = origin.offset(entry.lx(), entry.ly(), entry.lz());
                if (BoatRouteCache.matchesTag(tag)) {
                    BoatRouteCache.collectFromTag(worldPos, tag);
                } else if (TrainDepartureCache.matchesTag(tag)) {
                    TrainDepartureCache.collectFromTag(worldPos, tag);
                }
            }
        }
        BoatRouteCache.finishCollection(areas);
        TrainDepartureCache.finishCollection(areas);
        // 无重置地图不做单点重置，重置点缓存保持原样（避免把空点位写进去后下一局关灯关不掉）
        if (!areas.areasSettings.noReset) {
            MapResetManager.saveArea(level);
        }
        // 任务点缓存同时承载可选字段 boatRoutes / trainDepartures；没有数据时字段整段省略
        MapScannerManager.saveArea(level);
    }

    private static void broadcastTaskPoints(ServerLevel level) {
        if (GameUtils.taskBlocks == null || GameUtils.taskBlocks.isEmpty()) return;
        var snapshot = org.agmas.noellesroles.game.modes.echo.content.EchoMachineTasks.snapshot(level, GameUtils.taskBlocks);
        ScanAllTaskPointsPayload payload = new ScanAllTaskPointsPayload(snapshot);
        for (ServerPlayer player : level.players()) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    private static BlockPos resolveTargetOrigin(MapPackageManifest manifest, BlockPos explicitOrigin, String mapId) {
        if (explicitOrigin != null) {
            return explicitOrigin.immutable();
        }
        BlockPos override = getCustomOriginOverride(mapId);
        if (override != null) {
            return override;
        }
        return manifest.defaultOrigin != null ? manifest.defaultOrigin.toBlockPos() : BlockPos.ZERO;
    }
}
