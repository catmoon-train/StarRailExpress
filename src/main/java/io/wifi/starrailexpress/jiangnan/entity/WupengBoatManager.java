package io.wifi.starrailexpress.jiangnan.entity;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameStarted;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import io.wifi.starrailexpress.jiangnan.JiangnanEntities;
import io.wifi.starrailexpress.jiangnan.block.BoatRouteBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.List;

/**
 * 乌篷船的投放与清理。
 *
 * <p>
 * 船的航线完全由地图里的<b>航线方块</b>决定（见 {@code BoatRouteBlock}），代码里不再
 * 保留任何「只对某张地图生效」的写死航线：游戏正式开始（{@link OnGameStarted}）时扫描
 * 当前游玩地图（优先重置粘贴区，退化时用游玩区），只要扫描到已收尾的航线起点方块，
 * 就沿它的航线生成一艘乌篷船；游戏开始与结束时都会先清掉旧的船。
 * </p>
 *
 * <p>
 * 航线坐标保存在起点方块实体里且是相对偏移，因此扫描到的绝对是<b>当前地图</b>的坐标，
 * 地图从复制模板区偏移到粘贴区、或换地图包原点都不需要重新绑定。
 * </p>
 */
public final class WupengBoatManager {
    /** 单次扫描的方块数量上限：超大游玩区直接跳过，避免开局卡主线程。 */
    private static final long MAX_SCAN_VOLUME = 8_000_000L;

    private WupengBoatManager() {
    }

    public static void registerEvents() {
        OnGameStarted.EVENT.register(WupengBoatManager::onGameStarted);
        OnGameEnd.EVENT.register((level, gameComponent) -> clearBoats(level));
    }

    /** 游戏正式开始：先清掉旧船，再按地图内的航线方块重新生成。 */
    private static void onGameStarted(ServerLevel level) {
        clearBoats(level);
        int spawned = spawnFromRoutes(level);
        if (spawned > 0) {
            SRE.LOGGER.info("[BoatRoute] 按航线方块生成了 {} 艘乌篷船", spawned);
        }
    }

    /**
     * 扫描当前游玩地图里的航线方块并生成船。
     *
     * @return 成功生成的船数量
     */
    public static int spawnFromRoutes(ServerLevel level) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        if (areas == null) {
            return 0;
        }
        AABB scanBox = routeScanBox(areas);
        if (scanBox == null) {
            return 0;
        }
        BlockPos min = BlockPos.containing(scanBox.minX, scanBox.minY, scanBox.minZ);
        BlockPos max = BlockPos.containing(scanBox.maxX, scanBox.maxY, scanBox.maxZ);
        long volume = (long) (max.getX() - min.getX() + 1)
                * (long) (max.getY() - min.getY() + 1)
                * (long) (max.getZ() - min.getZ() + 1);
        if (volume > MAX_SCAN_VOLUME) {
            SRE.LOGGER.warn("[BoatRoute] 游玩区过大（{} 格），跳过航线方块扫描", volume);
            return 0;
        }

        Block routeBlock = JiangnanBlocks.BOAT_ROUTE;
        int spawned = 0;
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (!level.getBlockState(pos).is(routeBlock)) {
                continue;
            }
            BlockPos anchorPos = pos.immutable();
            if (level.getBlockEntity(anchorPos) instanceof BoatRouteBlockEntity route
                    && spawnBoat(level, route)) {
                spawned++;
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

    /** 按一条已收尾的航线生成一艘来回行驶的乌篷船。 */
    private static boolean spawnBoat(ServerLevel level, BoatRouteBlockEntity route) {
        if (!route.isSailable()) {
            return false;
        }
        List<Vec3> points = route.worldWaypoints();
        if (points.size() < 2) {
            return false;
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

    /**
     * 航线方块的扫描范围：优先「重置粘贴区」（运行时地图真正所在的位置，
     * 与项目地图扫描用的范围一致），没有粘贴区时退化为「游玩区」。
     */
    private static AABB routeScanBox(AreasWorldComponent areas) {
        AABB paste = areas.getResetPasteArea();
        if (isUsable(paste)) {
            return paste;
        }
        AABB play = areas.getPlayArea();
        return isUsable(play) ? play : null;
    }

    private static boolean isUsable(AABB box) {
        return box != null
                && (box.maxX - box.minX) > 0.001D
                && (box.maxY - box.minY) > 0.001D
                && (box.maxZ - box.minZ) > 0.001D;
    }
}
