package org.agmas.noellesroles.vehicle;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static org.agmas.noellesroles.vehicle.DriveTrain.*;
import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

/** 总距负责升降，周期变距负责水平运动，尾桨单独控制偏航。 */
final class FlightControl {
    static final int DESCEND = 32, STRAFE_LEFT = 64, STRAFE_RIGHT = 128;
    private float yawRate;
    float power;
    Vec3 velocity = Vec3.ZERO;

    float step(VehicleEntity car, int keys, boolean running) {
        VehicleSpec spec = car.spec();
        boolean engine = running && !car.broken(VehiclePart.ROTOR);
        float max = car.broken(VehiclePart.ENGINE) ? .71f : 1;
        power = Mth.approach(power, engine ? max : 0, engine ? .023f : .04f);
        boolean tail = car.broken(VehiclePart.TAIL_ROTOR);
        boolean hover = car.active(VehicleEntity.PARK);
        int pedal = direction(keys, FORWARD, BACK);
        int yaw = direction(keys, RIGHT, LEFT);
        int side = direction(keys, STRAFE_LEFT, STRAFE_RIGHT);
        int lift = direction(keys, HANDBRAKE, DESCEND);
        float turn = spec.get(TURN) / 12f * (car.broken(VehiclePart.STEERING) ? .48f : 1);
        yawRate = Mth.approach(yawRate, (tail ? 2.5f + yaw * .6f : yaw * turn) * power, .28f);
        double vy = velocity.y;
        if (!engine || power < .58) vy = Math.max(-1.65, vy - .073 * (1.05 - power));
        else {
            double target = lift * (lift > 0 ? .42 : .32) * power;
            if (car.getY() >= car.level().getMaxBuildHeight() - 4) target = Math.min(target, -.1);
            vy = Mth.approach((float) vy, (float) target, .026f);
        }
        if (car.grounded() && lift <= 0) vy = -.05;
        double cap = (pedal < 0 ? spec.get(REVERSE) : spec.get(SPEED)) / 72d * power;
        Vec3 wanted = new Vec3(side * .48 * power, 0, pedal * cap).yRot(-car.getYRot() * Mth.DEG_TO_RAD);
        // 滑橇贴地时仍可低速挪开、原地转向，避免底盘被卡在墙角无法起飞。
        if (hover || !engine || power < .58) wanted = Vec3.ZERO;
        else if (car.grounded() && wanted.lengthSqr() > 0) wanted = wanted.normalize().scale(.095);
        var horizontal = velocity.multiply(1, 0, 1);
        double amount = (wanted.lengthSqr() < .001 ? spec.get(BRAKE) : spec.get(ACCEL)) / 400d;
        if (hover || car.grounded()) amount *= 2;
        if (car.broken(VehiclePart.BRAKES)) amount *= .48;
        Vec3 correction = wanted.subtract(horizontal);
        if (correction.length() > amount) correction = correction.normalize().scale(amount);
        velocity = horizontal.add(correction).add(0, vy, 0);
        return car.grounded() ? yawRate * .5f : yawRate;
    }

    private static int direction(int keys, int positive, int negative) {
        return ((keys & positive) == 0 ? 0 : 1) - ((keys & negative) == 0 ? 0 : 1);
    }
}
