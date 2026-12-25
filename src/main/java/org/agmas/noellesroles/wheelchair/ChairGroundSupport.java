package org.agmas.noellesroles.wheelchair;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** 服务端地形支撑和装配预览共用的支撑面。所有高度均相对实体脚底。 */
public final class ChairGroundSupport {
    private static final double AXLE = .20;
    private static final double TRAVEL = .04;
    // 原版碰撞箱可能被轮间凸起抬高。给车身留出轴心以下的净空，不扩大单轮悬挂行程。
    private static final double CLEARANCE = AXLE - .04;
    private static final double MAX_TILT = .34;
    private static final double MAX_LIFT = .60;

    private record Foot(String id, Vec3 axle, double ground, double bottom, double required) {}
    private final ArrayList<Foot> feet = new ArrayList<>();
    private double totalLoad;
    private final Map<String, Double> offsets = new HashMap<>();

    public static boolean runningGear(ChairData.ModuleDefinition def) {
        return def != null && (def.behavior().equals("wheel") || def.behavior().equals("track"));
    }

    /** 轮轴使用统一基准，履带挂点沿用底边。悬空轮仍需保持轮轴位置。 */
    static Vec3 axle(Vec3 point, ChairData.ModuleDefinition def) {
        return def.behavior().equals("wheel") ? point.add(0, AXLE, 0) : point;
    }

    public static double centerOffset(ChairData.ModuleDefinition def, double size) {
        return def != null && def.behavior().equals("wheel") ? AXLE - size * .5 : 0;
    }

    public void add(String id, Vec3 point, ChairData.ModuleDefinition def, double ground) {
        if (!Double.isFinite(ground)) return;
        boolean wheel = def.behavior().equals("wheel");
        Vec3 axle = axle(point, def);
        double bottom = ground + (wheel ? def.radius() : 0);
        double required = bottom - axle.y;
        if (required < -MAX_LIFT || required > MAX_LIFT + TRAVEL) return;
        feet.add(new Foot(id, axle, ground, bottom, required));
    }

    /** 只采样接触带下方实际覆盖的碰撞子盒，避免楼梯上半格或侧墙误支撑。 */
    void probe(ModularWheelchairEntity chair, String id, Vec3 point, ChairData.ModuleDefinition def) {
        if (!chair.onGround() && chair.getDeltaMovement().y > 0) return;
        // 沿上刻倾斜后的轮轴投影探测，避免在台阶边缘仍用水平车体的坐标。
        Vec3 axle = axle(point, def);
        Vec3 pos = chair.bodyPose(1).world(chair.position(), chair.getYRot(), axle);
        double half = def.behavior().equals("track") ? .16 : .085;
        double base = chair.getY();
        var box = new AABB(pos.x - half, base - MAX_LIFT - .01, pos.z - half,
            pos.x + half, base + MAX_LIFT + .01, pos.z + half);
        double ground = Double.NEGATIVE_INFINITY;
        for (var shape : chair.level().getBlockCollisions(chair, box)) {
            for (var part : shape.toAabbs()) {
                if (part.maxY <= base + MAX_LIFT && part.intersects(box))
                    ground = Math.max(ground, part.maxY - base);
            }
        }
        // 允许轮组先于底盘触地，但不把下降途中尚未到达的路面算作支撑。
        if (chair.onGround() || ground >= -1e-4) add(id, point, def, ground);
    }

    // 在不穿过支撑点的条件下，寻找支撑点中心最低的平面。
    // 同高解优先保持水平，防止三大一小时为了够到小轮而跷起另一角。
    private double score(double x, double z, double cx, double cz) {
        if (x*x + z*z > MAX_TILT * MAX_TILT) return Double.POSITIVE_INFINITY;
        double h = Double.NEGATIVE_INFINITY;
        for (var f : feet)
            h = Math.max(h, f.required - x * (f.axle.x - cx) - z * (f.axle.z - cz));
        return h + .025 * (x*x + z*z);
    }

    private boolean coplanarHorizontally() {
        double first = feet.getFirst().required;
        for (var foot : feet) if (Math.abs(first - foot.required) > 1e-5) return false;
        return true;
    }

    public ChairBodyPose solve() {
        offsets.clear();
        totalLoad = 0;
        if (feet.isEmpty()) return ChairBodyPose.LEVEL;
        double x = 0, z = 0;
        if (feet.size() == 2) {
            // 两点只确定沿连线的坡度，垂直于连线的方向自动平衡。
            var a = feet.get(0);
            var b = feet.get(1);
            Vec3 axis = b.axle.subtract(a.axle).multiply(1, 0, 1);
            double span = axis.length();
            if (span > 1e-5) {
                double slope = Math.clamp((b.required - a.required) / span, -MAX_TILT, MAX_TILT);
                x = axis.x * slope / span;
                z = axis.z * slope / span;
            }
        } else if (feet.size() > 2 && !coplanarHorizontally()) {
            double cx = 0, cz = 0;
            for (var f : feet) { cx += f.axle.x; cz += f.axle.z; }
            cx /= feet.size();
            cz /= feet.size();
            double best = score(0, 0, cx, cz);
            // 固定九轮细化，开销随轮数线性增加，支持任意挂点布局。
            for (double step = .16; step > .0005; step *= .5) {
                double ox = x, oz = z;
                for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
                    if (i == 0 && j == 0) continue;
                    double nx = ox + i * step, nz = oz + j * step;
                    double cost = score(nx, nz, cx, cz);
                    if (cost < best) { best = cost; x = nx; z = nz; }
                }
            }
        }
        double up = Math.sqrt(1 - x*x - z*z);
        double height = Double.NEGATIVE_INFINITY;
        double road = Double.NEGATIVE_INFINITY;
        for (var f : feet) {
            double tilt = x * f.axle.x + z * f.axle.z;
            height = Math.max(height, f.bottom - tilt - up * f.axle.y);
            road = Math.max(road, f.ground - tilt);
        }
        // 只补偿轮下路面相对碰撞箱的落差，避免平地上人为抬高的轮子被吸到地面。
        double lowerBound = Math.clamp(road, -CLEARANCE, 0.0);
        var pose = new ChairBodyPose((float)Math.clamp(height, lowerBound, MAX_LIFT), (float)x, (float)z);
        for (var f : feet) {
            double correction = (f.bottom - pose.transform(f.axle).y) / up;
            if (Math.abs(correction) <= TRAVEL + 1e-5) {
                if (Math.abs(correction) < .001) correction = 0;
                offsets.put(f.id, correction);
                totalLoad += springLoad(correction);
            }
        }
        // 真正托底时不继续向下压车体，也不凭空提供牵引力。
        return offsets.isEmpty() && pose.height() < 0 ? ChairBodyPose.LEVEL : pose;
    }

    // 底盘被凸起托住时，允许驾驶员前后挪车。探测点必须分居车身两侧或前后，
    // 且轮下有相近高度的路面。此判断不改变接地、载荷、悬挂或履带越阶能力。
    boolean canRock(java.util.function.Predicate<String> driven) {
        if (!offsets.isEmpty() || feet.size() < 2) return false;
        for (var a : feet) {
            if (!nearRoad(a) || !driven.test(a.id)) continue;
            for (var b : feet) {
                if (!nearRoad(b) || Math.abs(a.ground - b.ground) > CLEARANCE) continue;
                if (opposite(a.axle.x, b.axle.x) || opposite(a.axle.z, b.axle.z)) return true;
            }
        }
        return false;
    }

    private static boolean nearRoad(Foot f) {
        // 仅接受正常安装高度附近的行走件，排除挂在车身高处的备用轮。
        return f.ground >= -MAX_LIFT && f.ground < -CLEARANCE
            && f.required - f.ground >= -TRAVEL;
    }

    private static boolean opposite(double a, double b) {
        return Math.min(a, b) < -.1 && Math.max(a, b) > .1;
    }

    // 悬挂伸长时减小该轮承担的载荷，归一化后所有接地轮的平均系数为 1。
    private static double springLoad(double offset) { return Math.max(.05, 1 + offset / TRAVEL); }

    public float loadFactor(String id) {
        return grounded(id) ? (float)(springLoad(travel(id)) * offsets.size() / totalLoad) : 0;
    }

    boolean supportsBase() {
        for (var foot : feet) {
            if (grounded(foot.id) && Math.abs(foot.ground) < 1e-4) return true;
        }
        return false;
    }

    public boolean grounded(String id) { return offsets.containsKey(id); }
    public double travel(String id) { return offsets.getOrDefault(id, 0.0); }
}
