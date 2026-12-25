package org.agmas.noellesroles.vehicle.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.vehicle.*;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

import static org.agmas.noellesroles.vehicle.VehicleEntity.*;
import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

/** 面数据为 RGBA、图集行号、四个毫米坐标。资源重载时一次性转换，编辑器与实体共用。 */
final class CarModel {
    static final ResourceLocation TEXTURE = Noellesroles.id("textures/entity/road_vehicle.png");
    // 车辆和其他实体的提交顺序不固定。玻璃需要被车身和墙体遮挡，但不能挡掉后绘制的实体。
    private static final RenderType GLASS = RenderType.create("sre_vehicle_glass", DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS, 4096, true, true, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(TEXTURE, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setLightmapState(RenderStateShard.LIGHTMAP)
                    .setOverlayState(RenderStateShard.OVERLAY)
                    .createCompositeState(true));
    private record Quad(int color, int row, Vector3f[] points, Vector3f normal) {}
    private record Group(String name, float x, float y, float z, List<Quad> faces, boolean glass) {}
    private record Mesh(List<Group> near, List<Group> medium, List<Group> far) {
        List<Group> at(double distanceSq) {
            return distanceSq < 16 * 16 ? near : distanceSq < 40 * 40 ? medium : far;
        }
    }
    private static final java.util.EnumMap<VehicleModel, Mesh> models = new java.util.EnumMap<>(VehicleModel.class);

    private static Mesh carriage;

    static void reload(ResourceManager manager) {
        List<Group> coach = read(manager, "carriage");
        carriage = new Mesh(coach, simplify(coach, .065f, false), simplify(coach, .165f, false));
        for (VehicleModel model : VehicleModel.values()) {
            List<Group> full = read(manager, model.id);
            models.put(model, new Mesh(full, simplify(full, .065f, model.bike()), simplify(full, .165f, model.bike())));
        }
    }

    // 每个运动部件独立聚类，网格内共用质心，折叠四边形时保留仍有面积的三角形。
    // 只在资源重载时计算；透明面、发光面和小型信号灯不做聚类。
    private static List<Group> simplify(List<Group> groups, float cell, boolean narrow) {
        List<Group> result = new ArrayList<>();
        for (Group group : groups) {
            if (group.name.startsWith("interior_") || group.name.startsWith("needle") || group.name.equals("steering")) continue;
            if (group.glass || group.faces.size() <= 24) {
                result.add(group);
                continue;
            }
            boolean wheel = group.name.startsWith("wheel");
            float grid = cell * (narrow ? .28f : wheel ? .65f : 1);
            var centers = new java.util.HashMap<org.joml.Vector3i, Vector3f>();
            var counts = new java.util.IdentityHashMap<Vector3f, Integer>();
            List<Quad> faces = new ArrayList<>();
            for (Quad face : group.faces) {
                if (face.row != 0 || narrow && (face.points[0].distanceSquared(face.points[1]) > .036f
                        || face.points[1].distanceSquared(face.points[2]) > .036f)) {
                    faces.add(face);
                    continue;
                }
                Vector3f[] points = new Vector3f[4];
                int size = 0;
                for (Vector3f p : face.points) {
                    org.joml.Vector3i key;
                    if (wheel) {
                        // 沿轮轴、半径和圆周聚类，避免方格采样把细轮胎挤成断开的三角形。
                        int sectors = cell < .07f ? 20 : 12;
                        double y = p.y - group.y, z = p.z - group.z;
                        int sector = (int) Math.round(Math.atan2(y, z) * sectors / (2 * Math.PI));
                        key = new org.joml.Vector3i(Math.round((p.x - group.x) / grid),
                                (int) Math.round(Math.hypot(y, z) / grid), Math.floorMod(sector, sectors));
                    } else key = new org.joml.Vector3i(Math.round(p.x / grid), Math.round(p.y / grid), Math.round(p.z / grid));
                    Vector3f center = centers.computeIfAbsent(key, k -> new Vector3f());
                    if (center == points[0] || center == points[1] || center == points[2]) continue;
                    center.add(p);
                    counts.merge(center, 1, Integer::sum);
                    points[size++] = center;
                }
                if (size < 3) continue;
                if (size == 3) points[3] = points[2];
                faces.add(new Quad(face.color, face.row, points, face.normal));
            }
            counts.forEach((p, count) -> p.div(count));
            if (!faces.isEmpty()) result.add(new Group(group.name, group.x, group.y, group.z, faces, false));
        }
        return result;
    }

    private static List<Group> read(ResourceManager manager, String name) {
        var id = Noellesroles.id("vehicle/" + name + ".json");
        List<Group> groups = new ArrayList<>();
        try (var reader = manager.openAsReader(id)) {
            for (var entry : JsonParser.parseReader(reader).getAsJsonObject().entrySet()) {
                var object = entry.getValue().getAsJsonObject();
                var pivot = object.getAsJsonArray("pivot");
                List<Quad> solid = new ArrayList<>(), glass = new ArrayList<>();
                for (JsonElement element : object.getAsJsonArray("faces")) {
                    var face = element.getAsJsonArray();
                    Vector3f[] p = new Vector3f[4];
                    for (int i = 0; i < 4; i++) {
                        int j = 2 + 3 * i;
                        p[i] = new Vector3f(face.get(j).getAsFloat(), face.get(j + 1).getAsFloat(), face.get(j + 2).getAsFloat()).mul(.001f);
                    }
                    Vector3f n = new Vector3f(p[1]).sub(p[0]).cross(new Vector3f(p[2]).sub(p[0])).normalize();
                    if (!n.isFinite()) continue;
                    int argb = Integer.rotateRight(face.get(0).getAsInt(), 8);
                    (argb >>> 24 == 255 ? solid : glass).add(new Quad(argb, face.get(1).getAsInt(), p, n));
                }
                for (var faces : List.of(solid, glass)) if (!faces.isEmpty()) {
                    groups.add(new Group(entry.getKey(), pivot.get(0).getAsFloat(), pivot.get(1).getAsFloat(),
                            pivot.get(2).getAsFloat(), faces, faces == glass));
                }
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
        groups.sort(java.util.Comparator.comparing(Group::glass));
        return groups;
    }

    static void render(VehicleSpec spec, VehicleEntity car, int flags, int ticks, float delta,
                       PoseStack pose, MultiBufferSource buffers, int light, float previewFold) {
        int broken = car == null ? 0 : car.broken();
        float speed = car == null ? 0 : car.speed();
        float steer = car == null ? 0 : Mth.lerp(delta, car.previousSteer, car.steering());
        var mc = net.minecraft.client.Minecraft.getInstance();
        Mesh mesh = car != null && car.isCarriage() ? carriage : models.get(spec.model());
        if (mesh == null) return;
        boolean aboard = car != null && mc.getCameraEntity() != null && mc.getCameraEntity().getVehicle() == car;
        boolean cockpit = aboard && car.mech() != null && mc.options.getCameraType().isFirstPerson();
        double distanceSq = car == null || aboard ? 0 : car.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition());
        Vector3f point = new Vector3f(), normal = new Vector3f();
        boolean translucent = false;
        MechRig.Pose rig = !spec.model().mech() ? null : car != null ? car.mech().pose(delta)
                : MechControl.preview(spec, ticks + delta, previewFold);
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        // 座舱内保留双臂与武器，折叠过程中收起穿过观察口的机构。
        for (Group group : mesh.at(distanceSq)) {
            String name = group.name;
            boolean interior = name.startsWith("interior_");
            if (interior) {
                if (!cockpit || !car.mechVehicle()) continue;
                name = name.substring(9);
            } else if (cockpit && (car.mechTransforming() || !(name.startsWith("w0_") || name.startsWith("w1_")
                    || !car.mechVehicle() && (name.startsWith("lower") || name.startsWith("hand") || name.startsWith("index"))))) continue;
            if (rig != null && !MechRig.visible(name, rig)) continue;
            int i = name.charAt(name.length() - 1) - '0';
            if (name.startsWith("seat") && Integer.parseInt(name.substring(4)) >= spec.get(SEATS)) continue;
            if (name.equals("windscreen") && (broken & VehiclePart.GLASS.bit()) != 0) continue;
            if (group.glass && !translucent) {
                out = buffers.getBuffer(GLASS);
                translucent = true;
            }
            pose.pushPose();
            boolean tank = spec.model() == VehicleModel.TANK;
            if (rig != null && !interior) pose.mulPose(MechRig.transform(name, rig));
            if (tank && (name.equals("turret") || name.equals("gun") || name.equals("seat1"))) {
                var ring = TankControl.RING;
                pose.translate(ring.x, ring.y, ring.z);
                pose.mulPose(Axis.YP.rotationDegrees(car == null ? 18 : -car.turretYaw()));
                pose.translate(-ring.x, -ring.y, -ring.z);
            }
            boolean pivot = (rig == null || interior) && (group.x != 0 || group.y != 0 || group.z != 0);
            if (pivot) pose.translate(group.x, group.y, group.z);
            if (spec.model() == VehicleModel.GUNSHIP && GunshipControl.moving(name)) {
                // 挂点随机体运动，但炮架抵消滚转和俯仰，瞄准轴与服务端弹道一致。
                if (car != null) {
                    pose.mulPose(Axis.ZP.rotationDegrees(-car.bank(delta)));
                    pose.mulPose(Axis.XP.rotationDegrees(-car.pitch));
                }
                boolean pod = name.startsWith("pod");
                pose.mulPose(Axis.YP.rotationDegrees(car == null ? 0 : -GunshipControl.bearing(car, pod)));
                pose.mulPose(Axis.XP.rotationDegrees(car == null ? 8 : -GunshipControl.elevation(car, pod)));
            }
            if (tank && name.equals("gun")) {
                pose.mulPose(Axis.XP.rotationDegrees(car == null ? -6 : -car.gunPitch()));
                if (car != null) pose.translate(0, 0, -TankControl.recoil(car, delta));
            }
            if (name.startsWith("door")) {
                float angle = car == null ? ((flags & 1 << i) != 0 ? (i % 2 == 0 ? -65 : 65) : 0) : car.doorRotation(i, delta);
                if (spec.model() == VehicleModel.GUNSHIP) pose.translate(0, 0, GunshipControl.slide(i, angle));
                else pose.mulPose(Axis.YP.rotationDegrees(angle));
            } else if (name.equals("rotor") || name.equals("tailRotor")) {
                boolean tail = name.equals("tailRotor");
                float angle = car == null ? (ticks + delta) * .09f : car.rotorAngle(tail) + car.rotorSpeed() * delta * (tail ? 3.84f : 1.28f);
                pose.mulPose((tail ? Axis.XP : Axis.YP).rotation(angle));
            } else if (name.equals("fork")) {
                pose.mulPose(Axis.YP.rotationDegrees(-steer * spec.get(TURN)));
            } else if (name.equals("crank") && spec.model() == VehicleModel.BICYCLE && car != null) {
                pose.mulPose(Axis.XP.rotation(Mth.lerp(delta, car.lastWheelAngle, car.wheelAngle) * .42f));
            } else if (name.equals("propeller") && car != null) {
                pose.mulPose(Axis.ZP.rotation(Mth.lerp(delta, car.lastWheelAngle, car.wheelAngle)));
            } else if (rig == null && name.startsWith("wheel")) {
                if (!tank && spec.model() != VehicleModel.TRAIN && (i == 0 || i == 1 && !spec.model().bike()))
                    pose.mulPose(Axis.YP.rotationDegrees(-steer * spec.get(TURN)));
                if (!tank && (broken & VehiclePart.wheel(spec.model(), i).bit()) != 0) {
                    pose.translate(0, -.095, 0);
                    pose.scale(1, .73f, .89f);
                }
                if (car != null && !(tank && car.broken(VehiclePart.wheel(spec.model(), i)))) {
                    float spin = Mth.lerp(delta, car.lastWheelAngle, car.wheelAngle);
                    if (tank) spin += (i % 2 == 0 ? 1 : -1) * car.trackTurn;
                    pose.mulPose(Axis.XP.rotation(spin));
                }
            } else if (name.equals("steering")) pose.mulPose(Axis.ZP.rotationDegrees(steer * 145));
            else if (name.startsWith("needle")) {
                float fraction = i == 0 ? Math.abs(speed) * 72 / spec.get(SPEED)
                        : (flags & IGNITION) != 0 ? DriveTrain.rpm(speed, spec.get(SPEED)) / 5500f : 0;
                pose.mulPose(Axis.ZP.rotationDegrees(Math.min(fraction, 1) * 263));
            }
            if (pivot) pose.translate(-group.x, -group.y, -group.z);
            int on = switch (name) {
                case "left" -> (broken & VehiclePart.LAMP_L.bit()) != 0 ? -1 : flags & LIGHTS;
                case "right" -> (broken & VehiclePart.LAMP_R.bit()) != 0 ? -1 : flags & LIGHTS;
                case "red" -> (broken & VehiclePart.BAR.bit()) != 0 ? -1 : ticks % 8 < 4 ? flags & BEACON : 0;
                case "blue" -> (broken & VehiclePart.BAR.bit()) != 0 ? -1 : ticks % 8 >= 4 ? flags & BEACON : 0;
                case "tail" -> (broken & VehiclePart.TAIL.bit()) != 0 ? -1 : flags & (LIGHTS | BRAKING);
                case "reverse" -> (broken & VehiclePart.TAIL.bit()) != 0 ? -1 : speed < -.01f ? 1 : 0;
                case "turnL" -> ticks % 16 < 8 ? flags & SIGNAL_L : 0;
                case "turnR" -> ticks % 16 < 8 ? flags & SIGNAL_R : 0;
                default -> -2;
            };
            var matrix = pose.last();
            boolean track = tank && car != null && (name.equals("trackL") || name.equals("trackR"));
            for (Quad face : group.faces) {
                int color = face.color;
                if (track) {
                    boolean left = name.equals("trackL");
                    float phase = car.wheelAngle + (left ? car.trackTurn : -car.trackTurn);
                    if (car.broken(left ? VehiclePart.TRACK_L : VehiclePart.TRACK_R)) color = 0xff3e2922;
                    else if (Mth.sin(face.points[0].z * 14 + phase * 4) < -.55f) color = 0xff000000 | (color & 0xfefefe) >>> 1;
                }
                if (on == -1) color = 0xff1d232b;
                if (on == 0) color = 0xff000000 | (color & 0xfefefe) >>> 1;
                if (on == BRAKING || on == (LIGHTS | BRAKING)) color = 0xffff3946;
                int brightness = on > 0 || face.row == 5 ? LightTexture.FULL_BRIGHT : light;
                matrix.transformNormal(face.normal, normal);
                for (int j = 0; j < 4; j++) {
                    float u = j == 1 || j == 2 ? .998f : .002f;
                    float v = (face.row + (j < 2 ? .994f : .006f)) / 8;
                    matrix.pose().transformPosition(face.points[j], point);
                    out.addVertex(point.x, point.y, point.z, color, u, v, OverlayTexture.NO_OVERLAY, brightness,
                            normal.x, normal.y, normal.z);
                }
            }
            pose.popPose();
        }
    }
}
