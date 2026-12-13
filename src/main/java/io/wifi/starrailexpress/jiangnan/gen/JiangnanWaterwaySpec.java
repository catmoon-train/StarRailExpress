package io.wifi.starrailexpress.jiangnan.gen;

import java.util.ArrayList;
import java.util.List;

/** 江南小镇水巷中心线与乌篷船航线的单一数据源。 */
public final class JiangnanWaterwaySpec {
    public static final int WIDTH = 152;
    public static final int HEIGHT = 48;
    public static final int DEPTH = 152;
    public static final int GROUND_Y = 12;
    public static final int WATER_Y = 11;
    public static final int BED_Y = 9;
    public static final int CULVERT_FLOOR_Y = 4;

    private JiangnanWaterwaySpec() {
    }

    public static int northSouthCanalCenterX(int z) {
        return 76 + (int) Math.round(4.5 * Math.sin(z * 0.068));
    }

    public static int eastWestCanalCenterZ(int x) {
        return 76 + (int) Math.round(4.0 * Math.cos(x * 0.068));
    }

    public static int northSouthCanalHalfWidth(int z) {
        if (Math.abs(z - 76) <= 10) {
            return 8;
        }
        return 5;
    }

    public static int eastWestCanalHalfWidth(int x) {
        if (Math.abs(x - 76) <= 10) {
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
        List<List<RoutePoint>> routes = new ArrayList<>(2);
        double boatY = WATER_Y + 0.55;

        // 航线一：南北「澄江水街」往返主线（偏西航道去、偏东航道回，避开碰撞）
        List<RoutePoint> nsRoute = new ArrayList<>();
        for (int z = 14; z <= 138; z += 16) {
            nsRoute.add(new RoutePoint(northSouthCanalCenterX(z) - 1.6, boatY, z, z == 46 || z == 110));
        }
        for (int z = 138; z >= 14; z -= 16) {
            nsRoute.add(new RoutePoint(northSouthCanalCenterX(z) + 1.6, boatY, z, z == 78 || z == 14));
        }
        routes.add(nsRoute);

        // 航线二：东西「烟雨横塘」往返支线（偏北去、偏南回）
        List<RoutePoint> ewRoute = new ArrayList<>();
        for (int x = 14; x <= 138; x += 16) {
            ewRoute.add(new RoutePoint(x, boatY, eastWestCanalCenterZ(x) - 1.3, x == 46 || x == 110));
        }
        for (int x = 138; x >= 14; x -= 16) {
            ewRoute.add(new RoutePoint(x, boatY, eastWestCanalCenterZ(x) + 1.3, x == 78 || x == 14));
        }
        routes.add(ewRoute);

        return routes;
    }
}
