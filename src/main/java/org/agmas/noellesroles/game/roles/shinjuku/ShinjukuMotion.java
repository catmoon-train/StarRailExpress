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

    /** 空挥只垫步。命中后的下一拳可以多跨一步，但不能转身吸人或跨楼层追击。 */
    static boolean inFront(Vec3 forward, Vec3 target) {
        double gap = target.horizontalDistance();
        return gap > .05 && gap <= 7.25 && Math.abs(target.y) <= 1.75 && forward.dot(target) >= .87 * gap;
    }

    static double followThrough(int kind, Vec3 forward, Vec3 target, boolean chase) {
        double reach = switch (kind) {
            case 1 -> 2.65;
            case 2 -> 2.35;
            case 3 -> 3.15;
            case 4 -> 2.58;
            default -> 3.0;
        };
        if (!inFront(forward, target)) return Math.min(1.12, reach * .42);
        return Math.clamp(target.horizontalDistance() - 1.15, 0, reach + (chase ? .85 : 0));
    }

    /** 每次采样最多向对手侧修正约十度，方向始终由当前面向主导。 */
    static Vec3 pursuit(Vec3 forward, Vec3 target) {
        if (!inFront(forward, target)) return forward;
        return forward.lerp(target.multiply(1, 0, 1).normalize(), .35).normalize();
    }

    /** 拳、肘、膝、踢与黑闪分别给出水平冲量和挑空量，防守能卸力。 */
    static Vec3 recoil(int kind, Vec3 target, Vec3 facing, boolean guarded) {
        Vec3 axis = target.horizontalDistanceSqr() > .01 ? target.multiply(1,0,1).normalize() : facing;
        double force = switch (kind) {
            case 1 -> .36;
            case 2 -> .43;
            case 3 -> .49;
            case 4 -> .89;
            default -> 1.05;
        };
        if (guarded) return axis.scale(force * .24).add(0, .025, 0);
        double lift = switch (kind) { case 3 -> .265; case 4 -> .22; case 5 -> .285; default -> .097; };
        double lateral = kind == 2 ? .095 : 0;
        return axis.scale(force).add(-axis.z * lateral, lift, axis.x * lateral);
    }

    /** 沿冲刺射线至圆形场界的剩余水平距离。 */
    static double room(Vec3 relative, Vec3 dir, double radius) {
        double along = relative.x * dir.x + relative.z * dir.z;
        return Math.max(0, Math.sqrt(Math.max(0, along * along + radius * radius - relative.horizontalDistanceSqr())) - along);
    }

    /** 冲刺跟随本人转头，保留按下时的侧移方向，不自动锁定敌人。 */
    static Vec3 steer(Vec3 current, Vec3 desired, boolean red) {
        double angle = Math.atan2(current.x * desired.z - current.z * desired.x, current.dot(desired));
        double limit = Math.toRadians(red ? 10 : 17);
        return current.yRot((float)-Math.clamp(angle, -limit, limit)).normalize();
    }

    static double dashRange(boolean red, Vec3 direction, Vec3 target) {
        double range = red ? 8.4 : 9.6;
        double gap = target.horizontalDistance();
        // 宿傩正面接敌留出拳距；侧移和贴身突围时允许穿过对方身侧。
        if (red && gap > 2 && Math.abs(target.y) < 1.75 && direction.dot(target) > gap*.97)
            return Math.min(range, gap-1.25);
        return range;
    }

    /** 前段爆发、末段收速。每一刻按剩余路程分配，不受回包延迟拖长。 */
    static double dashSpeed(double left, int remaining, boolean red) {
        double weight = red ? 1.45 : 1.15;
        return left * (1 + weight*(remaining-1)) / (remaining * (1 + weight*(remaining-1)/2));
    }

    static final class Steps {
        private final int interval, refill;
        private int charges = 3, next, recover;
        Steps(boolean sukuna) {
            interval = sukuna ? 8 : 6;
            refill = sukuna ? 40 : 35;
        }
        int charges() { return charges; }
        boolean ready(int tick) { return tick >= next && charges > 0; }
        boolean spend(int tick) {
            if (!ready(tick)) return false;
            if (charges-- == 3) recover = tick + refill;
            next = tick + interval;
            return true;
        }
        void parry() { charges = Math.min(3, charges + 1); }
        void tick(int tick) {
            if (charges < 3 && tick >= recover) {
                charges++;
                recover = tick + refill;
            }
        }
    }
}
