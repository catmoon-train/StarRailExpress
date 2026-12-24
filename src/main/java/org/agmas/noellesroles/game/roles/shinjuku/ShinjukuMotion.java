package org.agmas.noellesroles.game.roles.shinjuku;

import net.minecraft.world.phys.Vec3;

/** 只接收方向意图，飞行高度、射程和冲刺预算由服务端决定。 */
final class ShinjukuMotion {
    private ShinjukuMotion() {}

    static Vec3 forward(float yaw) {
        double radians = Math.toRadians(yaw);
        return new Vec3(-Math.sin(radians), 0, Math.cos(radians));
    }

    static Vec3 direction(float yaw, int code) {
        Vec3 look = forward(yaw);
        if (code < 8 || code > 16) return look;
        int ahead = (code - 8) / 3 - 1, right = (code - 8) % 3 - 1;
        if (ahead == 0 && right == 0) return look;
        return look.scale(ahead).add(-look.z * right, 0, look.x * right).normalize();
    }

    /** 同层瞄脚时把终点托至躯干高度；从高台俯射时保留瞄准的下层落点，不强制平射。 */
    static Vec3 orbEnd(Vec3 eye, Vec3 look, float yaw, double range, double floor, int kind) {
        Vec3 end = eye.add(look.scale(range));
        double minY = Math.min(eye.y, floor + (kind == 18 ? 1.32 : 1.12));
        if (look.y >= 0 || end.y >= minY) return end;
        double fall = eye.y - minY;
        double run = Math.sqrt(Math.max(0, range * range - fall * fall));
        if (eye.y - floor > 3.0) {
            double aimed = (eye.y - floor) * look.horizontalDistance() / -look.y;
            run = Math.min(run, aimed);
        }
        return eye.add(forward(yaw).scale(run)).add(0, -fall, 0);
    }

    /** 每一击都有起步，近身收短，空挥不追踪。只沿出拳时的水平朝向前进。 */
    static double followThrough(int kind, Vec3 forward, Vec3 target) {
        double reach = switch (kind) {
            case 1 -> 2.25;
            case 2 -> 1.85;
            case 3 -> 2.85;
            case 4 -> 2.15;
            default -> 2.6;
        };
        double gap = target.horizontalDistance();
        if (Math.abs(target.y) > 1.65 || gap > 6.5 || forward.dot(target) < .86 * gap)
            return reach * .42;
        return Math.clamp(gap - 1.35, 0, reach);
    }

    /** 沿冲刺射线至圆形场界的剩余水平距离。 */
    static double room(Vec3 relative, Vec3 dir, double radius) {
        double along = relative.x * dir.x + relative.z * dir.z;
        return Math.max(0, Math.sqrt(Math.max(0, along * along + radius * radius - relative.horizontalDistanceSqr())) - along);
    }

    static final class Steps {
        private final int interval, refill;
        private int charges = 2, next, recover;
        Steps(boolean sukuna) {
            interval = sukuna ? 15 : 10;
            refill = sukuna ? 54 : 46;
        }
        int charges() { return charges; }
        boolean ready(int tick) { return tick >= next && charges > 0; }
        boolean spend(int tick) {
            if (!ready(tick)) return false;
            if (charges-- == 2) recover = tick + refill;
            next = tick + interval;
            return true;
        }
        void tick(int tick) {
            if (charges < 2 && tick >= recover) {
                charges++;
                recover = tick + refill;
            }
        }
    }
}
