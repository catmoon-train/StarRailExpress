package org.agmas.noellesroles.vehicle;

import net.minecraft.util.Mth;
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
                    b.getXsize()/2, b.getZsize()/2, c, s);
        }
    }
    private record Box(double x, double z, double bottom, double top, double w, double l, double c, double s) {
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
        return bounds(model, pose);
    }

    private static AABB bounds(VehicleModel model, Pose pose) {
        AABB result = pose.box(model.hull()[0]).bounds();
        for (int i = 1; i < model.hull().length; i++) result = result.minmax(pose.box(model.hull()[i]).bounds());
        return result;
    }

    private final VehicleEntity car;
    private final List<Box> obstacles = new ArrayList<>();
    private static final Pose WORLD = new Pose(Vec3.ZERO, 0);
    private VehicleCollision(VehicleEntity car, AABB region) {
        this.car = car;
        var level = car.level();
        for (var shape : level.getBlockCollisions(car, region)) {
            shape.forAllBoxes((x,y,z,u,v,w) -> obstacles.add(new Box((x+u)*.5, (z+w)*.5, y,v,(u-x)*.5,(w-z)*.5,1,0)));
        }
        for (VehicleEntity other : level.getEntitiesOfClass(VehicleEntity.class, region.inflate(5), e -> e != car && e.isAlive())) {
            if (!region.intersects(other.getBoundingBox())) continue;
            Pose pose = new Pose(other.position(), other.getYRot());
            for (AABB part : other.model().hull()) obstacles.add(pose.box(part));
        }
    }

    public static boolean fits(VehicleEntity car, VehicleModel model) {
        var bounds = bounds(model, car.position(), car.getYRot());
        if (model.flying()) bounds = bounds.minmax(disc(car.position()));
        return new VehicleCollision(car, bounds).free(model, new Pose(car.position(), car.getYRot()));
    }

    private static AABB disc(Vec3 p) {
        return new AABB(p.x - 4.6, p.y + 2.51, p.z - 4.6, p.x + 4.6, p.y + 2.65, p.z + 4.6);
    }

    private boolean rotorClear(Vec3 p) {
        for (Box wall : obstacles) {
            if (wall.top <= p.y + 2.51 || wall.bottom >= p.y + 2.65) continue;
            double dx = p.x - wall.x, dz = p.z - wall.z;
            double x = Math.max(0, Math.abs(dx*wall.c + dz*wall.s) - wall.w);
            double z = Math.max(0, Math.abs(dz*wall.c - dx*wall.s) - wall.l);
            if (x*x + z*z < 4.6*4.6) return false;
        }
        return true;
    }

    private boolean free(VehicleModel model, Pose pose) {
        if (model.flying() && !rotorClear(pose.at)) return false;
        var border = car.level().getWorldBorder();
        for (var part : model.hull()) {
            Box oriented = pose.box(part);
            if (border.getDistanceToBorder(oriented.x, oriented.z) < oriented.w + oriented.l) {
                AABB limit = oriented.bounds();
                if (limit.minX < border.getMinX() || limit.minZ < border.getMinZ()
                        || limit.maxX > border.getMaxX() || limit.maxZ > border.getMaxZ()) return false;
            }
            for (Box wall : obstacles) if (oriented.overlaps(wall)) return false;
        }
        return true;
    }

    private double fraction(Pose pose, Vec3 delta) {
        if (free(car.model(), pose.move(delta))) return 1;
        double a = 0, b = 1;
        for (int i = 0; i < 10; i++) {
            double t = (a+b)*.5;
            if (free(car.model(), pose.move(delta.scale(t)))) a = t;
            else b = t;
        }
        return a;
    }

    /** 每段最多 0.18 格，避免高速跨过薄墙。触地后可尝试台阶；上空和天花板仍须留出车身空间。 */
    public static Result move(VehicleEntity car, Vec3 motion, float turn) {
        var model = car.model();
        double step = model.stepHeight();
        double margin = .15 + Math.abs(Math.toRadians(turn)) * 6;
        var base = model.flying() ? car.getBoundingBox().minmax(disc(car.position())) : car.getBoundingBox();
        var region = base.expandTowards(motion).inflate(margin, step + .03, margin);
        var scene = new VehicleCollision(car, region);
        int steps = Math.max(1, Mth.ceil((motion.length() + Math.abs(Math.toRadians(turn)) * 5.3) / .18));
        float yaw = car.getYRot();
        Pose pose = new Pose(car.position(), yaw);
        boolean xHit = false, zHit = false, yHit = false, grounded = car.grounded();
        Vec3 delta = motion.scale(1d / steps);
        for (int i = 0; i < steps; i++) {
            if (turn != 0) {
                Pose rotated = new Pose(pose.at, yaw + turn / steps);
                if (scene.free(model, rotated)) { pose = rotated; yaw += turn / steps; }
            }
            if (!yHit && delta.y != 0) {
                Vec3 vertical = new Vec3(0, delta.y, 0);
                double t = scene.fraction(pose, vertical);
                pose = pose.move(vertical.scale(t));
                yHit = t < 1;
                grounded = yHit && delta.y < 0;
            }
            Vec3 flat = new Vec3(xHit ? 0 : delta.x, 0, zHit ? 0 : delta.z);
            if (flat.lengthSqr() == 0) continue;
            if (scene.free(model, pose.move(flat))) { pose = pose.move(flat); continue; }
            if (grounded && !model.flying()) {
                Pose up = pose.move(new Vec3(0, step, 0));
                if (scene.free(model, up) && scene.free(model, up.move(flat))) {
                    pose = up.move(flat);
                    Vec3 down = new Vec3(0, -step, 0);
                    pose = pose.move(down.scale(scene.fraction(pose, down)));
                    continue;
                }
            }
            if (flat.x != 0) {
                Vec3 x = new Vec3(flat.x, 0, 0);
                double t = scene.fraction(pose, x);
                pose = pose.move(x.scale(t)); xHit = t < 1;
            }
            if (flat.z != 0) {
                Vec3 z = new Vec3(0, 0, flat.z);
                double t = scene.fraction(pose, z);
                pose = pose.move(z.scale(t)); zHit = t < 1;
            }
        }
        grounded = motion.y <= 0 && !scene.free(model, pose.move(new Vec3(0, -.003, 0)));
        car.setYRot(Mth.wrapDegrees(yaw));
        car.setPos(pose.at);
        car.setBoundingBox(bounds(model, pose.at, yaw));
        car.setOnGround(grounded);
        car.horizontalCollision = xHit || zHit;
        car.verticalCollision = yHit;
        return new Result(xHit, yHit, zHit, grounded);
    }

    public record Result(boolean xHit, boolean yHit, boolean zHit, boolean grounded) {}

    /** 原版玩家碰撞使用窄切片逼近旋转体，只构造与本次查询相交的部分，货斗中间留空。 */
    public static void playerShape(VehicleEntity car, AABB query, java.util.function.Consumer<VoxelShape> shapes) {
        Pose pose = new Pose(car.position(), car.getYRot());
        Box target = WORLD.box(query);
        for (AABB part : car.model().hull()) {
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
