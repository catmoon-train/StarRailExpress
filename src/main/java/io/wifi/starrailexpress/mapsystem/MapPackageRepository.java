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
            throw new IllegalArgumentException("地图名称不能为空");
        }
        String value = raw.trim().replace('\\', '/');
        if (value.endsWith(EXT_SREMAP)) {
            value = value.substring(0, value.length() - EXT_SREMAP.length());
        } else if (value.endsWith(EXT_JSON)) {
            value = value.substring(0, value.length() - EXT_JSON.length());
        }
        if (value.isBlank() || value.length() > 128 || value.startsWith("/") || value.endsWith("/")) {
            throw new IllegalArgumentException("地图名称为空、过长或格式无效");
        }
        for (String segment : value.split("/", -1)) {
            if (segment.isBlank() || ".".equals(segment) || "..".equals(segment) || segment.contains(":")) {
                throw new IllegalArgumentException("地图名称包含非法路径片段");
            }
        }
        Path rel = Path.of(value).normalize();
        if (rel.isAbsolute() || rel.getNameCount() == 0) {
            throw new IllegalArgumentException("地图名称必须是相对路径");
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
            throw new IOException("地图路径越界: " + mapId);
        }
        return target;
    }

    public static Path resolveGlobalPackagePath(String mapId) throws IOException {
        Path root = globalMapsDir();
        Path target = root.resolve(normalizeMapId(mapId) + EXT_SREMAP).normalize();
        if (!target.startsWith(root)) {
            throw new IOException("全局地图路径越界: " + mapId);
        }
        return target;
    }

    public static Path resolveLegacyJsonPath(MinecraftServer server, String mapId) throws IOException {
        Path root = legacyMapsDir(server);
        Path target = root.resolve(normalizeMapId(mapId) + EXT_JSON).normalize();
        if (!target.startsWith(root)) {
            throw new IOException("旧地图路径越界: " + mapId);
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
        return MapAsyncExecutor.supplyAsync(() -> loadPackageSync(server, mapId));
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
                    return OperationResult.fail(id, "地图包已存在，请启用覆盖保存");
                }
                byte[] encoded = MapPackageCodec.encode(snapshot, blocks);
                writeAtomic(worldPath, encoded);

                if (alsoSaveToGlobal) {
                    Path globalPath = resolveGlobalPackagePath(id);
                    writeAtomic(globalPath, encoded);
                }

                // 立即刷新内存缓存
                String sha = MapPackageCodec.decode(encoded).sha256();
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
                        String.format(Locale.ROOT, "已打包 %s (%.1f KB)", id, encoded.length / 1024.0),
                        encoded.length);
            } catch (Exception e) {
                SRE.LOGGER.error("[MapSystem] Failed to save .sremap '{}'", id, e);
                return OperationResult.fail(id, "保存失败: " + e.getMessage());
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
        AABB captureAabb = pickCaptureAabb(areas);
        if (MapPackageManifest.isDegenerate(captureAabb)) {
            return CompletableFuture.completedFuture(OperationResult.fail(normalized,
                    "未设置有效的 resetPasteArea / resetTemplateArea / playArea，无法打包方块"));
        }

        BlockPos minPos = BlockPos.containing(captureAabb.getMinPosition());
        BlockPos maxPos = BlockPos.containing(captureAabb.getMaxPosition());
        BoundingBox box = BoundingBox.fromCorners(minPos, maxPos);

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
        // 规范化锚点为本次捕获的最小角
        manifest = manifest.resolveToWorld(manifest.defaultOrigin.toBlockPos()).toLocalSpace(minPos);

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

        return MapAsyncExecutor.supplyAsync(() -> {
            try {
                Path legacyPath = resolveLegacyJsonPath(level.getServer(), normalized);
                if (!Files.isRegularFile(legacyPath)) {
                    return null;
                }
                JsonObject root = JsonParser.parseString(Files.readString(legacyPath, StandardCharsets.UTF_8)).getAsJsonObject();
                return root;
            } catch (Exception e) {
                SRE.LOGGER.error("[MapSystem] Failed to read legacy map JSON '{}'", normalized, e);
                return null;
            }
        }).thenCompose(root -> {
            if (root == null) {
                return CompletableFuture.completedFuture(OperationResult.fail(normalized, "旧版地图 JSON 不存在或损坏: " + normalized));
            }
            CompletableFuture<OperationResult> result = new CompletableFuture<>();
            level.getServer().execute(() -> {
                try {
                    MapConfig.MapEntry voteEntry = MapManager.getVoteMapInfo(level, normalized);
                    List<BlockPos> resetPts = readLegacyResetCache(level.getServer(), normalized);
                    LegacyScanData scanData = readLegacyScannerCache(level.getServer(), normalized);
                    List<WaypointData> wps = WaypointManager.get(level).getWaypointsByPath(normalized);

                    MapPackageManifest manifest = MapPackageManifest.fromLegacyJson(
                            normalized, root, voteEntry, resetPts, scanData.taskBlocks,
                            scanData.minigameIds, scanData.sabotageMinigameIds, wps);

                    // 优先从 resetTemplateArea 捕获干净模板方块，若模板未配置则退回 resetPasteArea / playArea
                    MapPackageManifest worldSpace = manifest.resolveToWorld(manifest.defaultOrigin.toBlockPos());
                    AABB templateBox = worldSpace.resetTemplateArea.toAABB();
                    AABB pasteBox = worldSpace.resetPasteArea.toAABB();
                    AABB playBox = worldSpace.playArea.toAABB();
                    AABB sourceBox = !MapPackageManifest.isDegenerate(templateBox) ? templateBox
                            : (!MapPackageManifest.isDegenerate(pasteBox) ? pasteBox : playBox);

                    if (MapPackageManifest.isDegenerate(sourceBox)) {
                        savePackageAsync(level.getServer(), manifest, null, overwrite, true, false)
                                .whenComplete((r, err) -> completeResult(result, r, err, normalized));
                        return;
                    }

                    BlockPos srcMin = BlockPos.containing(sourceBox.getMinPosition());
                    BlockPos srcMax = BlockPos.containing(sourceBox.getMaxPosition());
                    BoundingBox box = BoundingBox.fromCorners(srcMin, srcMax);

                    // 若捕获源为 templateArea，但点位在 pasteArea，对齐局部偏移：
                    // 把 pasteArea.min 作为世界原点，使得加载到新世界任何 targetOrigin 时，方块和点位完全重合！
                    BlockPos pasteAnchor = !MapPackageManifest.isDegenerate(pasteBox)
                            ? BlockPos.containing(pasteBox.getMinPosition()) : srcMin;
                    MapPackageManifest alignedLocal = worldSpace.toLocalSpace(pasteAnchor);
                    alignedLocal.resetTemplateArea = new MapPackageManifest.BoxData(0, 0, 0,
                            box.getXSpan() - 1, box.getYSpan() - 1, box.getZSpan() - 1);
                    alignedLocal.resetPasteArea = new MapPackageManifest.BoxData(0, 0, 0,
                            box.getXSpan() - 1, box.getYSpan() - 1, box.getZSpan() - 1);

                    FastMapPaster.captureRegionAsync(level, box)
                            .thenCompose(payload -> savePackageAsync(
                                    level.getServer(), alignedLocal, payload, overwrite, true, false))
                            .whenComplete((r, err) -> completeResult(result, r, err, normalized));
                } catch (Exception e) {
                    result.complete(OperationResult.fail(normalized, "迁移失败: " + e.getMessage()));
                }
            });
            return result;
        });
    }

    /** 异步导出地图包到全局共享目录 {@code <gameDir>/sre_maps/} 或 {@code <world>/map_exports/} 便于跨世界迁移。 */
    public static CompletableFuture<OperationResult> exportPackageAsync(MinecraftServer server, String mapId, boolean toGlobal) {
        return MapAsyncExecutor.supplyAsync(() -> {
            try {
                String id = normalizeMapId(mapId);
                Optional<Path> srcOpt = findPackageFile(server, id);
                if (srcOpt.isEmpty()) {
                    return OperationResult.fail(id, "找不到已打包的 .sremap 文件，请先执行 /sre:map pack 或 migrate");
                }
                Path src = srcOpt.get();
                Path dst = toGlobal
                        ? resolveGlobalPackagePath(id)
                        : exportsDir(server).resolve(id + EXT_SREMAP).normalize();
                if (src.toAbsolutePath().normalize().equals(dst.toAbsolutePath().normalize())) {
                    return OperationResult.ok(id, "地图包已在目标目录中: " + dst, Files.size(src));
                }
                Files.createDirectories(dst.getParent());
                byte[] bytes = Files.readAllBytes(src);
                writeAtomic(dst, bytes);
                return OperationResult.ok(id, "已导出地图包到 " + dst + " (" + String.format(Locale.ROOT, "%.1f KB", bytes.length / 1024.0) + ")", bytes.length);
            } catch (Exception e) {
                return OperationResult.fail(mapId, "导出失败: " + e.getMessage());
            }
        });
    }

    /**
     * 异步导入外部地图文件（支持 {@code .sremap} 和旧版 {@code .json}），来源支持
     * {@code <world>/map_imports/} 和全局共享目录 {@code <gameDir>/sre_maps/}，支持指定新的默认原点。
     */
    public static CompletableFuture<OperationResult> importPackageAsync(
            MinecraftServer server,
            String filename,
            String targetMapId,
            BlockPos customOrigin,
            boolean overwrite) {
        return MapAsyncExecutor.supplyAsync(() -> {
            try {
                String id = normalizeMapId(targetMapId);
                Path source = resolveImportSource(server, filename);
                if (source == null || !Files.isRegularFile(source)) {
                    return OperationResult.fail(id, "找不到待导入文件: " + filename + "（请放入 map_imports/ 或 sre_maps/）");
                }

                if (source.toString().toLowerCase(Locale.ROOT).endsWith(EXT_SREMAP) || MapPackageCodec.isSremapFile(source)) {
                    MapPackageCodec.MapPackage pkg = MapPackageCodec.readFile(source);
                    MapPackageManifest manifest = pkg.manifest().copy();
                    manifest.id = id;
                    if (customOrigin != null) {
                        manifest.defaultOrigin = MapPackageManifest.IntPos.from(customOrigin);
                    }
                    Path target = resolveWorldPackagePath(server, id);
                    if (Files.exists(target) && !overwrite) {
                        return OperationResult.fail(id, "目标地图包已存在，请加 force 参数覆盖");
                    }
                    byte[] encoded = MapPackageCodec.encode(manifest, pkg.blocks());
                    writeAtomic(target, encoded);
                    invalidateCache(target);
                    server.execute(() -> syncVoteEntry(server, manifest));
                    return OperationResult.ok(id,
                            String.format(Locale.ROOT, "已导入压缩地图包 %s (%.1f KB, 含方块=%s)",
                                    id, encoded.length / 1024.0, pkg.hasBlocks()),
                            encoded.length);
                } else {
                    // 兼容旧版 JSON 导入并自动转存为紧凑 .sremap（同时保留元数据兼容）
                    JsonObject root = JsonParser.parseString(Files.readString(source, StandardCharsets.UTF_8)).getAsJsonObject();
                    MapPackageManifest manifest = MapPackageManifest.fromLegacyJson(
                            id, root, null, List.of(), Map.of(), List.of(), List.of(), List.of());
                    if (customOrigin != null) {
                        manifest.defaultOrigin = MapPackageManifest.IntPos.from(customOrigin);
                    }
                    Path target = resolveWorldPackagePath(server, id);
                    if (Files.exists(target) && !overwrite) {
                        return OperationResult.fail(id, "目标地图包已存在，请加 force 参数覆盖");
                    }
                    byte[] encoded = MapPackageCodec.encode(manifest, null);
                    writeAtomic(target, encoded);
                    invalidateCache(target);
                    server.execute(() -> syncVoteEntry(server, manifest));
                    return OperationResult.ok(id, "已导入旧版 JSON 并转换为地图包 " + id, encoded.length);
                }
            } catch (Exception e) {
                SRE.LOGGER.error("[MapSystem] Import failed: {} -> {}", filename, targetMapId, e);
                return OperationResult.fail(targetMapId, "导入失败: " + e.getMessage());
            }
        });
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
                if (!hasPackage(server, id)) {
                    return OperationResult.fail(id, "尚未找到 " + id + ".sremap 备份包，已拒绝清理旧版文件以防数据丢失");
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
                return OperationResult.ok(id, "已清理旧版配置与缓存文件 (" + deleted + " 个)，保留 " + id + ".sremap", 0L);
            } catch (Exception e) {
                return OperationResult.fail(mapId, "清理旧版数据失败: " + e.getMessage());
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
        MapConfig.MapEntry updated = manifest.toVoteEntry();
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            MapConfig.MapEntry existing = list.get(i);
            if (existing != null && manifest.id.equals(existing.id)) {
                // 概率只由 train_vote_maps.json 维护，地图包同步不应覆盖玩家设置。
                updated.probability = existing.probability;
                list.set(i, updated);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            list.add(updated);
        }
        config.saveConfig(server);
        MapIntroData.invalidate();
        SyncMapConfigPayload.sendToAllPlayers();
    }

    // ======================== Internal Helpers ========================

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
            target.complete(OperationResult.fail(id, "操作失败: " + err.getMessage()));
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
                        long size = 0L;
                        try {
                            size = Files.size(p);
                        } catch (IOException ignored) {
                        }
                        MapConfig.MapEntry entry = voteMap.get(id);
                        String display = entry != null && entry.displayName != null ? entry.displayName : id;
                        target.put(id, new MapSummary(id, MapSource.LEGACY_JSON, display, false, size,
                                0, 0, 0, 0, 0, 0, ""));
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

    public static void writeAtomic(Path target, byte[] bytes) throws IOException {
        Files.createDirectories(target.getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.write(tmp, bytes);
        try {
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
