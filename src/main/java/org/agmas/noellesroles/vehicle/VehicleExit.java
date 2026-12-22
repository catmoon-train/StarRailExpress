package org.agmas.noellesroles.vehicle;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 先找同侧有支撑的出口，墙角再绕前后和另一侧。高空跳机允许无支撑，不把乘员塞进机顶或墙里。 */
final class VehicleExit {
    private VehicleExit() {}

    static Vec3 find(VehicleEntity car, LivingEntity passenger) {
        Vec3 here = car.local(passenger.position());
        double side = here.x < 0 ? -1 : 1;
        double edge = (car.mechTransforming() || car.mechVehicle() ? car.hull()[0].maxX : car.model().width / 2) + .48;
        if (car.model() == VehicleModel.GUNSHIP) edge = 1.63 + .48;
        double nose = car.model().length / 2 + .55;
        double rear = car.model().flying() ? -5.82 : -nose;
        Vec3 air = null;
        for (double rise : new double[]{.03, .53, 1.03, -.47, -.97}) {
            for (int direction : new int[]{1, -1}) {
                for (double dz : new double[]{0, .8, -.8, 1.6, -1.6, 2.4, -2.4}) {
                    Vec3 pos = car.world(new Vec3(edge * side * direction, rise, here.z + dz));
                    if (!clear(car, passenger, pos)) continue;
                    if (supported(car, passenger, pos)) return pos;
                    if (air == null) air = pos;
                }
            }
            for (double z : new double[]{nose, rear}) for (double x : new double[]{0, .8, -.8}) {
                Vec3 pos = car.world(new Vec3(x, rise, z));
                if (!clear(car, passenger, pos)) continue;
                if (supported(car, passenger, pos)) return pos;
                if (air == null) air = pos;
            }
        }
        if (air != null) return air;
        for (double z : new double[]{here.z, 0, .75, -.75}) {
            Vec3 top = car.world(new Vec3(0, car.model().height + .04, z));
            if (clear(car, passenger, top)) return top;
        }
        // 完全封闭时仍解除乘坐，不穿墙传送。留在原有净空，之后可挪出或重新登车。
        return passenger.position();
    }

    private static boolean clear(VehicleEntity car, LivingEntity p, Vec3 pos) {
        var world = car.level();
        var block = BlockPos.containing(pos);
        if (!world.isInWorldBounds(block) || !world.hasChunkAt(block) || !world.getWorldBorder().isWithinBounds(block)) return false;
        var bounds = p.getDimensions(Pose.STANDING).makeBoundingBox(pos);
        if (!world.noCollision(p, bounds) || !world.getEntitiesOfClass(LivingEntity.class, bounds, other -> other != p && other.isAlive() && !other.isSpectator()).isEmpty()) return false;
        return world.clip(new ClipContext(p.getEyePosition(), pos.add(0, 1.3, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }

    private static boolean supported(VehicleEntity car, LivingEntity p, Vec3 pos) {
        return !car.level().noBlockCollision(p, p.getDimensions(Pose.STANDING).makeBoundingBox(pos).move(0, -.55, 0));
    }
}
