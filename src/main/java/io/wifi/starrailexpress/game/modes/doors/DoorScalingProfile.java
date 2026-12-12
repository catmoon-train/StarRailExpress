package io.wifi.starrailexpress.game.modes.doors;

/**
 * Door 模式多人规模动态平衡配置：
 * 针对 12 人标准、24 人大型、32 人巨型对局自适应调整阵营配比、房间宽度/深度、
 * 躲藏容量、搜刮次数、虚空落后阈值、实体化错峰与灵核保护时间。
 */
public record DoorScalingProfile(
        Tier tier,
        int playerCount,
        int recommendedKillers,
        int recommendedVigilantes,
        int roomHalfWidthBonus,
        int roomDepthBonus,
        int pathHalfWidth,
        int wardrobesMin,
        int wardrobesMax,
        int wardrobeCapacity,
        int bedsPerRoom,
        int drawersMin,
        int drawersMax,
        int drawerMaxSearches,
        int wardrobeStashMaxSearches,
        int taskSpots,
        int platterRefillCharges,
        int preBuildAhead,
        int cullBehind,
        int voidLagThreshold,
        int voidGraceTicks,
        float voidDamage,
        int streamBlocksPerTick,
        int librarySwitches,
        int electricalSwitches,
        int elevatorPadRadius,
        int crucifixGlobalStock,
        int revolverGlobalStock,
        int coreBreakGraceTicks,
        int sameZoneManifestStaggerTicks,
        int killerDoorOpenGold,
        int maxSnareTraps,
        int extraRoundMinutes,
        boolean rallyCheckpointsEnabled,
        float rallyRatio
) {
    public enum Tier {
        SMALL,
        STANDARD_12,
        LARGE_24,
        MEGA_32
    }

    public static DoorScalingProfile forPlayerCount(int rawPlayerCount) {
        int count = Math.max(2, rawPlayerCount);
        int killers = recommendKillerCount(count);
        int vigilantes = recommendVigilanteCount(count, killers);

        if (count <= 8) {
            return new DoorScalingProfile(
                    Tier.SMALL, count, killers, vigilantes,
                    0, 0, 1,
                    2, 2, 1, 1,
                    2, 4, 1, 1,
                    3, 1,
                    6, 5, 4, 20, 6.0f, 1800,
                    4, 3, 1,
                    2, 2,
                    30, 0, 12, 6, 0,
                    false, 0.35f
            );
        }
        if (count <= 17) {
            return new DoorScalingProfile(
                    Tier.STANDARD_12, count, killers, vigilantes,
                    1, 1, 1,
                    3, 4, 1, 1,
                    3, 5, 2, 1,
                    4, 2,
                    7, 6, 5, 30, 5.0f, 2200,
                    5, 4, 2,
                    3, 3,
                    50, 100, 11, 8, 0,
                    true, 0.40f
            );
        }
        if (count <= 26) {
            return new DoorScalingProfile(
                    Tier.LARGE_24, count, killers, vigilantes,
                    2, 3, 2,
                    5, 6, 2, 2,
                    5, 6, 3, 2,
                    5, 5,
                    8, 8, 6, 40, 5.0f, 3000,
                    6, 5, 2,
                    5, 5,
                    70, 140, 9, 10, 3,
                    true, 0.40f
            );
        }
        return new DoorScalingProfile(
                Tier.MEGA_32, count, killers, vigilantes,
                3, 5, 2,
                6, 8, 2, 3,
                6, 8, 4, 2,
                7, 7,
                9, 9, 7, 45, 4.5f, 3800,
                8, 6, 2,
                7, 6,
                80, 160, 7, 12, 5,
                true, 0.38f
        );
    }

    private static int recommendKillerCount(int count) {
        int raw;
        if (count <= 5) raw = 1;
        else if (count <= 15) raw = 2;   // 12人 -> 2名杀手
        else if (count <= 20) raw = 3;
        else if (count <= 26) raw = 4;   // 24人 -> 4名杀手
        else if (count <= 30) raw = 5;
        else raw = 6;                    // 32人 -> 6名杀手
        return Math.max(1, Math.min(8, Math.min(raw, count - 1)));
    }

    private static int recommendVigilanteCount(int count, int killers) {
        int maxAllowed = Math.max(1, count - killers);
        int raw;
        if (count <= 7) raw = 1;
        else if (count <= 15) raw = 2;   // 12人 -> 2名警长
        else if (count <= 20) raw = 3;
        else if (count <= 26) raw = 4;   // 24人 -> 4名警长
        else raw = 5;                    // 32人 -> 5名警长
        return Math.min(maxAllowed, raw);
    }

    /**
     * 按杀手人数与玩家档位计算每位杀手拥有的灵核数：
     * - 12p (2杀手): 3核/人 -> 共6核
     * - 24p (4杀手): 4核/人 -> 共16核
     * - 32p (6杀手): 4核/人 -> 共24核（少人强推时补到5核/人）
     */
    public int computeCoresPerKiller(int actualKillers) {
        if (actualKillers <= 1) {
            return playerCount >= 8 ? 4 : 3;
        }
        return switch (tier) {
            case SMALL, STANDARD_12 -> 3;
            case LARGE_24 -> 4;
            case MEGA_32 -> actualKillers <= 4 ? 5 : 4;
        };
    }

    public static boolean isRallyCheckpointDoor(int nextRoomNum) {
        return nextRoomNum == 15 || nextRoomNum == 35 || nextRoomNum == 65 || nextRoomNum == 85;
    }

    public int requiredRallySurvivors(int livingSurvivors) {
        if (!rallyCheckpointsEnabled || livingSurvivors < 4) {
            return 1;
        }
        return Math.max(2, Math.min(livingSurvivors, (int) Math.ceil(livingSurvivors * rallyRatio)));
    }

    public int requiredElevatorSurvivors(int livingSurvivors) {
        if (livingSurvivors <= 2) {
            return 1;
        }
        return Math.max(1, Math.min(livingSurvivors, (int) Math.ceil(livingSurvivors * 0.50)));
    }

    public int estimatedRoomHidingSlots() {
        return wardrobesMax * wardrobeCapacity + bedsPerRoom;
    }
}
