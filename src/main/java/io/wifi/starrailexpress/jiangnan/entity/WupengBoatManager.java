package io.wifi.starrailexpress.jiangnan.entity;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameStarted;
import io.wifi.starrailexpress.jiangnan.JiangnanEntities;
import io.wifi.starrailexpress.jiangnan.block.BoatRouteBlockEntity;
import io.wifi.starrailexpress.jiangnan.block.BoatRouteCache;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 乌篷船的投放与清理。
 *
 * <p>
 * 船的航线完全由地图里的<b>航线方块</b>决定（见 {@code BoatRouteBlock}），代码里不再
 * 保留任何「只对某张地图生效」的写死航线。
 * </p>
 *
 * <p>
 * 扫描发生在<b>地图制作阶段</b>：{@code /tmm:game scan}（以及批量扫描地图等所有走
 * {@code MapResetManager.scanArea} 的流程）会顺带收集已收尾的航线起点，写进地图扫描缓存的
 * 可选字段 {@code boatRoutes}（{@code map_scanner_caches/<mapName>.cache.json}，见 {@link BoatRouteCache}）。
 * 游戏正式开始（{@link OnGameStarted}）时只读这份缓存生成船 ——
 * 开局阶段绝不做逐方块的全图扫描，否则会同步加载上千个区块把服务器卡死。
 * </p>
 *
 * <p>
 * 航线坐标保存在起点方块实体里且是相对偏移，缓存里同样只存「起点世界坐标 + 相对偏移」，
 * 因此地图从复制模板区偏移到粘贴区、或换地图包原点都不需要重新绑定；但更换粘贴区之后
 * 需要重新跑一次 {@code /tmm:game scan}。
 * </p>
 */
public final class WupengBoatManager {

    private WupengBoatManager() {
    }

    public static void registerEvents() {
        OnGameStarted.EVENT.register(WupengBoatManager::onGameStarted);
        OnGameEnd.EVENT.register((level, gameComponent) -> clearBoats(level));
    }

    /** 游戏正式开始：先清掉旧船，再按地图制作阶段缓存的航线生成。 */
    private static void onGameStarted(ServerLevel level) {
        clearBoats(level);
        int spawned = spawnFromRoutes(level);
        if (spawned > 0) {
            SRE.LOGGER.info("[BoatRoute] 按航线缓存生成了 {} 艘乌篷船", spawned);
        }
    }

    /**
     * 按当前地图的航线缓存生成船（不扫描方块）。
     *
     * @return 成功生成的船数量
     */
    public static int spawnFromRoutes(ServerLevel level) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        if (areas == null) {
            return 0;
        }
        List<BoatRouteCache.Route> routes = BoatRouteCache.loadArea(level, areas.mapName);
        int spawned = 0;
        for (BoatRouteCache.Route route : routes) {
            if (spawnBoat(level, route)) {
                spawned++;
            } else {
                BlockPos anchor = route.anchorPos();
                SRE.LOGGER.warn("[BoatRoute] 航线起点 {} 生成船失败（缓存数据不可用）",
                        anchor == null ? "未知" : anchor.toShortString());
            }
        }
        return spawned;
    }

    /** 清掉世界内所有乌篷船（游戏开始/结束时调用）。 */
    public static void clearBoats(ServerLevel level) {
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof WupengBoatEntity boat) {
                boat.ejectPassengers();
                boat.discard();
            }
        }
    }

    /** 按一条缓存航线生成一艘来回行驶的乌篷船。 */
    private static boolean spawnBoat(ServerLevel level, BoatRouteCache.Route route) {
        BlockPos anchor = route.anchorPos();
        List<BlockPos> offsets = route.pathOffsets();
        if (anchor == null || offsets.size() < 2) {
            return false;
        }
        List<Vec3> points = new ArrayList<>(offsets.size());
        for (BlockPos offset : offsets) {
            points.add(new Vec3(
                    anchor.getX() + offset.getX() + 0.5D,
                    anchor.getY() + offset.getY() + BoatRouteBlockEntity.WAYPOINT_Y_OFFSET,
                    anchor.getZ() + offset.getZ() + 0.5D));
        }
        WupengBoatEntity boat = JiangnanEntities.WUPENG_BOAT.create(level);
        if (boat == null) {
            return false;
        }
        Vec3 start = points.get(0);
        Vec3 next = points.get(1);
        float yaw = (float) (Math.atan2(-(next.x - start.x), next.z - start.z) * 180.0D / Math.PI);
        boat.moveTo(start.x, start.y, start.z, yaw, 0.0F);
        // 航线方块不区分码头，全部按「不停靠」处理；来回行驶到两端自动折返。
        boat.setRoute(points, Collections.nCopies(points.size(), Boolean.FALSE), 1);
        boat.setPingPong(true);
        return level.addFreshEntity(boat);
    }
}
