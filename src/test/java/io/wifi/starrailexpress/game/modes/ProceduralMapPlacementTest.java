package io.wifi.starrailexpress.game.modes;

import io.wifi.starrailexpress.game.modes.funny.wheelchair_war.ProceduralMazeGenerator;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 程序化地图落点规范回归测试：
 * X 必须是很远的负值、Z 不许落在 ±5000 内、各模式程序化地图互不重叠。
 */
class ProceduralMapPlacementTest {
    /** 诡门酒店 101 间房的最大占地（与 DoorProceduralBuildTask 的上界一致）。 */
    private static final int HOTEL_HALF_WIDTH = 28;
    private static final int HOTEL_DEPTH = 2500;
    /** 结算舞台 33×31×15 的半宽 / 深度。 */
    private static final int STAGE_HALF_WIDTH = 16;
    private static final int STAGE_DEPTH = 31;

    @Test
    void wheelchairWarMazeLandsInTheReservedFarNegativeBand() {
        BlockPos origin = ProceduralMapPlacement.WHEELCHAIR_WAR_ORIGIN;
        assertTrue(ProceduralMapPlacement.isValidBox(origin,
                        ProceduralMazeGenerator.DEFAULT_SIZE_X, ProceduralMazeGenerator.DEFAULT_SIZE_Z),
                "轮椅大战迷宫必须落在很远的负 X 且 Z 避开 ±5000");
        assertTrue(ProceduralMapPlacement.isValidBox(origin,
                        ProceduralMazeGenerator.generate(new java.util.Random(123456L)).sizeX,
                        ProceduralMazeGenerator.generate(new java.util.Random(123456L)).sizeZ),
                "实际生成的迷宫尺寸同样必须满足落点规范");
    }

    @Test
    void doorHotelAndSettlementStageFollowTheSameRule() {
        BlockPos hotel = ProceduralMapPlacement.DOOR_HOTEL_ORIGIN;
        assertTrue(ProceduralMapPlacement.isValidBox(
                        hotel.offset(-HOTEL_HALF_WIDTH, 0, 0),
                        HOTEL_HALF_WIDTH * 2 + 1,
                        HOTEL_DEPTH),
                "诡门酒店整栋楼必须落在很远的负 X 且 Z 避开 ±5000");

        BlockPos stageCenter = ProceduralMapPlacement.SETTLEMENT_STAGE_CENTER;
        assertTrue(ProceduralMapPlacement.isValidRegion(
                        stageCenter.getX() - STAGE_HALF_WIDTH,
                        stageCenter.getX() + STAGE_HALF_WIDTH,
                        stageCenter.getZ() - STAGE_DEPTH / 2,
                        stageCenter.getZ() + STAGE_DEPTH / 2),
                "结算舞台必须落在很远的负 X 且 Z 避开 ±5000");
    }

    @Test
    void proceduralMapsNeverOverlapEachOther() {
        BlockPos wheelchair = ProceduralMapPlacement.WHEELCHAIR_WAR_ORIGIN;
        BlockPos hotel = ProceduralMapPlacement.DOOR_HOTEL_ORIGIN.offset(-HOTEL_HALF_WIDTH, 0, 0);
        BlockPos stage = ProceduralMapPlacement.SETTLEMENT_STAGE_CENTER.offset(-STAGE_HALF_WIDTH, 0, -STAGE_DEPTH / 2);

        assertFalse(ProceduralMapPlacement.boxesOverlap(
                        wheelchair, ProceduralMazeGenerator.DEFAULT_SIZE_X, ProceduralMazeGenerator.DEFAULT_SIZE_Z,
                        hotel, HOTEL_HALF_WIDTH * 2 + 1, HOTEL_DEPTH),
                "轮椅大战与诡门酒店的程序化地图不允许重叠");
        assertFalse(ProceduralMapPlacement.boxesOverlap(
                        wheelchair, ProceduralMazeGenerator.DEFAULT_SIZE_X, ProceduralMazeGenerator.DEFAULT_SIZE_Z,
                        stage, STAGE_HALF_WIDTH * 2 + 1, STAGE_DEPTH),
                "轮椅大战与结算舞台不允许重叠");
        assertFalse(ProceduralMapPlacement.boxesOverlap(
                        hotel, HOTEL_HALF_WIDTH * 2 + 1, HOTEL_DEPTH,
                        stage, STAGE_HALF_WIDTH * 2 + 1, STAGE_DEPTH),
                "诡门酒店与结算舞台不允许重叠");
    }

    /** 包含外围城市立面的完整占位。 */
    private static final int SHINJUKU_HALF = 102;
    private static final int SHINJUKU_SIZE = SHINJUKU_HALF * 2 + 1;

    @Test
    void shinjukuArenaBandsFollowTheRuleAndNeverOverlapOtherMaps() {
        BlockPos north = ProceduralMapPlacement.SHINJUKU_ARENA_ORIGIN;
        BlockPos south = ProceduralMapPlacement.SHINJUKU_ARENA_SOUTH_ORIGIN;
        assertTrue(ProceduralMapPlacement.isValidBox(north, SHINJUKU_SIZE, SHINJUKU_SIZE),
                "新宿决战场主落点必须落在很远的负 X 且 Z 避开 ±5000");
        assertTrue(ProceduralMapPlacement.isValidBox(south, SHINJUKU_SIZE, SHINJUKU_SIZE),
                "新宿决战场备用落点同样必须满足落点规范");
        assertFalse(ProceduralMapPlacement.boxesOverlap(north, SHINJUKU_SIZE, SHINJUKU_SIZE,
                        south, SHINJUKU_SIZE, SHINJUKU_SIZE),
                "新宿决战场主落点与备用落点不允许重叠");

        BlockPos wheelchair = ProceduralMapPlacement.WHEELCHAIR_WAR_ORIGIN;
        BlockPos hotel = ProceduralMapPlacement.DOOR_HOTEL_ORIGIN.offset(-HOTEL_HALF_WIDTH, 0, 0);
        BlockPos stage = ProceduralMapPlacement.SETTLEMENT_STAGE_CENTER.offset(-STAGE_HALF_WIDTH, 0, -STAGE_DEPTH / 2);
        for (BlockPos band : new BlockPos[]{north, south}) {
            assertFalse(ProceduralMapPlacement.boxesOverlap(band, SHINJUKU_SIZE, SHINJUKU_SIZE, wheelchair,
                    ProceduralMazeGenerator.DEFAULT_SIZE_X, ProceduralMazeGenerator.DEFAULT_SIZE_Z),
                    "新宿决战场与轮椅大战迷宫不允许重叠");
            assertFalse(ProceduralMapPlacement.boxesOverlap(band, SHINJUKU_SIZE, SHINJUKU_SIZE, hotel,
                    HOTEL_HALF_WIDTH * 2 + 1, HOTEL_DEPTH), "新宿决战场与诡门酒店不允许重叠");
            assertFalse(ProceduralMapPlacement.boxesOverlap(band, SHINJUKU_SIZE, SHINJUKU_SIZE, stage,
                    STAGE_HALF_WIDTH * 2 + 1, STAGE_DEPTH), "新宿决战场与结算舞台不允许重叠");
        }
    }

    @Test
    void randomTrainNeverOverlapsOtherMaps() {
        var origin = ProceduralMapPlacement.RANDOM_TRAIN_ORIGIN;
        assertTrue(ProceduralMapPlacement.isValidBox(origin, 12, 68 * 128));
        for (var other : new BlockPos[]{ProceduralMapPlacement.WHEELCHAIR_WAR_ORIGIN,
                ProceduralMapPlacement.DOOR_HOTEL_ORIGIN.offset(-28, 0, 0),
                ProceduralMapPlacement.SETTLEMENT_STAGE_CENTER.offset(-16, 0, -15),
                ProceduralMapPlacement.SHINJUKU_ARENA_ORIGIN, ProceduralMapPlacement.SHINJUKU_ARENA_SOUTH_ORIGIN}) {
            assertFalse(ProceduralMapPlacement.boxesOverlap(origin, 12, 68 * 128, other, 205, 2501));
        }
    }

    @Test
    void normalPlayAreaOriginsAreRejected() {
        // 正 X、Z 在 0 附近就是普通游玩地图所在区域，程序化地图绝不允许落在这里
        assertFalse(ProceduralMapPlacement.isValidBox(new BlockPos(0, 64, 0), 96, 96));
        assertFalse(ProceduralMapPlacement.isValidBox(new BlockPos(1000, 64, -3000), 96, 96),
                "Z 落在 ±5000 内即使 X 为正也不允许");
        assertFalse(ProceduralMapPlacement.isValidRegion(-24000, -23905, -5000, 5000),
                "整块 Z 区间与 ±5000 相交即不允许");
        assertFalse(ProceduralMapPlacement.isFarNegativeX(-5000, -4905),
                "X 不够远（> -10000）不算合规");
        assertThrows(IllegalStateException.class, () -> ProceduralMapPlacement.requireValidBox(
                new BlockPos(0, 64, 0), 96, 96, "测试"));
    }
}
