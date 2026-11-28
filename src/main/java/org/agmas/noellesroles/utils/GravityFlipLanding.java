/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.utils;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 反重力叠体分离时的安全落点。
 *
 * <p>正常重力下找脚下的地板上表面；反重力下找<b>头顶（世界坐标向上）方块的下表面</b>，
 * 让玩家沿当前重力方向「落」在那个面上。候选点会先用玩家真实碰撞箱做无碰撞 /
 * 非窒息检查，找不到安全点就<b>原地不动</b>，绝不把玩家从方块里传送出去。
 */
public final class GravityFlipLanding {

    private static final double EPSILON = 0.002D;
    private static final int SEARCH_RADIUS = 8;

    private static final double[] HORIZONTAL_OFFSETS = {0.0D, 0.6D, -0.6D, 1.2D, -1.2D};

    private GravityFlipLanding() {
    }

    /**
     * 把玩家移动到相对当前重力方向安全的支撑面上。
     *
     * @param target    被落位的玩家
     * @param preferred 优先落点的水平位置（脚底 Y 只作为搜索起点）
     * @param flipped   落位时玩家是否处于反重力
     */
    public static void relocateAfterSeparation(ServerPlayer target, @Nullable Vec3 preferred, boolean flipped) {
        if (target == null || target.level().isClientSide()) {
            return;
        }
        Vec3 base = preferred == null ? target.position() : preferred;
        Vec3 spot = findSafeSpot(target, base, flipped);
        if (spot == null) {
            return;
        }
        target.teleportTo(spot.x, spot.y, spot.z);
        target.setDeltaMovement(Vec3.ZERO);
        target.fallDistance = 0.0F;
    }

    /** 只计算落点；完全找不到安全位置时返回 {@code null}。 */
    @Nullable
    public static Vec3 findSafeSpot(ServerPlayer target, Vec3 base, boolean flipped) {
        Level level = target.level();
        EntityDimensions dimensions = target.getDimensions(target.getPose());
        float width = dimensions.width();
        float height = dimensions.height();

        for (double dx : HORIZONTAL_OFFSETS) {
            for (double dz : HORIZONTAL_OFFSETS) {
                double x = base.x + dx;
                double z = base.z + dz;
                Double y = supportY(level, x, z, base.y, height, flipped);
                if (y != null && isClear(target, x, y, z, width, height)) {
                    return new Vec3(x, y, z);
                }
            }
        }
        // 兜底：当前位置如果本来就安全，就不必折腾；否则保持不动，让原版物理自己脱困。
        if (isClear(target, target.getX(), target.getY(), target.getZ(), width, height)) {
            return target.position();
        }
        return null;
    }

    /**
     * 沿重力方向找最近的实体方块支撑面。
     * <ul>
     *     <li>正常重力：向下找到方块上表面（blockY + 1）</li>
     *     <li>反重力：向上找到方块下表面（blockY），玩家脚底要再往下让出一个身高</li>
     * </ul>
     */
    @Nullable
    private static Double supportY(Level level, double x, double z, double baseY, float height, boolean flipped) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        if (flipped) {
            int start = Math.max(level.getMinBuildHeight(), (int) Math.floor(baseY + height));
            int end = Math.min(level.getMaxBuildHeight(), start + SEARCH_RADIUS);
            for (int y = start; y <= end; y++) {
                pos.set((int) Math.floor(x), y, (int) Math.floor(z));
                if (isSolid(level, pos)) {
                    return (double) y - height - EPSILON;
                }
            }
            return baseY;
        }
        int start = Math.min(level.getMaxBuildHeight(), (int) Math.floor(baseY) - 1);
        int end = Math.max(level.getMinBuildHeight(), start - SEARCH_RADIUS);
        for (int y = start; y >= end; y--) {
            pos.set((int) Math.floor(x), y, (int) Math.floor(z));
            if (isSolid(level, pos)) {
                return (double) y + 1.0D + EPSILON;
            }
        }
        return baseY;
    }

    private static boolean isSolid(Level level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static boolean isClear(ServerPlayer target, double x, double y, double z, float width, float height) {
        AABB box = new AABB(
                x - width / 2.0D + EPSILON, y + EPSILON, z - width / 2.0D + EPSILON,
                x + width / 2.0D - EPSILON, y + height - EPSILON, z + width / 2.0D - EPSILON);
        Level level = target.level();
        return level.noCollision(target, box) && !level.collidesWithSuffocatingBlock(target, box);
    }
}
