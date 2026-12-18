package org.agmas.noellesroles.wheelchair.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.ui.UiText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.entity.WheelchairEntityModel;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.wheelchair.ChairGuide;
import org.agmas.noellesroles.wheelchair.ChairFrame;
import org.agmas.noellesroles.wheelchair.ChairGroundSupport;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.util.*;

final class ChairPreview {
    private static final ResourceLocation TEXTURE = Noellesroles.id("textures/entity/wheelchair.png");
    private static final int[][] BOX_FACES = {
            { 0, 2, 6, 4 }, { 1, 3, 7, 5 }, { 0, 1, 5, 4 },
            { 2, 3, 7, 6 }, { 0, 2, 3, 1 }, { 4, 6, 7, 5 }
    };

    private final WheelchairEntityModel chassis = new WheelchairEntityModel(Minecraft.getInstance()
            .getEntityModels().bakeLayer(WheelchairEntityModel.SEAT));
    private final Map<String, Vector3f> markers = new LinkedHashMap<>();
    private final List<CalloutNode> callouts = new ArrayList<>();
    private final Matrix4f projection = new Matrix4f();

    ItemStack moduleRoot;
    ChairFrame frame = ChairFrame.STANDARD;
    float yaw = 32f;
    float pitch = 18f;
    float zoom = 1.0f;
    float panX;
    float panY;

    private float targetYaw = 32f;
    private float targetPitch = 18f;
    private float targetZoom = 1.0f;
    private boolean autoFocus;
    private long lastRenderNanos = System.nanoTime();

    private record CalloutNode(String id, int x, int y, int w, int h, int anchorX, int anchorY, boolean leftSide,
                               ItemStack icon, String label, boolean occupied) {}

    void setCameraPreset(float yaw, float pitch, float zoom) {
        this.targetYaw = Mth.wrapDegrees(yaw);
        this.targetPitch = Mth.clamp(pitch, -65f, 80f);
        this.targetZoom = Mth.clamp(zoom, 0.55f, 2.5f);
        this.panX = 0f;
        this.panY = 0f;
        this.autoFocus = true;
    }

    void resetView() {
        setCameraPreset(32f, 18f, 1.0f);
    }

    void cancelAutoFocus() {
        this.autoFocus = false;
    }

    void addPan(double dx, double dy) {
        this.autoFocus = false;
        this.panX = Mth.clamp(this.panX + (float) dx, -180f, 180f);
        this.panY = Mth.clamp(this.panY + (float) dy, -140f, 140f);
    }

    void addOrbit(double dx, double dy) {
        this.autoFocus = false;
        this.yaw = Mth.wrapDegrees(this.yaw - (float) dx * 0.9f);
        this.pitch = Mth.clamp(this.pitch + (float) dy * 0.75f, -65f, 80f);
    }

    void addZoom(double scrollDelta) {
        this.autoFocus = false;
        this.zoom = Mth.clamp(this.zoom * (float) Math.pow(1.12, scrollDelta), 0.55f, 2.5f);
    }

    void focusSlot(@Nullable JsonObject spec) {
        if (spec == null || !spec.has("position")) return;
        var pos = spec.getAsJsonArray("position");
        double px = pos.get(0).getAsDouble();
        double py = pos.get(1).getAsDouble();
        double pz = pos.get(2).getAsDouble();
        if (Math.hypot(px, pz) < 0.14) {
            if (py < 0.2) {
                targetYaw = 42f;
                targetPitch = 6f;
                targetZoom = 1.15f;
            } else {
                targetYaw = 32f;
                targetPitch = 22f;
                targetZoom = 1.08f;
            }
        } else {
            float base = (float) -Math.toDegrees(Math.atan2(px, pz));
            float offset = px >= 0 ? 22f : -22f;
            targetYaw = Mth.wrapDegrees(base + offset);
            targetPitch = Mth.clamp(14f + (float) (py - 0.35) * 20f, -15f, 45f);
            targetZoom = 1.16f;
        }
        panX *= 0.35f;
        panY *= 0.35f;
        autoFocus = true;
    }

    Vector3f displacement(double dx, double dy) {
        return projection.transformDirection(new Vector3f((float) dx, (float) dy, 0));
    }

    @Nullable String pick(double mx, double my) {
        for (var node : callouts) {
            if (mx >= node.x && mx < node.x + node.w && my >= node.y && my < node.y + node.h) {
                return node.id;
            }
        }
        String hit = null;
        float nearest = -Float.MAX_VALUE;
        for (var entry : markers.entrySet()) {
            var p = entry.getValue();
            if (Math.hypot(mx - p.x, my - p.y) <= 10 && p.z > nearest) {
                hit = entry.getKey();
                nearest = p.z;
            }
        }
        return hit;
    }

    @Nullable String hoveredSlot(double mx, double my) {
        return pick(mx, my);
    }

    void render(GuiGraphics g, int x, int y, int w, int h, JsonObject slots, JsonObject catalog,
                String selected, JsonObject draft, @Nullable String hoveredModule,
                float rotationPreview, boolean hasRotationPreview,
                boolean showEmptyPlaceholders, int mouseX, int mouseY) {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastRenderNanos) / 1_000_000_000f));
        lastRenderNanos = now;
        if (autoFocus) {
            float alpha = 1f - (float) Math.exp(-9.5 * dt);
            yaw = Mth.wrapDegrees(yaw + Mth.wrapDegrees(targetYaw - yaw) * alpha);
            pitch = Mth.lerp(alpha, pitch, targetPitch);
            zoom = Mth.lerp(alpha, zoom, targetZoom);
            if (Math.abs(Mth.wrapDegrees(targetYaw - yaw)) < 0.25f
                    && Math.abs(targetPitch - pitch) < 0.25f
                    && Math.abs(targetZoom - zoom) < 0.005f) {
                yaw = targetYaw;
                pitch = targetPitch;
                zoom = targetZoom;
                autoFocus = false;
            }
        }

        var mc = Minecraft.getInstance();
        var pose = g.pose();
        var buffers = mc.renderBuffers().bufferSource();
        boolean fourWheel = frame == ChairFrame.FOUR_WHEEL;
        float scale = Math.min(w / (fourWheel ? 3.5f : 2.35f), h / (fourWheel ? 2.65f : 1.95f)) * zoom;
        markers.clear();
        callouts.clear();

        Map<String, ItemStack> slotIcons = new LinkedHashMap<>();
        Map<String, String> slotLabels = new LinkedHashMap<>();
        Map<String, Boolean> slotOccupied = new LinkedHashMap<>();

        g.enableScissor(x, y, x + w, y + h);
        g.flush();
        // Y 轴在 GUI 正交空间被负缩放翻转，必须同步翻转正面绕序否则 3D 模型会背面剔除。
        int winding = GL11.glGetInteger(GL11.GL_FRONT_FACE);
        GL11.glFrontFace(winding == GL11.GL_CCW ? GL11.GL_CW : GL11.GL_CCW);
        Lighting.setupForEntityInInventory();
        pose.pushPose();
        try {
            pose.translate(x + w * 0.5f + panX, y + h * 0.72f + panY, 150);
            pose.scale(scale, -scale, scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            renderFloorGrid(buffers.getBuffer(RenderType.debugQuads()), pose.last().pose(), fourWheel);

            // 先应用编辑中的旋转和挂点草稿，再用同一批坐标拟合平地支撑面。
            record PreviewMount(String id, JsonObject spec, Vec3 point, float heading, String installedId,
                                String displayModule, boolean occupied, float displaySize) {}
            var mounts = new ArrayList<PreviewMount>();
            var support = new ChairGroundSupport();
            if (slots != null) {
                var selectedEntry = slots.has(selected) ? slots.getAsJsonObject(selected) : null;
                float baseSelectedRot = selectedEntry != null && selectedEntry.has("rotation")
                        ? selectedEntry.get("rotation").getAsFloat() : 0f;

                for (String id : slots.keySet()) {
                    var entry = slots.getAsJsonObject(id);
                    var spec = id.equals(selected) && draft != null ? draft : entry.getAsJsonObject("spec");
                    var pos = spec.getAsJsonArray("position");
                    float size = spec.get("size").getAsFloat();
                    var point = new Vec3(pos.get(0).getAsDouble(), pos.get(1).getAsDouble(), pos.get(2).getAsDouble());
                    float entryRot = entry.has("rotation") ? entry.get("rotation").getAsFloat() : 0f;
                    if (id.equals(selected) && hasRotationPreview) {
                        entryRot = rotationPreview;
                    }
                    float heading = spec.get("yaw").getAsFloat() + entryRot;

                    if (id.startsWith(selected + "/") && selectedEntry != null) {
                        var previous = selectedEntry.getAsJsonObject("spec");
                        var pivot = previous.getAsJsonArray("position");
                        float turn = 0f;
                        if (draft != null) {
                            var after = draft.getAsJsonArray("position");
                            turn += draft.get("yaw").getAsFloat() - previous.get("yaw").getAsFloat();
                            point = point.subtract(pivot.get(0).getAsDouble(), pivot.get(1).getAsDouble(), pivot.get(2).getAsDouble())
                                    .yRot((float) Math.toRadians(-turn))
                                    .add(after.get(0).getAsDouble(), after.get(1).getAsDouble(), after.get(2).getAsDouble());
                        }
                        if (hasRotationPreview) {
                            float rotDelta = rotationPreview - baseSelectedRot;
                            Vec3 currentPivot = draft != null
                                    ? new Vec3(draft.getAsJsonArray("position").get(0).getAsDouble(),
                                            draft.getAsJsonArray("position").get(1).getAsDouble(),
                                            draft.getAsJsonArray("position").get(2).getAsDouble())
                                    : new Vec3(pivot.get(0).getAsDouble(), pivot.get(1).getAsDouble(), pivot.get(2).getAsDouble());
                            point = point.subtract(currentPivot)
                                    .yRot((float) Math.toRadians(-rotDelta))
                                    .add(currentPivot);
                            turn += rotDelta;
                        }
                        heading += turn;
                    }

                    boolean isHoveredPreview = id.equals(selected) && hoveredModule != null;
                    String installedId = entry.has("module") ? entry.get("module").getAsString() : "";
                    String displayModule = isHoveredPreview ? hoveredModule : installedId;
                    boolean occupied = !displayModule.isEmpty() && catalog != null && catalog.has(displayModule);

                    var definition = occupied ? ChairGuide.client.modules().get(ResourceLocation.parse(displayModule)) : null;
                    float displaySize = definition == null ? size : definition.displaySize(size);
                    if (moduleRoot == null && ChairGroundSupport.runningGear(definition)) {
                        support.add(id, point, definition, 0);
                    }
                    point = point.add(0, ChairGroundSupport.centerOffset(definition, displaySize), 0);
                    mounts.add(new PreviewMount(id, spec, point, heading, installedId, displayModule, occupied, displaySize));
                }
            }
            var body = support.solve();
            pose.translate(0, body.height(), 0);
            pose.mulPose(body.rotation());
            projection.set(pose.last().pose()).invert();

            pose.pushPose();
            if (moduleRoot != null) {
                ChairModuleRenderer.draw(mc.getItemRenderer(), moduleRoot, .34f, 0, pose, buffers, LightTexture.FULL_BRIGHT, mc.level);
            } else if (frame == ChairFrame.BICYCLE) {
                ChairModuleRenderer.drawBicycleFrame(mc.getItemRenderer(), pose, buffers, LightTexture.FULL_BRIGHT, mc.level);
            } else {
                pose.mulPose(Axis.YP.rotationDegrees(180));
                pose.scale(-1, -1, 1);
                chassis.showFourWheel(fourWheel);
                pose.translate(0, -1.501, 0);
                chassis.renderToBuffer(pose, buffers.getBuffer(chassis.renderType(TEXTURE)),
                        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1);
            }
            pose.popPose();

            if (slots != null) {
                for (var mount : mounts) {
                    String id = mount.id();
                    var spec = mount.spec();
                    float size = spec.get("size").getAsFloat();
                    Vec3 point = mount.point();
                    float heading = mount.heading();
                    String installedId = mount.installedId();
                    String displayModule = mount.displayModule();
                    boolean occupied = mount.occupied();
                    float displaySize = mount.displaySize();
                    pose.pushPose();
                    pose.translate(point.x, point.y + support.travel(id), point.z);
                    markers.put(id, pose.last().pose().transformPosition(new Vector3f(0, displaySize / 2, 0)));

                    if (id.equals(selected) && showEmptyPlaceholders) {
                        renderMountAxes(buffers.getBuffer(RenderType.debugQuads()), pose.last().pose(), size * 0.9f);
                    }

                    slotOccupied.put(id, !installedId.isEmpty());
                    slotLabels.put(id, ChairGuide.name(spec.get("name").getAsString()).getString());
                    if (!installedId.isEmpty() && catalog != null && catalog.has(installedId)) {
                        var iconItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse(
                                catalog.getAsJsonObject(installedId).get("icon").getAsString()));
                        slotIcons.put(id, new ItemStack(iconItem));
                    } else {
                        slotIcons.put(id, ItemStack.EMPTY);
                    }

                    if (occupied) {
                        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(
                                catalog.getAsJsonObject(displayModule).get("icon").getAsString()));
                        ChairModuleRenderer.draw(mc.getItemRenderer(), new ItemStack(item), displaySize, heading, pose,
                                buffers, LightTexture.FULL_BRIGHT, mc.level);
                    } else if (showEmptyPlaceholders) {
                        ChairModuleRenderer.draw(mc.getItemRenderer(), new ItemStack(ModItems.CHAIR_MODULE_ITEM), size, heading, pose,
                                buffers, LightTexture.FULL_BRIGHT, mc.level);
                    }
                    pose.popPose();
                }
            }
            buffers.endBatch();
        } finally {
            pose.popPose();
            GL11.glFrontFace(winding);
            Lighting.setupFor3DItems();
            g.disableScissor();
        }

        // 所有 2D 锚点、引线与悬浮卡片在 GL 状态还原后绘制。
        g.enableScissor(x, y, x + w, y + h);
        pose.pushPose();
        pose.translate(0, 0, 220);

        String hoveredId = hoveredSlot(mouseX, mouseY);

        if (moduleRoot == null && w >= 220 && h >= 150 && !markers.isEmpty()) {
            buildCallouts(x, y, w, h, selected, slotIcons, slotLabels, slotOccupied);
            for (var node : callouts) {
                boolean isSel = node.id.equals(selected);
                boolean isHov = node.id.equals(hoveredId);
                drawLeaderLine(g, node.anchorX, node.anchorY, node.x, node.y + node.h / 2, node.w, node.leftSide,
                        isSel ? SRETheme.BRASS_BRIGHT : (isHov ? SRETheme.BRASS : 0x886B522D));
            }
            for (var node : callouts) {
                boolean isSel = node.id.equals(selected);
                boolean isHov = node.id.equals(hoveredId);
                int bg = isSel ? SRETheme.SELECTED_TOP : (isHov ? SRETheme.CARD_BG_HOVER : 0xD81A1511);
                int border = isSel ? SRETheme.BRASS_BRIGHT : (isHov ? SRETheme.BRASS : SRETheme.CARD_BORDER);
                UiSurface.card(g, node.x, node.y, node.w, node.h, bg, border, UiSurface.RADIUS_ROW);
                if (isSel) {
                    g.fill(node.x + 1, node.y + 2, node.x + 3, node.y + node.h - 2, SRETheme.BRASS_BRIGHT);
                }
                if (!node.icon.isEmpty()) {
                    g.renderItem(node.icon, node.x + 3, node.y + 2);
                } else {
                    g.fill(node.x + 4, node.y + 3, node.x + 18, node.y + 17, 0x44100D0A);
                    g.renderOutline(node.x + 4, node.y + 3, 14, 14, SRETheme.CARD_BORDER);
                    UiText.drawCentered(g, mc.font, Component.literal("+"), node.x + 11, node.y + 6,
                            isSel ? SRETheme.BRASS_BRIGHT : SRETheme.MUTED);
                }
                int textX = node.x + 21;
                int textMaxW = Math.max(8, node.w - 24);
                String clipped = MapUiGraphics.clip(mc.font, node.label, textMaxW);
                int textColor = isSel ? SRETheme.TITLE : (node.occupied ? SRETheme.TEXT : SRETheme.MUTED);
                UiText.draw(g, mc.font, Component.literal(clipped), textX, node.y + 6, textColor);
            }
        }

        // 为所有挂点绘制轻量 3D 锚点圆环（选中态加高亮外框）。
        for (var entry : markers.entrySet()) {
            var p = entry.getValue();
            if (p.x < x + 2 || p.x >= x + w - 2 || p.y < y + 2 || p.y >= y + h - 2) continue;
            int mx = Math.round(p.x);
            int my = Math.round(p.y);
            boolean isSel = entry.getKey().equals(selected);
            boolean isHov = entry.getKey().equals(hoveredId);
            if (isSel) {
                g.fill(mx - 5, my - 5, mx + 6, my + 6, 0x44F0C878);
                g.renderOutline(mx - 5, my - 5, 11, 11, SRETheme.BRASS_BRIGHT);
                g.fill(mx - 1, my - 1, mx + 2, my + 2, SRETheme.BRASS_BRIGHT);
            } else if (isHov) {
                g.renderOutline(mx - 4, my - 4, 9, 9, SRETheme.BRASS);
                g.fill(mx - 1, my - 1, mx + 2, my + 2, SRETheme.BRASS);
            } else {
                g.renderOutline(mx - 3, my - 3, 7, 7, 0xAA8A7346);
                g.fill(mx, my, mx + 1, my + 1, SRETheme.GOLD);
            }
        }

        pose.popPose();
        g.disableScissor();
    }

    private void buildCallouts(int vx, int vy, int vw, int vh, String selected,
                               Map<String, ItemStack> icons, Map<String, String> labels, Map<String, Boolean> occupied) {
        int cardW = Mth.clamp((vw - 140) / 2, 68, 98);
        int cardH = 20;
        int gap = 4;
        int maxPerSide = Math.max(1, (vh - 28) / (cardH + gap));

        List<Candidate> left = new ArrayList<>();
        List<Candidate> right = new ArrayList<>();
        float centerX = vx + vw * 0.5f;

        for (var entry : markers.entrySet()) {
            String id = entry.getKey();
            Vector3f p = entry.getValue();
            int prio = id.equals(selected) ? 3 : (!id.contains("/") ? 2 : (id.startsWith(selected + "/") ? 2 : 1));
            var c = new Candidate(id, p.x, p.y, prio);
            if (p.x < centerX) left.add(c);
            else right.add(c);
        }

        layoutCalloutSide(left, true, vx + 6, vy + 8, vy + vh - 22, cardW, cardH, gap, maxPerSide, icons, labels, occupied);
        layoutCalloutSide(right, false, vx + vw - 6 - cardW, vy + 8, vy + vh - 22, cardW, cardH, gap, maxPerSide, icons, labels, occupied);
    }

    private void layoutCalloutSide(List<Candidate> list, boolean leftSide, int cardX, int minY, int maxY,
                                   int cardW, int cardH, int gap, int maxPerSide,
                                   Map<String, ItemStack> icons, Map<String, String> labels, Map<String, Boolean> occupied) {
        if (list.isEmpty()) return;
        list.sort((a, b) -> {
            int p = Integer.compare(b.priority, a.priority);
            return p != 0 ? p : Float.compare(a.my, b.my);
        });
        if (list.size() > maxPerSide) {
            list = new ArrayList<>(list.subList(0, maxPerSide));
        }
        list.sort(Comparator.comparingDouble(c -> c.my));

        int n = list.size();
        int[] ys = new int[n];
        for (int i = 0; i < n; i++) {
            ys[i] = Math.round(list.get(i).my - cardH * 0.5f);
        }
        int cursor = minY;
        for (int i = 0; i < n; i++) {
            ys[i] = Math.max(ys[i], cursor);
            cursor = ys[i] + cardH + gap;
        }
        int limit = maxY - cardH;
        for (int i = n - 1; i >= 0; i--) {
            ys[i] = Math.min(ys[i], limit);
            limit = ys[i] - cardH - gap;
        }

        for (int i = 0; i < n; i++) {
            var c = list.get(i);
            if (ys[i] < minY - 4 || ys[i] + cardH > maxY + 4) continue;
            callouts.add(new CalloutNode(
                    c.id, cardX, ys[i], cardW, cardH,
                    Math.round(c.mx), Math.round(c.my), leftSide,
                    icons.getOrDefault(c.id, ItemStack.EMPTY),
                    labels.getOrDefault(c.id, c.id),
                    occupied.getOrDefault(c.id, false)
            ));
        }
    }

    private record Candidate(String id, float mx, float my, int priority) {}

    private static void drawLeaderLine(GuiGraphics g, int ax, int ay, int cardX, int cardCy, int cardW, boolean leftSide, int color) {
        int edgeX = leftSide ? cardX + cardW : cardX;
        int elbowX = leftSide ? Math.max(edgeX + 6, Math.min(ax, edgeX + 16))
                : Math.min(edgeX - 6, Math.max(ax, edgeX - 16));
        drawHLine(g, edgeX, elbowX, cardCy, color);
        drawVLine(g, elbowX, cardCy, ay, color);
        drawHLine(g, elbowX, ax, ay, color);
    }

    private static void drawHLine(GuiGraphics g, int x1, int x2, int y, int color) {
        int lo = Math.min(x1, x2), hi = Math.max(x1, x2);
        if (hi > lo) g.fill(lo, y, hi + 1, y + 1, color);
    }

    private static void drawVLine(GuiGraphics g, int x, int y1, int y2, int color) {
        int lo = Math.min(y1, y2), hi = Math.max(y1, y2);
        if (hi > lo) g.fill(x, lo, x + 1, hi + 1, color);
    }

    private static void renderFloorGrid(VertexConsumer vc, Matrix4f mat, boolean fourWheel) {
        float half = fourWheel ? 1.5f : 1.0f;
        float step = 0.5f;
        float r = 0.008f;
        for (float d = -half; d <= half + 1e-4f; d += step) {
            boolean edge = Math.abs(Math.abs(d) - half) < 1e-3f;
            int color = edge ? 0x55D9A441 : 0x26D9A441;
            bar(vc, mat, d - r, -r, -half, d + r, r, half, color);
            bar(vc, mat, -half, -r, d - r, half, r, d + r, color);
        }
        // 车头朝向标（+Z 方向），让 3D 旋转后一眼区分前后。
        bar(vc, mat, -0.14f, -r, half + 0.08f, 0.14f, r, half + 0.12f, 0xAAD9A441);
        bar(vc, mat, -0.07f, -r, half + 0.12f, 0.07f, r, half + 0.17f, 0xAAD9A441);
        bar(vc, mat, -0.025f, -r, half + 0.17f, 0.025f, r, half + 0.22f, 0xFFF0C878);
    }

    private static void renderMountAxes(VertexConsumer vc, Matrix4f mat, float len) {
        float r = 0.012f;
        bar(vc, mat, 0, -r, -r, len, r, r, 0xCCFF5555);
        bar(vc, mat, -r, 0, -r, r, len, r, 0xCC55FF55);
        bar(vc, mat, -r, -r, 0, r, r, len, 0xCC5588FF);
    }

    private static void bar(VertexConsumer vc, Matrix4f mat, float minX, float minY, float minZ,
                            float maxX, float maxY, float maxZ, int color) {
        float[] xs = { minX, maxX };
        float[] ys = { minY, maxY };
        float[] zs = { minZ, maxZ };
        for (int[] face : BOX_FACES) {
            for (int corner : face) {
                vc.addVertex(mat, xs[corner & 1], ys[(corner >> 1) & 1], zs[(corner >> 2) & 1]).setColor(color);
            }
        }
    }
}
