package io.wifi.starrailexpress.jiangnan.entity;

import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnTrainAreaHaveReseted;
import io.wifi.starrailexpress.jiangnan.JiangnanEntities;
import io.wifi.starrailexpress.jiangnan.gen.JiangnanWaterwaySpec;
import io.wifi.starrailexpress.mapsystem.MapPackageLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class WupengBoatManager {
    private WupengBoatManager() {
    }

    public static void registerEvents() {
        OnTrainAreaHaveReseted.EVENT.register(WupengBoatManager::respawnBoatsIfJiangnan);
        OnGameEnd.EVENT.register((level, gameComponent) -> clearBoatsInPlayArea(level));
    }

    public static void respawnBoatsIfJiangnan(ServerLevel level) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        if (areas == null || areas.areasSettings == null) {
            return;
        }
        boolean isJiangnan = areas.areasSettings.landscapeHorizonPreset == AreasSettings.LandscapeHorizonPreset.JIANGNAN_MISTY_MOUNTAINS
                || (areas.mapName != null && areas.mapName.contains("jiangnan"));
        clearBoatsInPlayArea(level);
        if (!isJiangnan) {
            return;
        }

        BlockPos origin = resolveOrigin(level, areas);
        AABB play = areas.getPlayArea();
        int width = play == null ? JiangnanWaterwaySpec.WIDTH : JiangnanWaterwaySpec.layoutWidth(play.getXsize());
        List<List<JiangnanWaterwaySpec.RoutePoint>> routes = JiangnanWaterwaySpec.buildClosedBoatRoutes(width);
        for (List<JiangnanWaterwaySpec.RoutePoint> route : routes) {
            if (route.isEmpty()) {
                continue;
            }
            List<Vec3> worldPts = new ArrayList<>(route.size());
            List<Boolean> docks = new ArrayList<>(route.size());
            for (JiangnanWaterwaySpec.RoutePoint rp : route) {
                worldPts.add(new Vec3(origin.getX() + rp.x(), origin.getY() + rp.y(), origin.getZ() + rp.z()));
                docks.add(rp.dock());
            }
            // 每条主航线对角投放 2 艘错位游弋的乌篷船
            for (int k = 0; k < 2; k++) {
                int startIdx = (k * route.size()) / 2;
                WupengBoatEntity boat = JiangnanEntities.WUPENG_BOAT.create(level);
                if (boat == null) {
                    continue;
                }
                Vec3 start = worldPts.get(startIdx);
                Vec3 next = worldPts.get((startIdx + 1) % worldPts.size());
                float yaw = (float) (Math.atan2(-(next.x - start.x), next.z - start.z) * 180.0 / Math.PI);
                boat.moveTo(start.x, start.y, start.z, yaw, 0.0f);
                boat.setRoute(worldPts, docks, (startIdx + 1) % worldPts.size());
                level.addFreshEntity(boat);
            }
        }
    }

    public static void clearBoatsInPlayArea(ServerLevel level) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        if (areas == null || areas.getPlayArea() == null) {
            return;
        }
        AABB box = areas.getPlayArea().inflate(16.0);
        for (WupengBoatEntity boat : level.getEntitiesOfClass(WupengBoatEntity.class, box)) {
            boat.ejectPassengers();
            boat.discard();
        }
    }

    private static BlockPos resolveOrigin(ServerLevel level, AreasWorldComponent areas) {
        var active = MapPackageLoader.activeState(level);
        if (active.isPresent()) {
            return active.get().appliedOrigin();
        }
        AABB paste = areas.getResetPasteArea();
        if (paste != null && paste.maxX > paste.minX) {
            return BlockPos.containing(paste.minX, paste.minY, paste.minZ);
        }
        AABB play = areas.getPlayArea();
        return play != null ? BlockPos.containing(play.minX, play.minY, play.minZ) : BlockPos.ZERO;
    }
}
