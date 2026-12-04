package io.wifi.starrailexpress.station.gen;

import net.minecraft.core.BlockPos;

/**
 * 终末星空列车空间站 12 大功能分区定义（含游戏管理室与启程水晶观测落点）。
 */
public enum StationZone {
    TRAIN_PLATFORM("train_platform", "列车停靠站", 0, 1, 56, 180.0f),
    MAIN_ENTRANCE("main_entrance", "主入口", 0, 1, 38, 180.0f),
    CENTRAL_HALL("central_hall", "中央大厅", 0, 1, 18, 180.0f),
    CINEMA("cinema", "游戏回放影厅", 0, 1, -40, 180.0f),
    ARCHIVES("archives", "档案库", -64, 1, -34, 180.0f),
    CHESS_ROOM("chess_room", "棋牌室", 64, 1, -34, 180.0f),
    TUTORIAL("tutorial", "教程区", -64, 1, 5, 180.0f),
    QUESTS("quests", "任务区", 64, 1, 5, 180.0f),
    LOUNGE("lounge", "休息区", -64, 1, 38, 0.0f),
    SHOP("shop", "兑换商店", -32, 1, 38, 180.0f),
    DINING("dining", "餐饮区", 32, 1, 38, 180.0f),
    GAME_MANAGEMENT("game_management", "游戏管理室", 64, 1, 38, 180.0f);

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
