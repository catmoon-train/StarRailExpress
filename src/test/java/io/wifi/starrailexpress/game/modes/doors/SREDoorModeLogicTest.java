package io.wifi.starrailexpress.game.modes.doors;

import io.wifi.starrailexpress.game.modes.doors.killer.DoorKillerType;
import io.wifi.starrailexpress.game.modes.doors.map.DoorRoomPlanner;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SREDoorModeLogicTest {

    @Test
    void sanitySpeedCurveReachesExactHalfAtZeroMood() {
        assertEquals(1.0f, DoorSanityHandler.computeSanitySpeedMultiplier(1.0f), 1e-5f);
        assertEquals(1.0f, DoorSanityHandler.computeSanitySpeedMultiplier(0.70f), 1e-5f);
        assertEquals(0.75f, DoorSanityHandler.computeSanitySpeedMultiplier(0.35f), 1e-5f);
        assertEquals(0.50f, DoorSanityHandler.computeSanitySpeedMultiplier(0.0f), 1e-5f);
        assertEquals(0.50f, DoorSanityHandler.computeSanitySpeedMultiplier(-0.2f), 1e-5f);
        assertEquals(1.0f, DoorSanityHandler.computeSanitySpeedMultiplier(Float.NaN), 1e-5f);
    }

    @Test
    void scalingProfilesBalance12And24And32Players() {
        DoorScalingProfile p6 = DoorScalingProfile.forPlayerCount(6);
        DoorScalingProfile p12 = DoorScalingProfile.forPlayerCount(12);
        DoorScalingProfile p24 = DoorScalingProfile.forPlayerCount(24);
        DoorScalingProfile p32 = DoorScalingProfile.forPlayerCount(32);

        assertEquals(DoorScalingProfile.Tier.SMALL, p6.tier());
        assertEquals(DoorScalingProfile.Tier.STANDARD_12, p12.tier());
        assertEquals(DoorScalingProfile.Tier.LARGE_24, p24.tier());
        assertEquals(DoorScalingProfile.Tier.MEGA_32, p32.tier());

        // 阵营与总灵核验证：12p(2/2/6核)、24p(4/4/16核)、32p(6/5/24核)
        assertEquals(2, p12.recommendedKillers());
        assertEquals(2, p12.recommendedVigilantes());
        assertEquals(6, p12.recommendedKillers() * p12.computeCoresPerKiller(p12.recommendedKillers()));

        assertEquals(4, p24.recommendedKillers());
        assertEquals(4, p24.recommendedVigilantes());
        assertEquals(16, p24.recommendedKillers() * p24.computeCoresPerKiller(p24.recommendedKillers()));

        assertEquals(6, p32.recommendedKillers());
        assertEquals(5, p32.recommendedVigilantes());
        assertEquals(24, p32.recommendedKillers() * p32.computeCoresPerKiller(p32.recommendedKillers()));

        // 单房 + 相邻房躲藏位（衣柜*容量 + 床底）足以支撑 12/24/32 人散开躲避 Rush
        int survivors12 = 12 - p12.recommendedKillers();
        int survivors24 = 24 - p24.recommendedKillers();
        int survivors32 = 32 - p32.recommendedKillers();
        assertTrue(p12.estimatedRoomHidingSlots() * 2 >= survivors12);
        assertTrue(p24.estimatedRoomHidingSlots() * 2 >= survivors24);
        assertTrue(p32.estimatedRoomHidingSlots() * 2 >= survivors32);

        // Void 阈值与集结/电梯半数逻辑
        assertEquals(5, p12.voidLagThreshold());
        assertEquals(6, p24.voidLagThreshold());
        assertEquals(7, p32.voidLagThreshold());
        assertTrue(DoorScalingProfile.isRallyCheckpointDoor(15));
        assertTrue(DoorScalingProfile.isRallyCheckpointDoor(65));
        assertEquals(13, p32.requiredElevatorSurvivors(26));
        assertTrue(p32.requiredRallySurvivors(26) >= 10);
    }

    @Test
    void scaled100DoorsKeepAllMilestonesAndZeroOverlapAcrossAllTiers() {
        int[] playerSamples = {6, 12, 24, 32};
        for (int count : playerSamples) {
            DoorScalingProfile profile = DoorScalingProfile.forPlayerCount(count);
            for (long seed = 1L; seed <= 12L; seed++) {
                List<DoorRoomPlanner.PlannedRoom> rooms = DoorRoomPlanner.planSequence(seed * 7919L + count, profile);
                assertEquals(101, rooms.size(), "0~100 共应包含 101 个房间 (count=" + count + ")");

                assertEquals(DoorRoomPlanner.RoomType.RECEPTION_LOBBY, rooms.get(0).type());
                assertEquals(DoorRoomPlanner.RoomType.INFIRMARY_OUTPOST, rooms.get(25).type());
                assertEquals(DoorRoomPlanner.RoomType.GRAND_LIBRARY, rooms.get(50).type());
                assertEquals(DoorRoomPlanner.RoomType.JEFF_SHOP, rooms.get(52).type());
                assertEquals(DoorRoomPlanner.RoomType.GUIDING_CHAPEL, rooms.get(75).type());
                for (int g = 90; g <= 99; g++) {
                    assertEquals(DoorRoomPlanner.RoomType.GREENHOUSE_DARK, rooms.get(g).type());
                    assertTrue(rooms.get(g).initialDark());
                }
                assertEquals(DoorRoomPlanner.RoomType.ELECTRICAL_ELEVATOR, rooms.get(100).type());

                for (int i = 0; i < rooms.size(); i++) {
                    for (int j = i + 1; j < rooms.size(); j++) {
                        assertFalse(rooms.get(i).overlaps(rooms.get(j)),
                                "房间 " + i + " 与 " + j + " 不应发生包围盒重叠 (count=" + count + ", seed=" + seed + ")");
                    }
                }
            }
        }
    }

    @Test
    void independentWinNeutralsAreFilteredOut() {
        assertFalse(SREDoorGameMode.isAllowedDoorNeutralFlags(true, false, false, false, false, true));
        assertFalse(SREDoorGameMode.isAllowedDoorNeutralFlags(false, true, false, false, false, true));
        assertFalse(SREDoorGameMode.isAllowedDoorNeutralFlags(false, false, true, false, false, true));
        assertFalse(SREDoorGameMode.isAllowedDoorNeutralFlags(false, false, false, true, false, true));
        assertFalse(SREDoorGameMode.isAllowedDoorNeutralFlags(false, false, false, false, true, true));
        assertTrue(SREDoorGameMode.isAllowedDoorNeutralFlags(false, false, false, false, false, true));
    }

    @Test
    void eightSpecialKillersDefined() {
        assertEquals(8, DoorKillerType.values().length);
    }
}
