package io.wifi.starrailexpress.game.modes;

import net.minecraft.core.BlockPos;

/**
 * 程序化地图落点规范。
 *
 * <p>普通游玩地图（列车、大厅与人工编辑的地图包）都落在 <b>X 轴为正、Z 轴在 0 附近</b> 的区域。
 * 自带地图生成/重建的游戏模式（{@code GameMode#usesProceduralMap()} 为 true 的模式、结算舞台等）
 * 若把方块写进同一块空间，就会凭空覆盖正在使用的游玩地图，因此必须遵守：
 *
 * <ol>
 *   <li><b>X 轴固定在很远的负值</b>：整块地图的 X 包围盒上界必须 {@code <= }{@value #FAR_NEGATIVE_X_LIMIT}；</li>
 *   <li><b>Z 轴不得进入 ±{@value #RESERVED_Z_RADIUS}</b>：Z 包围盒必须整体落在 {@code (5000, +∞)} 或 {@code (-∞, -5000)}；</li>
 *   <li><b>各模式程序化地图互不重叠</b>：每个模式在 {@link #FAR_NEGATIVE_X_LIMIT} 左侧占用互不相交的坐标带，
 *       新增模式必须先在下面的常量区登记自己的落点，并加入 {@code ProceduralMapPlacementTest} 的非重叠断言。</li>
 * </ol>
 *
 * <p>详见 {@code docs/程序化地图落点规范.md}。
 */
public final class ProceduralMapPlacement {
    /** 正常游玩地图 Z 轴占用半径：程序化地图的 Z 包围盒禁止与 {@code [-RESERVED_Z_RADIUS, RESERVED_Z_RADIUS]} 相交。 */
    public static final int RESERVED_Z_RADIUS = 5000;

    /** 程序化地图允许的最大 X 坐标（含）：必须更小（更负）才能与正常游玩区彻底隔离。 */
    public static final int FAR_NEGATIVE_X_LIMIT = -10000;

    /**
     * 轮椅大战程序化迷宫落点（{@code 96×22×96}）：
     * 占 X {@code -24000..-23905}、Y {@code 64..85}、Z {@code 24000..24095}。
     */
    public static final BlockPos WHEELCHAIR_WAR_ORIGIN = new BlockPos(-24000, 64, 24000);

    /**
     * 诡门酒店程序化楼层落点：101 间房沿 Z 轴逐间推进，整栋楼最大占用
     * X {@code origin±28}、Y {@code origin..origin+14}、Z {@code origin..origin+2500}，
     * 即 X {@code -25052..-24996}、Z {@code 24000..26500}。
     */
    public static final BlockPos DOOR_HOTEL_ORIGIN = new BlockPos(-25024, 96, 24000);

    /**
     * 结算舞台默认中心（配置项 {@code settlementStageX/Y/Z} 的默认值）：
     * 占 X {@code -100016..-99984}、Y {@code 0..14}、Z {@code 23985..24015}。
     */
    public static final BlockPos SETTLEMENT_STAGE_CENTER = new BlockPos(-100000, 0, 24000);

    /**
     * 新宿决战场落点（{@code 205×32×205}，含中心直径 170 格的开放区及外围楼群）：
     * 占 X {@code -25998..-25794}、Z {@code 24002..24206}；Y 由世界最大建筑高度推出（默认 288..319）。
     */
    public static final BlockPos SHINJUKU_ARENA_ORIGIN = new BlockPos(-25998, 288, 24002);

    /**
     * 新宿决战场备用落点（与主落点同 X 带、Z 换到负侧）：占 Z {@code -24078..-23874}。
     * 主落点被世界边界或既有建筑挡住时才使用。
     */
    public static final BlockPos SHINJUKU_ARENA_SOUTH_ORIGIN = new BlockPos(-25998, 288, -24078);

    /** 随机列车：最多 68 × 128 格，X -28000..-27989，Y 192..208，Z 16000..24703。 */
    public static final BlockPos RANDOM_TRAIN_ORIGIN = new BlockPos(-28000, 192, 16000);

    private ProceduralMapPlacement() {
    }

    /** X 包围盒是否整体落在「很远的负 X」区域。 */
    public static boolean isFarNegativeX(int minX, int maxX) {
        return maxX < 0 && maxX <= FAR_NEGATIVE_X_LIMIT;
    }

    /** Z 包围盒是否完全避开正常游玩地图所在的 {@code ±RESERVED_Z_RADIUS}。 */
    public static boolean outsideReservedZ(int minZ, int maxZ) {
        return maxZ < -RESERVED_Z_RADIUS || minZ > RESERVED_Z_RADIUS;
    }

    /** 区域（X/Z 包围盒）是否满足落点规范（不校验互不重叠）。 */
    public static boolean isValidRegion(int minX, int maxX, int minZ, int maxZ) {
        return isFarNegativeX(minX, maxX) && outsideReservedZ(minZ, maxZ);
    }

    /** 以 {@code origin} 为最小角、边长 {@code sizeX × sizeZ} 的区域是否满足落点规范。 */
    public static boolean isValidBox(BlockPos origin, int sizeX, int sizeZ) {
        int minX = origin.getX();
        int maxX = origin.getX() + Math.max(1, sizeX) - 1;
        int minZ = origin.getZ();
        int maxZ = origin.getZ() + Math.max(1, sizeZ) - 1;
        return isValidRegion(minX, maxX, minZ, maxZ);
    }

    /** 两个 X/Z 包围盒是否相交（闭区间）。 */
    public static boolean regionsOverlap(int minX1, int maxX1, int minZ1, int maxZ1,
                                         int minX2, int maxX2, int minZ2, int maxZ2) {
        return minX1 <= maxX2 && maxX1 >= minX2 && minZ1 <= maxZ2 && maxZ1 >= minZ2;
    }

    /** 两个以最小角 + 尺寸表示的区域是否相交（闭区间）。 */
    public static boolean boxesOverlap(BlockPos origin1, int sizeX1, int sizeZ1,
                                       BlockPos origin2, int sizeX2, int sizeZ2) {
        return regionsOverlap(
                origin1.getX(), origin1.getX() + Math.max(1, sizeX1) - 1,
                origin1.getZ(), origin1.getZ() + Math.max(1, sizeZ1) - 1,
                origin2.getX(), origin2.getX() + Math.max(1, sizeX2) - 1,
                origin2.getZ(), origin2.getZ() + Math.max(1, sizeZ2) - 1);
    }

    /**
     * 构建程序化地图前的硬性体检：违反落点规范直接抛错，宁可中止开局也不允许覆盖正常游玩地图。
     *
     * @param origin 最小角坐标
     * @param sizeX  地图 X 尺寸
     * @param sizeZ  地图 Z 尺寸
     * @param what   用于报错的调用方名称
     */
    public static void requireValidBox(BlockPos origin, int sizeX, int sizeZ, String what) {
        if (!isValidBox(origin, sizeX, sizeZ)) {
            throw new IllegalStateException("程序化地图落点违反规范（" + what + "）：origin=" + origin
                    + " size=" + sizeX + "×" + sizeZ
                    + "，要求 X 上界≤" + FAR_NEGATIVE_X_LIMIT
                    + " 且 Z 完全避开 ±" + RESERVED_Z_RADIUS
                    + "，详见 docs/程序化地图落点规范.md");
        }
    }
}
