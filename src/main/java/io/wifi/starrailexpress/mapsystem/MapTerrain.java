package io.wifi.starrailexpress.mapsystem;
import io.wifi.utils.SreI18n;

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
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.3cdf51f292db"));
        }
        if ((long) sizeX * sizeY > MAX_BLOCK_VOLUME / sizeZ)
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.b0ef3ae0df81"));
        return new BoundingBox(origin.getX(), origin.getY(), origin.getZ(),
                Math.addExact(origin.getX(), sizeX - 1),
                Math.addExact(origin.getY(), sizeY - 1),
                Math.addExact(origin.getZ(), sizeZ - 1));
    }

    public static BoundingBox bounds(MapPackageManifest manifest, BlockPos origin) {
        if (manifest == null || manifest.blockSize == null) throw new IllegalArgumentException(SreI18n.tr("sre.auto.bba77db3d470"));
        return bounds(origin, manifest.blockSize.x, manifest.blockSize.y, manifest.blockSize.z);
    }

    public static BoundingBox box(AABB area) {
        if (area == null || !Double.isFinite(area.minX) || !Double.isFinite(area.minY)
                || !Double.isFinite(area.minZ) || !Double.isFinite(area.maxX)
                || !Double.isFinite(area.maxY) || !Double.isFinite(area.maxZ)) {
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.1f184ff5af21"));
        }
        BlockPos min = BlockPos.containing(Math.min(area.minX, area.maxX), Math.min(area.minY, area.maxY), Math.min(area.minZ, area.maxZ));
        BlockPos max = BlockPos.containing(Math.max(area.minX, area.maxX), Math.max(area.minY, area.maxY), Math.max(area.minZ, area.maxZ));
        return BoundingBox.fromCorners(min, max);
    }

    public static void check(ServerLevel level, BoundingBox box) {
        if (level == null || box == null) throw new IllegalArgumentException(SreI18n.tr("sre.auto.a2d134eb31e1"));
        if (box.minY() < level.getMinBuildHeight() || box.maxY() >= level.getMaxBuildHeight()) {
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.c77e24fd2748") + box);
        }
        long sx = (long) box.maxX() - box.minX() + 1;
        long sy = (long) box.maxY() - box.minY() + 1;
        long sz = (long) box.maxZ() - box.minZ() + 1;
        if (sx <= 0 || sy <= 0 || sz <= 0 || sx > MAX_BLOCK_VOLUME / sy / sz)
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.87dd594bd151") + box);
        if (!level.getWorldBorder().isWithinBounds(new BlockPos(box.minX(), box.minY(), box.minZ()))
                || !level.getWorldBorder().isWithinBounds(new BlockPos(box.maxX(), box.maxY(), box.maxZ())))
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.9966b54c7f94") + box);
    }

    /** 编辑、迁移和清理都不可意外读写大厅准备区。 */
    public static void checkOutsideLobby(ServerLevel level, BoundingBox box) {
        check(level, box);
        var lobby = io.wifi.starrailexpress.cca.AreasWorldComponent.KEY.get(level).getReadyArea();
        if (!MapPackageManifest.isDegenerate(lobby) && lobby.intersects(AABB.of(box)))
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.73c55ca0b908") + box);
    }
}
