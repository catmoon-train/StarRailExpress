package org.agmas.noellesroles.vehicle;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

/** 20 Hz 自行车模型，速度为格/刻，控制输入渐变，侧滑与车头朝向分离。 */
public final class DriveTrain {
    public static final int FORWARD = 1, BACK = 2, LEFT = 4, RIGHT = 8, HANDBRAKE = 16;
    public float speed, steering, slip;
    public boolean braking, skid;
    private float throttle, yawRate;
    private int reverseDelay;
    private Vec3 sideways = Vec3.ZERO;

    Vec3 withRecoil(Vec3 motion) {
        if (sideways == Vec3.ZERO) return motion;
        Vec3 result = motion.add(sideways);
        sideways = sideways.lengthSqr() < .0001 ? Vec3.ZERO : sideways.scale(.72);
        return result;
    }

    // 正撞退车，斜撞还有沿墙的分量；不要瞬间转动车身，否则长车会旋入墙体。
    void rebound(Vec3 reflected, float yaw) {
        Vec3 forward = Vec3.directionFromRotation(0, yaw);
        speed = (float) reflected.dot(forward);
        sideways = new Vec3(reflected.x, 0, reflected.z).subtract(forward.scale(speed));
        slip = yawRate = throttle = 0;
    }

    public float step(VehicleSpec spec, int keys, boolean powered, float grip, int broken, boolean boost) {
        int pedal = ((keys & FORWARD) != 0 ? 1 : 0) - ((keys & BACK) != 0 ? 1 : 0);
        int wheel = ((keys & RIGHT) != 0 ? 1 : 0) - ((keys & LEFT) != 0 ? 1 : 0);
        boolean hand = (keys & HANDBRAKE) != 0;
        boolean opposite = speed * pedal < 0;
        VehicleModel model = spec.model();
        if (model == VehicleModel.TANK) return tracks(spec, pedal, wheel, hand, powered, grip, broken, boost);
        if (model.wheels() == 0) return 0;
        int tyres = 0, bias = 0;
        for (int i = 0; i < model.wheels(); i++) {
            if ((broken & VehiclePart.wheel(model, i).bit()) == 0) continue;
            tyres++;
            if (!model.bike()) bias += i % 2 == 0 ? -1 : 1;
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
        throttle = Mth.approach(throttle, powered && !braking && pedal != 0 ? 1f : 0f, braking ? .5f : .29f);
        if (braking) {
            float brake = spec.get(BRAKE) / 400f * traction * (hand ? 1.32f : 1f);
            speed = Mth.approach(speed, 0, brake * (failed ? .33f : 1f) + .001f);
            if (opposite && speed == 0) reverseDelay = 2;
        } else if (powered && pedal != 0 && abs < vmax) {
            float thrust = spec.get(ACCEL) / 400f * throttle * traction;
            if ((broken & VehiclePart.ENGINE.bit()) != 0) thrust *= .38f;
            speed = Mth.approach(speed, pedal * vmax, thrust * (1 - .42f * abs / vmax));
        } else if (!powered || pedal == 0 || abs > vmax) {
            speed = Mth.approach(speed, 0, .0022f + abs * abs * .0045f + (pedal != 0 && abs > vmax ? .01f : 0));
        }
        // 低速回头弯给足舵角，高速按轴距限制角速度。手刹解除后逐步恢复附着力。
        float lock = (broken & VehiclePart.STEERING.bit()) != 0 ? .38f : 1;
        float response = model == VehicleModel.KART || model.bike() ? .24f : model == VehicleModel.BUS || model == VehicleModel.DAYUN ? .13f : .19f;
        float target = (wheel + bias * .065f) * lock / (1 + (model.bike() ? 2.45f : 1.54f) * abs * abs);
        // 高速点按方向时也留出渐进区；松手与反打比继续加舵更快。
        float rate = wheel == 0 || steering * wheel < 0 ? response * 1.65f : response / (1 + abs * abs);
        steering = Mth.approach(steering, target, rate);
        float turn = (float) Math.toDegrees(speed * Math.tan(Math.toRadians(steering * spec.get(TURN))) / model.wheelbase());
        float limit = (model == VehicleModel.KART ? 10f : model.bike() ? 8.6f : 7.8f) / (1 + .25f * abs * abs);
        float wanted = Mth.clamp(turn, -limit, limit) * (.52f + .48f * traction) * (hand ? 1.26f : 1);
        yawRate = Mth.lerp(wheel == 0 ? .76f : response * 2.6f, yawRate, wanted);
        if (Math.abs(speed) < .01f || Math.abs(yawRate) < .002f) yawRate = 0;
        slip = Mth.clamp((slip - yawRate) * (hand && abs > .17f ? .84f : 1 - .84f * traction), -38, 38);
        skid = abs > .22 && (hand || Math.abs(slip) > 6 || braking && abs > .58 || traction < .42f);
        return yawRate;
    }

    /** 船体离水后只剩惯性；舵效依赖过水速度，松油时保留短暂滑行。 */
    float boat(VehicleSpec spec, int keys, boolean powered, boolean afloat, int broken) {
        int pedal = ((keys & FORWARD) != 0 ? 1 : 0) - ((keys & BACK) != 0 ? 1 : 0);
        int rudder = ((keys & RIGHT) != 0 ? 1 : 0) - ((keys & LEFT) != 0 ? 1 : 0);
        braking = (keys & HANDBRAKE) != 0 || speed * pedal < 0 || (keys & 3) == 3;
        float max = spec.get(pedal < 0 ? REVERSE : SPEED) / 72f * ((broken & VehiclePart.ENGINE.bit()) == 0 ? 1 : .32f);
        float target = powered && afloat && !braking ? pedal * max : 0;
        float drag = .005f + .012f * speed * speed;
        float brake = spec.get(BRAKE) / 400f * ((broken & VehiclePart.BRAKES.bit()) != 0 ? .4f : 1f);
        speed = Mth.approach(speed, target, !afloat ? .11f : braking ? brake : target == 0 ? drag : spec.get(ACCEL) / 400f);
        steering = Mth.approach(steering, afloat ? rudder * ((broken & VehiclePart.STEERING.bit()) == 0 ? 1 : .35f) : 0, .14f);
        yawRate = afloat ? Mth.lerp(.34f, yawRate, steering * spec.get(TURN) * .145f * Mth.clamp(speed * 2, -1, 1)) : 0;
        slip = (slip - yawRate) * .72f;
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
        float loss = (float) (kmh * kmh * .012 * spec.get(IMPACT) / 100);
        return .4f * (spec.model().mech() ? Math.min(2, loss * .01f) : loss);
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
