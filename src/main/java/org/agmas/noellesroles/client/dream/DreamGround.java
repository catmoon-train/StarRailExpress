package org.agmas.noellesroles.client.dream;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 不把墙角、门扇或未加载区块当成落脚点。 */
@Environment(EnvType.CLIENT)
final class DreamGround {
    private DreamGround() {}

    static boolean canStand(Level level, Vec3 feet) {
        AABB body = new AABB(feet.x - 0.3, feet.y, feet.z - 0.3, feet.x + 0.3, feet.y + 1.8, feet.z + 0.3);
        return loaded(level, body) && supported(level, feet, 0.06)
                && !level.getBlockCollisions(null, body).iterator().hasNext();
    }

    // ClientLevel.hasChunk 始终为真，必须查询真实缓存，不能把占位空区块当空气。
    static boolean loaded(Level level, AABB box) {
        int maxX = (int) Math.floor(box.maxX) >> 4;
        int maxZ = (int) Math.floor(box.maxZ) >> 4;
        for (int x = (int) Math.floor(box.minX) >> 4; x <= maxX; x++) {
            for (int z = (int) Math.floor(box.minZ) >> 4; z <= maxZ; z++) {
                if (level.getChunkSource().getChunkNow(x, z) == null) return false;
            }
        }
        return true;
    }

    static boolean clear(Entity entity, Vec3 feet) {
        Level level = entity.level();
        AABB box = entity.getBoundingBox().move(feet.subtract(entity.position()));
        return loaded(level, box)
                && level.getWorldBorder().isWithinBounds(box)
                && level.noBlockCollision(entity, box.deflate(1.0E-6D));
    }

    static boolean safeLanding(Entity entity, Vec3 feet) {
        return clear(entity, feet) && supported(entity.level(), feet, 0.08D);
    }

    static Vec3 nearbyLanding(Entity entity, Vec3 origin) {
        if (safeLanding(entity, origin)) return origin;
        BlockPos center = BlockPos.containing(origin);
        for (BlockPos pos : BlockPos.withinManhattan(center, 2, 1, 2)) {
            Vec3 candidate = Vec3.atBottomCenterOf(pos);
            if (safeLanding(entity, candidate)) return candidate;
        }
        return null;
    }

    static boolean supported(Level level, Vec3 feet, double depth) {
        AABB footprint = new AABB(feet.x - 0.12, feet.y - depth, feet.z - 0.12,
                feet.x + 0.12, feet.y, feet.z + 0.12);
        if (!loaded(level, footprint)) return false;
        for (var shape : level.getBlockCollisions(null, footprint)) {
            for (AABB box : shape.toAabbs()) {
                if (box.maxY <= feet.y + 0.001 && box.maxY >= feet.y - depth
                        && box.minX <= feet.x && box.maxX >= feet.x && box.minZ <= feet.z && box.maxZ >= feet.z) {
                    return true;
                }
            }
        }
        return false;
    }
}
