package org.agmas.noellesroles.vehicle;

import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.block.Blocks;
import org.agmas.noellesroles.vehicle.VehicleImpact.Surface;
import org.agmas.noellesroles.vehicle.track.RaceTrack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/** 外包围只用于取候选。沿世界 X/Z 及车身左右、前后四根轴做分离轴检测。 */
public final class VehicleCollision {
    private static final double EPS = 1e-6;
    private record Pose(Vec3 at, double c, double s) {
        Pose(Vec3 at, float yaw) { this(at, Math.cos(Math.toRadians(yaw)), Math.sin(Math.toRadians(yaw))); }
        Pose move(Vec3 delta) { return new Pose(at.add(delta), c, s); }
        Box box(AABB b) {
            double x = (b.minX + b.maxX) / 2, z = (b.minZ + b.maxZ) / 2;
            return new Box(at.x + c*x - s*z, at.z + s*x + c*z, at.y + b.minY, at.y + b.maxY,
                    b.getXsize()/2, b.getZsize()/2, c, s, Surface.VEHICLE);
        }
    }
    private record Box(double x, double z, double bottom, double top, double w, double l, double c, double s, Surface surface) {
        AABB bounds() {
            double dx = w * Math.abs(c) + l * Math.abs(s), dz = l * Math.abs(c) + w * Math.abs(s);
            return new AABB(x - dx, bottom, z - dz, x + dx, top, z + dz);
        }
        boolean overlaps(Box b) {
            if (bottom >= b.top - EPS || b.bottom >= top - EPS) return false;
            double cos = Math.abs(c*b.c + s*b.s), sin = Math.abs(s*b.c - c*b.s);
            double dx = b.x-x, dz = b.z-z;
            return Math.abs(c*dx + s*dz) < w + b.w*cos + b.l*sin - EPS
                    && Math.abs(c*dz - s*dx) < l + b.l*cos + b.w*sin - EPS
                    && Math.abs(b.c*dx + b.s*dz) < b.w + w*cos + l*sin - EPS
                    && Math.abs(b.c*dz - b.s*dx) < b.l + l*cos + w*sin - EPS;
        }
    }

    public static AABB bounds(VehicleModel model, Vec3 pos, float yaw) {
        Pose pose = new Pose(pos, yaw);
        return bounds(model.hull(), pose);
    }

    static AABB bounds(VehicleEntity car) {
        return bounds(car.hull(), new Pose(car.position(), car.getYRot()));
    }

    private static AABB bounds(AABB[] hull, Pose pose) {
        AABB result = pose.box(hull[0]).bounds();
        for (int i = 1; i < hull.length; i++) result = result.minmax(pose.box(hull[i]).bounds());
        return result;
    }

    private final VehicleEntity car;
    private final AABB[] hull;
    private final List<Box> obstacles = new ArrayList<>();
    private Surface blocker;
    private static final Pose WORLD = new Pose(Vec3.ZERO, 0);
    private VehicleCollision(VehicleEntity car, AABB region) {
        this(car, region, car.hull(), car.model());
    }
    private VehicleCollision(VehicleEntity car, AABB region, AABB[] hull, VehicleModel model) {
        this.hull = hull;
        this.car = car;
        var level = car.level();
        // 在原版遍历器仍持有方块坐标时记录材质；栅栏的碰撞体会伸到上一格。
        record Obstacle(VoxelShape shape, Surface surface) {}
        new BlockCollisions<>(level, car, region, false, (pos, shape) -> {
            var state = level.getBlockState(pos);
            Surface surface = model == VehicleModel.SPEEDBOAT && state.is(Blocks.LILY_PAD) ? Surface.CLEAR
                    : RaceTrack.isRubber(state) ? Surface.RUBBER : Surface.WALL;
            return new Obstacle(shape, surface);
        }).forEachRemaining(obstacle -> {
            if (obstacle.surface != Surface.CLEAR) obstacle.shape.forAllBoxes((x,y,z,u,v,w) -> obstacles.add(
                    new Box((x+u)*.5, (z+w)*.5, y,v,(u-x)*.5,(w-z)*.5,1,0,obstacle.surface)));
        });
        for (VehicleEntity other : level.getEntitiesOfClass(VehicleEntity.class, region.inflate(5),
                e -> e.rootCar() != car.rootCar() && e.isAlive())) {
            if (!region.intersects(other.getBoundingBox())) continue;
            Pose pose = new Pose(other.position(), other.getYRot());
            for (AABB part : other.hull()) obstacles.add(pose.box(part));
        }
    }

    // 既有车辆重启不应被桨尖的旧重叠锁死；生成仍走严格 fits。
    static boolean canStartRotor(VehicleEntity car) {
        Vec3 pos = car.position();
        var scene = new VehicleCollision(car, disc(pos));
        for (Box wall : scene.obstacles) if (rotorDistance(pos, wall) < 1.05 * 1.05) return false;
        return true;
    }

    public static boolean fits(VehicleEntity car, VehicleModel model) {
        var bounds = bounds(model, car.position(), car.getYRot());
        if (model.flying()) bounds = bounds.minmax(disc(car.position()));
        return new VehicleCollision(car, bounds, model.hull(), model).free(model, new Pose(car.position(), car.getYRot()));
    }

    static boolean canTransform(VehicleEntity car) {
        Pose pose = new Pose(car.position(), car.getYRot());
        AABB[] target = MechControl.targetHull(car);
        AABB region = bounds(target, pose);
        if (!new VehicleCollision(car, region, target, car.model()).free(car.model(), pose)) return false;
        Box[] boxes = new Box[target.length];
        for (int i = 0; i < target.length; i++) boxes[i] = pose.box(target[i]);
        return car.level().getEntities(car, region, e -> {
            if (!(e instanceof net.minecraft.world.entity.LivingEntity)
                    || !e.isAlive() || e.isSpectator() || car.hasPassenger(e)) return false;
            Box body = WORLD.box(e.getBoundingBox());
            for (Box part : boxes) if (part.overlaps(body)) return true;
            return false;
        }).isEmpty();
    }

    private static AABB disc(Vec3 p) {
        return new AABB(p.x - 4.6, p.y + 2.51, p.z - 4.6, p.x + 4.6, p.y + 2.65, p.z + 4.6);
    }

    private static double rotorDistance(Vec3 p, Box wall) {
        if (wall.top <= p.y + 2.51 || wall.bottom >= p.y + 2.65) return Double.POSITIVE_INFINITY;
        double dx = p.x - wall.x, dz = p.z - wall.z;
        double x = Math.max(0, Math.abs(dx*wall.c + dz*wall.s) - wall.w);
        double z = Math.max(0, Math.abs(dz*wall.c - dx*wall.s) - wall.l);
        return x*x + z*z;
    }

    static Surface trainObstruction(VehicleEntity head, Vec3 at, float yaw) {
        var model = VehicleModel.TRAIN;
        var pose = new Pose(at, yaw);
        var scene = new VehicleCollision(head, bounds(model.hull(), pose), model.hull(), model);
        return scene.free(model, pose) ? Surface.CLEAR : scene.blocker;
    }

    private boolean free(VehicleModel model, Pose pose) { return free(model, pose, null); }

    // 二分中只记录最后一次未通过的检测，即真正限制该轴位移的碰撞体。
    private boolean blocked(Surface surface) {
        blocker = surface;
        return false;
    }

    // 区块补载或存档恢复后桨盘可能已搭在墙边。只允许维持或减少原有接触，不得进入新的障碍。
    private boolean free(VehicleModel model, Pose pose, Pose from) {
        if (model.flying()) for (Box wall : obstacles) {
            double d = rotorDistance(pose.at, wall);
            if (d < 4.6*4.6 && (from == null || d + EPS < rotorDistance(from.at, wall))) return blocked(wall.surface);
        }
        var border = car.level().getWorldBorder();
        for (var part : hull) {
            Box oriented = pose.box(part);
            if (border.getDistanceToBorder(oriented.x, oriented.z) < oriented.w + oriented.l) {
                AABB limit = oriented.bounds();
                if (limit.minX < border.getMinX() || limit.minZ < border.getMinZ()
                        || limit.maxX > border.getMaxX() || limit.maxZ > border.getMaxZ()) return blocked(Surface.WALL);
            }
            for (Box wall : obstacles) if (oriented.overlaps(wall)) {
                if (!model.flying() || from == null) return blocked(wall.surface);
                Box prior = from.box(part);
                if (!prior.overlaps(wall) || penetration(oriented, wall) > penetration(prior, wall) + EPS) return blocked(wall.surface);
            }
        }
        return true;
    }

    private static double penetration(Box a, Box b) {
        double dx = a.x-b.x, dz = a.z-b.z;
        double c = Math.abs(a.c*b.c + a.s*b.s), s = Math.abs(a.s*b.c - a.c*b.s);
        double depth = Math.min(a.top-b.bottom, b.top-a.bottom);
        depth = Math.min(depth, a.w + b.w*c + b.l*s - Math.abs(a.c*dx + a.s*dz));
        depth = Math.min(depth, a.l + b.l*c + b.w*s - Math.abs(a.c*dz - a.s*dx));
        depth = Math.min(depth, b.w + a.w*c + a.l*s - Math.abs(b.c*dx + b.s*dz));
        return Math.min(depth, b.l + a.l*c + a.w*s - Math.abs(b.c*dz - b.s*dx));
    }

    private boolean supported(VehicleModel model, Pose pose) {
        Pose below = pose.move(new Vec3(0, -.004, 0));
        for (var part : hull) {
            if (model.flying() && part.minY > EPS) continue;
            Box foot = below.box(part);
            for (Box wall : obstacles) if (wall.top <= foot.bottom + .005 && foot.overlaps(wall)) return true;
        }
        return false;
    }

    private Pose stepUp(VehicleModel model, Pose pose, Vec3 flat, double maximum) {
        // 按道路顶面而不是保险杠下沿计高，先试最低台阶，整个上升过程检查车顶。
        var heights = new java.util.TreeSet<Double>();
        for (Box wall : obstacles) {
            double h = wall.top - pose.at.y;
            if (h > EPS && h <= maximum + EPS) heights.add(h);
        }
        for (double h : heights) {
            Pose up = pose.move(new Vec3(0, h, 0));
            if (!free(model, up, pose) || !free(model, up.move(flat), up)) continue;
            boolean clear = true;
            for (double y = .1; y < h; y += .1) {
                if (!free(model, pose.move(new Vec3(0, y, 0)), pose)) { clear = false; break; }
            }
            if (!clear) continue;
            Pose across = up.move(flat);
            Vec3 down = new Vec3(0, -h, 0);
            return across.move(down.scale(fraction(across, down)));
        }
        return null;
    }

    private double fraction(Pose pose, Vec3 delta) {
        if (free(car.model(), pose.move(delta), pose)) return 1;
        double a = 0, b = 1;
        for (int i = 0; i < 10; i++) {
            double t = (a+b)*.5;
            if (free(car.model(), pose.move(delta.scale(t)), pose)) a = t;
            else b = t;
        }
        return a;
    }

    /** 每段最多 0.18 格，避免高速跨过薄墙。触地后可尝试台阶；上空和天花板仍须留出车身空间。 */
    public static VehicleImpact move(VehicleEntity car, Vec3 motion, float turn) {
        var model = car.model();
        double step = car.maxUpStep();
        double margin = .15 + Math.abs(Math.toRadians(turn)) * 6;
        var base = model.flying() ? car.getBoundingBox().minmax(disc(car.position())) : car.getBoundingBox();
        var region = base.expandTowards(motion).inflate(margin, step + .03, margin);
        var scene = new VehicleCollision(car, region);
        int steps = Math.max(1, Mth.ceil((motion.length() + Math.abs(Math.toRadians(turn)) * 5.3) / .18));
        float yaw = car.getYRot();
        Pose pose = new Pose(car.position(), yaw);
        Surface xHit = Surface.CLEAR, zHit = Surface.CLEAR, yHit = Surface.CLEAR;
        boolean grounded = car.grounded();
        Vec3 delta = motion.scale(1d / steps);
        for (int i = 0; i < steps; i++) {
            if (turn != 0) {
                Pose rotated = new Pose(pose.at, yaw + turn / steps);
                if (scene.free(model, rotated, pose)) { pose = rotated; yaw += turn / steps; }
            }
            if (yHit == Surface.CLEAR && delta.y != 0) {
                Vec3 vertical = new Vec3(0, delta.y, 0);
                double t = scene.fraction(pose, vertical);
                pose = pose.move(vertical.scale(t));
                if (t < 1) yHit = scene.blocker;
                grounded = t < 1 && delta.y < 0 && scene.supported(model, pose);
            }
            Vec3 flat = new Vec3(xHit == Surface.CLEAR ? delta.x : 0, 0, zHit == Surface.CLEAR ? delta.z : 0);
            if (flat.lengthSqr() == 0) continue;
            if (scene.free(model, pose.move(flat), pose)) { pose = pose.move(flat); continue; }
            if (grounded && step > 0 && scene.blocker != Surface.RUBBER) {
                Pose stepped = scene.stepUp(model, pose, flat, step);
                if (stepped != null) { pose = stepped; continue; }
            }
            if (flat.x != 0) {
                Vec3 x = new Vec3(flat.x, 0, 0);
                double t = scene.fraction(pose, x);
                pose = pose.move(x.scale(t));
                if (t < 1) xHit = scene.blocker;
            }
            if (flat.z != 0) {
                Vec3 z = new Vec3(0, 0, flat.z);
                double t = scene.fraction(pose, z);
                pose = pose.move(z.scale(t));
                if (t < 1) zHit = scene.blocker;
            }
        }
        grounded = motion.y <= 0 && scene.supported(model, pose);
        car.setYRot(Mth.wrapDegrees(yaw));
        car.setPos(pose.at);
        car.setBoundingBox(bounds(scene.hull, pose));
        car.setOnGround(grounded);
        car.horizontalCollision = xHit != Surface.CLEAR || zHit != Surface.CLEAR;
        car.verticalCollision = yHit != Surface.CLEAR;
        return new VehicleImpact(xHit, yHit, zHit, grounded);
    }

    /** 原版玩家碰撞使用窄切片逼近旋转体，只构造与本次查询相交的部分，货斗中间留空。 */
    public static void playerShape(VehicleEntity car, AABB query, java.util.function.Consumer<VoxelShape> shapes) {
        Pose pose = new Pose(car.position(), car.getYRot());
        Box target = WORLD.box(query);
        for (AABB part : car.hull()) {
            Box box = pose.box(part);
            if (!box.overlaps(target)) continue;
            if (Math.abs(box.c * box.s) < .0001) {
                shapes.accept(Shapes.create(box.bounds()));
                continue;
            }
            AABB range = box.bounds();
            double dz = .14;
            double start = Math.max(0, Math.floor((query.minZ - range.minZ) / dz));
            for (double z = range.minZ + start*dz; z < Math.min(range.maxZ, query.maxZ); z += dz) {
                double end = Math.min(z+dz, range.maxZ), offset = (z+end)/2 - box.z;
                double a = box.x - offset * box.s / box.c, b = box.x + offset * box.c / box.s;
                double w = box.w / Math.abs(box.c), l = box.l / Math.abs(box.s);
                double low = Math.max(a-w, b-l), high = Math.min(a+w, b+l);
                if (high > low && high > query.minX && low < query.maxX)
                    shapes.accept(Shapes.box(low, box.bottom, z, high, box.top, end));
            }
        }
    }
}
