package org.agmas.noellesroles.vehicle;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/** 坐标与模型一致：车头 +Z，左侧 +X。每个轮胎和车门独立结算。 */
public enum VehiclePart {
    TYRE_FL(18), TYRE_FR(18), TYRE_RL(18), TYRE_RR(18),
    DOOR_FL(30), DOOR_FR(30), DOOR_RL(30), DOOR_RR(30),
    ENGINE(52), RESERVOIR(35), BRAKES(30), STEERING(32),
    LAMP_L(12), LAMP_R(12), TAIL(18), BAR(18), GLASS(22);

    public final int standard;
    public final String key;
    public static final VehiclePart[] WHEELS = {TYRE_FL, TYRE_FR, TYRE_RL, TYRE_RR};
    public static final VehiclePart[] DOORS = {DOOR_FL, DOOR_FR, DOOR_RL, DOOR_RR};

    VehiclePart(int standard) {
        this.standard = standard;
        this.key = name().toLowerCase(Locale.ROOT);
    }

    public int bit() {
        return 1 << ordinal();
    }

    public static int corner(Vec3 point) {
        return (point.x < 0 ? 1 : 0) + (point.z < -0.19 ? 2 : 0);
    }

    public static VehiclePart at(Vec3 p, boolean police) {
        double x = Math.abs(p.x);
        if (police && p.y > 1.64 && Math.abs(p.z + .2) < .15 && x < .65) return BAR;
        if (x > .96 && p.y >= .37 && Math.abs(p.z) < 1.09) return DOORS[corner(p)];
        if (p.y < .74 && x > .61 && Math.abs(Math.abs(p.z) - 1.45) < .41) return WHEELS[corner(p)];
        if (p.z > 1.91 && x > .47 && p.y > .52) return p.x > 0 ? LAMP_L : LAMP_R;
        if (p.z < -1.95 && p.y > .55) return TAIL;
        if (p.y < .52 && p.z > .65) return BRAKES;
        if (p.z > 2.2 && x < .24 && p.y <= .76) return STEERING;
        if (p.z > .76 && p.y <= 1.04) return ENGINE;
        if (p.z < -1.23 && p.y <= 1.04) return RESERVOIR;
        if (x > .68 && p.z < .82 && p.z > -1.09 && p.y < 1.54) return DOORS[corner(p)];
        if (p.y >= 1 && p.y < 1.54 && (p.z > .2 || p.z < -.83)) return GLASS;
        if (p.z > .05 && p.z < .82 && p.y <= 1.04) return STEERING;
        return null;
    }

    private static final AABB FLOOR = new AABB(-.935, .25, -2.31, .935, .395, 2.31);
    private static final AABB FRONT = new AABB(-.935, .39, .8, .935, 1, 2.31);
    private static final AABB REAR = new AABB(-.935, .39, -2.31, .935, 1, -1.07);
    private static final AABB ROOF = new AABB(-.74, 1.54, -.95, .74, 1.64, .24);
    private static final AABB BEACON = new AABB(-.64, 1.64, -.325, .64, 1.835, -.08);
    private static final AABB[] PANELS = new AABB[4];
    private static final Vec3[] HINGES = new Vec3[4];
    private static final AABB[] TYRES = new AABB[4];
    static {
        for (int i = 0; i < 4; i++) {
            Vec3 center = new Vec3((i % 2 == 0 ? 1 : -1) * .84, .35, i < 2 ? 1.45 : -1.45);
            TYRES[i] = new AABB(center, center).inflate(.13, .35, .35);
            double x = i % 2 == 0 ? .90 : -.90;
            double front = i < 2 ? .797 : -.202;
            HINGES[i] = new Vec3(x, 0, front);
            PANELS[i] = new AABB(x - .048, .37, i < 2 ? -.174 : -1.066, x + .048, 1.53, front);
        }
    }

    /** 只返回射线上的首个交点；不把旋转后外包围盒的空角算成车体。 */
    public static Vec3 clip(Vec3 from, Vec3 to, boolean police, int broken, int flags) {
        Vec3 best = FLOOR.clip(from, to).orElse(null);
        best = nearer(FRONT, from, to, best);
        best = nearer(REAR, from, to, best);
        best = nearer(ROOF, from, to, best);
        if ((broken & GLASS.bit()) == 0) {
            best = glass(from, to, best, .822, .231);
            best = glass(from, to, best, -1.422, -.933);
        }
        if (police) best = nearer(BEACON, from, to, best);
        for (int i = 0; i < 4; i++) {
            best = nearer(TYRES[i], from, to, best);
            if ((flags & 1 << i) == 0) {
                best = nearer(PANELS[i], from, to, best);
            } else {
                // 将射线绕铰链逆转到关门坐标系，不把敞开的门洞当成实体。
                Vec3 hinge = HINGES[i];
                float angle = (float) Math.toRadians(i % 2 == 0 ? 65 : -65);
                Vec3 a = from.subtract(hinge).yRot(angle).add(hinge);
                Vec3 b = to.subtract(hinge).yRot(angle).add(hinge);
                Vec3 hit = PANELS[i].clip(a, b).orElse(null);
                if (hit != null && (best == null || a.distanceToSqr(hit) < from.distanceToSqr(best))) {
                    best = hit.subtract(hinge).yRot(-angle).add(hinge);
                }
            }
        }
        return best;
    }

    private static Vec3 glass(Vec3 from, Vec3 to, Vec3 best, double base, double top) {
        double slope = (top - base) / .55;
        double depth = to.z - from.z - slope * (to.y - from.y);
        if (Math.abs(depth) < 1e-8) return best;
        double t = (base + slope * (from.y - 1) - from.z) / depth;
        if (t < 0 || t > 1) return best;
        Vec3 hit = from.lerp(to, t);
        if (hit.y < 1 || hit.y > 1.55 || Math.abs(hit.x) > .85 - .27 * (hit.y - 1)) return best;
        return best == null || from.distanceToSqr(hit) < from.distanceToSqr(best) ? hit : best;
    }

    private static Vec3 nearer(AABB box, Vec3 from, Vec3 to, Vec3 best) {
        Vec3 hit = box.clip(from, to).orElse(null);
        return hit != null && (best == null || from.distanceToSqr(hit) < from.distanceToSqr(best)) ? hit : best;
    }
}
