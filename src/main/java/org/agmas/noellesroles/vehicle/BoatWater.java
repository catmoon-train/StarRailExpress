package org.agmas.noellesroles.vehicle;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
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
            if (!level.getBlockState(cursor).getCollisionShape(level, cursor).isEmpty()) break;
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

    static double lift(double offset, double velocity) {
        if (!Double.isFinite(offset)) return Math.max(-1.6, velocity - .08);
        return Mth.clamp(.53 * velocity + .21 * offset, -.24, .28);
    }
}
