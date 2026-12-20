package org.agmas.noellesroles.vehicle;

import net.minecraft.util.Mth;

import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

/** 20 Hz 后轴自行车模型。速度为格/刻；调校面板使用 km/h、m/s²、度和 L/km。 */
public final class DriveTrain {
    public static final int FORWARD = 1, BACK = 2, LEFT = 4, RIGHT = 8, HANDBRAKE = 16;
    public float speed, steering, slip;
    public boolean braking;
    private float throttle;
    private int reverseDelay;

    public float step(VehicleSpec spec, int keys, boolean powered, float grip, int broken) {
        int pedal = ((keys & FORWARD) != 0 ? 1 : 0) - ((keys & BACK) != 0 ? 1 : 0);
        int wheel = ((keys & RIGHT) != 0 ? 1 : 0) - ((keys & LEFT) != 0 ? 1 : 0);
        boolean hand = (keys & HANDBRAKE) != 0;
        boolean opposite = speed * pedal < 0;
        int tyres = Integer.bitCount(broken & 15);
        float traction = grip * (1 - .16f * tyres);
        float vmax = (pedal < 0 ? spec.get(REVERSE) : spec.get(SPEED)) / 72f * (1 - .19f * tyres);
        if ((broken & VehiclePart.ENGINE.bit()) != 0) vmax *= .32f;
        if ((broken & VehiclePart.GLASS.bit()) != 0) vmax *= .85f;
        float abs = Math.abs(speed);
        boolean failed = (broken & VehiclePart.BRAKES.bit()) != 0;
        braking = hand || opposite || (keys & 3) == 3 || reverseDelay > 0;
        if (pedal == 0) reverseDelay = 0;
        else if (reverseDelay > 0) reverseDelay--;
        throttle = Mth.approach(throttle, powered && !braking && pedal != 0 ? 1f : 0f, .18f);
        if (braking) {
            float brake = spec.get(BRAKE) / 400f * traction * (hand ? 1.25f : 1f);
            speed = Mth.approach(speed, 0, brake * (failed ? .33f : 1f) + .001f);
            if (opposite && speed == 0) reverseDelay = 5;
        } else if (powered && pedal != 0 && abs < vmax) {
            float thrust = spec.get(ACCEL) / 400f * throttle * traction;
            if ((broken & VehiclePart.ENGINE.bit()) != 0) thrust *= .38f;
            speed = Mth.approach(speed, pedal * vmax, thrust * (1 - .58f * abs / vmax));
        } else if (!powered || pedal == 0 || abs > vmax) {
            speed = Mth.approach(speed, 0, .0025f + abs * abs * .0045f + (pedal != 0 && abs > vmax ? .01f : 0));
        }
        // 高速收小舵角，松开按键回正；滑胎时运动方向滞后于车头。
        float pull = (Integer.bitCount(broken & 10) - Integer.bitCount(broken & 5)) * .055f;
        float lock = (broken & VehiclePart.STEERING.bit()) != 0 ? .38f : 1;
        steering = Mth.approach(steering, (wheel + pull) * lock / (1 + 2.95f * abs * abs), wheel == 0 ? .19f : .115f);
        float turn = (float) Math.toDegrees(speed * Math.tan(Math.toRadians(steering * spec.get(TURN))) / 2.9);
        turn *= traction * (hand ? 1.35f : 1);
        slip = Mth.clamp((slip - turn) * (hand ? .84f : 1 - .84f * traction), -36, 36);
        return turn;
    }

    public float crashDamage(VehicleSpec spec, double lostSpeed) {
        double kmh = lostSpeed * 72;
        if (kmh < spec.get(CRASH)) return 0;
        return (float) (kmh * kmh * .012 * spec.get(IMPACT) / 100);
    }

    public static int gear(float speed, int maxKmh) {
        if (speed < -.001f) return -1;
        if (speed < .001f) return 0;
        return Mth.clamp(1 + (int) (speed * 72 * 5 / maxKmh), 1, 5);
    }

    public static int rpm(float speed, int maxKmh) {
        int gear = gear(speed, maxKmh);
        float ratio = Math.abs(speed) * 72 * 5 / maxKmh;
        return gear == 0 ? 780 : Mth.clamp((int) (900 + 3500 * ratio / Math.max(1, gear)), 800, 5500);
    }
}
