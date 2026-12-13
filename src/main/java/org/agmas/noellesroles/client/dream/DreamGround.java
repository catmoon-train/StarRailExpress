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
        return supported(level, feet, 0.06) && !level.getBlockCollisions(null, body).iterator().hasNext();
    }

    static boolean clear(Entity entity, Vec3 feet) {
        Level level = entity.level();
        AABB box = entity.getBoundingBox().move(feet.subtract(entity.position()));
        return level.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ))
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
        if (!level.hasChunkAt(BlockPos.containing(feet))) {
            return false;
        }
        AABB footprint = new AABB(feet.x - 0.12, feet.y - depth, feet.z - 0.12,
                feet.x + 0.12, feet.y, feet.z + 0.12);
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
