package io.wifi.starrailexpress.jiangnan.gen;

import java.util.ArrayList;
import java.util.List;

/** 江南小镇水巷中心线与乌篷船航线的单一数据源。 */
public final class JiangnanWaterwaySpec {
    public static final int WIDTH = 120;
    private static final int LEGACY_WIDTH = 152;
    public static final int HEIGHT = 48;
    public static final int DEPTH = WIDTH;
    public static final int GROUND_Y = 12;
    public static final int WATER_Y = 11;
    public static final int BED_Y = 9;
    public static final int CULVERT_FLOOR_Y = 4;

    private JiangnanWaterwaySpec() {
    }

    /** 地图包记录的是含首尾方块的坐标，旧包的 152 格对应 AABB 跨度 151。 */
    public static int layoutWidth(double playSpan) {
        return playSpan >= LEGACY_WIDTH - 1 ? LEGACY_WIDTH : WIDTH;
    }

    public static int northSouthCanalCenterX(int z) {
        return northSouthCanalCenterX(z, WIDTH);
    }

    private static int northSouthCanalCenterX(int z, int width) {
        double bend = width == LEGACY_WIDTH ? 4.5 : 2.5;
        return width / 2 + (int) Math.round(bend * Math.sin(z * 0.068));
    }

    public static int eastWestCanalCenterZ(int x) {
        return eastWestCanalCenterZ(x, WIDTH);
    }

    private static int eastWestCanalCenterZ(int x, int width) {
        double bend = width == LEGACY_WIDTH ? 4.0 : 2.5;
        return width / 2 + (int) Math.round(bend * Math.cos(x * 0.068));
    }

    public static int northSouthCanalHalfWidth(int z) {
        if (Math.abs(z - DEPTH / 2) <= 8) {
            return 8;
        }
        return 5;
    }

    public static int eastWestCanalHalfWidth(int x) {
        if (Math.abs(x - WIDTH / 2) <= 8) {
            return 8;
        }
        return 4;
    }

    public static boolean isCanal(int x, int z) {
        if (x < 4 || x >= WIDTH - 4 || z < 4 || z >= DEPTH - 4) {
            return false;
        }
        int cx = northSouthCanalCenterX(z);
        int cz = eastWestCanalCenterZ(x);
        return Math.abs(x - cx) <= northSouthCanalHalfWidth(z)
                || Math.abs(z - cz) <= eastWestCanalHalfWidth(x);
    }

    public record RoutePoint(double x, double y, double z, boolean dock) {
    }

    public static List<List<RoutePoint>> buildClosedBoatRoutes() {
        return buildClosedBoatRoutes(WIDTH);
    }

    public static List<List<RoutePoint>> buildClosedBoatRoutes(int width) {
        boolean legacy = width == LEGACY_WIDTH;
        int first = legacy ? 14 : 12;
        int last = width - first;
        int step = legacy ? 16 : 6;
        int nearDock = legacy ? 46 : 36;
        int farDock = legacy ? 110 : 84;
        double boatY = WATER_Y + 0.55;
        List<RoutePoint> nsRoute = new ArrayList<>();
        List<RoutePoint> ewRoute = new ArrayList<>();
        for (int i = first; i <= last; i += step) {
            boolean dock = i == nearDock || i == farDock;
            nsRoute.add(new RoutePoint(northSouthCanalCenterX(i, width) - 1.6, boatY, i, dock));
            ewRoute.add(new RoutePoint(i, boatY, eastWestCanalCenterZ(i, width) - 1.3, dock));
        }
        for (int i = last; i >= first; i -= step) {
            boolean dock = !legacy && (i == first || i == last);
            nsRoute.add(new RoutePoint(northSouthCanalCenterX(i, width) + 1.6, boatY, i, dock));
            ewRoute.add(new RoutePoint(i, boatY, eastWestCanalCenterZ(i, width) + 1.3, dock));
        }
        return List.of(nsRoute, ewRoute);
    }
}
