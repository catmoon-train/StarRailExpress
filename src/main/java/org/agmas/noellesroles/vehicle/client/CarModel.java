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
    private static final java.util.EnumMap<VehicleModel, List<Group>> models = new java.util.EnumMap<>(VehicleModel.class);

    static void reload(ResourceManager manager) {
        for (VehicleModel model : VehicleModel.values()) models.put(model, read(manager, model.id));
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
        boolean cockpit = car != null && car.mech() != null && mc.options.getCameraType().isFirstPerson()
                && mc.getCameraEntity() != null && mc.getCameraEntity().getVehicle() == car;
        boolean translucent = false;
        MechRig.Pose rig = !spec.model().mech() ? null : car != null ? car.mech().pose(delta)
                : MechControl.preview(spec, ticks + delta, previewFold);
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        // 座舱内保留双臂与武器，折叠过程中收起穿过观察口的机构。
        for (Group group : models.getOrDefault(spec.model(), List.of())) {
            String name = group.name;
            if (cockpit && (car.mechTransforming() || !(name.startsWith("w0_") || name.startsWith("w1_")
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
            if (rig != null) pose.mulPose(MechRig.transform(name, rig));
            if (tank && (name.equals("turret") || name.equals("gun") || name.equals("seat1"))) {
                var ring = TankControl.RING;
                pose.translate(ring.x, ring.y, ring.z);
                pose.mulPose(Axis.YP.rotationDegrees(car == null ? 18 : -car.turretYaw()));
                pose.translate(-ring.x, -ring.y, -ring.z);
            }
            if (rig == null) pose.translate(group.x, group.y, group.z);
            if (tank && name.equals("gun")) {
                pose.mulPose(Axis.XP.rotationDegrees(car == null ? -6 : -car.gunPitch()));
                if (car != null) pose.translate(0, 0, -TankControl.recoil(car, delta));
            }
            if (name.startsWith("door")) {
                float angle = car == null ? ((flags & 1 << i) != 0 ? (i % 2 == 0 ? -65 : 65) : 0) : car.doorRotation(i);
                pose.mulPose(Axis.YP.rotationDegrees(angle));
            } else if (name.equals("rotor") || name.equals("tailRotor")) {
                boolean tail = name.equals("tailRotor");
                float angle = car == null ? (ticks + delta) * .09f : car.rotorAngle(tail) + car.rotorSpeed() * delta * (tail ? 3.84f : 1.28f);
                pose.mulPose((tail ? Axis.XP : Axis.YP).rotation(angle));
            } else if (rig == null && name.startsWith("wheel")) {
                if (!tank && i < 2) pose.mulPose(Axis.YP.rotationDegrees(-steer * spec.get(TURN)));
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
            if (rig == null) pose.translate(-group.x, -group.y, -group.z);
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
            for (Quad face : group.faces) {
                int color = face.color;
                if (tank && car != null && (name.equals("trackL") || name.equals("trackR"))) {
                    boolean left = name.equals("trackL");
                    float phase = car.wheelAngle + (left ? car.trackTurn : -car.trackTurn);
                    if (car.broken(left ? VehiclePart.TRACK_L : VehiclePart.TRACK_R)) color = 0xff3e2922;
                    else if (Mth.sin(face.points[0].z * 14 + phase * 4) < -.55f) color = 0xff000000 | (color & 0xfefefe) >>> 1;
                }
                if (on == -1) color = 0xff1d232b;
                if (on == 0) color = 0xff000000 | (color & 0xfefefe) >>> 1;
                if (on == BRAKING || on == (LIGHTS | BRAKING)) color = 0xffff3946;
                int brightness = on > 0 || face.row == 5 ? LightTexture.FULL_BRIGHT : light;
                for (int j = 0; j < 4; j++) {
                    float u = j == 1 || j == 2 ? .998f : .002f;
                    float v = (face.row + (j < 2 ? .994f : .006f)) / 8;
                    out.addVertex(matrix, face.points[j]).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(brightness).setNormal(matrix, face.normal.x, face.normal.y, face.normal.z);
                }
            }
            pose.popPose();
        }
    }
}
