package org.agmas.noellesroles.vehicle;

import com.google.gson.JsonParser;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class VehicleDoorInteractionTest {
    private record Tri(Vec3 a, Vec3 u, Vec3 v, Vec3 n) {
        double hit(Vec3 origin, Vec3 ray, double best) {
            double den = n.dot(ray);
            if (Math.abs(den) < 1e-10) return best;
            double dx = a.x - origin.x, dy = a.y - origin.y, dz = a.z - origin.z;
            double t = (n.x * dx + n.y * dy + n.z * dz) / den;
            if (t <= 0 || t >= best) return best;
            double x = ray.y * dz - ray.z * dy, y = ray.z * dx - ray.x * dz, z = ray.x * dy - ray.y * dx;
            double p = -(x * v.x + y * v.y + z * v.z) / den;
            double q = (x * u.x + y * u.y + z * u.z) / den;
            return p >= -1e-6 && q >= -1e-6 && p + q <= 1.000001 ? t : best;
        }
    }

    private record Group(String name, Vec3 pivot, AABB box, List<Tri> tris) {}

    private List<Group> load(VehicleModel model) throws Exception {
        String path = "/assets/noellesroles/vehicle/" + model.id + ".json";
        List<Group> groups = new ArrayList<>();
        try (var in = new InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream(path), path), StandardCharsets.UTF_8)) {
            for (var entry : JsonParser.parseReader(in).getAsJsonObject().entrySet()) {
                String name = entry.getKey();
                if (name.startsWith("interior_")) continue;
                var obj = entry.getValue().getAsJsonObject();
                var piv = obj.getAsJsonArray("pivot");
                Vec3 center = new Vec3(piv.get(0).getAsDouble(), piv.get(1).getAsDouble(), piv.get(2).getAsDouble());
                AABB bounds = null;
                List<Tri> tris = new ArrayList<>();
                for (var el : obj.getAsJsonArray("faces")) {
                    var face = el.getAsJsonArray();
                    Vec3[] p = new Vec3[4];
                    for (int i = 0; i < 4; i++) {
                        int j = 2 + 3 * i;
                        p[i] = new Vec3(face.get(j).getAsDouble(), face.get(j + 1).getAsDouble(), face.get(j + 2).getAsDouble()).scale(.001);
                        AABB pt = new AABB(p[i], p[i]);
                        bounds = bounds == null ? pt : bounds.minmax(pt);
                    }
                    for (int i = 1; i < 3; i++) {
                        Vec3 u = p[i].subtract(p[0]), v = p[i + 1].subtract(p[0]), n = u.cross(v);
                        if (n.lengthSqr() > 1e-16) tris.add(new Tri(p[0], u, v, n));
                    }
                }
                if (bounds != null) groups.add(new Group(name, center, bounds.inflate(.002), tris));
            }
        }
        return groups;
    }

    private String raycast(VehicleModel model, List<Group> groups, Vec3 start, Vec3 end, int openMask, boolean glassBroken) {
        double best = 1;
        String hit = null;
        for (Group g : groups) {
            if (glassBroken && g.name.equals("windscreen")) continue;
            Vec3 a = start, b = end;
            if (g.name.startsWith("door")) {
                int i = g.name.charAt(4) - '0';
                if ((openMask & (1 << i)) != 0) {
                    float angle = i % 2 == 0 ? -65f : 65f;
                    if (model == VehicleModel.GUNSHIP) {
                        double offset = GunshipControl.slide(i, angle);
                        a = a.subtract(0, 0, offset);
                        b = b.subtract(0, 0, offset);
                    } else {
                        float rad = -angle * Mth.DEG_TO_RAD;
                        a = a.subtract(g.pivot).yRot(rad).add(g.pivot);
                        b = b.subtract(g.pivot).yRot(rad).add(g.pivot);
                    }
                }
            }
            if (!g.box.contains(a) && g.box.clip(a, b).isEmpty()) continue;
            Vec3 dir = b.subtract(a);
            double before = best;
            for (Tri t : g.tris) best = t.hit(a, dir, best);
            if (best < before) hit = g.name;
        }
        return hit;
    }

    @Test void smootherstepDoorCurveIsSmoothAndMonotonic() {
        assertEquals(0f, VehicleModel.easeDoor(0f), 1e-6f);
        assertEquals(0.5f, VehicleModel.easeDoor(0.5f), 1e-6f);
        assertEquals(1f, VehicleModel.easeDoor(1f), 1e-6f);
        assertEquals(0f, VehicleModel.easeDoor(-0.5f), 1e-6f);
        assertEquals(1f, VehicleModel.easeDoor(1.5f), 1e-6f);
        assertTrue(VehicleModel.easeDoor(0.1f) < 0.02f);
        assertTrue(VehicleModel.easeDoor(0.9f) > 0.98f);
        float prev = -1f;
        for (int i = 0; i <= 100; i++) {
            float cur = VehicleModel.easeDoor(i / 100f);
            assertTrue(cur >= prev);
            prev = cur;
        }
    }

    @Test void dooredModelsSupportOpenCloseAndSeatSightlines() throws Exception {
        var doored = EnumSet.of(VehicleModel.SEDAN, VehicleModel.PATROL, VehicleModel.DAYUN,
                VehicleModel.JEEP, VehicleModel.VAN, VehicleModel.BUS, VehicleModel.HELICOPTER, VehicleModel.GUNSHIP);
        for (VehicleModel model : VehicleModel.values()) {
            assertEquals(doored.contains(model), model.doors() > 0, model.id);
        }
        for (VehicleModel model : doored) {
            var groups = load(model);
            var mesh = VehicleMesh.of(model);
            for (int d = 0; d < model.doors(); d++) {
                AABB opening = mesh.doorOpening(d);
                assertNotNull(opening, model.id + " door" + d);
                double side = d % 2 == 0 ? 1 : -1;
                Vec3 dc = opening.getCenter();
                Vec3 eyeClosed = new Vec3(side * (Math.max(Math.abs(opening.minX), Math.abs(opening.maxX)) + 0.9), 1.62, dc.z);
                String closedHit = raycast(model, groups, eyeClosed, eyeClosed.add(dc.subtract(eyeClosed).scale(3)), 0, false);
                assertEquals("door" + d, closedHit, model.id + " closed door" + d);

                int seatIdx = d < 2 ? d : (model == VehicleModel.BUS ? 6 + (d - 2) : d);
                String seatName = "seat" + seatIdx;
                Group seat = groups.stream().filter(g -> g.name.equals(seatName)).findFirst().orElseThrow();
                Vec3 target = new Vec3(seat.box.getCenter().x, seat.box.minY + seat.box.getYsize() * 0.22, seat.box.getCenter().z);
                boolean entered = false;
                for (double dz : new double[]{-0.1, -0.25, 0.0, 0.15}) {
                    Vec3 eyeOpen = new Vec3(side * (Math.max(Math.abs(opening.minX), Math.abs(opening.maxX)) + 0.75),
                            Math.max(1.62, seat.box.minY + 0.4), dc.z + dz);
                    Vec3 endOpen = eyeOpen.add(target.subtract(eyeOpen).scale(3));
                    String openHit = raycast(model, groups, eyeOpen, endOpen, 1 << d, false);
                    if (seatName.equals(openHit) && opening.inflate(0.22, 0.14, 0.22).clip(eyeOpen, target).isPresent()) {
                        entered = true;
                        break;
                    }
                }
                assertTrue(entered, model.id + " open door" + d + " -> " + seatName);

                // 开门后射线瞄准打开门板中心应能命中并关闭该门。
                String doorName = "door" + d;
                Group doorGroup = groups.stream().filter(g -> g.name.equals(doorName)).findFirst().orElseThrow();
                Vec3 openDoorCenter;
                if (model == VehicleModel.GUNSHIP) {
                    openDoorCenter = dc.add(0, 0, GunshipControl.slide(d, d % 2 == 0 ? -65f : 65f));
                } else {
                    float rad = (d % 2 == 0 ? -65f : 65f) * Mth.DEG_TO_RAD;
                    openDoorCenter = dc.subtract(doorGroup.pivot).yRot(rad).add(doorGroup.pivot);
                }
                Vec3 eyeDoor = new Vec3(side * (Math.max(Math.abs(openDoorCenter.x), Math.abs(opening.maxX)) + 1.0), openDoorCenter.y, openDoorCenter.z);
                if (model != VehicleModel.GUNSHIP || d < 2) {
                    String openDoorHit = raycast(model, groups, eyeDoor, eyeDoor.add(openDoorCenter.subtract(eyeDoor).scale(3)), 1 << d, false);
                    assertEquals("door" + d, openDoorHit, model.id + " close open door" + d);
                }
            }
            // 前挡风玻璃破碎且所有门关闭时，从车头看向驾驶位不会穿过任何门洞。
            Group driverSeat = groups.stream().filter(g -> g.name.equals("seat0")).findFirst().orElseThrow();
            Vec3 frontEye = new Vec3(driverSeat.box.getCenter().x, driverSeat.box.getCenter().y + 0.1, model.length * 0.5 + 1.5);
            String frontHit = raycast(model, groups, frontEye, driverSeat.box.getCenter(), 0, true);
            assertNotEquals(null, frontHit);
            for (int d = 0; d < model.doors(); d++) {
                assertFalse(mesh.doorOpening(d).inflate(0.22, 0.14, 0.22).contains(frontEye));
            }
        }
    }
}
