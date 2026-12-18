package io.wifi.starrailexpress.jiangnan.block;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.MapResetManager;
import io.wifi.starrailexpress.game.MapResetManager.CachedBlockPos;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.utils.MapScannerManager;

import java.util.ArrayList;
import java.util.List;

/**
 * 乌篷船航线的「地图制作阶段」扫描结果。
 *
 * <p>
 * 航线数据本身存放在起点方块的方块实体里（见 {@link BoatRouteBlockEntity}），但开局时
 * 逐方块扫描整个重置粘贴区（约 170 万格）会同步加载成百上千个区块，直接把主线程卡死。
 * 因此航线改为随 {@code /tmm:game scan}（以及批量扫描地图、地图编辑器保存等所有走
 * {@link MapResetManager#scanArea} 的流程）在同一趟方块遍历里收集；游戏正式开始
 * （{@code OnGameStarted}）时只读收集结果生成船，不再做任何全图扫描。
 * </p>
 *
 * <p>
 * 结果不单独开缓存目录，而是作为可选字段 {@code boatRoutes} 存在
 * {@code map_scanner_caches/<mapName>.cache.json} 里，且只有真的扫到航线时才写入 ——
 * 绝大多数地图根本用不到航线，缓存文件里就不会出现这一项。
 * </p>
 *
 * <p>
 * 存的是「起点方块世界坐标 + 相对起点的航点偏移」，与 {@link BoatRouteBlockEntity}
 * 的存储方式一致，所以航线在模板区 / 粘贴区之间移动后偏移依然有效。换了地图粘贴区、
 * 或修改过航线之后，需要重新执行一次 {@code /tmm:game scan}。
 * </p>
 */
public final class BoatRouteCache {
    /** 单次兜底扫描的方块数量上限：超大区域直接跳过，避免卡死主线程。 */
    public static final long MAX_SCAN_VOLUME = 8_000_000L;

    /** 航线方块实体的注册 id（从地图包 NBT 里认出航线方块实体用）。 */
    private static final String ROUTE_TAG_ID = resolveTagId();

    private static String resolveTagId() {
        var key = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(JiangnanBlocks.BOAT_ROUTE_BE);
        return key == null ? "" : key.toString();
    }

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

    /** 重置复制结束时调用：把本轮收集到的航线交给地图扫描缓存一起落盘（没有航线就什么都不写）。 */
    public static void finishCopyCollection(AreasWorldComponent areas) {
        if (areas == null || areas.areasSettings.noReset) {
            // 无重置地图不做模板区 → 粘贴区复制，已有缓存保持原样
            copied.clear();
            return;
        }
        stash(copied, areas);
        copied.clear();
    }

    /** 把本轮收集结果交给地图扫描缓存一起落盘（没有内容时什么都不写）。 */
    public static void finishCollection(AreasWorldComponent areas) {
        stash(collected, areas);
        collected.clear();
    }

    /** 交给 {@link MapScannerManager} 暂存，等任务点缓存落盘时作为可选字段一起写出去。 */
    private static void stash(List<Route> routes, AreasWorldComponent areas) {
        if (areas == null || routes.isEmpty()) {
            return;
        }
        MapScannerManager.stashBoatRoutes(areas, new ArrayList<>(routes));
        SRE.LOGGER.info("[BoatRoute] 地图 {} 收集到 {} 条乌篷船航线", areas.mapName, routes.size());
    }

    // ───────────── 压缩地图包 / 编辑器等「不走区域扫描」路径的收集接口 ─────────────

    /** 清空上一轮的收集结果（开始一轮新的收集前调用）。 */
    public static void beginCollection() {
        collected.clear();
    }

    /** 方块实体 NBT 是否属于航线方块（用于从地图包载荷里认出航线）。 */
    public static boolean matchesTag(CompoundTag tag) {
        return tag != null && !ROUTE_TAG_ID.isEmpty() && ROUTE_TAG_ID.equals(tag.getString("id"));
    }

    /**
     * 从方块实体 NBT（压缩地图包载荷等）直接收集已收尾的航线，不需要读取世界里的方块。
     *
     * @param worldAnchor 起点方块在目标世界的坐标
     */
    public static void collectFromTag(BlockPos worldAnchor, CompoundTag tag) {
        if (worldAnchor == null || tag == null) {
            return;
        }
        if (!tag.getBoolean("Anchor") || !tag.getBoolean("Finished")) {
            return;
        }
        ListTag pathTag = tag.getList("Path", Tag.TAG_COMPOUND);
        List<BlockPos> offsets = new ArrayList<>(pathTag.size());
        for (int i = 0; i < pathTag.size(); i++) {
            CompoundTag entry = pathTag.getCompound(i);
            offsets.add(new BlockPos(entry.getInt("x"), entry.getInt("y"), entry.getInt("z")));
        }
        if (offsets.size() < 2) {
            return;
        }
        addCollected(worldAnchor.immutable(), offsets);
    }


    /** 按起点去重后加入收集结果。 */
    private static void addCollected(BlockPos anchor, List<BlockPos> offsets) {
        for (Route exists : collected) {
            BlockPos existsAnchor = exists.anchorPos();
            if (existsAnchor != null && existsAnchor.equals(anchor)) {
                return;
            }
        }
        collected.add(new Route(anchor, offsets));
    }


    /**
     * 注册到地图扫描流程：重置点扫描的那一趟方块遍历顺带收集航线，收集结果先暂存，
     * 等任务点缓存落盘时作为可选字段一起写出去。
     *
     * <p>模块初始化时调用一次即可。</p>
     */
    public static void registerScanListener() {
        MapResetManager.registerAreaScanListener(SCAN_LISTENER);
    }

    private static final MapResetManager.AreaScanListener SCAN_LISTENER = new MapResetManager.AreaScanListener() {
        @Override
        public void onScanBegin(ServerLevel level, AreasWorldComponent areas) {
            collected.clear();
            MapScannerManager.beginExtraCollection(areas);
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
                // 扫描范围里没有航线（含无重置地图）：退化为扫一遍游玩区
                scanPlayArea(level, areas);
            }
            // 依然没有航线就什么都不暂存，缓存文件里不会出现 boatRoutes 字段
            finishCollection(areas);
        }
    };

    /**
     * 读取当前地图已收集好的航线。
     *
     * <p>
     * 数据来自 {@code map_scanner_caches/<mapName>.cache.json} 的可选字段 {@code boatRoutes}，
     * 绝不在开局阶段回头扫描全图（否则又会退化成开局卡顿）。绝大多数地图根本没有航线，
     * 该字段不存在，此时直接返回空表，不打任何警告。
     * </p>
     *
     * @return 已收尾的航线列表（没扫过 / 本图没有航线 / 读取失败时为空）
     */
    public static List<Route> loadArea(ServerLevel level, String mapName) {
        if (level == null || mapName == null || mapName.isBlank()) {
            return new ArrayList<>();
        }
        MapScannerManager.MapScannerInfos infos = MapScannerManager.readInfos(level, mapName);
        if (infos == null) {
            SRE.LOGGER.warn(
                    "[BoatRoute] 地图 {} 还没有地图扫描缓存（map_scanner_caches），本局不生成乌篷船；请在地图制作阶段执行 /tmm:game scan",
                    mapName);
            return new ArrayList<>();
        }
        return infos.getBoatRoutes();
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

    private static boolean isUsable(AABB box) {
        return box != null
                && (box.maxX - box.minX) > 0.001D
                && (box.maxY - box.minY) > 0.001D
                && (box.maxZ - box.minZ) > 0.001D;
    }
}
