package org.agmas.noellesroles.game.modes.breach.map;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** 两端都包含的方块区域。类型顺序也是雷达协议顺序。 */
record MapZone(int type, BlockPos min, BlockPos max) {
    static final int BOUNDS = 0, WALL = 1, A = 2, B = 3, ATTACK = 4, DEFENSE = 5, CURTAIN = 6;
    static final List<String> NAMES = List.of("bounds", "wall", "a", "b", "attack", "defense", "curtain");
    static final int LIMIT = 256;
    static final int MAX_GLASS = 1024;

    MapZone {
        BlockPos p = min, q = max;
        min = new BlockPos(Math.min(p.getX(), q.getX()), Math.min(p.getY(), q.getY()), Math.min(p.getZ(), q.getZ()));
        max = new BlockPos(Math.max(p.getX(), q.getX()), Math.max(p.getY(), q.getY()), Math.max(p.getZ(), q.getZ()));
    }

    boolean contains(Vec3 p) {
        return p.x >= min.getX() && p.x < max.getX() + 1.0 && p.y >= min.getY() && p.y < max.getY() + 1.0
                && p.z >= min.getZ() && p.z < max.getZ() + 1.0;
    }

    boolean covers(BlockPos p) {
        return p.getX() >= min.getX() && p.getX() <= max.getX() && p.getY() >= min.getY() && p.getY() <= max.getY()
                && p.getZ() >= min.getZ() && p.getZ() <= max.getZ();
    }

    private boolean overlaps(MapZone other) {
        return min.getX() <= other.max.getX() && max.getX() >= other.min.getX()
                && min.getZ() <= other.max.getZ() && max.getZ() >= other.min.getZ();
    }

    static boolean legal(ServerLevel level, BlockPos p) {
        return p.getX() >= -29999984 && p.getX() < 29999984 && p.getZ() >= -29999984 && p.getZ() < 29999984
                && !level.isOutsideBuildHeight(p) && level.getWorldBorder().isWithinBounds(p);
    }

    /** 先限坐标与尺寸，再允许扫描地形；损坏的存档也走同一入口。 */
    static void validate(ServerLevel level, List<MapZone> zones) {
        if (zones.isEmpty() || zones.size() > LIMIT || zones.getFirst().type != BOUNDS)
            throw new IllegalArgumentException("请设置 bounds，分区总数不得超过 256");
        MapZone bounds = zones.getFirst();
        if (!legal(level, bounds.min) || !legal(level, bounds.max))
            throw new IllegalArgumentException("边界超出世界或建筑高度");
        int[] counts = new int[NAMES.size()];
        int glass = 0;
        for (MapZone z : zones) {
            if (z.type < BOUNDS || z.type > CURTAIN || !bounds.covers(z.min) || !bounds.covers(z.max))
                throw new IllegalArgumentException("分区越界：" + z.min.toShortString());
            counts[z.type]++;
            int w = z.max.getX() - z.min.getX() + 1;
            int h = z.max.getY() - z.min.getY() + 1;
            int d = z.max.getZ() - z.min.getZ() + 1;
            if (w > 256 || d > 256 || h > 96) throw new IllegalArgumentException("地图上限 256×96×256 (XYZ)");
            if (z.type >= A && z.type <= DEFENSE && (w > 32 || d > 32 || h > 8))
                throw new IllegalArgumentException("包点和出生区上限 32×8×32 (XYZ)");
            if (z.type == CURTAIN) {
                glass += w * h * d;
                if (h < 2 || (w != 1 && d != 1) || glass > MAX_GLASS)
                    throw new IllegalArgumentException("光幕须为至少两格高、厚一格的竖面，合计最多 1024 格");
            }
            if (z.type >= A) {
                for (MapZone other : zones) {
                    if (other.type >= A && other != z && z.overlaps(other))
                        throw new IllegalArgumentException("包点、出生区及光幕的水平投影不能重叠：" + z.min.toShortString());
                }
            }
        }
        for (int i = BOUNDS; i <= CURTAIN; i++) {
            if (i != WALL && (counts[i] == 0 || (i != CURTAIN && counts[i] > 1)))
                throw new IllegalArgumentException("缺失或重复的分区：" + NAMES.get(i));
        }
    }

    int[] radar() {
        return new int[]{type, min.getX(), min.getZ(), max.getX(), max.getZ()};
    }

    int[] encode() {
        return new int[]{type, min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ()};
    }

    @Override public String toString() {
        return NAMES.get(type) + " [" + min.toShortString() + "] → [" + max.toShortString() + "]";
    }
}
