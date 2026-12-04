package io.wifi.starrailexpress.station.gen;

import net.minecraft.core.BlockPos;

/**
 * 终末星空列车空间站 12 大功能分区定义（含英文指令标识、中文名称、相对坐标锚点与朝向）。
 */
public enum StationZone {
    TRAIN_PLATFORM("train_platform", "列车停靠站", 0, 2, 54, 180.0f),
    MAIN_ENTRANCE("main_entrance", "主入口", 0, 1, 36, 180.0f),
    CENTRAL_HALL("central_hall", "中央大厅", 0, 2, 12, 180.0f),
    CINEMA("cinema", "观影厅", 0, 1, -38, 180.0f),
    ARCHIVES("archives", "档案库", -52, 1, -28, 180.0f),
    CHESS_ROOM("chess_room", "棋牌室", 52, 1, -28, 180.0f),
    TUTORIAL("tutorial", "教程区", -70, 1, 4, 180.0f),
    QUESTS("quests", "任务区", 70, 1, 4, 180.0f),
    LOUNGE("lounge", "休息区", -68, 1, 30, 0.0f),
    SHOP("shop", "兑换商店", -30, 1, 32, 180.0f),
    DINING("dining", "餐饮区", 30, 1, 32, 180.0f),
    WARP_POD("warp_pod", "星穹传送舱", 68, 1, 30, 0.0f);

    public final String id;
    public final String displayName;
    public final int dx;
    public final int dy;
    public final int dz;
    public final float yaw;

    StationZone(String id, String displayName, int dx, int dy, int dz, float yaw) {
        this.id = id;
        this.displayName = displayName;
        this.dx = dx;
        this.dy = dy;
        this.dz = dz;
        this.yaw = yaw;
    }

    public BlockPos resolveTarget(BlockPos origin) {
        return origin.offset(dx, dy, dz);
    }

    public static StationZone byId(String id) {
        for (StationZone zone : values()) {
            if (zone.id.equalsIgnoreCase(id)) {
                return zone;
            }
        }
        return null;
    }

    public static StationZone byIndex(int index) {
        StationZone[] all = values();
        return all[Math.floorMod(index, all.length)];
    }
}
