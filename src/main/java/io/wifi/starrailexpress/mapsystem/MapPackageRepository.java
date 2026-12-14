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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.MapManager;
import io.wifi.starrailexpress.game.MapResetManager;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.starrailexpress.game.data.ServerMapConfig;
import io.wifi.starrailexpress.game.data.WaypointData;
import io.wifi.starrailexpress.game.data.WaypointManager;
import io.wifi.starrailexpress.network.MapIntroData;
import io.wifi.starrailexpress.network.SyncMapConfigPayload;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.utils.MapScannerManager;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * 统一地图包仓储：负责 {@code .sremap} 压缩地图包与旧版 {@code train_maps/*.json} 的发现、LRU 内存缓存、
 * 异步读写、跨世界共享目录导出/导入、以及旧存档一键迁移。
 *
 * <p>查找优先级：
 * <ol>
 *   <li>世界内压缩包：{@code <world>/sre_maps/<id>.sremap}</li>
 *   <li>全局共享包：{@code <gameDir>/sre_maps/<id>.sremap}（可直接跨世界零拷贝复用）</li>
 *   <li>旧版 JSON 配置：{@code <world>/train_maps/<id>.json}（完全兼容旧世界存档）</li>
 * </ol>
 */
public final class MapPackageRepository {
    public static final String WORLD_MAPS_DIR = "sre_maps";
    public static final String LEGACY_MAPS_DIR = "train_maps";
    public static final String IMPORTS_DIR = "map_imports";
    public static final String EXPORTS_DIR = "map_exports";
    public static final String EXT_SREMAP = ".sremap";
    public static final String EXT_JSON = ".json";

    private static final int MAX_PACKAGE_CACHE = 6;
    private static final int MAX_PEEK_CACHE = 128;
    private static final Map<Path, CompletableFuture<Optional<MapPackageCodec.MapPackage>>> IN_FLIGHT = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Object FILE_COMMIT = new Object();

    private static final Map<String, CachedPackage> PACKAGE_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, CachedPackage> eldest) {
                    return size() > MAX_PACKAGE_CACHE;
                }
            });

    private static final Map<String, CachedPeek> PEEK_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, CachedPeek> eldest) {
                    return size() > MAX_PEEK_CACHE;
                }
            });

    private record CachedPackage(Path path, long lastModifiedMs, long size, MapPackageCodec.MapPackage pkg) {
    }

    private record CachedPeek(Path path, long lastModifiedMs, long size, MapPackageCodec.PeekResult peek) {
    }

    public enum MapSource {
        WORLD_PACKAGE,
        GLOBAL_PACKAGE,
        LEGACY_JSON
    }

    public record MapSummary(
            String id,
            MapSource source,
            String displayName,
            boolean hasBlocks,
            long fileSize,
            int sizeX,
            int sizeY,
            int sizeZ,
            int originX,
            int originY,
            int originZ,
            String sha256) {
    }

    public record OperationResult(boolean success, String mapId, String message, long bytes) {
        public static OperationResult ok(String mapId, String msg, long bytes) {
            return new OperationResult(true, mapId, msg, bytes);
        }

        public static OperationResult fail(String mapId, String msg) {
            return new OperationResult(false, mapId, msg, 0L);
        }
    }

    private MapPackageRepository() {
    }

    public static Path worldMapsDir(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(WORLD_MAPS_DIR).toAbsolutePath().normalize();
    }

    public static Path globalMapsDir() {
        return FabricLoader.getInstance().getGameDir().resolve(WORLD_MAPS_DIR).toAbsolutePath().normalize();
    }

    public static Path legacyMapsDir(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(LEGACY_MAPS_DIR).toAbsolutePath().normalize();
    }

    public static Path importsDir(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(IMPORTS_DIR).toAbsolutePath().normalize();
    }

    public static Path exportsDir(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(EXPORTS_DIR).toAbsolutePath().normalize();
    }

    public static String normalizeMapId(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.4f2d7b588cd4"));
        }
        String value = raw.trim().replace('\\', '/');
        if (value.endsWith(EXT_SREMAP)) {
            value = value.substring(0, value.length() - EXT_SREMAP.length());
        } else if (value.endsWith(EXT_JSON)) {
            value = value.substring(0, value.length() - EXT_JSON.length());
        }
        if (value.isBlank() || value.length() > 128 || value.startsWith("/") || value.endsWith("/")) {
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.50932bd549f3"));
        }
        for (String segment : value.split("/", -1)) {
            if (segment.isBlank() || ".".equals(segment) || "..".equals(segment) || segment.contains(":")) {
                throw new IllegalArgumentException(SreI18n.tr("sre.auto.f691a5c26812"));
            }
        }
        Path rel = Path.of(value).normalize();
        if (rel.isAbsolute() || rel.getNameCount() == 0) {
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.5c5b21f71c3b"));
        }
        return rel.toString().replace(File.separatorChar, '/');
    }

    public static boolean isValidMapId(String raw) {
        try {
            normalizeMapId(raw);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static Path resolveWorldPackagePath(MinecraftServer server, String mapId) throws IOException {
        Path root = worldMapsDir(server);
        Path target = root.resolve(normalizeMapId(mapId) + EXT_SREMAP).normalize();
        if (!target.startsWith(root)) {
            throw new IOException(SreI18n.tr("sre.auto.e99ab6b6d52c") + mapId);
        }
        return target;
    }

    public static Path resolveGlobalPackagePath(String mapId) throws IOException {
        Path root = globalMapsDir();
        Path target = root.resolve(normalizeMapId(mapId) + EXT_SREMAP).normalize();
        if (!target.startsWith(root)) {
            throw new IOException(SreI18n.tr("sre.auto.78365c90ca55") + mapId);
        }
        return target;
    }

    public static Path resolveLegacyJsonPath(MinecraftServer server, String mapId) throws IOException {
        Path root = legacyMapsDir(server);
        Path target = root.resolve(normalizeMapId(mapId) + EXT_JSON).normalize();
        if (!target.startsWith(root)) {
            throw new IOException(SreI18n.tr("sre.auto.c9621f3014f7") + mapId);
        }
        return target;
    }

    /** 查找已存在的 .sremap 文件（优先世界目录，其次全局共享目录）。 */
    public static Optional<Path> findPackageFile(MinecraftServer server, String mapId) {
        try {
            Path worldPath = resolveWorldPackagePath(server, mapId);
            if (Files.isRegularFile(worldPath)) {
                return Optional.of(worldPath);
            }
            Path globalPath = resolveGlobalPackagePath(mapId);
            if (Files.isRegularFile(globalPath)) {
                return Optional.of(globalPath);
            }
        } catch (Exception ignored) {
        }
        return Optional.empty();
    }

    public static boolean hasPackage(MinecraftServer server, String mapId) {
        return findPackageFile(server, mapId).isPresent();
    }

    /** 带缓存同步读取完整地图包（尽量由异步任务调用，命中内存缓存时 <1ms）。 */
    public static Optional<MapPackageCodec.MapPackage> loadPackageSync(MinecraftServer server, String mapId) {
        Optional<Path> optPath = findPackageFile(server, mapId);
        if (optPath.isEmpty()) {
            return Optional.empty();
        }
        Path path = optPath.get();
        try {
            long mtime = Files.getLastModifiedTime(path).toMillis();
            long size = Files.size(path);
            String key = path.toAbsolutePath().toString();
            CachedPackage cached = PACKAGE_CACHE.get(key);
            if (cached != null && cached.lastModifiedMs == mtime && cached.size == size) {
                return Optional.of(cached.pkg);
            }
            MapPackageCodec.MapPackage pkg = MapPackageCodec.readFile(path);
            if (pkg.blocks() != null) {
                // 在后台线程预解析调色板，主线程粘贴零反射开销
                pkg.blocks().resolvePalette();
            }
            PACKAGE_CACHE.put(key, new CachedPackage(path, mtime, size, pkg));
            return Optional.of(pkg);
        } catch (Exception e) {
            SRE.LOGGER.error("[MapSystem] Failed to read .sremap package for '{}'", mapId, e);
            return Optional.empty();
        }
    }

    /** 完全异步加载并解码 .sremap 地图包（含调色板预热）。 */
    public static CompletableFuture<Optional<MapPackageCodec.MapPackage>> loadPackageAsync(MinecraftServer server, String mapId) {
        return MapAsyncExecutor.supplyAsync(() -> findPackageFile(server, mapId)).thenCompose(path -> {
            if (path.isEmpty()) return CompletableFuture.completedFuture(Optional.empty());
            var file = path.get();
            var future = IN_FLIGHT.computeIfAbsent(file, key -> MapAsyncExecutor.supplyAsync(() -> loadPackageSync(server, mapId)));
            future.whenComplete((result, error) -> IN_FLIGHT.remove(file, future));
            return future;
        });
    }

    /** 极速读取 .sremap 的 Manifest（跳过方块数据，带缓存）。 */
    public static Optional<MapPackageCodec.PeekResult> peekManifestSync(MinecraftServer server, String mapId) {
        Optional<Path> optPath = findPackageFile(server, mapId);
        if (optPath.isEmpty()) {
            return Optional.empty();
        }
        return peekManifestFile(optPath.get());
    }

    public static Optional<MapPackageCodec.PeekResult> peekManifestFile(Path path) {
        try {
            long mtime = Files.getLastModifiedTime(path).toMillis();
            long size = Files.size(path);
            String key = path.toAbsolutePath().toString();
            CachedPeek cached = PEEK_CACHE.get(key);
            if (cached != null && cached.lastModifiedMs == mtime && cached.size == size) {
                return Optional.of(cached.peek);
            }
            MapPackageCodec.PeekResult peek = MapPackageCodec.readManifestOnly(path);
            PEEK_CACHE.put(key, new CachedPeek(path, mtime, size, peek));
            return Optional.of(peek);
        } catch (Exception e) {
            SRE.LOGGER.warn("[MapSystem] Failed to peek .sremap manifest: {}", path, e);
            return Optional.empty();
        }
    }

    /** 收集所有可用地图（整合世界 .sremap、全局 .sremap、旧版 train_maps/*.json，按优先级去重）。 */
    public static List<MapSummary> listAllMaps(MinecraftServer server) {
        Map<String, MapSummary> byId = new LinkedHashMap<>();
        collectPackages(worldMapsDir(server), MapSource.WORLD_PACKAGE, byId);
        collectPackages(globalMapsDir(), MapSource.GLOBAL_PACKAGE, byId);
        collectLegacyJsons(legacyMapsDir(server), server, byId);
        List<MapSummary> out = new ArrayList<>(byId.values());
        out.sort(Comparator.comparing(MapSummary::id));
        return out;
    }

    public static CompletableFuture<List<MapSummary>> listAllMapsAsync(MinecraftServer server) {
        return MapAsyncExecutor.supplyAsync(() -> listAllMaps(server));
    }

    /** 获取所有可用地图 ID（包含 .sremap 与旧版 .json，供 MapManager.getAvailableMaps 复用）。 */
    public static List<String> listAllMapIds(MinecraftServer server, boolean includeSubdirs) {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        collectIds(worldMapsDir(server), EXT_SREMAP, includeSubdirs, ids);
        collectIds(globalMapsDir(), EXT_SREMAP, includeSubdirs, ids);
        collectIds(legacyMapsDir(server), EXT_JSON, includeSubdirs, ids);
        List<String> sorted = new ArrayList<>(ids);
        Collections.sort(sorted);
        return sorted;
    }

    /**
     * 异步写入 .sremap 地图包并更新缓存，可选同步更新 train_vote_maps.json（保持投票页、介绍页、轮换页完全兼容）。
     */
    public static CompletableFuture<OperationResult> savePackageAsync(
            MinecraftServer server,
            MapPackageManifest manifest,
            MapBlockPayload blocks,
            boolean overwrite,
            boolean syncVoteConfig,
            boolean alsoSaveToGlobal) {
        String id;
        try {
            id = normalizeMapId(manifest.id);
        } catch (Exception e) {
            return CompletableFuture.completedFuture(OperationResult.fail(manifest.id, e.getMessage()));
        }
        manifest.id = id;
        manifest.updatedAtEpochMs = System.currentTimeMillis();
        if (blocks != null) {
            manifest.blockSize = new MapPackageManifest.IntPos(blocks.sizeX, blocks.sizeY, blocks.sizeZ);
        }
        MapPackageManifest snapshot = manifest.copy();

        return MapAsyncExecutor.supplyAsync(() -> {
            try {
                Path worldPath = resolveWorldPackagePath(server, id);
                if (Files.exists(worldPath) && !overwrite) {
                    return OperationResult.fail(id, SreI18n.tr("sre.auto.777112964da3"));
                }
                var encodedResult = MapPackageCodec.encodeWithHash(snapshot, blocks);
                byte[] encoded = encodedResult.bytes();
                writePackage(worldPath, overwrite, temp -> Files.write(temp, encoded));

                if (alsoSaveToGlobal) {
                    Path globalPath = resolveGlobalPackagePath(id);
                    writePackage(globalPath, overwrite, temp -> Files.write(temp, encoded));
                }

                // 立即刷新内存缓存
                String sha = encodedResult.sha256();
                long mtime = Files.getLastModifiedTime(worldPath).toMillis();
                String key = worldPath.toAbsolutePath().toString();
                PACKAGE_CACHE.put(key, new CachedPackage(worldPath, mtime, encoded.length,
                        new MapPackageCodec.MapPackage(snapshot, blocks, sha)));
                PEEK_CACHE.put(key, new CachedPeek(worldPath, mtime, encoded.length,
                        new MapPackageCodec.PeekResult(snapshot, blocks != null && !blocks.isEmpty(), sha, encoded.length)));

                if (syncVoteConfig) {
                    server.execute(() -> syncVoteEntry(server, snapshot));
                } else {
                    server.execute(MapIntroData::invalidate);
                }
                return OperationResult.ok(id,
                        String.format(Locale.ROOT, SreI18n.tr("sre.auto.b3760828068b"), id, encoded.length / 1024.0),
                        encoded.length);
            } catch (Exception e) {
                SRE.LOGGER.error("[MapSystem] Failed to save .sremap '{}'", id, e);
                return OperationResult.fail(id, SreI18n.tr("sre.auto.40f902177b00") + e.getMessage());
            }
        });
    }

    /** 异步打包当前世界已加载地图的方块与完整配置到 {@code .sremap}。 */
    public static CompletableFuture<OperationResult> packCurrentWorldMapAsync(
            ServerLevel level,
            String mapId,
            boolean overwrite,
            boolean alsoSaveToGlobal) {
        String normalized;
        try {
            normalized = normalizeMapId(mapId);
        } catch (Exception e) {
            return CompletableFuture.completedFuture(OperationResult.fail(mapId, e.getMessage()));
        }

        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        if (!normalized.equals(areas.mapName)) return CompletableFuture.completedFuture(OperationResult.fail(normalized,
                SreI18n.tr("sre.auto.229c8412ec0e")));
        // 拒绝把「仍是默认值」的世界组件打成地图包：这种包会被 loadMap 当成优先来源，
        // 却把玩家送到默认游玩区（世界原点）而不是真正的地图。
        if (!areas.areasSettings.noReset && !areas.hasUsableResetRegion()) {
            return CompletableFuture.completedFuture(OperationResult.fail(normalized,
                    SreI18n.tr("sre.auto.eadf55aa71f1")));
        }
        AABB captureAabb = pickCaptureAabb(areas);
        if (MapPackageManifest.isDegenerate(captureAabb)) {
            return CompletableFuture.completedFuture(OperationResult.fail(normalized,
                    SreI18n.tr("sre.auto.b05c81af0ced")));
        }

        BlockPos minPos = BlockPos.containing(captureAabb.getMinPosition());
        BlockPos maxPos = BlockPos.containing(captureAabb.getMaxPosition());
        BoundingBox box = BoundingBox.fromCorners(minPos, maxPos);
        try { MapTerrain.checkOutsideLobby(level, box); }
        catch (RuntimeException e) { return CompletableFuture.completedFuture(OperationResult.fail(normalized, e.getMessage())); }

        // 在打包前确保重置点与任务点扫描最新（如果为空则自动扫描一次）
        if (GameUtils.resetPoints.isEmpty() && !areas.areasSettings.noReset) {
            MapResetManager.scanArea(level, areas);
        }
        if (GameUtils.taskBlocks.isEmpty() && !areas.areasSettings.noReset) {
            org.agmas.noellesroles.utils.MapScanner.scanAllTaskBlocks(level);
        }

        MapConfig.MapEntry voteEntry = MapManager.getVoteMapInfo(level, normalized);
        List<WaypointData> waypoints = WaypointManager.get(level).getWaypointsByPath(normalized);
        MapPackageManifest manifest = MapPackageManifest.fromWorldComponent(
                normalized, areas, voteEntry, GameUtils.resetPoints, GameUtils.taskBlocks, waypoints);
        // 规范化锚点为本次捕获的最小角，并扫描地图范围内的 NPC 生成方块
        manifest = manifest.resolveToWorld(manifest.defaultOrigin.toBlockPos());
        manifest.npcSpawns = net.exmo.sre.npc.runtime.NpcMapScanner.scanArea(level, captureAabb);
        manifest = manifest.toLocalSpace(minPos);

        MapPackageManifest finalManifest = manifest;
        return FastMapPaster.captureRegionAsync(level, box)
                .thenCompose(payload -> savePackageAsync(
                        level.getServer(), finalManifest, payload, overwrite, true, alsoSaveToGlobal));
    }

    /** 异步迁移单个旧版 {@code train_maps/<id>.json} 地图为压缩 {@code .sremap} 文件。 */
    public static CompletableFuture<OperationResult> migrateLegacyMapAsync(ServerLevel level, String mapId, boolean overwrite) {
        String normalized;
        try {
            normalized = normalizeMapId(mapId);
        } catch (Exception e) {
            return CompletableFuture.completedFuture(OperationResult.fail(mapId, e.getMessage()));
        }

        return readLegacyTerrainAsync(level, normalized)
                .thenCompose(pkg -> savePackageAsync(level.getServer(), pkg.manifest(), pkg.blocks(), overwrite, true, false))
                .exceptionally(error -> OperationResult.fail(normalized, SreI18n.tr("sre.auto.9f8a3c0d497c") + error.getMessage()));
    }

    /** 仅异步读取旧版 {@code train_maps/<id>.json} 的归一化清单，不捕获方块。 */
    public static CompletableFuture<MapPackageManifest> readLegacyManifestAsync(ServerLevel level, String normalized) {
        return readLegacyJsonAsync(level, normalized).thenApplyAsync(root -> {
            if (root == null) throw new IllegalArgumentException(SreI18n.tr("sre.auto.923bf447d87c") + normalized);
            MapPackageManifest manifest = buildLegacyManifest(level, normalized, root);
            if (!(root.has("resetTemplateArea") || root.has("resetPasteArea") || root.has("playArea"))) {
                throw new IllegalArgumentException(SreI18n.tr("sre.auto.4f301aed18df"));
            }
            AABB sourceBox = pickLegacySourceAabb(manifest.resolveToWorld(manifest.defaultOrigin.toBlockPos()));
            if (MapPackageManifest.isDegenerate(sourceBox)) {
                throw new IllegalArgumentException(SreI18n.tr("sre.auto.4f301aed18df"));
            }
            return manifest;
        }, level.getServer());
    }

    /** 仅从指定旧图的模板构建内存包，不改当前地图配置，也不写入磁盘。 */
    public static CompletableFuture<MapPackageCodec.MapPackage> readLegacyTerrainAsync(ServerLevel level, String normalized) {
        return readLegacyJsonAsync(level, normalized).thenComposeAsync(root -> {
                    if (root == null) throw new IllegalArgumentException(SreI18n.tr("sre.auto.923bf447d87c") + normalized);
                    MapPackageManifest manifest = buildLegacyManifest(level, normalized, root);

                    // 优先从 resetTemplateArea 捕获干净模板方块，若模板未配置则退回 resetPasteArea / playArea
                    MapPackageManifest worldSpace = manifest.resolveToWorld(manifest.defaultOrigin.toBlockPos());
                    AABB pasteBox = worldSpace.resetPasteArea.toAABB();
                    AABB sourceBox = pickLegacySourceAabb(worldSpace);

                    if (MapPackageManifest.isDegenerate(sourceBox) || !(root.has("resetTemplateArea") || root.has("resetPasteArea") || root.has("playArea"))) {
                        throw new IllegalArgumentException(SreI18n.tr("sre.auto.4f301aed18df"));
                    }
                    BoundingBox box = MapTerrain.box(sourceBox);
                    MapTerrain.checkOutsideLobby(level, box);
                    BlockPos srcMin = new BlockPos(box.minX(), box.minY(), box.minZ());

                    // 若捕获源为 templateArea，但点位在 pasteArea，对齐局部偏移：
                    // 把 pasteArea.min 作为世界原点，使得加载到新世界任何 targetOrigin 时，方块和点位完全重合！
                    BlockPos pasteAnchor = !MapPackageManifest.isDegenerate(pasteBox)
                            ? BlockPos.containing(pasteBox.getMinPosition()) : srcMin;
                    MapPackageManifest alignedLocal = worldSpace.toLocalSpace(pasteAnchor);
                    alignedLocal.resetTemplateArea = new MapPackageManifest.BoxData(0, 0, 0,
                            box.getXSpan() - 1, box.getYSpan() - 1, box.getZSpan() - 1);
                    alignedLocal.resetPasteArea = new MapPackageManifest.BoxData(0, 0, 0,
                            box.getXSpan() - 1, box.getYSpan() - 1, box.getZSpan() - 1);

                    alignedLocal.blockSize = new MapPackageManifest.IntPos(box.getXSpan(), box.getYSpan(), box.getZSpan());
                    return FastMapPaster.captureRegionAsync(level, box).thenApply(payload -> {
                        if (payload.isEmpty()) throw new IllegalArgumentException(SreI18n.tr("sre.auto.35cd676c5ae3") + box);
                        return new MapPackageCodec.MapPackage(alignedLocal, payload, "");
                    });
        }, level.getServer());
    }

    private static CompletableFuture<JsonObject> readLegacyJsonAsync(ServerLevel level, String normalized) {
        return MapAsyncExecutor.supplyAsync(() -> {
            try {
                Path legacyPath = resolveLegacyJsonPath(level.getServer(), normalized);
                if (!Files.isRegularFile(legacyPath)) {
                    return null;
                }
                return JsonParser.parseString(Files.readString(legacyPath, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception e) {
                SRE.LOGGER.error("[MapSystem] Failed to read legacy map JSON '{}'", normalized, e);
                return null;
            }
        });
    }

    private static MapPackageManifest buildLegacyManifest(ServerLevel level, String normalized, JsonObject root) {
        MapConfig.MapEntry voteEntry = MapManager.getVoteMapInfo(level, normalized);
        List<BlockPos> resetPts = readLegacyResetCache(level.getServer(), normalized);
        LegacyScanData scanData = readLegacyScannerCache(level.getServer(), normalized);
        List<WaypointData> wps = WaypointManager.get(level).getWaypointsByPath(normalized);
        return MapPackageManifest.fromLegacyJson(
                normalized, root, voteEntry, resetPts, scanData.taskBlocks,
                scanData.minigameIds, scanData.sabotageMinigameIds, wps);
    }

    private static AABB pickLegacySourceAabb(MapPackageManifest worldSpace) {
        AABB templateBox = worldSpace.resetTemplateArea.toAABB();
        AABB pasteBox = worldSpace.resetPasteArea.toAABB();
        AABB playBox = worldSpace.playArea.toAABB();
        return !MapPackageManifest.isDegenerate(templateBox) ? templateBox
                : (!MapPackageManifest.isDegenerate(pasteBox) ? pasteBox : playBox);
    }

    /** 异步导出地图包到全局共享目录 {@code <gameDir>/sre_maps/} 或 {@code <world>/map_exports/} 便于跨世界迁移。 */
    public static CompletableFuture<OperationResult> exportPackageAsync(MinecraftServer server, String mapId, boolean toGlobal) {
        return exportPackageAsync(server, mapId, toGlobal, false);
    }

    public static CompletableFuture<OperationResult> exportPackageAsync(MinecraftServer server, String mapId, boolean toGlobal, boolean overwrite) {
        return MapAsyncExecutor.supplyAsync(() -> {
            try {
                String id = normalizeMapId(mapId);
                Optional<Path> srcOpt = findPackageFile(server, id);
                if (srcOpt.isEmpty()) {
                    return OperationResult.fail(id, SreI18n.tr("sre.auto.6ee7318e5e9c"));
                }
                Path src = srcOpt.get();
                var pkg = MapPackageCodec.readFile(src);
                if (!pkg.hasBlocks()) return OperationResult.fail(id, SreI18n.tr("sre.auto.51e438f6f613"));
                Path dst = toGlobal
                        ? resolveGlobalPackagePath(id)
                        : exportsDir(server).resolve(id + EXT_SREMAP).normalize();
                if (src.toAbsolutePath().normalize().equals(dst.toAbsolutePath().normalize())) {
                    return OperationResult.ok(id, SreI18n.tr("sre.auto.aaf9e1bcbffc") + dst, Files.size(src));
                }
                long size = Files.size(src);
                writePackage(dst, overwrite, temp -> Files.copy(src, temp, StandardCopyOption.REPLACE_EXISTING));
                return OperationResult.ok(id, SreI18n.tr("sre.auto.f5c8353f6a6a") + dst, size);
            } catch (Exception e) {
                return OperationResult.fail(mapId, SreI18n.tr("sre.auto.2e0d8c60da96") + e.getMessage());
            }
        });
    }

    /**
     * 异步导入外部地图文件（支持 {@code .sremap} 和旧版 {@code .json}），来源支持
     * {@code <world>/map_imports/} 和全局共享目录 {@code <gameDir>/sre_maps/}，支持指定新的默认原点。
     *
     * @param customOrigin 指定新的投放原点；为空时沿用包内默认原点
     * @param offset       整体偏移量（叠加在原点之上），用于把地图挪到与现有地图不重叠的位置
     * @param dimension    目标维度（用于与已投放地图做重叠检测）；为空时跳过重叠检测
     */
    public static CompletableFuture<OperationResult> importPackageAsync(
            MinecraftServer server,
            String filename,
            String targetMapId,
            BlockPos customOrigin,
            BlockPos offset,
            String dimension,
            boolean overwrite) {
        return MapAsyncExecutor.supplyAsync(() -> {
            try {
                String id = normalizeMapId(targetMapId);
                Path source = resolveImportSource(server, filename);
                if (source == null || !Files.isRegularFile(source)) {
                    return OperationResult.fail(id, SreI18n.tr("sre.auto.c99bd151f66e") + filename + SreI18n.tr("sre.auto.a5753cee1f49"));
                }

                if (source.toString().toLowerCase(Locale.ROOT).endsWith(EXT_SREMAP) || MapPackageCodec.isSremapFile(source)) {
                    var frames = MapPackageCodec.readImportFrames(source);
                    var pkg = frames.pkg();
                    if (pkg.hasBlocks()) pkg.blocks().resolvePalette();
                    MapPackageManifest manifest = pkg.manifest().resolveToWorld(pkg.manifest().defaultOrigin.toBlockPos())
                            .toLocalSpace(pkg.manifest().defaultOrigin.toBlockPos());
                    manifest.id = id;
                    if (customOrigin != null) {
                        manifest.defaultOrigin = MapPackageManifest.IntPos.from(customOrigin);
                    }
                    if (offset != null) {
                        manifest.defaultOrigin = manifest.defaultOrigin.offset(offset.getX(), offset.getY(), offset.getZ());
                    }
                    String overlap = findImportOverlap(dimension, id, manifest, overwrite);
                    if (overlap != null) {
                        return OperationResult.fail(id, overlap);
                    }
                    Path target = resolveWorldPackagePath(server, id);
                    if (Files.exists(target) && !overwrite) {
                        return OperationResult.fail(id, SreI18n.tr("sre.auto.d3aedfdd2741"));
                    }
                    byte[] encoded = frames.encodeManifest(manifest).bytes();
                    writePackage(target, overwrite, temp -> Files.write(temp, encoded));
                    if (pkg.hasBlocks()) server.execute(() -> syncVoteEntry(server, manifest));
                    return OperationResult.ok(id,
                            String.format(Locale.ROOT, SreI18n.tr("sre.auto.09116b946337"),
                                    id, encoded.length / 1024.0, pkg.hasBlocks() ? SreI18n.tr("sre.auto.0363f2d89feb") : SreI18n.tr("sre.auto.6ebbd2524260")),
                            encoded.length);
                } else {
                    // 兼容旧版 JSON 导入并自动转存为紧凑 .sremap（同时保留元数据兼容）
                    JsonObject root = JsonParser.parseString(Files.readString(source, StandardCharsets.UTF_8)).getAsJsonObject();
                    MapPackageManifest raw = MapPackageManifest.fromLegacyJson(
                            id, root, null, List.of(), Map.of(), List.of(), List.of(), List.of());
                    // 归一化为以原默认原点为锚点的局部坐标，后续设置原点 / 偏移时整张地图会一起平移。
                    MapPackageManifest manifest = raw.resolveToWorld(raw.defaultOrigin.toBlockPos())
                            .toLocalSpace(raw.defaultOrigin.toBlockPos());
                    manifest.id = id;
                    if (customOrigin != null) {
                        manifest.defaultOrigin = MapPackageManifest.IntPos.from(customOrigin);
                    }
                    if (offset != null) {
                        manifest.defaultOrigin = manifest.defaultOrigin.offset(offset.getX(), offset.getY(), offset.getZ());
                    }
                    String overlap = findImportOverlap(dimension, id, manifest, overwrite);
                    if (overlap != null) {
                        return OperationResult.fail(id, overlap);
                    }
                    Path target = resolveWorldPackagePath(server, id);
                    if (Files.exists(target) && !overwrite) {
                        return OperationResult.fail(id, SreI18n.tr("sre.auto.d3aedfdd2741"));
                    }
                    byte[] encoded = MapPackageCodec.encode(manifest, null);
                    writePackage(target, overwrite, temp -> Files.write(temp, encoded));
                    return OperationResult.ok(id, SreI18n.tr("sre.auto.41666c693768") + id + SreI18n.tr("sre.auto.4f63c3d8ea83"), encoded.length);
                }
            } catch (Exception e) {
                SRE.LOGGER.error("[MapSystem] Import failed: {} -> {}", filename, targetMapId, e);
                return OperationResult.fail(targetMapId, SreI18n.tr("sre.auto.45332d135f83") + e.getMessage());
            }
        });
    }

    /**
     * 导入前的重叠检测：目标坐标与现有已投放地图重叠时返回拒绝原因，否则返回 {@code null}。
     *
     * <p>重叠时直接拒绝导入并提示玩家改用 {@code offset <x> <y> <z>} 调整导入位置；
     * {@code force} 表示管理员强制导入，跳过该检测。</p>
     */
    private static String findImportOverlap(String dimension, String mapId,
            MapPackageManifest manifest, boolean overwrite) {
        if (dimension == null || dimension.isBlank() || overwrite) {
            return null;
        }
        BlockPos target = manifest.defaultOrigin.toBlockPos();
        var bounds = MapPlacementRegistry.computeWorldBounds(manifest, target);
        var conflicts = MapPlacementRegistry.findOverlaps(dimension, mapId, bounds);
        if (conflicts.isEmpty()) {
            return null;
        }
        List<String> ids = conflicts.stream().map(record -> record.mapId).toList();
        return SreI18n.tr("sre.map.import.overlap", String.join(", ", ids));
    }

    public static void invalidateCache(Path path) {
        if (path == null) return;
        String key = path.toAbsolutePath().toString();
        PACKAGE_CACHE.remove(key);
        PEEK_CACHE.remove(key);
    }

    public static void clearAllCaches() {
        PACKAGE_CACHE.clear();
        PEEK_CACHE.clear();
    }

    /**
     * 安全清理旧版 JSON 地图配置与旧扫描缓存（仅当该地图已存在 {@code .sremap} 压缩包时才允许清理，防止误删数据）。
     */
    public static CompletableFuture<OperationResult> cleanupLegacyFilesAsync(MinecraftServer server, String mapId) {
        return MapAsyncExecutor.supplyAsync(() -> {
            try {
                String id = normalizeMapId(mapId);
                if (loadPackageSync(server, id).filter(MapPackageCodec.MapPackage::hasBlocks).isEmpty()) {
                    return OperationResult.fail(id, SreI18n.tr("sre.auto.b975fe7f49cf"));
                }
                int deleted = 0;
                Path legacyJson = resolveLegacyJsonPath(server, id);
                if (Files.deleteIfExists(legacyJson)) deleted++;
                Path resetCache = server.getWorldPath(LevelResource.ROOT)
                        .resolve("map_reset_point_caches").resolve(id + ".cache.json");
                if (Files.deleteIfExists(resetCache)) deleted++;
                Path scanCache = server.getWorldPath(LevelResource.ROOT)
                        .resolve("map_scanner_caches").resolve(id + ".cache.json");
                if (Files.deleteIfExists(scanCache)) deleted++;
                return OperationResult.ok(id, SreI18n.tr("sre.auto.674d0436bc1b") + deleted + SreI18n.tr("sre.auto.27c61a32672e") + id + ".sremap", 0L);
            } catch (Exception e) {
                return OperationResult.fail(mapId, SreI18n.tr("sre.auto.1e0f6cd39068") + e.getMessage());
            }
        });
    }

    /** 同步更新 {@code train_vote_maps.json} 中的对应条目，确保旧版投票、轮换与地图介绍 UI 立即可见。 */
    public static void syncVoteEntry(MinecraftServer server, MapPackageManifest manifest) {
        if (server == null || manifest == null || manifest.id == null || manifest.id.isBlank()) {
            return;
        }
        ServerMapConfig config = ServerMapConfig.getInstance(server);
        List<MapConfig.MapEntry> list = config.getMaps();
        if (list == null) {
            return;
        }
        MapConfig.MapEntry incoming = manifest.toVoteEntry();
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            MapConfig.MapEntry existing = list.get(i);
            if (existing != null && manifest.id.equals(existing.id)) {
                // 只让地图包覆盖它确实给出了有效值的字段，管理员手写的内容保持不变。
                existing.mergeFrom(incoming);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            list.add(incoming);
        }
        config.saveConfig(server);
        MapIntroData.invalidate();
        SyncMapConfigPayload.sendToAllPlayers();
    }

    // ======================== Internal Helpers ========================

    public static CompletableFuture<OperationResult> previewImportAsync(MinecraftServer server, String filename) {
        return MapAsyncExecutor.supplyAsync(() -> {
            try {
                Path source = resolveImportSource(server, filename);
                if (source == null) return OperationResult.fail("", SreI18n.tr("sre.auto.cd182b2c9784") + filename);
                MapPackageManifest manifest;
                boolean terrain = false;
                if (source.toString().toLowerCase(Locale.ROOT).endsWith(EXT_SREMAP) || MapPackageCodec.isSremapFile(source)) {
                    var peek = MapPackageCodec.readManifestOnly(source);
                    manifest = peek.manifest();
                    terrain = peek.hasBlocks();
                } else {
                    try (var reader = Files.newBufferedReader(source, StandardCharsets.UTF_8)) {
                        manifest = MapPackageManifest.fromLegacyJson(filename, JsonParser.parseReader(reader).getAsJsonObject(),
                                null, List.of(), Map.of(), List.of(), List.of(), List.of());
                    }
                }
                return OperationResult.ok(manifest.id, String.format(Locale.ROOT,
                        SreI18n.tr("sre.auto.d64dfd2c735f"), source.getFileName(), manifest.id,
                        manifest.defaultOrigin.toBlockPos().toShortString(), terrain
                                ? manifest.blockSize.x + "×" + manifest.blockSize.y + "×" + manifest.blockSize.z : SreI18n.tr("sre.auto.6ebbd2524260"),
                        Files.size(source) / 1024.0), Files.size(source));
            } catch (Exception e) {
                return OperationResult.fail("", SreI18n.tr("sre.auto.aeb4ffe5b47a") + e.getMessage());
            }
        });
    }

    private static Path resolveImportSource(MinecraftServer server, String rawFilename) {
        if (rawFilename == null || rawFilename.isBlank()) return null;
        String cleaned = rawFilename.trim().replace('\\', '/');
        if (cleaned.contains("..")) return null;

        Path imports = importsDir(server);
        Path global = globalMapsDir();
        List<Path> candidates = new ArrayList<>();
        candidates.add(imports.resolve(cleaned));
        if (!cleaned.endsWith(EXT_SREMAP)) candidates.add(imports.resolve(cleaned + EXT_SREMAP));
        if (!cleaned.endsWith(EXT_JSON)) candidates.add(imports.resolve(cleaned + EXT_JSON));
        candidates.add(global.resolve(cleaned));
        if (!cleaned.endsWith(EXT_SREMAP)) candidates.add(global.resolve(cleaned + EXT_SREMAP));

        for (Path p : candidates) {
            Path norm = p.toAbsolutePath().normalize();
            if ((norm.startsWith(imports) || norm.startsWith(global)) && Files.isRegularFile(norm)) {
                return norm;
            }
        }
        return null;
    }

    private static AABB pickCaptureAabb(AreasWorldComponent areas) {
        if (!MapPackageManifest.isDegenerate(areas.getResetPasteArea())) {
            return areas.getResetPasteArea();
        }
        if (!MapPackageManifest.isDegenerate(areas.getResetTemplateArea())) {
            return areas.getResetTemplateArea();
        }
        return areas.getPlayArea();
    }

    private static void completeResult(CompletableFuture<OperationResult> target, OperationResult res, Throwable err, String id) {
        if (err != null) {
            target.complete(OperationResult.fail(id, SreI18n.tr("sre.auto.be4a600c9200") + err.getMessage()));
        } else {
            target.complete(res);
        }
    }

    private static void collectPackages(Path dir, MapSource source, Map<String, MapSummary> target) {
        if (!Files.isDirectory(dir)) return;
        try (var walk = Files.walk(dir, 6)) {
            walk.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(EXT_SREMAP))
                    .forEach(p -> {
                        String rel = dir.relativize(p).toString().replace(File.separatorChar, '/');
                        String id = rel.substring(0, rel.length() - EXT_SREMAP.length());
                        if (target.containsKey(id)) return;
                        Optional<MapPackageCodec.PeekResult> peekOpt = peekManifestFile(p);
                        if (peekOpt.isPresent()) {
                            MapPackageCodec.PeekResult peek = peekOpt.get();
                            MapPackageManifest m = peek.manifest();
                            String display = (m.vote != null && !m.vote.displayName.isBlank()) ? m.vote.displayName : id;
                            target.put(id, new MapSummary(id, source, display, peek.hasBlocks(), peek.fileSize(),
                                    m.blockSize.x, m.blockSize.y, m.blockSize.z,
                                    m.defaultOrigin.x, m.defaultOrigin.y, m.defaultOrigin.z,
                                    peek.sha256()));
                        }
                    });
        } catch (IOException e) {
            SRE.LOGGER.warn("[MapSystem] Failed to scan package dir {}", dir, e);
        }
    }

    private static void collectLegacyJsons(Path dir, MinecraftServer server, Map<String, MapSummary> target) {
        if (!Files.isDirectory(dir)) return;
        Map<String, MapConfig.MapEntry> voteMap = new HashMap<>();
        for (MapConfig.MapEntry e : ServerMapConfig.getInstance(server).getMaps()) {
            if (e != null && e.id != null) voteMap.put(e.id, e);
        }
        try (var walk = Files.walk(dir, 6)) {
            walk.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(EXT_JSON))
                    .forEach(p -> {
                        String rel = dir.relativize(p).toString().replace(File.separatorChar, '/');
                        String id = rel.substring(0, rel.length() - EXT_JSON.length());
                        if (target.containsKey(id)) return;
                        MapConfig.MapEntry entry = voteMap.get(id);
                        String display = entry != null && entry.displayName != null ? entry.displayName : id;
                        try (var reader = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                            var manifest = MapPackageManifest.fromLegacyJson(id, JsonParser.parseReader(reader).getAsJsonObject(),
                                    null, List.of(), Map.of(), List.of(), List.of(), List.of());
                            var origin = manifest.defaultOrigin;
                            var size = manifest.blockSize;
                            target.put(id, new MapSummary(id, MapSource.LEGACY_JSON, display, false, Files.size(p),
                                    size.x, size.y, size.z, origin.x, origin.y, origin.z, ""));
                        } catch (Exception e) {
                            SRE.LOGGER.warn("[MapSystem] Failed to read legacy map overview {}", p, e);
                        }
                    });
        } catch (IOException e) {
            SRE.LOGGER.warn("[MapSystem] Failed to scan legacy dir {}", dir, e);
        }
    }

    private static void collectIds(Path dir, String ext, boolean recursive, Set<String> out) {
        if (!Files.isDirectory(dir)) return;
        int depth = recursive ? 6 : 1;
        try (var walk = Files.walk(dir, depth)) {
            walk.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(ext))
                    .forEach(p -> {
                        String rel = dir.relativize(p).toString().replace(File.separatorChar, '/');
                        out.add(rel.substring(0, rel.length() - ext.length()));
                    });
        } catch (IOException ignored) {
        }
    }

    private static List<BlockPos> readLegacyResetCache(MinecraftServer server, String mapId) {
        Path path = server.getWorldPath(LevelResource.ROOT).resolve("map_reset_point_caches").resolve(mapId + ".cache.json");
        if (!Files.isRegularFile(path)) return List.of();
        try {
            JsonObject obj = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
            MapResetManager.MapResetInfos infos = MapResetManager.gson.fromJson(obj, MapResetManager.MapResetInfos.class);
            return infos != null ? infos.getAllBlockPos() : List.of();
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private record LegacyScanData(Map<BlockPos, Integer> taskBlocks, Set<String> minigameIds, Set<String> sabotageMinigameIds) {
    }

    private static LegacyScanData readLegacyScannerCache(MinecraftServer server, String mapId) {
        Path path = server.getWorldPath(LevelResource.ROOT).resolve("map_scanner_caches").resolve(mapId + ".cache.json");
        if (!Files.isRegularFile(path)) return new LegacyScanData(Map.of(), Set.of(), Set.of());
        try {
            JsonObject obj = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
            MapScannerManager.MapScannerInfos infos = MapScannerManager.gson.fromJson(obj, MapScannerManager.MapScannerInfos.class);
            if (infos == null) return new LegacyScanData(Map.of(), Set.of(), Set.of());
            return new LegacyScanData(infos.getInfos(), infos.getMinigameIds(), infos.getSabotageMinigameIds());
        } catch (Exception ignored) {
            return new LegacyScanData(Map.of(), Set.of(), Set.of());
        }
    }

    @FunctionalInterface
    private interface FileWriter { void write(Path file) throws IOException; }

    private static void writePackage(Path target, boolean overwrite, FileWriter writer) throws IOException {
        atomicWrite(target, overwrite, writer);
        invalidateCache(target);
    }

    public static void writeAtomic(Path target, byte[] bytes) throws IOException {
        atomicWrite(target, true, temp -> Files.write(temp, bytes));
    }

    private static void atomicWrite(Path target, boolean overwrite, FileWriter writer) throws IOException {
        Files.createDirectories(target.getParent());
        Path tmp = Files.createTempFile(target.getParent(), ".sre-map-", ".tmp");
        try {
            writer.write(tmp);
            synchronized (FILE_COMMIT) {
                if (!overwrite && Files.exists(target)) throw new IOException(SreI18n.tr("sre.auto.850c2674c596") + target.getFileName());
                try { Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
                catch (AtomicMoveNotSupportedException ignored) { Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING); }
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
