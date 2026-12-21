package org.agmas.noellesroles.vehicle;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static org.agmas.noellesroles.vehicle.DriveTrain.*;
import static org.agmas.noellesroles.vehicle.VehicleEntity.*;
import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

/** 人形在机身朝向上做带惯性的平移，变车后交回原有轮式传动。 */
final class MechLocomotion {
    private Vec3 velocity = Vec3.ZERO, dashAxis = Vec3.ZERO;
    private float yawRate;
    private boolean jumping;
    boolean flying;
    int dash, recovery;

    void boost(VehicleEntity car, int keys) {
        if (recovery > 0 || car.active(PARK) || !car.active(IGNITION) || car.mechTransforming() || car.mechVehicle()) return;
        dashAxis = direction(keys, car.getYRot());
        if (dashAxis.lengthSqr() < .01) dashAxis = Vec3.directionFromRotation(0, car.getYRot());
        dash = car.model() == VehicleModel.AETHER ? 7 : 9;
        recovery = car.model() == VehicleModel.AETHER ? 38 : 32;
        car.playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH, .9f, .63f);
    }

    private static Vec3 direction(int keys, float yaw) {
        int x = ((keys & LEFT) != 0 ? 1 : 0) - ((keys & RIGHT) != 0 ? 1 : 0);
        int z = ((keys & FORWARD) != 0 ? 1 : 0) - ((keys & BACK) != 0 ? 1 : 0);
        return new Vec3(x, 0, z).normalize().yRot(-yaw * Mth.DEG_TO_RAD);
    }

    float step(VehicleEntity car, ServerLevel level, ServerPlayer pilot, int keys) {
        boolean online = pilot != null && car.active(IGNITION) && car.fuse() == 0 && !car.mechTransforming();
        boolean mobile = online && !car.active(PARK);
        if (!mobile) { keys = 0; dash = 0; }
        boolean aerial = car.model() == VehicleModel.AETHER;
        boolean up = (keys & HANDBRAKE) != 0, down = (keys & FlightControl.DESCEND) != 0;
        if (!online || car.grounded() && !up) flying = false;
        if (aerial && up && !flying) {
            flying = true;
            car.playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH, .7f, .95f);
        }
        float yaw = car.getYRot();
        float lock = car.spec().get(TURN) * (car.broken(VehiclePart.STEERING) ? .09f : .23f);
        float error = mobile ? Mth.wrapDegrees(pilot.getYRot() - yaw) : 0;
        yawRate = Mth.approach(yawRate, Mth.clamp(error * .47f, -lock, lock), 2.4f);
        if (Math.abs(error) < Math.abs(yawRate)) yawRate = error;
        double vertical = velocity.y;
        if (flying) {
            double target = (up ? .54 : 0) - (down ? .54 : 0);
            if (car.getY() >= level.getMaxBuildHeight() - 7) target = Math.min(-.1, target);
            vertical = Mth.approach((float) vertical, (float) target, .076f);
        } else if (!aerial && up && !jumping && car.grounded()) {
            vertical = .57;
            car.playSound(SoundEvents.IRON_GOLEM_STEP, 1, .8f);
        } else vertical = Math.max(-1.5, vertical - .08);
        jumping = up;
        double speed = car.spec().get(SPEED) / 72.0 * (flying ? .84 : aerial ? .27 : .31);
        if ((keys & BACK) != 0) speed *= .75;
        Vec3 wanted = dash > 0 ? dashAxis.scale(aerial ? 1.68 : 1.43) : direction(keys, yaw + yawRate).scale(speed);
        if (car.broken(VehiclePart.ENGINE)) wanted = wanted.scale(.48);
        if (car.isInWater()) wanted = wanted.scale(.44);
        Vec3 horizontal = velocity.multiply(1, 0, 1);
        double response = dash > 0 ? .55 : wanted.lengthSqr() < .001 ? car.spec().get(BRAKE) / 155d : car.spec().get(ACCEL) / 160d;
        if (!car.grounded() && !flying) response *= .28;
        if (car.broken(VehiclePart.BRAKES)) response *= .67;
        Vec3 change = wanted.subtract(horizontal);
        if (change.lengthSqr() > response * response) change = change.normalize().scale(response);
        velocity = horizontal.add(change).add(0, vertical, 0);
        if (!level.isPositionEntityTicking(net.minecraft.core.BlockPos.containing(car.position().add(velocity)))) {
            velocity = new Vec3(0, vertical, 0);
        }
        return yawRate;
    }

    Vec3 velocity() { return velocity; }

    void afterMove(VehicleCollision.Result hit) {
        velocity = velocity.multiply(hit.xHit() ? 0 : 1, hit.yHit() ? 0 : 1, hit.zHit() ? 0 : 1);
        if (hit.xHit() || hit.zHit()) dash = 0;
        if (hit.grounded()) flying = false;
    }
}
