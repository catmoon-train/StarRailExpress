package org.agmas.noellesroles.vehicle;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;


/** 车身和车轴使用模型本地坐标（+Z 车头，+X 左）；轮距、坐垫位置供双端共用。 */
public enum VehicleModel {
    SEDAN(1.90, 4.62, 1.64, .35, .84, 1.45, 5, .435, .60, .16, .95,
            new Tune(4, 85, 22, 6, 12, 34, 120, 60, 40, 8, 28)),
    PATROL(1.90, 4.62, 1.84, .35, .84, 1.45, 5, .435, .60, .16, .95,
            new Tune(4, 112, 28, 8, 15, 36, 165, 70, 55, 10, 34)),
    DAYUN(2.48, 7.8, 3.15, .54, 1.03, 2.55, 2, .55, 1.33, 2.23, 0,
            new Tune(2, 72, 15, 4, 9, 32, 440, 220, 160, 32, 30)),
    KART(1.36, 2.16, .98, .24, .56, .73, 1, 0, .32, -.23, 0,
            new Tune(1, 96, 18, 12, 17, 31, 65, 12, 12, 4, 21)),
    JEEP(2.02, 4.48, 1.96, .43, .88, 1.38, 4, .45, .82, .35, 1,
            new Tune(4, 91, 25, 7, 13, 40, 210, 90, 70, 14, 38)),
    VAN(1.94, 5.18, 2.21, .36, .83, 1.64, 6, .44, .78, 1.28, 1.16,
            new Tune(6, 78, 18, 5, 11, 35, 175, 75, 55, 12, 27)),
    BUS(2.54, 9.6, 3.18, .5, 1.06, 3.09, 14, .62, 1.23, 3.68, 1.20,
            new Tune(14, 68, 14, 3, 10, 39, 360, 180, 140, 26, 32)),
    HELICOPTER(2.08, 5.10, 2.70, 0, 0, 0, 4, .46, .77, 1.03, 1.23,
            new Tune(4, 138, 38, 8, 10, 42, 230, 150, 110, 24, 25)),
    TANK(3, 5.8, 2.63, .404, 1.205, 2.1, 2, .50, .57, 1.56, 1.88,
            new Tune(2, 54, 18, 4, 11, 36, 3400, 320, 260, 45, 42)),
    AETHER(3.5, 5.8, 5.6, .51, 1.17, 1.94, 2, .42, 3.54, 0, 0,
            new Tune(2, 126, 34, 14, 21, 36, 420, 260, 220, 22, 52)),
    BASTION(3.5, 5.8, 5.6, .51, 1.17, 1.94, 2, .42, 3.54, 0, 0,
            new Tune(2, 104, 30, 12, 22, 34, 610, 340, 280, 29, 62)),
    GUNSHIP(2.08, 5.10, 2.70, 0, 0, 0, 4, .46, .77, 1.03, 1.23,
            new Tune(4, 128, 36, 8, 11, 40, 365, 195, 150, 31, 32)),
    SPEEDBOAT(2.60, 6.6, 2.15, 0, 0, 1.68, 4, .52, 1.04, .55, 1.31,
            new Tune(4, 98, 19, 10, 12, 35, 195, 115, 85, 18, 34)),
    MOTORCYCLE(.91, 2.34, 1.47, .36, 0, .79, 1, 0, .85, -.21, 0,
            new Tune(1, 116, 12, 13, 19, 32, 85, 23, 18, 5, 29)),
    BICYCLE(.66, 1.92, 1.28, .345, 0, .602, 1, 0, .94, -.23, 0,
            new Tune(1, 32, 7, 5, 11, 37, 40, 1, 0, 0, 18)),
    TRAIN(2.40, 5, 3.32, .40, .73, 1.65, 14, .56, 1.24, 1.48, 5.65,
            new Tune(14, 88, 16, 5, 12, 14, 850, 360, 300, 30, 30)),
    SUBMARINE(2.80, 7.8, 3.30, 0, 0, 1.8, 4, .52, 1.04, 1.14, 1.35,
            new Tune(4, 54, 18, 8, 14, 32, 420, 190, 160, 24, 28));

    public record Tune(int seats, int speed, int reverse, int accel, int brake, int turn, int hp,
                       int tank, int initial, int consumption, int crash) {}
    private final Tune tune;
    public final String id;
    public final double width, length, height, seatX, cushion, frontSeat, rowSpacing, axle;
    private final double radius, track;
    public final int seats;
    private final AABB[] hull;

    VehicleModel(double width, double length, double height, double radius, double track, double axle,
                 int seats, double seatX, double cushion, double frontSeat, double rowSpacing, Tune tune) {
        this.width = width; this.length = length; this.height = height; this.radius = radius;
        this.track = track; this.axle = axle; this.seats = seats; this.seatX = seatX;
        this.cushion = cushion; this.frontSeat = frontSeat; this.rowSpacing = rowSpacing;
        this.tune = tune;
        id = name().toLowerCase(Locale.ROOT);
        hull = buildHull();
    }

    public static VehicleModel byId(String id) {
        for (var model : values()) if (model.id.equals(id)) return model;
        return SEDAN;
    }

    public boolean flying() { return this == HELICOPTER || this == GUNSHIP; }
    public boolean aquatic() { return this == SPEEDBOAT || this == SUBMARINE; }
    public boolean bike() { return this == MOTORCYCLE || this == BICYCLE; }
    public boolean mech() { return this == AETHER || this == BASTION; }
    /** 摩托车爆炸外圈起始伤害（低于载具默认的 20）。 */
    public static final int MOTORCYCLE_BLAST_DAMAGE = 8;
    /** 自行车耐久耗尽只报废，不进入自毁倒计时。 */
    public boolean selfDestructsOnDamage() { return this != BICYCLE; }
    public int wheels() { return flying() || aquatic() ? 0 : bike() ? 2 : this == TANK ? 10 : this == DAYUN ? 6 : 4; }
    public int doors() { return mech() || bike() || aquatic() || this == TRAIN || this == KART || this == TANK ? 0 : this == DAYUN ? 2 : 4; }
    /** 五次平滑曲线，用于开关门首尾缓动。 */
    public static float easeDoor(float t) {
        float c = Math.clamp(t, 0f, 1f);
        return c * c * c * (c * (c * 6f - 15f) + 10f);
    }
    public double wheelRadius() { return radius; }
    public double wheelbase() { return this == DAYUN ? 4.56 : 2 * axle; }
    public double stepHeight() { return aquatic() || this == TRAIN ? 0 : mech() || this == TANK ? 1.25 : this == JEEP ? 1.05 : this == KART ? .51 : flying() ? .05 : .63; }
    public String engine() {
        return switch (this) {
            case SEDAN -> "engine";
            case DAYUN, TRAIN -> "diesel";
            case HELICOPTER -> "rotor";
            case KART -> "kart";
            case SPEEDBOAT, SUBMARINE -> "boat_engine";
            case BICYCLE -> "bicycle_chain";
            case PATROL -> "patrol_engine";
            case JEEP -> "jeep_engine";
            case VAN -> "van_engine";
            case BUS -> "bus_engine";
            case TANK -> "tank_engine";
            case AETHER -> "aether_engine";
            case BASTION -> "bastion_engine";
            case GUNSHIP -> "gunship_engine";
            case MOTORCYCLE -> "motorcycle_engine";
        };
    }
    public Vec3 wheel(int i) {
        if (bike()) return new Vec3(0, radius, i == 0 ? axle : -axle);
        if (this == TANK) return new Vec3(i % 2 == 0 ? track : -track, .47, axle - i / 2 * 1.05);
        double z = i < 2 ? axle : this == DAYUN ? (i < 4 ? -1.4 : -2.62) : -axle;
        return new Vec3(i % 2 == 0 ? track : -track, radius, z);
    }
    public Vec3 seat(int index) {
        if (this == TANK && index == 1) return new Vec3(-.42, .67, -.32);
        if (this == TRAIN && index >= 2) return new Vec3(index % 2 == 0 ? seatX : -seatX, cushion - .89, -rowSpacing * (index / 2));
        boolean middle = seats == 5 && index == 4;
        double x = middle ? 0 : (index % 2 == 0 ? seatX : -seatX);
        return new Vec3(x, cushion - .89, frontSeat - rowSpacing * (middle ? 1 : index / 2));
    }
    public int doorForSeat(int i) { return i < 2 ? i : 2 + i % 2; }
    public int corner(Vec3 point) {
        return (point.x < 0 ? 1 : 0) + (doors() > 2 && point.z < (seats == 5 ? -.19 : frontSeat - .5 * rowSpacing) ? 2 : 0);
    }

    public int initial(VehicleSpec.Setting setting) {
        return switch (setting) {
            case POLICE -> this == PATROL ? 1 : 0;
            case SEATS -> tune.seats;
            case SPEED -> tune.speed;
            case REVERSE -> tune.reverse;
            case ACCEL -> tune.accel;
            case BRAKE -> tune.brake;
            case TURN -> tune.turn;
            case HEALTH -> tune.hp;
            case TANK -> tune.tank;
            case INITIAL -> tune.initial;
            case CONSUMPTION -> tune.consumption;
            case CRASH -> tune.crash;
            case FUEL -> this == KART || this == BICYCLE ? 0 : 1;
            case DAMAGE -> this == MOTORCYCLE ? MOTORCYCLE_BLAST_DAMAGE : setting.initial;
            default -> setting.initial;
        };
    }

    public boolean supports(VehiclePart part) {
        if (bike()) return switch (part) {
            case TYRE_FL, TYRE_RL, BRAKES, STEERING, LAMP_L, LAMP_R, TAIL -> true;
            case ENGINE, RESERVOIR, GLASS -> this == MOTORCYCLE;
            default -> false;
        };
        if (mech()) return switch (part) {
            case ENGINE, BRAKES, RESERVOIR, STEERING, TYRE_FL, TYRE_FR, TYRE_RL, TYRE_RR -> true;
            default -> false;
        };
        return switch (part) {
            case BAR -> this == PATROL;
            case TYRE_ML, TYRE_MR -> this == DAYUN;
            case TYRE_FL, TYRE_FR, TYRE_RL, TYRE_RR -> wheels() > 0 && this != TANK;
            case TRACK_L, TRACK_R, TURRET, CANNON -> this == TANK;
            case ROTOR, TAIL_ROTOR -> flying();
            case DOOR_FL, DOOR_FR -> doors() > 0;
            case DOOR_RL, DOOR_RR -> doors() > 2;
            default -> true;
        };
    }

    public int durability(VehiclePart part) {
        return Math.round(part.standard * switch (this) {
            case DAYUN -> 2.4f;
            case TANK -> 2.8f;
            case AETHER -> 2.1f;
            case BASTION -> 2.7f;
            case BUS, TRAIN, SUBMARINE -> 2f;
            case KART -> .65f;
            case JEEP -> 1.5f;
            case PATROL, VAN, HELICOPTER, SPEEDBOAT -> 1.2f;
            case GUNSHIP -> 1.65f;
            case BICYCLE -> .5f;
            case MOTORCYCLE -> .85f;
            default -> 1f;
        });
    }

    AABB[] hull() { return hull; }
    private static AABB box(double half, double y, double z, double maxY, double end) {
        return new AABB(-half, y, z, half, maxY, end);
    }
    // 车头、乘员舱、尾部和桨毂分层，镜片、雨刷、开启的门不参与道路碰撞。
    private AABB[] buildHull() {
        double w = width / 2, l = length / 2;
        return switch (id) {
            case "motorcycle" -> new AABB[]{box(.17, 0, -l, radius*2, l),
                    box(.34, .12, -.86, .80, .37), box(.25, .80, -1.04, 1.15, .92),
                    box(.45, 1.15, .33, height, .61)};
            case "bicycle" -> new AABB[]{box(.14, 0, -l, radius*2, l),
                    box(.14, .20, -.90, 1.04, .69), box(.10, .69, .29, 1.10, .96),
                    box(.20, 1.10, .35, 1.16, .61), box(.33, 1.15, .43, 1.28, .56)};
            case "submarine" -> new AABB[]{box(.77, 0, -2.94, .46, 2.82), box(w, .46, -2.78, 1.86, 2.62),
                    box(1.11, 1.86, -2.26, 2.38, 2.52), box(.94, .42, 2.6, 2.12, 3.35),
                    box(.57, .70, 3.35, 1.72, l), box(.69, .40, -l, 1.76, -2.78), box(.52, 2.36, -1.6, height, -.48)};
            case "train" -> new AABB[]{box(.91, 0, -2.13, .68, 2.13), box(w, .60, -2.29, 3.06, 2.29),
                    box(1.01, .61, -l, 2.97, l), box(1.04, 3.06, -2.28, height, 2.28)};
            case "speedboat" -> new AABB[]{box(.82, 0, -2.81, .67, 2.15),
                    box(1.10, .37, -2.96, 1.16, -2.0), box(1.08, 1.16, -2.96, 1.48, -2.0),
                    box(1.27, .37, -2.0, 1.16, -1.0), box(1.27, 1.16, -2.0, 1.45, -.04),
                    box(1.30, .37, -1.0, 1.16, 1.0), box(1.24, .37, 1.0, 1.16, 2.06),
                    box(.99, .37, 2.06, 1.16, 2.78), box(.90, 1.16, 2.06, 1.72, 2.78),
                    box(.36, .64, 2.78, 1.72, l), box(.82, 1.45, -2.0, 1.65, -.04),
                    box(1.30, 1.16, -.04, 1.45, 1.56), box(1.17, 1.45, 0.0, 1.80, 1.56),
                    box(1.12, 1.80, 0.0, height, 1.56), box(.90, .14, -l, 1.34, -2.96)};
            case "aether", "bastion" -> new AABB[]{box(1.05, 0, -.83, 2.65, .99),
                    box(1.32, 2.45, -1.05, 4.65, .97), box(w, 3.3, -.79, 4.79, .86),
                    box(.66, 4.64, -.58, height, .62)};
            case "tank" -> new AABB[]{
                    new AABB(.91, 0, -2.57, 1.49, .95, 2.57), new AABB(-1.49, 0, -2.57, -.91, .95, 2.57),
                    box(.82, .17, -l, .48, l), box(1.5, .48, -l, 1.52, l),
                    box(1.16, 1.51, -1.75, 2.30, .97), box(.84, 2.29, -1.21, height, .48)};
            case "sedan", "patrol" -> new AABB[]{box(.94, 0, -1.87, 1, 1.87), box(.85, .22, -l, .95, -1.87),
                    box(.85, .22, 1.87, .86, id.equals("patrol") ? 2.41 : l), box(.79, 1, -1.33, 1.55, .74),
                    box(.73, 1.55, -.94, 1.64, .23), box(.64, 1.62, -.32, height, -.08)};
            case "dayun" -> new AABB[]{
                    new AABB(.82, 0, 2.00, 1.22, 1.10, 3.10), new AABB(-1.22, 0, 2.00, -.82, 1.10, 3.10),
                    new AABB(.80, 0, -1.98, 1.24, 1.10, -.84), new AABB(-1.24, 0, -1.98, -.80, 1.10, -.84),
                    new AABB(.80, 0, -3.20, 1.24, 1.10, -2.06), new AABB(-1.24, 0, -3.20, -.80, 1.10, -2.06),
                    new AABB(.82, .45, -1.10, 1.24, 1.10, .99), new AABB(-1.24, .45, -1.10, -.82, 1.10, .99),
                    box(.60, .18, -3.25, 1.43, 1.22), box(w, 1.22, -l, 1.43, 1.22),
                    box(1.18, .18, -l, 1.22, -3.19), box(w, .42, 1.22, height, l),
                    new AABB(-w, 1.43, -l, -1.08, 2.4, 1.22), new AABB(1.08, 1.43, -l, w, 2.4, 1.22),
                    box(w, 1.43, -l, 2.4, -3.65), box(w, 1.43, 1.12, 2.4, 1.23)};
            case "kart" -> new AABB[]{box(w, 0, -.98, .53, .98), box(.47, .11, -l, .50, l), box(.39, .53, -.61, height, .37)};
            case "jeep" -> new AABB[]{box(w, 0, -1.84, 1.12, 1.84), box(.93, .32, -l, 1.14, l), box(.92, 1.12, -1.97, height, .79)};
            case "van" -> new AABB[]{
                    new AABB(.73, 0, 1.25, .95, .74, 2.02), new AABB(-.95, 0, 1.25, -.73, .74, 2.02),
                    new AABB(.73, 0, -2.02, .95, .74, -1.25), new AABB(-.95, 0, -2.02, -.73, .74, -1.25),
                    box(.87, .22, -2.58, .31, l), box(.94, .30, -l, 2.04, l), box(.86, 2.04, -2.52, height, 2.54)};
            case "helicopter", "gunship" -> {
                AABB[] cabin = {box(.94, 0, -1.52, .42, 1.72), box(w, .35, -1.6, 2.15, 1.92),
                        box(.81, .55, 1.92, 1.76, l), box(.30, 1.1, -4.83, 1.82, -1.6), box(.42, .95, -5.25, height, -4.52),
                        box(.49, 2.15, -.65, 2.6, .54)};
                if (id.equals("helicopter")) yield cabin;
                AABB[] armed = java.util.Arrays.copyOf(cabin, cabin.length + 2);
                armed[cabin.length] = box(1.63, .41, -.37, 1.06, 1.36);
                armed[cabin.length + 1] = box(.42, .2, 1.84, .93, 2.68);
                yield armed;
            }
            default -> new AABB[]{box(w, 0, -axle - radius, 1, axle + radius), box(w, .3, -l, height - .18, l), box(w - .09, height - .18, -l + .16, height, l - .24)};
        };
    }
}
