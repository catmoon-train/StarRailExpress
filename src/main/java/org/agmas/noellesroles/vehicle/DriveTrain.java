package org.agmas.noellesroles.vehicle;

import net.minecraft.util.Mth;

import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

/** 20 Hz 自行车模型，速度为格/刻，控制输入渐变，侧滑与车头朝向分离。 */
public final class DriveTrain {
    public static final int FORWARD = 1, BACK = 2, LEFT = 4, RIGHT = 8, HANDBRAKE = 16;
    public float speed, steering, slip;
    public boolean braking, skid;
    private float throttle, yawRate;
    private int reverseDelay;

    public float step(VehicleSpec spec, int keys, boolean powered, float grip, int broken, boolean boost) {
        int pedal = ((keys & FORWARD) != 0 ? 1 : 0) - ((keys & BACK) != 0 ? 1 : 0);
        int wheel = ((keys & RIGHT) != 0 ? 1 : 0) - ((keys & LEFT) != 0 ? 1 : 0);
        boolean hand = (keys & HANDBRAKE) != 0;
        boolean opposite = speed * pedal < 0;
        VehicleModel model = spec.model();
        if (model == VehicleModel.TANK) return tracks(spec, pedal, wheel, hand, powered, grip, broken, boost);
        int tyres = 0, bias = 0;
        for (int i = 0; i < model.wheels(); i++) {
            if ((broken & VehiclePart.wheel(model, i).bit()) == 0) continue;
            tyres++;
            bias += i % 2 == 0 ? -1 : 1;
        }
        float damage = tyres / (float) model.wheels();
        float traction = grip * (1 - .64f * damage);
        float vmax = (pedal < 0 ? spec.get(REVERSE) : spec.get(SPEED)) / 72f * (1 - .76f * damage);
        if (boost && pedal >= 0) vmax *= 1.38f;
        if ((broken & VehiclePart.ENGINE.bit()) != 0) vmax *= .32f;
        if ((broken & VehiclePart.GLASS.bit()) != 0) vmax *= .85f;
        float abs = Math.abs(speed);
        boolean failed = (broken & VehiclePart.BRAKES.bit()) != 0;
        braking = hand || opposite || (keys & 3) == 3 || reverseDelay > 0;
        if (pedal == 0) reverseDelay = 0;
        else if (reverseDelay > 0) reverseDelay--;
        throttle = Mth.approach(throttle, powered && !braking && pedal != 0 ? 1f : 0f, .2f);
        if (braking) {
            float brake = spec.get(BRAKE) / 400f * traction * (hand ? 1.32f : 1f);
            speed = Mth.approach(speed, 0, brake * (failed ? .33f : 1f) + .001f);
            if (opposite && speed == 0) reverseDelay = 5;
        } else if (powered && pedal != 0 && abs < vmax) {
            float thrust = spec.get(ACCEL) / 400f * throttle * traction;
            if ((broken & VehiclePart.ENGINE.bit()) != 0) thrust *= .38f;
            speed = Mth.approach(speed, pedal * vmax, thrust * (1 - .42f * abs / vmax));
        } else if (!powered || pedal == 0 || abs > vmax) {
            speed = Mth.approach(speed, 0, .0022f + abs * abs * .0045f + (pedal != 0 && abs > vmax ? .01f : 0));
        }
        // 低速回头弯给足舵角，高速按轴距限制角速度。手刹解除后逐步恢复附着力。
        float lock = (broken & VehiclePart.STEERING.bit()) != 0 ? .38f : 1;
        float response = model == VehicleModel.KART ? .23f : model == VehicleModel.BUS || model == VehicleModel.DAYUN ? .095f : .15f;
        float target = (wheel + bias * .065f) * lock / (1 + 1.85f * abs * abs);
        steering = Mth.approach(steering, target, wheel == 0 ? response * 1.4f : response);
        float turn = (float) Math.toDegrees(speed * Math.tan(Math.toRadians(steering * spec.get(TURN))) / model.wheelbase());
        float limit = model == VehicleModel.KART ? 9.2f : 6.5f;
        yawRate = Mth.lerp(response * 3, yawRate, Mth.clamp(turn, -limit, limit) * (.58f + .42f * traction) * (hand ? 1.38f : 1));
        if (Math.abs(speed) < .01f) yawRate = 0;
        slip = Mth.clamp((slip - yawRate) * (hand ? .87f : 1 - .8f * traction), -42, 42);
        skid = abs > .22 && (hand || Math.abs(slip) > 6 || braking && abs > .58 || traction < .42f);
        return yawRate;
    }

    /** 两侧独立差速，停在原地也能反向驱动两条履带掉头。 */
    private float tracks(VehicleSpec spec, int pedal, int turn, boolean hand, boolean powered, float grip, int broken, boolean boost) {
        boolean left = (broken & VehiclePart.TRACK_L.bit()) == 0;
        boolean right = (broken & VehiclePart.TRACK_R.bit()) == 0;
        float engine = (broken & VehiclePart.ENGINE.bit()) == 0 ? 1 : .34f;
        float steeringLimit = (broken & VehiclePart.STEERING.bit()) == 0 ? 1 : .35f;
        boolean reversing = pedal * speed < 0;
        braking = hand || reversing || reverseDelay > 0;
        if (reverseDelay > 0) reverseDelay--;
        float thrust = powered && !braking ? pedal * engine : 0;
        float yaw = powered && !braking ? turn * steeringLimit * (pedal == 0 ? .9f : .58f) : 0;
        float l = left ? Mth.clamp(thrust + yaw, -1, 1) : 0;
        float r = right ? Mth.clamp(thrust - yaw, -1, 1) : 0;
        float max = spec.get(pedal < 0 ? REVERSE : SPEED) / 72f * (boost && pedal > 0 ? 1.38f : 1);
        float wanted = (l + r) * .5f * max;
        float brake = spec.get(BRAKE) * ((broken & VehiclePart.BRAKES.bit()) == 0 ? 1 : .38f);
        float rate = braking ? brake : wanted == 0 ? brake * .48f : spec.get(ACCEL);
        speed = Mth.approach(speed, wanted, rate * grip / 400f);
        if (reversing && speed == 0) reverseDelay = 4;
        steering = Mth.approach(steering, (l - r) * .5f, .16f);
        yawRate = steering * spec.get(TURN) * .12f * grip;
        slip *= .76f;
        skid = Math.abs(speed) > .2 && (hand || grip < .5);
        return yawRate;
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
