package org.agmas.noellesroles.vehicle;

import net.minecraft.util.Mth;

import static org.agmas.noellesroles.vehicle.DriveTrain.*;
import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

/** 车钟给定巡航挡位，压载控制与推进独立；紧急排水优先于驾驶输入。 */
final class SubmarineControl {
    static final double DRAFT = 1.50;
    private int gear, lastOrder, repeat;
    private double vertical, recoil;
    private boolean emergency;

    int gear() { return gear; }
    double vertical() { return vertical; }
    boolean emergency() { return emergency; }
    void surface() { emergency = true; gear = 0; }
    void impact(double velocity) { vertical = 0; recoil = velocity; }

    float step(DriveTrain drive, VehicleSpec spec, int keys, boolean enabled, double depth, int broken) {
        boolean wet = Double.isFinite(depth);
        if (!wet || depth <= .001) emergency = false;
        int order = keys & (FORWARD | BACK);
        if (!wet || !enabled || emergency || order == (FORWARD | BACK)) gear = 0;
        else if (order != 0 && (order != lastOrder || --repeat <= 0)) {
            gear = Mth.clamp(gear + (order == FORWARD ? 1 : -1), -2, 4);
            repeat = 9;
        }
        lastOrder = order;
        float target = gear * (gear < 0 ? spec.get(REVERSE) / 2f : spec.get(SPEED) / 4f) / 72f;
        if ((broken & VehiclePart.ENGINE.bit()) != 0) target *= .32f;
        drive.braking = target * drive.speed < 0 || Math.abs(target) < Math.abs(drive.speed);
        float rate = (drive.braking ? spec.get(BRAKE) : spec.get(ACCEL)) / 400f;
        if (drive.braking && (broken & VehiclePart.BRAKES.bit()) != 0) rate *= .4f;
        drive.speed = Mth.approach(drive.speed, target, wet ? rate : .12f);
        int rudder = ((keys & RIGHT) != 0 ? 1 : 0) - ((keys & LEFT) != 0 ? 1 : 0);
        drive.steering = Mth.approach(drive.steering, wet && enabled ? rudder : 0, .12f);
        float authority = (broken & VehiclePart.STEERING.bit()) != 0 ? .35f : 1;
        if (!wet) vertical = Math.max(-1.6, vertical - .08);
        else {
            int trim = ((keys & HANDBRAKE) != 0 ? 1 : 0) - ((keys & FlightControl.DESCEND) != 0 ? 1 : 0);
            // 零压载保持当前深度，不会像快艇一样自动浮回水面。
            double desired = emergency ? .48 : !enabled ? 0 : trim * .21;
            vertical = Math.min(depth, desired + recoil);
        }
        recoil *= .55;
        if (Math.abs(recoil) < .001) recoil = 0;
        return drive.steering * spec.get(TURN) * .11f * authority * Mth.clamp(drive.speed * 3, -1, 1);
    }
}
