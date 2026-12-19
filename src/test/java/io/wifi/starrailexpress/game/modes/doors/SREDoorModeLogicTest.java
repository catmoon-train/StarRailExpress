package io.wifi.starrailexpress.game.modes.doors;

import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.game.modes.doors.container.DoorClosetManager;
import io.wifi.starrailexpress.game.modes.doors.killer.DoorKillerType;
import io.wifi.starrailexpress.game.modes.doors.map.DoorMapConfig;
import io.wifi.starrailexpress.game.modes.doors.map.DoorRoomPlanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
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
    void eightSpecialKillersDefinedAndModelsPresent() throws Exception {
        assertEquals(8, DoorKillerType.values().length);
        for (DoorKillerType type : DoorKillerType.values()) {
            assertTrue(type.manifestDurationTicks >= 120);
            assertTrue(type.eventCost > 0);
        }

        java.nio.file.Path modelDir = java.nio.file.Paths.get(
                "src/main/resources/assets/starrailexpress/models/item");
        String[] threeDModels = {
                "door_crucifix.json",
                "door_flashlight.json",
                "door_flashlight_on.json",
                "door_exorcist_revolver.json",
                "door_sanity_pill.json",
                "door_vitamins.json"
        };
        for (String name : threeDModels) {
            java.nio.file.Path p = modelDir.resolve(name);
            assertTrue(java.nio.file.Files.exists(p), "3D 模型应存在: " + name);
            String content = java.nio.file.Files.readString(p);
            assertTrue(content.contains("\"elements\""), "模型应包含立体体素 elements: " + name);
        }
        String offFlashlight = java.nio.file.Files.readString(modelDir.resolve("door_flashlight.json"));
        assertTrue(offFlashlight.contains("starrailexpress:lit"), "手电筒模型应包含 lit 动态开关 override");
    }

    @Test
    void allDoorLocalizationKeysPresentAcrossLangPacks() throws Exception {
        java.nio.file.Path assets = java.nio.file.Paths.get(
                "src/main/resources/assets");
        String[] locales = {"zh_cn", "zh_tw", "en_us"};
        String[] killers = {"door_rush", "door_seek", "door_figure", "door_screech", "door_eyes", "door_dupe", "door_halt", "door_hide"};
        String[] items = {
                "door_crucifix", "door_exorcist_revolver", "door_sanity_pill", "door_vitamins",
                "door_bandage", "door_flashlight", "door_skeleton_key", "door_room_key",
                "door_director_blackout", "door_director_lock", "door_director_event", "door_director_manifest"
        };
        String[] deathReasons = {
                "door_rush", "door_seek", "door_figure", "door_screech", "door_eyes", "door_dupe",
                "door_halt", "door_hide", "door_snare", "door_void", "door_crucifix", "door_exorcism"
        };

        for (String loc : locales) {
            String roleNames = java.nio.file.Files.readString(assets.resolve("role_name_goals/lang/" + loc + ".json"));
            String roleIntros = java.nio.file.Files.readString(assets.resolve("role_modifier_intro/lang/" + loc + ".json"));
            String skillIntros = java.nio.file.Files.readString(assets.resolve("skill_intro/lang/" + loc + ".json"));
            String itemIntros = java.nio.file.Files.readString(assets.resolve("item_intro/lang/" + loc + ".json"));
            String mainLang = java.nio.file.Files.readString(assets.resolve("starrailexpress/lang/" + loc + ".json"));

            for (String k : killers) {
                assertTrue(roleNames.contains("\"announcement.star.role." + k + "\""), loc + " 缺少职业名: " + k);
                assertTrue(roleNames.contains("\"announcement.star.goals." + k + "\""), loc + " 缺少目标: " + k);
                assertTrue(roleNames.contains("\"announcement.star.win." + k + "\""), loc + " 缺少胜利: " + k);
                assertTrue(roleIntros.contains("\"info.screen.roleid." + k + "\""), loc + " 缺少详细介绍: " + k);
                assertTrue(roleIntros.contains("\"info.screen.roleid." + k + ".simple\""), loc + " 缺少简短介绍: " + k);
                assertTrue(skillIntros.contains("\"skill.intro.role." + k + "\""), loc + " 缺少技能说明: " + k);
            }
            for (String it : items) {
                assertTrue(mainLang.contains("\"item.starrailexpress." + it + "\""), loc + " 缺少物品名: " + it);
                assertTrue(itemIntros.contains("\"item.starrailexpress." + it + ".desc\""), loc + " 缺少物品介绍: " + it);
            }
            for (String dr : deathReasons) {
                assertTrue(mainLang.contains("\"death_reason.starrailexpress." + dr + "\""), loc + " 缺少死因: " + dr);
            }
            assertTrue(roleNames.contains("\"announcement.star.win.door_mode\""), loc + " 缺少模式胜利标语");
            assertTrue(mainLang.contains("\"hud.sre.tip.gamemode.door_mode\""), loc + " 缺少模式名");
            assertTrue(mainLang.contains("\"map.sre.door_hotel.name\""), loc + " 缺少门模式地图名");
            assertTrue(mainLang.contains("\"map.sre.door_hotel.desc\""), loc + " 缺少门模式地图描述");
        }
    }

    @Test
    void doorRoomSpawnAnchorAlwaysPointsAtHotelSpawn() {
        // 所有房间 / 复活出生点都按酒店入口登记：X/Z 取方块中心，Y 保持踩地高度
        Vec3 anchor = DoorMapConfig.doorSpawnAnchorVec(new BlockPos(-9540, 97, 12));
        assertEquals(-9539.5, anchor.x, 1e-6);
        assertEquals(97.0, anchor.y, 1e-6);
        assertEquals(12.5, anchor.z, 1e-6);

        // 接待大厅未落成时退回程序化原点的兜底站位，与 SREDoorGameMode 开局兜底一致
        assertEquals(SREDoorGameMode.PROCEDURAL_ORIGIN.offset(0, 1, 3), DoorMapConfig.defaultSpawnPos());
        assertEquals(DoorMapConfig.doorSpawnAnchorVec(DoorMapConfig.defaultSpawnPos()),
                DoorMapConfig.doorSpawnAnchorVec(null));
    }

    @Test
    void doorMapConfigShouldIsolateLegacyMapEffects() {
        assertTrue(DoorMapConfig.isBuiltInId("door_hotel"));
        assertTrue(DoorMapConfig.isBuiltInId("door_hotel.json"));
        assertFalse(DoorMapConfig.isBuiltInId("areas1"));

        AreasSettings s = DoorMapConfig.createDefaultSettings();
        assertTrue(s.canJump);
        assertTrue(s.noReset);
        assertFalse(s.mustCopy);
        assertTrue(s.mobEffects.isEmpty());
        assertTrue(s.initialItems.isEmpty());
        assertTrue(s.bannedBlock.isEmpty());
        assertFalse(s.snowEnabled);
        assertFalse(s.sandEnabled);
        assertFalse(s.haveOutsideSound);
        assertEquals(AreasSettings.BackgroundAmbienceSound.none, s.sceneInsideSound);
        assertEquals(AreasSettings.BackgroundAmbienceSound.none, s.sceneOutsideSound);
        assertEquals(0, s.deadInDarknessTime);
        assertEquals(0.0, s.gravityModifier, 1e-6);
        assertFalse(s.minigameQuestEnabled);
        assertFalse(s.meetingEnabled);
        assertFalse(s.planeCrashEventEnabled);
        assertTrue(s.fogEnabled);
        assertTrue(s.disabledTasks.contains("OUTSIDE"));
    }

    @Test
    void wardrobeInsidePositionShouldNeverOverlapDoorOrWall() {
        BlockPos base = new BlockPos(10, 97, 20);
        double playerHalf = 0.30;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            Vec3 p = DoorClosetManager.computeWardrobeInsidePos(base, dir);
            double minPx = p.x - playerHalf;
            double maxPx = p.x + playerHalf;
            double minPz = p.z - playerHalf;
            double maxPz = p.z + playerHalf;

            // 1. 不超出方块背墙或侧墙（留在 [0,1]x[0,1] 方块内腔）
            assertTrue(minPx >= base.getX() + 0.01 && maxPx <= base.getX() + 0.99,
                    "X 轴应完全位于衣柜内腔: " + dir + " -> " + p);
            assertTrue(minPz >= base.getZ() + 0.01 && maxPz <= base.getZ() + 0.99,
                    "Z 轴应完全位于衣柜内腔: " + dir + " -> " + p);

            // 2. 不与走廊侧 3/16 (0.1875) 关门门板重叠
            if (dir == Direction.EAST) {
                assertTrue(maxPx <= base.getX() + 1.0 - 0.1875 - 0.01);
            } else if (dir == Direction.WEST) {
                assertTrue(minPx >= base.getX() + 0.1875 + 0.01);
            } else if (dir == Direction.SOUTH) {
                assertTrue(maxPz <= base.getZ() + 1.0 - 0.1875 - 0.01);
            } else if (dir == Direction.NORTH) {
                assertTrue(minPz >= base.getZ() + 0.1875 + 0.01);
            }
        }
        assertTrue(DoorClosetManager.shouldIgnoreExitClick(100L, 100L));
        assertTrue(DoorClosetManager.shouldIgnoreExitClick(100L, 109L));
        assertFalse(DoorClosetManager.shouldIgnoreExitClick(100L, 110L));
    }

    @Test
    void doorModeShouldSpeedUpMoodTasksByFiftyPercent() {
        assertEquals(107, SREDoorGameMode.scaleMoodTaskDuration(160, SREDoorGameMode.MOOD_TASK_SPEED_MULTIPLIER));
        assertEquals(80, SREDoorGameMode.scaleMoodTaskDuration(120, SREDoorGameMode.MOOD_TASK_SPEED_MULTIPLIER));
        assertEquals(133, SREDoorGameMode.scaleMoodTaskDuration(200, SREDoorGameMode.MOOD_TASK_SPEED_MULTIPLIER));
        assertEquals(7, SREDoorGameMode.scaleMoodTaskDuration(10, SREDoorGameMode.MOOD_TASK_SPEED_MULTIPLIER));
        assertEquals(160, SREDoorGameMode.scaleMoodTaskDuration(160, 1.0f));
    }
}
