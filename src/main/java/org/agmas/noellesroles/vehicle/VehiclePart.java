package org.agmas.noellesroles.vehicle;

import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/** 旧枚举序号写入了 v1 生成指令，新增部件只追加。 */
public enum VehiclePart {
    TYRE_FL(18), TYRE_FR(18), TYRE_RL(18), TYRE_RR(18),
    DOOR_FL(30), DOOR_FR(30), DOOR_RL(30), DOOR_RR(30),
    ENGINE(52), RESERVOIR(35), BRAKES(30), STEERING(32),
    LAMP_L(12), LAMP_R(12), TAIL(18), BAR(18), GLASS(22),
    TYRE_ML(18), TYRE_MR(18), ROTOR(60), TAIL_ROTOR(32),
    TRACK_L(38), TRACK_R(38), TURRET(65), CANNON(42);

    public final int standard;
    public final String key;
    public static final VehiclePart[] WHEELS = {TYRE_FL, TYRE_FR, TYRE_RL, TYRE_RR};
    public static final VehiclePart[] DOORS = {DOOR_FL, DOOR_FR, DOOR_RL, DOOR_RR};

    VehiclePart(int standard) {
        this.standard = standard;
        this.key = name().toLowerCase(Locale.ROOT);
    }

    public int bit() { return 1 << ordinal(); }
    public static VehiclePart wheel(VehicleModel m, int i) {
        if (m.bike()) return i == 0 ? TYRE_FL : TYRE_RL;
        if (m == VehicleModel.TANK) return i % 2 == 0 ? TRACK_L : TRACK_R;
        if (m == VehicleModel.DAYUN && (i == 2 || i == 3)) return i == 2 ? TYRE_ML : TYRE_MR;
        return WHEELS[i >= 4 ? i - 2 : i];
    }

    static VehiclePart at(Vec3 p, VehicleModel m) {
        if (m == VehicleModel.TANK) {
            if (p.y > 1.54) return TURRET;
            if (p.y < .92 && Math.abs(p.x) > .93) return p.x > 0 ? TRACK_L : TRACK_R;
            if (p.z < -1.25) return p.x > 0 ? ENGINE : RESERVOIR;
        }
        if (m.flying()) {
            if (p.z < -4.4) return TAIL_ROTOR;
            if (p.y >= 2.27) return ROTOR;
            if (p.z < -1.2) return RESERVOIR;
            if (p.y > 1.8) return ENGINE;
        }
        if (m == VehicleModel.PATROL && p.y > 1.64) return BAR;
        if (m == VehicleModel.KART && p.z < -.45) return ENGINE;
        double z = p.z / (m.length / 2), x = Math.abs(p.x) / (m.width / 2);
        if (z > .81 && x > .5 && p.y > m.cushion * .75) return p.x > 0 ? LAMP_L : LAMP_R;
        if (z < -.86 && p.y > m.cushion * .8) return TAIL;
        if (z > .4 && p.y < m.cushion * .8) return BRAKES;
        if (z > .9 && x < .28 && p.y < m.cushion * 1.28) return STEERING;
        if (z > .35 && p.y < m.cushion + .48) return ENGINE;
        if (z < -.44 && p.y < m.cushion + .48) return RESERVOIR;
        return null;
    }
}
