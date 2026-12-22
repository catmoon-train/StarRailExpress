package org.agmas.noellesroles.vehicle;

import net.minecraft.world.phys.Vec3;

/** 按实际被挡的轴分别处理，橡胶地板不抵消正撞石墙的伤害。 */
public record VehicleImpact(Surface x, Surface y, Surface z, boolean grounded) {
    public enum Surface { CLEAR, WALL, VEHICLE, RUBBER }
    public record Response(Vec3 velocity, double lostSpeed, boolean rebound) {}

    public Response resolve(VehicleModel model, Vec3 motion) {
        boolean kart = model == VehicleModel.KART && motion.horizontalDistance() * 72 >= 21;
        boolean bx = x == Surface.RUBBER || kart && x == Surface.WALL;
        boolean bz = z == Surface.RUBBER || kart && z == Surface.WALL;
        boolean by = y == Surface.RUBBER && Math.abs(motion.y) > .14;
        double loss = Math.hypot(x == Surface.CLEAR || bx ? 0 : motion.x, z == Surface.CLEAR || bz ? 0 : motion.z);
        if (!model.mech() && y != Surface.CLEAR && y != Surface.RUBBER && (model.flying() || motion.y < -.68)) {
            loss = Math.max(loss, Math.abs(motion.y));
        }
        return new Response(new Vec3(out(x, motion.x, bx), out(y, motion.y, by), out(z, motion.z, bz)), loss, bx || bz);
    }

    private static double out(Surface surface, double velocity, boolean bounce) {
        return surface == Surface.CLEAR ? velocity : bounce ? -.7 * velocity : 0;
    }
}
