package org.agmas.noellesroles.vehicle;

import com.google.gson.JsonParser;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/** 服务端只读取模组自带几何，不信任客户端资源包。枪线先粗筛分组，再求最近三角面。 */
public final class VehicleMesh {
    private static final ConcurrentHashMap<VehicleModel, VehicleMesh> CACHE = new ConcurrentHashMap<>();
    private record Group(String name, Vec3 pivot, AABB box, List<Triangle> faces) {}
    private record Triangle(Vec3 a, Vec3 u, Vec3 v, Vec3 normal) {
        double intersect(Vec3 origin, Vec3 ray, double closest) {
            double den = normal.dot(ray);
            if (Math.abs(den) < 1e-10) return closest;
            double dx = a.x - origin.x, dy = a.y - origin.y, dz = a.z - origin.z;
            double t = (normal.x*dx + normal.y*dy + normal.z*dz) / den;
            if (t <= 0 || t >= closest) return closest;
            double x = ray.y*dz - ray.z*dy, y = ray.z*dx - ray.x*dz, z = ray.x*dy - ray.y*dx;
            double p = -(x*v.x + y*v.y + z*v.z) / den;
            double q = (x*u.x + y*u.y + z*u.z) / den;
            return p >= -1e-6 && q >= -1e-6 && p + q <= 1.000001 ? t : closest;
        }
    }
    private final List<Group> groups = new ArrayList<>();
    private final AABB[] doorOpenings = new AABB[4];
    private final VehicleModel model;
    private Vec3 wheel;
    public static VehicleMesh of(VehicleModel model) { return CACHE.computeIfAbsent(model, VehicleMesh::new); }
    public @Nullable AABB doorOpening(int index) { return index >= 0 && index < 4 ? doorOpenings[index] : null; }
    Vec3 steering() { return wheel; }

    private static final class Coach {
        static final VehicleMesh MESH = new VehicleMesh(VehicleModel.TRAIN, "carriage");
    }
    static VehicleMesh carriage() { return Coach.MESH; }

    private VehicleMesh(VehicleModel model) {
        this(model, model.id);
    }

    private VehicleMesh(VehicleModel model, String resource) {
        this.model = model;
        wheel = new Vec3(model.seatX, model.cushion + .4, model.frontSeat + .38);
        String path = "/assets/noellesroles/vehicle/" + resource + ".json";
        try (var in = new InputStreamReader(Objects.requireNonNull(VehicleMesh.class.getResourceAsStream(path), path), StandardCharsets.UTF_8)) {
            for (var entry : JsonParser.parseReader(in).getAsJsonObject().entrySet()) {
                String name = entry.getKey();
                if (name.startsWith("interior_")) continue;
                var data = entry.getValue().getAsJsonObject();
                var pivot = data.getAsJsonArray("pivot");
                Vec3 center = new Vec3(pivot.get(0).getAsDouble(), pivot.get(1).getAsDouble(), pivot.get(2).getAsDouble());
                if (name.equals("steering")) wheel = center;
                AABB bounds = null;
                List<Triangle> triangles = new ArrayList<>();
                for (var element : data.getAsJsonArray("faces")) {
                    var face = element.getAsJsonArray();
                    Vec3[] p = new Vec3[4];
                    for (int i = 0; i < 4; i++) {
                        int j = 2 + i * 3;
                        p[i] = new Vec3(face.get(j).getAsDouble(), face.get(j+1).getAsDouble(), face.get(j+2).getAsDouble()).scale(.001);
                        AABB point = new AABB(p[i], p[i]);
                        bounds = bounds == null ? point : bounds.minmax(point);
                    }
                    for (int i = 1; i < 3; i++) {
                        Vec3 u = p[i].subtract(p[0]), v = p[i+1].subtract(p[0]), n = u.cross(v);
                        if (n.lengthSqr() > 1e-16) triangles.add(new Triangle(p[0], u, v, n));
                    }
                }
                if (bounds != null) {
                    AABB box = bounds.inflate(.002);
                    groups.add(new Group(name, center, box, triangles));
                    if (name.startsWith("door") && name.length() == 5) {
                        int d = name.charAt(4) - '0';
                        if (d >= 0 && d < 4) doorOpenings[d] = bounds;
                    }
                }
            }
        } catch (IOException e) { throw new IllegalStateException(path, e); }
    }

    public record Hit(Vec3 point, VehiclePart part, String group) {}
    public Hit clip(VehicleEntity car, Vec3 start, Vec3 end) {
        return clip(car, start, end, 1f);
    }
    public Hit clip(VehicleEntity car, Vec3 start, Vec3 end, float delta) {
        boolean bank = model.bike() || model == VehicleModel.GUNSHIP || model == VehicleModel.SPEEDBOAT;
        Vec3 from = bank ? car.untilted(start) : start, to = bank ? car.untilted(end) : end;
        MechRig.Pose pose = model.mech() ? car.mech().pose(1) : null;
        double nearest = 1;
        String name = null;
        for (Group g : groups) {
            if (pose != null && !MechRig.visible(g.name, pose)) continue;
            if (g.name.equals("windscreen") && car.broken(VehiclePart.GLASS)) continue;
            if (g.name.startsWith("seat") && Integer.parseInt(g.name.substring(4)) >= car.spec().get(VehicleSpec.Setting.SEATS)) continue;
            Vec3 a = from, b = to;
            if (pose != null) {
                var inverse = MechRig.transform(g.name, pose).invert();
                a = new Vec3(inverse.transformPosition(from.toVector3f()));
                b = new Vec3(inverse.transformPosition(to.toVector3f()));
            } else if (model == VehicleModel.TANK && (g.name.equals("turret") || g.name.equals("gun") || g.name.equals("seat1"))) {
                boolean barrel = g.name.equals("gun");
                a = TankControl.inverse(from, car, barrel);
                b = TankControl.inverse(to, car, barrel);
            } else if (model == VehicleModel.GUNSHIP && GunshipControl.moving(g.name)) {
                a = GunshipControl.inverse(start, g.pivot, car);
                b = GunshipControl.inverse(end, g.pivot, car);
            } else if (model.bike() && (g.name.equals("fork") || g.name.equals("wheel0"))) {
                float angle = car.steering() * car.spec().get(VehicleSpec.Setting.TURN) * Mth.DEG_TO_RAD;
                a = from.subtract(g.pivot).yRot(angle).add(g.pivot);
                b = to.subtract(g.pivot).yRot(angle).add(g.pivot);
            } else if (g.name.startsWith("door")) {
                int i = g.name.charAt(4) - '0';
                if (model == VehicleModel.GUNSHIP) {
                    double offset = GunshipControl.slide(i, car.doorRotation(i, delta));
                    a = from.subtract(0, 0, offset);
                    b = to.subtract(0, 0, offset);
                } else {
                    float angle = -car.doorRotation(i, delta) * Mth.DEG_TO_RAD;
                    a = from.subtract(g.pivot).yRot(angle).add(g.pivot);
                    b = to.subtract(g.pivot).yRot(angle).add(g.pivot);
                }
            } else if (g.name.equals("rotor") || g.name.equals("tailRotor")) {
                float angle = -car.rotorAngle(g.name.equals("tailRotor"));
                a = from.subtract(g.pivot); b = to.subtract(g.pivot);
                a = (g.name.equals("rotor") ? a.yRot(angle) : a.xRot(-angle)).add(g.pivot);
                b = (g.name.equals("rotor") ? b.yRot(angle) : b.xRot(-angle)).add(g.pivot);
            }
            if (!g.box.contains(a) && g.box.clip(a,b).isEmpty()) continue;
            Vec3 direction = b.subtract(a);
            double before = nearest;
            for (Triangle tri : g.faces) nearest = tri.intersect(a, direction, nearest);
            if (before > nearest) name = g.name;
        }
        if (name == null) return null;
        Vec3 point = from.lerp(to, nearest);
        VehiclePart part = switch (name) {
            case "windscreen" -> VehiclePart.GLASS;
            case "red", "blue" -> VehiclePart.BAR;
            case "rotor" -> VehiclePart.ROTOR;
            case "tailRotor" -> VehiclePart.TAIL_ROTOR;
            case "steering", "fork" -> VehiclePart.STEERING;
            case "propeller" -> VehiclePart.ENGINE;
            case "turret" -> VehiclePart.TURRET;
            case "gun" -> VehiclePart.CANNON;
            case "trackL" -> VehiclePart.TRACK_L;
            case "trackR" -> VehiclePart.TRACK_R;
            case "left" -> VehiclePart.LAMP_L;
            case "right" -> VehiclePart.LAMP_R;
            case "tail", "reverse" -> VehiclePart.TAIL;
            default -> name.startsWith("door") ? VehiclePart.DOORS[name.charAt(4)-'0']
                    : name.startsWith("wheel") ? VehiclePart.wheel(model, name.charAt(5)-'0') : VehiclePart.at(point, model);
        };
        return new Hit(bank ? start.lerp(end, nearest) : point, part, name);
    }
}
