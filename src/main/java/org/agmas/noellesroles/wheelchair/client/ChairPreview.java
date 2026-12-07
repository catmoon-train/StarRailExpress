package org.agmas.noellesroles.wheelchair.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.entity.WheelchairEntityModel;
import org.agmas.noellesroles.init.ModItems;
import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.Map;

final class ChairPreview {
    private static final ResourceLocation TEXTURE = Noellesroles.id("textures/entity/wheelchair.png");
    private final WheelchairEntityModel chassis = new WheelchairEntityModel(Minecraft.getInstance()
            .getEntityModels().bakeLayer(WheelchairEntityModel.SEAT));
    private final Map<String, Vector3f> markers = new LinkedHashMap<>();
    ItemStack moduleRoot;
    boolean fourWheel;
    float yaw = 32;
    float pitch = 14;

    private final org.joml.Matrix4f projection = new org.joml.Matrix4f();
    Vector3f displacement(double dx, double dy) {
        return projection.transformDirection(new Vector3f((float)dx,(float)dy,0));
    }
    String pick(double x, double y) {
        String hit = null;
        float nearest = -Float.MAX_VALUE;
        for (var entry : markers.entrySet()) {
            var p = entry.getValue();
            if (Math.hypot(x - p.x, y - p.y) <= 8 && p.z > nearest) {
                hit = entry.getKey();
                nearest = p.z;
            }
        }
        return hit;
    }

    void render(GuiGraphics g, int x, int y, int w, int h, JsonObject slots, JsonObject catalog,
                String selected, JsonObject draft, String hoveredModule) {
        var mc = Minecraft.getInstance();
        var pose = g.pose();
        var buffers = mc.renderBuffers().bufferSource();
        float scale = Math.min(w / (fourWheel?3.6f:2.3f), h / (fourWheel?2.7f:1.85f));
        markers.clear();
        g.enableScissor(x, y, x + w, y + h);
        g.flush();
        int winding = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_FRONT_FACE);
        org.lwjgl.opengl.GL11.glFrontFace(winding == org.lwjgl.opengl.GL11.GL_CCW ? org.lwjgl.opengl.GL11.GL_CW : org.lwjgl.opengl.GL11.GL_CCW);
        Lighting.setupForEntityInInventory();
        pose.pushPose();
        try {
            pose.translate(x + w * .5f, y + h * .80f, 100);
            pose.scale(scale, -scale, scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            projection.set(pose.last().pose()).invert();
            pose.pushPose();
            if (moduleRoot!=null) {
                ChairModuleRenderer.draw(mc.getItemRenderer(),moduleRoot,.34f,0,pose,buffers,LightTexture.FULL_BRIGHT,mc.level);
            } else {
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.scale(-1, -1, 1);
            chassis.showFourWheel(fourWheel);
            pose.translate(0, -1.501, 0);
            chassis.renderToBuffer(pose, buffers.getBuffer(chassis.renderType(TEXTURE)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1);
            }
            pose.popPose();
            for (String id : slots.keySet()) {
                var entry = slots.getAsJsonObject(id);
                var spec = id.equals(selected) && draft != null ? draft : entry.getAsJsonObject("spec");
                var pos = spec.getAsJsonArray("position");
                float size = spec.get("size").getAsFloat();
                var point = new net.minecraft.world.phys.Vec3(pos.get(0).getAsDouble(),pos.get(1).getAsDouble(),pos.get(2).getAsDouble());
                float heading = spec.get("yaw").getAsFloat() + (entry.has("rotation") ? entry.get("rotation").getAsFloat() : 0);
                if (draft != null && id.startsWith(selected + "/")) {
                    var previous = slots.getAsJsonObject(selected).getAsJsonObject("spec");
                    var before = previous.getAsJsonArray("position");
                    var after = draft.getAsJsonArray("position");
                    float turn = draft.get("yaw").getAsFloat() - previous.get("yaw").getAsFloat();
                    point = point.subtract(before.get(0).getAsDouble(),before.get(1).getAsDouble(),before.get(2).getAsDouble())
                        .yRot((float)Math.toRadians(-turn))
                        .add(after.get(0).getAsDouble(),after.get(1).getAsDouble(),after.get(2).getAsDouble());
                    heading += turn;
                }
                pose.pushPose();
                pose.translate(point.x, point.y, point.z);
                markers.put(id, pose.last().pose().transformPosition(new Vector3f(0, size / 2, 0)));
                String module = id.equals(selected) && hoveredModule != null ? hoveredModule
                        : entry.has("module") ? entry.get("module").getAsString() : "";
                var item = catalog.has(module) ? BuiltInRegistries.ITEM.get(ResourceLocation.parse(
                        catalog.getAsJsonObject(module).get("icon").getAsString())) : ModItems.CHAIR_MODULE_ITEM;
                ChairModuleRenderer.draw(mc.getItemRenderer(), new ItemStack(item), size, heading, pose,
                        buffers, LightTexture.FULL_BRIGHT, mc.level);
                pose.popPose();
            }
            buffers.endBatch();
        } finally {
            pose.popPose();
            org.lwjgl.opengl.GL11.glFrontFace(winding);
            Lighting.setupFor3DItems();
            g.disableScissor();
        }
        var selectedPoint = markers.get(selected);
        if (selectedPoint != null && selectedPoint.x >= x && selectedPoint.x < x+w && selectedPoint.y >= y && selectedPoint.y < y+h) {
            pose.pushPose();
            pose.translate(0, 0, 200);
            g.renderOutline((int)selectedPoint.x - 6, (int)selectedPoint.y - 6, 13, 13, 0xffffc857);
            pose.popPose();
        }
    }
}
