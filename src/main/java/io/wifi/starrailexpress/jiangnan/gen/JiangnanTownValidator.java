package io.wifi.starrailexpress.jiangnan.gen;

import io.wifi.starrailexpress.jiangnan.gen.JiangnanTownPlanner.Cell;
import io.wifi.starrailexpress.jiangnan.gen.JiangnanTownPlanner.TownPlan;

import java.util.*;

/** 江南小镇纯逻辑拓扑与 32 人狼人杀契约自检器。 */
public final class JiangnanTownValidator {
    public record ValidationReport(boolean valid, List<String> errors, int chairCount, int reachableRooms) {
    }

    private JiangnanTownValidator() {
    }

    public static ValidationReport validate(TownPlan plan) {
        List<String> errors = new ArrayList<>();
        // 水下、四角和高处同样必须封闭，避免生成时被桥或岸边装饰覆盖。
        for (int y = JiangnanWaterwaySpec.BED_Y + 1; y < plan.height; y++) {
            for (int x = 0; x < plan.width; x++) {
                if (plan.get(x, y, 0) != Cell.BARRIER_WATER_EDGE
                        || plan.get(x, y, plan.depth - 1) != Cell.BARRIER_WATER_EDGE) {
                    errors.add("North/south barrier gap at x=" + x + ", y=" + y);
                    break;
                }
            }
            for (int z = 1; z < plan.depth - 1; z++) {
                if (plan.get(0, y, z) != Cell.BARRIER_WATER_EDGE
                        || plan.get(plan.width - 1, y, z) != Cell.BARRIER_WATER_EDGE) {
                    errors.add("West/east barrier gap at z=" + z + ", y=" + y);
                    break;
                }
            }
        }
        if (plan.rooms.size() != 32) {
            errors.add("Expected 32 rooms, got " + plan.rooms.size());
        }
        Set<Integer> seenRoomIds = new HashSet<>();
        for (JiangnanTownPlanner.RoomSpec room : plan.rooms) {
            if (!seenRoomIds.add(room.roomId())) {
                errors.add("Duplicate roomId " + room.roomId());
            }
            if (!isStandable(plan, room.spawnX(), room.spawnY(), room.spawnZ())) {
                errors.add("Room " + room.roomId() + " spawn is obstructed");
            }
        }

        // 检查中心祠堂 15 格内椅子数 >= 32
        int chairCount = 0;
        boolean hasBell = false;
        for (int x = plan.meetingX - 15; x <= plan.meetingX + 15; x++) {
            for (int y = plan.meetingY - 3; y <= plan.meetingY + 4; y++) {
                for (int z = plan.meetingZ - 15; z <= plan.meetingZ + 15; z++) {
                    Cell c = plan.get(x, y, z);
                    if (c == Cell.TAISHI_CHAIR || c == Cell.DRUM_STOOL) {
                        chairCount++;
                    } else if (c == Cell.BRONZE_BELL) {
                        hasBell = true;
                    }
                }
            }
        }
        if (chairCount < 32) {
            errors.add("Insufficient meeting chairs: " + chairCount);
        }
        if (!hasBell) {
            errors.add("Missing central bronze bell");
        }

        // 3D 步行 BFS 检查中心广场是否可达全部 32 间厢房与核心任务点
        boolean[][][] visited = runWalkableBfs(plan, plan.meetingX, plan.meetingY, plan.meetingZ);
        int reachableRooms = 0;
        for (JiangnanTownPlanner.RoomSpec room : plan.rooms) {
            if (visited[room.spawnX()][room.spawnY()][room.spawnZ()]) {
                reachableRooms++;
            } else {
                errors.add("Room " + room.roomId() + " unreachable from meeting plaza");
            }
        }

        // 暗渠井口地下连通检查
        if (plan.culvertHatches.size() < 8) {
            errors.add("Expected >= 8 culvert hatches, got " + plan.culvertHatches.size());
        } else {
            int[] first = plan.culvertHatches.get(0);
            boolean[][][] under = runWalkableBfs(plan, first[0], JiangnanWaterwaySpec.CULVERT_FLOOR_Y + 1, first[2]);
            for (int[] h : plan.culvertHatches) {
                if (plan.get(h[0], h[1], h[2]) != Cell.CULVERT_HATCH_FLOOR) {
                    errors.add("Culvert hatch overwritten at " + h[0] + "," + h[2]);
                }
                if (!under[h[0]][JiangnanWaterwaySpec.CULVERT_FLOOR_Y + 1][h[2]]) {
                    errors.add("Culvert hatch disconnected at " + h[0] + "," + h[2]);
                }
            }
        }

        // 乌篷船航线水面净空检查
        for (List<JiangnanWaterwaySpec.RoutePoint> route : JiangnanWaterwaySpec.buildClosedBoatRoutes()) {
            for (JiangnanWaterwaySpec.RoutePoint pt : route) {
                int rx = (int) Math.round(pt.x());
                int rz = (int) Math.round(pt.z());
                if (plan.get(rx, JiangnanWaterwaySpec.WATER_Y, rz) != Cell.WATER) {
                    errors.add("Boat route leaves canal at " + rx + "," + rz);
                    break;
                }
                for (int cy = JiangnanWaterwaySpec.WATER_Y + 1; cy <= JiangnanWaterwaySpec.WATER_Y + 3; cy++) {
                    if (isSolid(plan.get(rx, cy, rz))) {
                        errors.add("Boat clearance blocked at " + rx + "," + cy + "," + rz);
                        break;
                    }
                }
            }
        }

        return new ValidationReport(errors.isEmpty(), errors, chairCount, reachableRooms);
    }

    private static boolean[][][] runWalkableBfs(TownPlan plan, int startX, int startY, int startZ) {
        boolean[][][] visited = new boolean[plan.width][plan.height][plan.depth];
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        if (isPassable(plan.get(startX, startY, startZ))) {
            visited[startX][startY][startZ] = true;
            queue.add(new int[]{startX, startY, startZ});
        }
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty()) {
            int[] cur = queue.poll();
            int x = cur[0], y = cur[1], z = cur[2];
            for (int[] d : dirs) {
                int nx = x + d[0], nz = z + d[1];
                if (nx < 0 || nz < 0 || nx >= plan.width || nz >= plan.depth) continue;
                for (int dy = -1; dy <= 1; dy++) {
                    int ny = y + dy;
                    if (ny < 1 || ny >= plan.height - 2) continue;
                    if (visited[nx][ny][nz]) continue;
                    if (isStandable(plan, nx, ny, nz)) {
                        visited[nx][ny][nz] = true;
                        queue.add(new int[]{nx, ny, nz});
                    }
                }
            }
        }
        return visited;
    }

    private static boolean isStandable(TownPlan plan, int x, int y, int z) {
        if (!isPassable(plan.get(x, y, z)) || !isPassable(plan.get(x, y + 1, z))) {
            return false;
        }
        Cell below = plan.get(x, y - 1, z);
        return isSolid(below) || below == Cell.LADDER_N || below == Cell.LADDER_S;
    }

    private static boolean isPassable(Cell c) {
        return c == Cell.AIR
                || c == Cell.ROOM_DOOR_LOWER
                || c == Cell.ROOM_DOOR_UPPER
                || c == Cell.LATTICE_DOOR_NS
                || c == Cell.LATTICE_DOOR_EW
                || c == Cell.CULVERT_HATCH_FLOOR
                || c == Cell.LADDER_N
                || c == Cell.LADDER_S
                || c == Cell.BRONZE_BELL
                || c == Cell.TAISHI_CHAIR
                || c == Cell.DRUM_STOOL
                || c == Cell.MINIGAME_QUEST
                || c == Cell.STONE_LANTERN
                || c == Cell.PALACE_LANTERN
                || c == Cell.TEA_STOVE
                || c == Cell.DYE_RACK
                || c == Cell.CALLIGRAPHY_DESK
                || c == Cell.WELL_WINCH
                || c == Cell.OPERA_GONG
                || c == Cell.FOOD_PLATTER
                || c == Cell.DRINK_PLATTER
                || c == Cell.BRUSH_PLATTER
                || c == Cell.SHEARS_PLATTER
                || c == Cell.EXERCISE_MAT
                || c == Cell.DUST_SCENE
                || c == Cell.TRANSPORT_START
                || c == Cell.TRANSPORT_END
                || c == Cell.BUSH_SCENE
                || c == Cell.CROP_SCENE;
    }

    private static boolean isSolid(Cell c) {
        return c == Cell.STONE_GROUND
                || c == Cell.BARRIER_WATER_EDGE
                || c == Cell.COBBLE_STREET
                || c == Cell.FLAGSTONE_PATH
                || c == Cell.PLANK_FLOOR
                || c == Cell.BRICK_WALL
                || c == Cell.WHITE_WALL
                || c == Cell.DARK_TIMBER
                || c == Cell.DARK_ROOF
                || c == Cell.SPRINKLER;
    }
}
