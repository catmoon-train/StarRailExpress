package org.agmas.noellesroles.vehicle;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 水线相对船底高 48 厘米。船首、重心、船尾分别采样，不用整船碰撞箱判定水面。 */
final class BoatWater {
    static final double DRAFT = .48;

    static double surface(Level level, Vec3 pos, int depth) {
        var cursor = BlockPos.containing(pos).mutable();
        for (int i = 0; i <= depth; i++, cursor.move(0, -1, 0)) {
            var state = level.getFluidState(cursor);
            if (state.is(FluidTags.WATER)) return cursor.getY() + state.getHeight(level, cursor);
            var block = level.getBlockState(cursor);
            if (!block.is(Blocks.LILY_PAD) && !block.getCollisionShape(level, cursor).isEmpty()) break;
        }
        return Double.NaN;
    }

    static double target(VehicleEntity boat) {
        int wet = 0;
        double sum = 0;
        for (int i = -1; i <= 1; i++) {
            Vec3 probe = boat.world(new Vec3(0, 1, i * 1.85));
            double level = surface(boat.level(), probe, 2);
            if (level > boat.getY() - .08) {
                sum += level;
                wet++;
            }
        }
        return wet == 0 ? Double.NaN : sum / wet - DRAFT;
    }

    /** 潜艇从艇底所在水柱向上找连续水面，不会把水下的空气层或洞顶当作可潜水区。 */
    static double depth(VehicleEntity sub) {
        Level level = sub.level();
        var pos = BlockPos.containing(sub.getX(), sub.getY() + .15, sub.getZ()).mutable();
        if (!level.getFluidState(pos).is(FluidTags.WATER)) return Double.NaN;
        while (pos.getY() + 1 < level.getMaxBuildHeight()) {
            pos.move(0, 1, 0);
            if (!level.getFluidState(pos).is(FluidTags.WATER)) {
                pos.move(0, -1, 0);
                break;
            }
        }
        return pos.getY() + level.getFluidState(pos).getHeight(level, pos) - sub.getY() - SubmarineControl.DRAFT;
    }

    static double lift(double offset, double velocity) {
        if (!Double.isFinite(offset)) return Math.max(-1.6, velocity - .08);
        return Mth.clamp(.53 * velocity + .21 * offset, -.24, .28);
    }
}
