package io.wifi.starrailexpress.game.modes.doors.map;

import io.wifi.starrailexpress.game.modes.doors.DoorScalingProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 100 关程序化酒店序列规划器（纯逻辑，可独立做单元测试）：
 * - 0 关接待厅、25 关医疗前哨、50 关大图书馆、52 关 Jeff 商店、75 关圣光礼拜堂、90~99 关温室黑暗区、100 关配电室逃生电梯
 * - 沿 +Z 主轴严格递增推进，L 型转角限制在安全横向槽位内，确保 101 个房间包围盒零重叠自交
 */
public final class DoorRoomPlanner {
    public static final int TOTAL_DOORS = 100;

    public enum RoomType {
        RECEPTION_LOBBY,
        INFIRMARY_OUTPOST,
        STANDARD_HALL,
        HOTEL_SUITE,
        L_CORNER_LEFT,
        L_CORNER_RIGHT,
        COURTYARD_HALL,
        DARK_CORRIDOR,
        LOCKED_CHAMBER,
        GRAND_LIBRARY,
        JEFF_SHOP,
        GUIDING_CHAPEL,
        GREENHOUSE_DARK,
        ELECTRICAL_ELEVATOR
    }

    public record PlannedRoom(
            int roomNumber,
            RoomType type,
            int centerX,
            int minX,
            int maxX,
            int minY,
            int maxY,
            int minZ,
            int maxZ,
            int entryLocalX,
            int exitLocalX,
            boolean initialDark,
            boolean initialLocked
    ) {
        public boolean overlaps(PlannedRoom other) {
            return this.minX <= other.maxX && this.maxX >= other.minX
                    && this.minY <= other.maxY && this.maxY >= other.minY
                    && this.minZ <= other.maxZ && this.maxZ >= other.minZ;
        }
    }

    private DoorRoomPlanner() {
    }

    public static List<PlannedRoom> planSequence(long seed) {
        return planSequence(seed, DoorScalingProfile.forPlayerCount(12));
    }

    public static List<PlannedRoom> planSequence(long seed, DoorScalingProfile profile) {
        DoorScalingProfile safeProfile = profile != null ? profile : DoorScalingProfile.forPlayerCount(12);
        Random rng = new Random(seed);
        List<PlannedRoom> rooms = new ArrayList<>(TOTAL_DOORS + 1);
        int cursorX = 0;
        int cursorZ = 0;

        for (int num = 0; num <= TOTAL_DOORS; num++) {
            RoomType type = pickRoomType(num, cursorX, rng);
            int halfW;
            int depth;
            int height = 6;
            int nextXOffset = 0;

            switch (type) {
                case RECEPTION_LOBBY -> {
                    halfW = 7;
                    depth = 14;
                }
                case INFIRMARY_OUTPOST, GUIDING_CHAPEL -> {
                    halfW = 7;
                    depth = 15;
                    height = 7;
                }
                case GRAND_LIBRARY -> {
                    halfW = 9;
                    depth = 18;
                    height = 9;
                }
                case JEFF_SHOP -> {
                    halfW = 6;
                    depth = 14;
                }
                case ELECTRICAL_ELEVATOR -> {
                    halfW = 8;
                    depth = 16;
                    height = 7;
                }
                case COURTYARD_HALL -> {
                    halfW = 7;
                    depth = 14;
                    height = 8;
                }
                case L_CORNER_LEFT -> {
                    halfW = 7;
                    depth = 12;
                    nextXOffset = -4;
                }
                case L_CORNER_RIGHT -> {
                    halfW = 7;
                    depth = 12;
                    nextXOffset = 4;
                }
                case HOTEL_SUITE -> {
                    halfW = 6;
                    depth = 12;
                }
                case GREENHOUSE_DARK -> {
                    halfW = 6;
                    depth = 11;
                    height = 7;
                }
                default -> {
                    halfW = 5;
                    depth = 11;
                }
            }

            // 如果下一关是特殊里程碑，提前拉直，保证大型里程碑空间充裕且门框对齐
            if (num == 24 || num == 49 || num == 51 || num == 74 || num == 89 || num == 99) {
                if (type == RoomType.L_CORNER_LEFT || type == RoomType.L_CORNER_RIGHT) {
                    type = RoomType.STANDARD_HALL;
                    halfW = 5;
                    depth = 11;
                    nextXOffset = 0;
                }
            }

            halfW += safeProfile.roomHalfWidthBonus();
            depth += safeProfile.roomDepthBonus();

            int entryX = cursorX;
            int exitX = Math.max(-16, Math.min(16, cursorX + nextXOffset));
            int minX = Math.min(entryX, exitX) - halfW;
            int maxX = Math.max(entryX, exitX) + halfW;
            int minZ = cursorZ;
            int maxZ = cursorZ + depth - 1;

            boolean dark = type == RoomType.DARK_CORRIDOR
                    || type == RoomType.GREENHOUSE_DARK
                    || (num > 10 && type == RoomType.HOTEL_SUITE && rng.nextFloat() < 0.14f);
            boolean locked = type == RoomType.LOCKED_CHAMBER
                    || type == RoomType.GRAND_LIBRARY
                    || type == RoomType.ELECTRICAL_ELEVATOR;

            rooms.add(new PlannedRoom(
                    num,
                    type,
                    (minX + maxX) / 2,
                    minX,
                    maxX,
                    0,
                    height,
                    minZ,
                    maxZ,
                    entryX,
                    exitX,
                    dark,
                    locked
            ));

            cursorX = exitX;
            cursorZ = maxZ + 1;
        }

        return rooms;
    }

    private static RoomType pickRoomType(int num, int cursorX, Random rng) {
        if (num == 0) return RoomType.RECEPTION_LOBBY;
        if (num == 25) return RoomType.INFIRMARY_OUTPOST;
        if (num == 50) return RoomType.GRAND_LIBRARY;
        if (num == 52) return RoomType.JEFF_SHOP;
        if (num == 75) return RoomType.GUIDING_CHAPEL;
        if (num >= 90 && num <= 99) return RoomType.GREENHOUSE_DARK;
        if (num == 100) return RoomType.ELECTRICAL_ELEVATOR;
        if (num <= 2) return RoomType.STANDARD_HALL;

        int roll = rng.nextInt(100);
        if (roll < 28) return RoomType.STANDARD_HALL;
        if (roll < 48) return RoomType.HOTEL_SUITE;
        if (roll < 64) {
            if (cursorX >= 8) return RoomType.L_CORNER_LEFT;
            if (cursorX <= -8) return RoomType.L_CORNER_RIGHT;
            return rng.nextBoolean() ? RoomType.L_CORNER_LEFT : RoomType.L_CORNER_RIGHT;
        }
        if (roll < 76) return RoomType.COURTYARD_HALL;
        if (roll < 89) return RoomType.DARK_CORRIDOR;
        return RoomType.LOCKED_CHAMBER;
    }
}
