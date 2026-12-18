package org.agmas.noellesroles.wheelchair;

import net.minecraft.world.phys.Vec3;

/** 服务端维护卷扬机状态，实际控制轮椅的一端按同步绳长解算单向约束。 */
final class ChairGrapplePhysics {
    private static final double MIN_LENGTH = 1.5;
    private static final double MAX_SPEED = 1.5;
    private static final double BRAKING = .055;

    private double length;
    private double speed;

    ChairGrapplePhysics(double distance) {
        length = Math.max(MIN_LENGTH, distance);
    }

    // 以一台标准电机、总负载 24 为基准，限制空载转速。
    static double reelSpeed(double power, double load) {
        return Math.min(MAX_SPEED, 1.1 * (power / .65) * (24 / load));
    }

    double reel(double distance, double power, double load) {
        double remaining = length - MIN_LENGTH;
        if (remaining <= 0 || power <= 0 || distance - length > 1.5) {
            // 断电锁绳，受阻时停止卷入，避免在墙后积累巨大的拉力。
            speed = 0;
            return length;
        }
        double limit = reelSpeed(power, load);
        // 提前减速，尽量由重力自然消耗竖直上冲速度。
        double brakingSpeed = Math.sqrt(2 * BRAKING * remaining);
        speed = Math.min(Math.min(limit, speed + limit * .1), brakingSpeed);
        length = Math.max(MIN_LENGTH, length - speed);
        return length;
    }

    static Vec3 constrain(Vec3 toAnchor, Vec3 velocity, double length) {
        double distance = toAnchor.length();
        if (distance < 1e-6 || toAnchor.subtract(velocity).lengthSqr() <= length * length) return velocity;
        Vec3 inward = toAnchor.scale(1 / distance);
        double radial = velocity.dot(inward);
        double tangentSq = Math.max(0, velocity.lengthSqr() - radial * radial);
        // 在保留切向速度的条件下，求下一刻仍处于绳长球面内所需的最小向内速度。
        double required = distance - Math.sqrt(Math.max(0, length * length - tangentSq));
        double pull = Math.min(MAX_SPEED, required) - radial;
        return pull > 0 ? velocity.add(inward.scale(pull)) : velocity;
    }
}
