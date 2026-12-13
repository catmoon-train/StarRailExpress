package io.wifi.starrailexpress.station.gen;
import io.wifi.utils.SreI18n;

import net.minecraft.core.BlockPos;

/**
 * 终末星空列车空间站 12 大功能分区定义（含游戏管理室与启程水晶观测落点）。
 */
public enum StationZone {
    TRAIN_PLATFORM("train_platform", SreI18n.tr("sre.auto.955618657c7e"), 0, 1, 56, 180.0f),
    MAIN_ENTRANCE("main_entrance", SreI18n.tr("sre.auto.1061699f999f"), 0, 1, 38, 180.0f),
    CENTRAL_HALL("central_hall", SreI18n.tr("sre.auto.0b7262c696be"), 0, 1, 18, 180.0f),
    CINEMA("cinema", SreI18n.tr("sre.auto.dc7df44636a9"), 0, 1, -40, 180.0f),
    ARCHIVES("archives", SreI18n.tr("sre.auto.4745da30370f"), -64, 1, -34, 180.0f),
    CHESS_ROOM("chess_room", SreI18n.tr("sre.auto.5c910929637f"), 64, 1, -34, 180.0f),
    TUTORIAL("tutorial", SreI18n.tr("sre.auto.56ab42d1a7c0"), -64, 1, 5, 180.0f),
    QUESTS("quests", SreI18n.tr("sre.auto.2b876d19ed7d"), 64, 1, 5, 180.0f),
    LOUNGE("lounge", SreI18n.tr("sre.auto.ae744ead5af5"), -64, 1, 38, 0.0f),
    SHOP("shop", SreI18n.tr("sre.auto.a368d48a672e"), -32, 1, 38, 180.0f),
    DINING("dining", SreI18n.tr("sre.auto.6a506614ec30"), 32, 1, 38, 180.0f),
    GAME_MANAGEMENT("game_management", SreI18n.tr("sre.auto.f4b064dc9daf"), 64, 1, 38, 180.0f);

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
