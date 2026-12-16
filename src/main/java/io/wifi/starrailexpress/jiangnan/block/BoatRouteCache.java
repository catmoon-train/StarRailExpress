package io.wifi.starrailexpress.jiangnan.block;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.MapResetManager;
import io.wifi.starrailexpress.game.MapResetManager.CachedBlockPos;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * 乌篷船航线的「地图制作阶段」扫描缓存。
 *
 * <p>
 * 航线数据本身存放在起点方块的方块实体里（见 {@link BoatRouteBlockEntity}），但开局时
 * 逐方块扫描整个重置粘贴区（约 170 万格）会同步加载成百上千个区块，直接把主线程卡死。
 * 因此航线改为随 {@code /tmm:game scan}（以及批量扫描地图、地图编辑器保存等所有走
 * {@link MapResetManager#scanArea} 的流程）在同一趟方块遍历里收集，写入
 * {@code <world>/map_boat_route_caches/<mapName>.cache.json}；游戏正式开始
 * （{@code OnGameStarted}）时只读这份缓存生成船，不再做任何全图扫描。
 * </p>
 *
 * <p>
 * 缓存里存的是「起点方块世界坐标 + 相对起点的航点偏移」，与 {@link BoatRouteBlockEntity}
 * 的存储方式一致，所以航线在模板区 / 粘贴区之间移动后偏移依然有效。缓存按地图名保存，
 * 因此换了地图粘贴区、或修改过航线之后，需要重新执行一次 {@code /tmm:game scan}。
 * </p>
 */
public final class BoatRouteCache {
    /** 缓存目录（与 {@code map_reset_point_caches} / {@code map_scanner_caches} 同级）。 */
    private static final String CACHE_DIR = "map_boat_route_caches";
    /** 单次兜底扫描的方块数量上限：超大区域直接跳过，避免卡死主线程。 */
    public static final long MAX_SCAN_VOLUME = 8_000_000L;

    private static final Gson gson = new Gson();

    /** 一条已收尾的航线：起点方块世界坐标 + 相对起点的航点偏移（第 0 项恒为 (0,0,0)）。 */
    public static final class Route {
        public CachedBlockPos anchor;
        public ArrayList<CachedBlockPos> path;

        public Route() {
        }

        public Route(BlockPos anchor, List<BlockPos> path) {
            this.anchor = new CachedBlockPos(anchor);
            this.path = new ArrayList<>(path.size());
            for (BlockPos offset : path) {
                this.path.add(new CachedBlockPos(offset));
            }
        }

        /** 起点方块坐标（缓存损坏时返回 {@code null}）。 */
        public BlockPos anchorPos() {
            return anchor == null ? null : anchor.getBlockPos();
        }

        /** 相对起点的航点偏移（缓存损坏时返回空表）。 */
        public List<BlockPos> pathOffsets() {
            List<BlockPos> offsets = new ArrayList<>();
            if (path == null) {
                return offsets;
            }
            for (CachedBlockPos cached : path) {
                if (cached != null) {
                    offsets.add(cached.getBlockPos());
                }
            }
            return offsets;
        }
    }

    /** 缓存文件的 JSON 结构。 */
    public static final class RouteInfos {
        public ArrayList<Route> routes;

        public RouteInfos() {
        }

        public RouteInfos(List<Route> routes) {
            this.routes = new ArrayList<>(routes);
        }

        public List<Route> getRoutes() {
            return routes == null ? new ArrayList<>() : new ArrayList<>(routes);
        }
    }

    /** 本轮扫描收集到的航线（由 {@link MapResetManager} 的方块遍历回调填充）。 */
    private static final List<Route> collected = new ArrayList<>();

    private BoatRouteCache() {
    }

    /** 本轮「重置复制」（模板区 → 粘贴区）收集到的航线，坐标已换算到粘贴区。 */
    private static final List<Route> copied = new ArrayList<>();

    /** 重置复制开始时调用：清空上一轮复制收集结果。 */
    public static void beginCopyCollection() {
        copied.clear();
    }

    /**
     * 重置复制逐格推进时顺带刷新航线（模板区 {@code fromPos} → 粘贴区 {@code toPos}）。
     *
     * <p>
     * 航线数据存在起点方块实体里，航点是相对起点的偏移，所以复制时直接把源方块实体的航点
     * 搬到粘贴区坐标即可，不需要在开局后再扫一遍整张地图。这里只有航线方块才会读方块实体，
     * 其它方块的开销就是一次方块状态判断。
     * </p>
     */
    public static void collectCopiedBlock(ServerLevel level, BlockPos fromPos, BlockPos toPos,
            BlockState state) {
        if (!state.is(JiangnanBlocks.BOAT_ROUTE)) {
            return;
        }
        if (!(level.getBlockEntity(fromPos) instanceof BoatRouteBlockEntity route)) {
            return;
        }
        if (!route.isAnchor() || !route.isSailable()) {
            return;
        }
        copied.add(new Route(toPos.immutable(), route.getPath()));
    }

    /** 重置复制结束时调用：把本轮收集到的航线写入缓存（等价于旧行为「复制后自动刷新」）。 */
    public static void finishCopyAndSave(ServerLevel level, AreasWorldComponent areas) {
        if (areas == null || areas.areasSettings.noReset) {
            // 无重置地图不做模板区 → 粘贴区复制，缓存保持原样
            copied.clear();
            return;
        }
        saveArea(level, areas, copied);
        copied.clear();
    }


    /**
     * 注册到地图扫描流程：重置点扫描的那一趟方块遍历顺带收集航线，扫描结束时落盘。
     *
     * <p>模块初始化时调用一次即可。</p>
     */
    public static void registerScanListener() {
        MapResetManager.registerAreaScanListener(new MapResetManager.AreaScanListener() {
            @Override
            public void onScanBegin(ServerLevel level, AreasWorldComponent areas) {
                collected.clear();
            }

            @Override
            public void onBlockScanned(ServerLevel level, BlockPos pos, BlockState state) {
                if (!state.is(JiangnanBlocks.BOAT_ROUTE)) {
                    return;
                }
                if (!(level.getBlockEntity(pos) instanceof BoatRouteBlockEntity route)) {
                    SRE.LOGGER.warn("[BoatRoute] 航线方块 {} 没有方块实体（航线数据丢失），未计入缓存",
                            pos.toShortString());
                    return;
                }
                if (!route.isAnchor()) {
                    // 其它航线方块只是地图制作时的标记点，本身不存航线数据
                    return;
                }
                if (!route.isSailable()) {
                    SRE.LOGGER.warn("[BoatRoute] 航线起点 {} 不可用（已收尾={}，航点数={}），未计入缓存",
                            pos.toShortString(), route.isFinished(), route.getPath().size());
                    return;
                }
                collected.add(new Route(pos.immutable(), route.getPath()));
            }

            @Override
            public void onScanEnd(ServerLevel level, AreasWorldComponent areas) {
                if (collected.isEmpty()) {
                    // 重置扫描范围里没有航线（含无重置地图）：退化为扫一遍游玩区
                    scanPlayArea(level, areas);
                }
                saveArea(level, areas, collected);
            }
        });
    }

    /**
     * 读取当前地图的航线缓存。
     *
     * <p>没有缓存文件时只打一条提示并返回空表 —— 绝不在开局阶段回头扫描全图，
     * 否则又会退化成开局卡顿。</p>
     *
     * @return 已收尾的航线列表（读取失败或未扫描过时为空）
     */
    public static List<Route> loadArea(ServerLevel level, String mapName) {
        if (mapName == null || mapName.isBlank()) {
            SRE.LOGGER.warn("[BoatRoute] 当前地图没有名字，跳过航线缓存读取");
            return new ArrayList<>();
        }
        Path cachePath = cachePath(level, mapName);
        File file = cachePath.toFile();
        if (!file.isFile()) {
            SRE.LOGGER.warn(
                    "[BoatRoute] 地图 {} 没有航线缓存（{}），本局不生成乌篷船；请在地图制作阶段执行 /tmm:game scan",
                    mapName, cachePath);
            return new ArrayList<>();
        }
        try (FileReader reader = new FileReader(file)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            RouteInfos infos = gson.fromJson(root, RouteInfos.class);
            return infos == null ? new ArrayList<>() : infos.getRoutes();
        } catch (Exception e) {
            SRE.LOGGER.error("[BoatRoute] 读取航线缓存失败：{}", cachePath, e);
            return new ArrayList<>();
        }
    }

    /** 把收集到的航线写入当前地图的缓存文件。 */
    private static void saveArea(ServerLevel level, AreasWorldComponent areas, List<Route> routes) {
        String mapName = areas == null ? null : areas.mapName;
        if (mapName == null || mapName.isBlank()) {
            SRE.LOGGER.warn("[BoatRoute] 当前地图没有名字，跳过航线缓存保存");
            return;
        }
        Path cachePath = cachePath(level, mapName);
        File dir = cachePath.toFile().getParentFile();
        if (dir != null && !dir.exists()) {
            dir.mkdirs();
        }
        try (FileWriter writer = new FileWriter(cachePath.toFile())) {
            gson.toJson(new RouteInfos(routes), writer);
            SRE.LOGGER.info("[BoatRoute] 已扫描并缓存地图 {} 的 {} 条乌篷船航线（{}）",
                    mapName, routes.size(), cachePath);
        } catch (Exception e) {
            SRE.LOGGER.error("[BoatRoute] 保存航线缓存失败：{}", cachePath, e);
        }
    }

    /** 兜底：重置扫描范围里没有航线时，扫一遍游玩区。 */
    private static void scanPlayArea(ServerLevel level, AreasWorldComponent areas) {
        if (areas == null) {
            return;
        }
        AABB box = areas.getPlayArea();
        if (!isUsable(box)) {
            return;
        }
        BlockPos min = BlockPos.containing(box.minX, box.minY, box.minZ);
        BlockPos max = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
        long volume = (long) (max.getX() - min.getX() + 1)
                * (long) (max.getY() - min.getY() + 1)
                * (long) (max.getZ() - min.getZ() + 1);
        if (volume > MAX_SCAN_VOLUME) {
            SRE.LOGGER.warn("[BoatRoute] 游玩区过大（{} 格），跳过航线兜底扫描；请把航线放在重置粘贴区内",
                    volume);
            return;
        }
        int found = 0;
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (!level.getBlockState(pos).is(JiangnanBlocks.BOAT_ROUTE)) {
                continue;
            }
            BlockPos routePos = pos.immutable();
            if (!(level.getBlockEntity(routePos) instanceof BoatRouteBlockEntity route)) {
                continue;
            }
            if (!route.isAnchor() || !route.isSailable()) {
                continue;
            }
            collected.add(new Route(routePos, route.getPath()));
            found++;
        }
        SRE.LOGGER.info("[BoatRoute] 重置扫描范围内没有航线，游玩区兜底扫描找到 {} 条航线", found);
    }

    private static Path cachePath(ServerLevel level, String mapName) {
        return Paths.get(level.getServer().getWorldPath(LevelResource.ROOT).toString(),
                CACHE_DIR, mapName + ".cache.json");
    }

    private static boolean isUsable(AABB box) {
        return box != null
                && (box.maxX - box.minX) > 0.001D
                && (box.maxY - box.minY) > 0.001D
                && (box.maxZ - box.minZ) > 0.001D;
    }
}
