package io.wifi.starrailexpress.mapsystem;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

/** 地图地形方块体的范围构造与世界边界校验。 */
public final class MapTerrain {
    private static final long MAX_BLOCK_VOLUME = 64L * 1024L * 1024L;

    private MapTerrain() {}

    public static BoundingBox bounds(BlockPos origin, int sizeX, int sizeY, int sizeZ) {
        if (origin == null || sizeX <= 0 || sizeY <= 0 || sizeZ <= 0) {
            throw new IllegalArgumentException("地图地形尺寸必须为正数");
        }
        if ((long) sizeX * sizeY > MAX_BLOCK_VOLUME / sizeZ)
            throw new IllegalArgumentException("地图地形体积过大");
        return new BoundingBox(origin.getX(), origin.getY(), origin.getZ(),
                Math.addExact(origin.getX(), sizeX - 1),
                Math.addExact(origin.getY(), sizeY - 1),
                Math.addExact(origin.getZ(), sizeZ - 1));
    }

    public static BoundingBox bounds(MapPackageManifest manifest, BlockPos origin) {
        if (manifest == null || manifest.blockSize == null) throw new IllegalArgumentException("地图包缺少方块尺寸");
        return bounds(origin, manifest.blockSize.x, manifest.blockSize.y, manifest.blockSize.z);
    }

    public static BoundingBox box(AABB area) {
        if (area == null || !Double.isFinite(area.minX) || !Double.isFinite(area.minY)
                || !Double.isFinite(area.minZ) || !Double.isFinite(area.maxX)
                || !Double.isFinite(area.maxY) || !Double.isFinite(area.maxZ)) {
            throw new IllegalArgumentException("地图区域坐标无效");
        }
        BlockPos min = BlockPos.containing(Math.min(area.minX, area.maxX), Math.min(area.minY, area.maxY), Math.min(area.minZ, area.maxZ));
        BlockPos max = BlockPos.containing(Math.max(area.minX, area.maxX), Math.max(area.minY, area.maxY), Math.max(area.minZ, area.maxZ));
        return BoundingBox.fromCorners(min, max);
    }

    public static void check(ServerLevel level, BoundingBox box) {
        if (level == null || box == null) throw new IllegalArgumentException("地图地形范围为空");
        if (box.minY() < level.getMinBuildHeight() || box.maxY() >= level.getMaxBuildHeight()) {
            throw new IllegalArgumentException("地图地形超出世界高度范围: " + box);
        }
        long sx = (long) box.maxX() - box.minX() + 1;
        long sy = (long) box.maxY() - box.minY() + 1;
        long sz = (long) box.maxZ() - box.minZ() + 1;
        if (sx <= 0 || sy <= 0 || sz <= 0 || sx > MAX_BLOCK_VOLUME / sy / sz)
            throw new IllegalArgumentException("地图地形体积无效: " + box);
        if (!level.getWorldBorder().isWithinBounds(new BlockPos(box.minX(), box.minY(), box.minZ()))
                || !level.getWorldBorder().isWithinBounds(new BlockPos(box.maxX(), box.maxY(), box.maxZ())))
            throw new IllegalArgumentException("地图地形超出世界边界: " + box);
    }

    /** 编辑、迁移和清理都不可意外读写大厅准备区。 */
    public static void checkOutsideLobby(ServerLevel level, BoundingBox box) {
        check(level, box);
        var lobby = io.wifi.starrailexpress.cca.AreasWorldComponent.KEY.get(level).getReadyArea();
        if (!MapPackageManifest.isDegenerate(lobby) && lobby.intersects(AABB.of(box)))
            throw new IllegalArgumentException("地形范围与大厅准备区重叠: " + box);
    }
}
