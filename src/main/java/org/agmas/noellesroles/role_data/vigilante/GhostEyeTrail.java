package org.agmas.noellesroles.role_data.vigilante;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;

/** 鬼打墙：让走出边缘的人重复刚走过的一小段路，而不是在边界逐帧回弹。 */
final class GhostEyeTrail {
    private static final double RADIUS = GhostEyeDomain.RADIUS;
    private static final double INNER = RADIUS - 1.5;
    private final ArrayDeque<Vec3> steps = new ArrayDeque<>();

    void confine(ServerPlayer player, Vec3 center) {
        Vec3 here = player.position();
        if (here.distanceToSqr(center) <= RADIUS * RADIUS) {
            if (player.onGround() && (steps.isEmpty() || steps.peekFirst().distanceToSqr(here) >= 0.16)) {
                steps.addFirst(here);
                if (steps.size() > 20) steps.removeLast();
            }
            return;
        }

        if (player.isPassenger()) player.stopRiding();
        Vec3 destination = loopBack(player, center, player.position());
        if (destination == null) return;
        // 相对移动同时保留客户端镜头和行走惯性，无转头、提示音或硬性停步。
        Vec3 shift = destination.subtract(player.position());
        player.teleportRelative(shift.x, shift.y, shift.z);
        player.fallDistance = 0;
        steps.clear();
    }

    @Nullable
    private Vec3 loopBack(ServerPlayer player, Vec3 center, Vec3 here) {
        for (Vec3 step : steps) {
            if (step.distanceToSqr(center) > INNER * INNER || step.distanceToSqr(here) < 2.5 * 2.5
                    || Math.abs(step.y - here.y) > 0.6) continue;
            // 直廊里尽量按整格平移，让脚下纹理和贴墙距离保持连续。
            Vec3 aligned = new Vec3(here.x + Math.rint(step.x - here.x), step.y, here.z + Math.rint(step.z - here.z));
            if (aligned.distanceToSqr(step) < 0.09 && aligned.distanceToSqr(center) <= INNER * INNER
                    && safe(player, aligned, true)) return aligned;
            if (safe(player, step, true)) return step;
        }

        // 被移动中的诡域边缘扫到时可能没有脚印。优先保持楼层，沿半径向内找有支撑的落点。
        Vec3 radial = here.subtract(center).multiply(1, 0, 1).normalize();
        for (double distance = RADIUS - 2.5; distance > 0; distance -= 0.5) {
            Vec3 candidate = center.add(radial.scale(distance));
            Vec3 sameFloor = new Vec3(candidate.x, here.y, candidate.z);
            if (sameFloor.distanceToSqr(center) <= INNER * INNER && safe(player, sameFloor, true)) return sameFloor;
            if (here.y != center.y && safe(player, candidate, true)) return candidate;
        }
        // 楼梯、楼层变化或杨间正在跳跃：最后才使用中心附近的位置，绝不强塞进实心方块。
        for (int dy : new int[] {0, 1, -1, 2, -2}) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    Vec3 candidate = center.add(dx, dy, dz);
                    if (safe(player, candidate, true)) return candidate;
                }
            }
        }
        // 水中或空中没有可站立地板，允许落在域内无碰撞的位置，不让地面检查成为逃逸手段。
        Vec3 inward = center.add(here.subtract(center).normalize().scale(RADIUS - 2.5));
        if (safe(player, inward, false)) return inward;
        return safe(player, center, false) ? center : null;
    }

    private static boolean safe(ServerPlayer player, Vec3 pos, boolean needsFloor) {
        ServerLevel level = player.serverLevel();
        AABB box = player.getBoundingBox().move(pos.subtract(player.position()));
        if (!level.hasChunkAt(BlockPos.containing(pos)) || !level.getWorldBorder().isWithinBounds(box)
                || box.minY < level.getMinBuildHeight() || box.maxY > level.getMaxBuildHeight()
                || !level.noCollision(player, box)) return false;
        if (level.containsAnyLiquid(box)) {
            return !needsFloor && level.getFluidState(BlockPos.containing(pos)).is(net.minecraft.tags.FluidTags.WATER);
        }
        return !needsFloor || !level.noBlockCollision(player, box.move(0, -0.15, 0));
    }
}
