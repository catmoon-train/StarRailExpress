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
            .getEntityModels().bakeLayer(WheelchairEntityModel.LAYER_LOCATION));
    private final Map<String, Vector3f> markers = new LinkedHashMap<>();
    float yaw = 32;
    float pitch = 14;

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
        float scale = Math.min(w / 2.3f, h / 1.85f);
        markers.clear();
        g.enableScissor(x, y, x + w, y + h);
        g.flush();
        Lighting.setupForEntityInInventory();
        pose.pushPose();
        try {
            pose.translate(x + w * .5f, y + h * .80f, 100);
            pose.scale(-scale, -scale, scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.scale(-1, -1, 1);
            pose.translate(0, -1.501, 0);
            chassis.renderToBuffer(pose, buffers.getBuffer(chassis.renderType(TEXTURE)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1);
            pose.popPose();
            for (String id : slots.keySet()) {
                var entry = slots.getAsJsonObject(id);
                var spec = id.equals(selected) && draft != null ? draft : entry.getAsJsonObject("spec");
                var pos = spec.getAsJsonArray("position");
                float size = spec.get("size").getAsFloat();
                pose.pushPose();
                pose.translate(pos.get(0).getAsDouble(), pos.get(1).getAsDouble(), pos.get(2).getAsDouble());
                markers.put(id, pose.last().pose().transformPosition(new Vector3f(0, size / 2, 0)));
                String module = id.equals(selected) && hoveredModule != null ? hoveredModule
                        : entry.has("module") ? entry.get("module").getAsString() : "";
                var item = catalog.has(module) ? BuiltInRegistries.ITEM.get(ResourceLocation.parse(
                        catalog.getAsJsonObject(module).get("icon").getAsString())) : ModItems.CHAIR_MODULE_ITEM;
                ChairModuleRenderer.draw(mc.getItemRenderer(), new ItemStack(item), size, spec.get("yaw").getAsFloat(), pose,
                        buffers, LightTexture.FULL_BRIGHT, mc.level);
                pose.popPose();
            }
            buffers.endBatch();
        } finally {
            pose.popPose();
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
