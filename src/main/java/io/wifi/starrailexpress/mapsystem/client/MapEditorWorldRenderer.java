/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.mapsystem.client;
import io.wifi.utils.SreI18n;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.mapsystem.MapPackageManifest;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.TaskBlockOverlayRenderer;

import java.util.Locale;
import java.util.Map;

/**
 * Blender / Unity 风格 3D 场景视口渲染器：
 * 绘制地图所有区域包围盒、六面缩放手柄、点位/房间/任务点/路径点标记、RGB XYZ 轴向 Gizmo、
 * 方块选区包围盒与实时拖拽预览线框。
 */
@Environment(EnvType.CLIENT)
public final class MapEditorWorldRenderer {
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new ByteBufferBuilder(65536));

    private MapEditorWorldRenderer() {
    }

    public static void register() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(MapEditorWorldRenderer::render);
    }

    private static void render(WorldRenderContext context) {
        if (!MapEditorClient.isActive() || context.matrixStack() == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        MapPackageManifest m = MapEditorClient.manifest();
        var state = MapEditorClient.state();
        PoseStack pose = context.matrixStack();
        Vec3 cam = context.camera().getPosition();
        String selected = MapEditorClient.selectedId();
        String hovered = MapEditorClient.hoveredObjectId();

        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);

        VertexConsumer lines = BUFFER.getBuffer(TaskBlockOverlayRenderer.ALWAYS_VISIBLE_THICK_LINES);

        // 1. 区域包围盒
        drawArea(pose, lines, "area:playArea", m.playArea.toAABB(), 0x44DD66, selected, hovered);
        drawArea(pose, lines, "area:resetPasteArea", m.resetPasteArea.toAABB(), 0x33D6FF, selected, hovered);
        if (!m.resetTemplateArea.isEmpty()) {
            drawArea(pose, lines, "area:resetTemplateArea", m.resetTemplateArea.toAABB(), 0x4D7BFF, selected, hovered);
        }
        if (m.sceneAreaConfigured && !m.sceneArea.isEmpty()) {
            drawArea(pose, lines, "area:sceneArea", m.sceneArea.toAABB(), 0xEE55FF, selected, hovered);
        }
        if (m.settings != null && m.settings.meetingEnabled) {
            AABB chairBox = MapEditorClient.getAreaBox(m, "area:meetingChairScanBox");
            if (chairBox != null) {
                drawArea(pose, lines, "area:meetingChairScanBox", chairBox, 0xFF9933, selected, hovered);
            }
        }

        // 2. 方块选区包围盒（Pos1 / Pos2）
        if (state.selPos1() != null) {
            drawBoxColor(pose, lines, new AABB(state.selPos1()), 0xFFD4AF37, 0.95f);
        }
        if (state.selPos2() != null) {
            drawBoxColor(pose, lines, new AABB(state.selPos2()), 0xFF5EB7D8, 0.95f);
        }
        if (state.selPos1() != null && state.selPos2() != null) {
            BlockPos p1 = state.selPos1();
            BlockPos p2 = state.selPos2();
            AABB selBox = new AABB(
                    Math.min(p1.getX(), p2.getX()), Math.min(p1.getY(), p2.getY()), Math.min(p1.getZ(), p2.getZ()),
                    Math.max(p1.getX(), p2.getX()) + 1.0, Math.max(p1.getY(), p2.getY()) + 1.0, Math.max(p1.getZ(), p2.getZ()) + 1.0);
            drawBoxColor(pose, lines, selBox, 0xFFFFD450, 0.9f);
        }

        // 3. 地图原点锚点十字标记
        BlockPos origin = state.origin();
        Vec3 oCenter = new Vec3(origin.getX(), origin.getY(), origin.getZ());
        drawCross(pose, lines, oCenter, 1.4, 0xFFFFFFFF);

        // 4. 点位 / 房间 / 会议 / 任务点 / 路径点
        Vec3 sp = new Vec3(m.spectatorSpawnPos.x, m.spectatorSpawnPos.y, m.spectatorSpawnPos.z);
        drawPointMarker(pose, lines, "point:spectatorSpawn", sp, 0xC866FF, selected, hovered);
        drawOrientationArrow(pose, lines, sp, m.spectatorSpawnPos.yaw, m.spectatorSpawnPos.pitch, 0xE6A8FF);

        if (m.settings != null && m.settings.meetingPosition != null) {
            drawPointMarker(pose, lines, "point:meeting", m.settings.meetingPosition.toVec3(), 0xFF8833, selected, hovered);
        }
        if (m.settings != null && m.settings.halloweenNpcSpawnPos != null
                && !(m.settings.halloweenNpcSpawnPos.x == 0 && m.settings.halloweenNpcSpawnPos.y == 0
                && m.settings.halloweenNpcSpawnPos.z == 0)) {
            var hp = m.settings.halloweenNpcSpawnPos;
            drawPointMarker(pose, lines, "point:halloweenNpc", new Vec3(hp.x + 0.5, hp.y + 0.5, hp.z + 0.5),
                    0xFFAA22, selected, hovered);
        }

        for (Map.Entry<Integer, MapPackageManifest.Vec3Data> e : m.roomPositions.entrySet()) {
            if (e.getValue() == null) continue;
            drawPointMarker(pose, lines, "room:" + e.getKey(), e.getValue().toVec3(), 0xFFD4AF37, selected, hovered);
        }

        for (int i = 0; i < m.taskPoints.size(); i++) {
            var tp = m.taskPoints.get(i);
            Vec3 p = new Vec3(tp.x + 0.5, tp.y + 0.5, tp.z + 0.5);
            if (p.distanceToSqr(cam) > 96 * 96) continue;
            int col = MapEditorClient.taskMeta(tp.taskType).color() & 0xFFFFFF;
            drawPointMarker(pose, lines, "task:" + i, p, col, selected, hovered);
        }

        for (int i = 0; i < m.waypoints.size(); i++) {
            var wp = m.waypoints.get(i);
            Vec3 p = new Vec3(wp.x + 0.5, wp.y + 0.5, wp.z + 0.5);
            drawPointMarker(pose, lines, "waypoint:" + i, p, wp.color & 0xFFFFFF, selected, hovered);
        }

        // 5. 选中对象的 Blender/Unity 3D RGB Transform Gizmo 与六面缩放手柄
        Vec3 selAnchor = MapEditorClient.getObjectAnchor(m, selected);
        if (selAnchor != null) {
            Vec3 gizmoCenter = MapEditorClient.isGrabbing() && selected.equals(MapEditorClient.grabTargetId())
                    ? selAnchor.add(MapEditorClient.grabCurrentDelta())
                    : selAnchor;
            drawXyzGizmo(pose, lines, gizmoCenter, MapEditorClient.hoveredHandle(), MapEditorClient.grabHandle());

            if (selected.startsWith("area:") && MapEditorClient.toolMode() == MapEditorClient.ToolMode.GIZMO_RESIZE) {
                AABB areaBox = MapEditorClient.getAreaBox(m, selected);
                if (areaBox != null) {
                    if (MapEditorClient.isGrabbing() && selected.equals(MapEditorClient.grabTargetId())) {
                        areaBox = MapEditorClient.applyBoxDelta(areaBox, MapEditorClient.grabHandle(),
                                MapEditorClient.grabCurrentDelta());
                    }
                    for (Map.Entry<MapEditorClient.GizmoHandle, Vec3> fh : MapEditorClient.faceHandleCenters(areaBox).entrySet()) {
                        boolean active = fh.getKey() == MapEditorClient.hoveredHandle()
                                || fh.getKey() == MapEditorClient.grabHandle();
                        double r = active ? 0.42 : 0.28;
                        int col = active ? 0xFFFFEE33 : 0xFF66EEFF;
                        drawBoxColor(pose, lines,
                                new AABB(fh.getValue().subtract(r, r, r), fh.getValue().add(r, r, r)), col, 0.95f);
                    }
                }
            }
        }

        // 6. 实时拖拽预览幽灵框
        if (MapEditorClient.isGrabbing()) {
            String target = MapEditorClient.grabTargetId();
            Vec3 delta = MapEditorClient.grabCurrentDelta();
            if (target.startsWith("area:")) {
                AABB box = MapEditorClient.getAreaBox(m, target);
                if (box != null) {
                    AABB preview = MapEditorClient.applyBoxDelta(box, MapEditorClient.grabHandle(), delta);
                    drawBoxColor(pose, lines, preview, 0xFFFFEE44, 1.0f);
                }
            } else {
                Vec3 base = MapEditorClient.getObjectAnchor(m, target);
                if (base != null) {
                    Vec3 previewPos = base.add(delta);
                    drawBoxColor(pose, lines,
                            new AABB(previewPos.subtract(0.35, 0.35, 0.35), previewPos.add(0.35, 0.35, 0.35)),
                            0xFFFFEE44, 1.0f);
                }
            }
        }

        BUFFER.endBatch();

        // 7. 3D 空间文字标签（限近距离 42 格内最多 36 个，保证帧率）
        renderLabels(mc, pose, cam, m, state.origin(), selected);
        BUFFER.endBatch();

        pose.popPose();
    }

    private static void drawArea(PoseStack pose, VertexConsumer lines, String id, AABB box, int rgb,
                                 String selected, String hovered) {
        if (MapPackageManifest.isDegenerate(box)) return;
        boolean isSel = id.equals(selected);
        boolean isHov = id.equals(hovered);
        int col = isSel ? 0xFFFFF066 : (isHov ? 0xFFFFFFFF : rgb);
        float alpha = isSel ? 1.0f : 0.72f;
        drawBoxColor(pose, lines, box, col, alpha);
    }

    private static void drawPointMarker(PoseStack pose, VertexConsumer lines, String id, Vec3 pos, int rgb,
                                        String selected, String hovered) {
        boolean isSel = id.equals(selected);
        boolean isHov = id.equals(hovered);
        double r = isSel ? 0.42 : (isHov ? 0.36 : 0.28);
        int col = isSel ? 0xFFFFF066 : (isHov ? 0xFFFFFFFF : rgb);
        drawBoxColor(pose, lines, new AABB(pos.subtract(r, r, r), pos.add(r, r, r)), col, 0.95f);
        drawCross(pose, lines, pos, r * 1.45, col);
    }

    private static void drawXyzGizmo(PoseStack pose, VertexConsumer lines, Vec3 origin,
                                     MapEditorClient.GizmoHandle hovered, MapEditorClient.GizmoHandle active) {
        double len = 2.2;
        boolean xHi = hovered == MapEditorClient.GizmoHandle.AXIS_X || active == MapEditorClient.GizmoHandle.AXIS_X;
        boolean yHi = hovered == MapEditorClient.GizmoHandle.AXIS_Y || active == MapEditorClient.GizmoHandle.AXIS_Y;
        boolean zHi = hovered == MapEditorClient.GizmoHandle.AXIS_Z || active == MapEditorClient.GizmoHandle.AXIS_Z;

        drawAxisShaft(pose, lines, origin, origin.add(len, 0, 0), xHi ? 0xFFFFF044 : 0xFFFF3B3B);
        drawAxisShaft(pose, lines, origin, origin.add(0, len, 0), yHi ? 0xFFFFF044 : 0xFF45E645);
        drawAxisShaft(pose, lines, origin, origin.add(0, 0, len), zHi ? 0xFFFFF044 : 0xFF3E8CFF);
    }

    private static void drawAxisShaft(PoseStack pose, VertexConsumer lines, Vec3 start, Vec3 end, int rgb) {
        drawLine(pose, lines, start, end, rgb, 1.0f);
        double tip = 0.18;
        drawBoxColor(pose, lines, new AABB(end.subtract(tip, tip, tip), end.add(tip, tip, tip)), rgb, 1.0f);
    }

    private static void drawOrientationArrow(PoseStack pose, VertexConsumer lines, Vec3 pos, float yaw, float pitch, int rgb) {
        float radYaw = -yaw * Mth.DEG_TO_RAD;
        float radPitch = -pitch * Mth.DEG_TO_RAD;
        double cosPitch = Math.cos(radPitch);
        Vec3 dir = new Vec3(Math.sin(radYaw) * cosPitch, Math.sin(radPitch), Math.cos(radYaw) * cosPitch);
        drawAxisShaft(pose, lines, pos, pos.add(dir.scale(1.8)), rgb);
    }

    private static void drawCross(PoseStack pose, VertexConsumer lines, Vec3 c, double r, int rgb) {
        drawLine(pose, lines, c.add(-r, 0, 0), c.add(r, 0, 0), rgb, 0.9f);
        drawLine(pose, lines, c.add(0, -r, 0), c.add(0, r, 0), rgb, 0.9f);
        drawLine(pose, lines, c.add(0, 0, -r), c.add(0, 0, r), rgb, 0.9f);
    }

    private static void drawLine(PoseStack pose, VertexConsumer lines, Vec3 a, Vec3 b, int rgb, float alpha) {
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float bl = (rgb & 0xFF) / 255f;
        Vec3 d = b.subtract(a);
        double len = Math.max(1e-5, d.length());
        float nx = (float) (d.x / len);
        float ny = (float) (d.y / len);
        float nz = (float) (d.z / len);
        var last = pose.last();
        lines.addVertex(last, (float) a.x, (float) a.y, (float) a.z).setColor(r, g, bl, alpha).setNormal(last, nx, ny, nz);
        lines.addVertex(last, (float) b.x, (float) b.y, (float) b.z).setColor(r, g, bl, alpha).setNormal(last, nx, ny, nz);
    }

    private static void drawBoxColor(PoseStack pose, VertexConsumer lines, AABB box, int rgb, float alpha) {
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        LevelRenderer.renderLineBox(pose, lines, box, r, g, b, alpha);
    }

    private static void renderLabels(Minecraft mc, PoseStack pose, Vec3 cam, MapPackageManifest m,
                                     BlockPos origin, String selected) {
        int budget = 36;
        drawBillboard(mc, pose, cam, new Vec3(origin.getX(), origin.getY() + 1.6, origin.getZ()),
                "ORIGIN (" + origin.getX() + "," + origin.getY() + "," + origin.getZ() + ")", 0xFFFFFFFF);
        budget--;

        drawBillboardIfNear(mc, pose, cam, new Vec3(m.spectatorSpawnPos.x, m.spectatorSpawnPos.y + 0.9, m.spectatorSpawnPos.z),
                SreI18n.tr("sre.auto.6568da09750c"), 0xFFE6A8FF);
        if (m.settings != null && m.settings.meetingPosition != null) {
            drawBillboardIfNear(mc, pose, cam, m.settings.meetingPosition.toVec3().add(0, 0.9, 0),
                    SreI18n.tr("sre.auto.5957feabf195"), 0xFFFFAA55);
        }

        for (Map.Entry<Integer, MapPackageManifest.Vec3Data> e : m.roomPositions.entrySet()) {
            if (budget <= 0 || e.getValue() == null) break;
            Vec3 p = e.getValue().toVec3().add(0, 0.85, 0);
            if (p.distanceToSqr(cam) <= 42 * 42) {
                drawBillboard(mc, pose, cam, p, SreI18n.tr("sre.auto.8f9e7959d390") + e.getKey(),
                        ("room:" + e.getKey()).equals(selected) ? 0xFFFFFF55 : 0xFFFFD477);
                budget--;
            }
        }
        for (int i = 0; i < m.taskPoints.size() && budget > 0; i++) {
            var tp = m.taskPoints.get(i);
            Vec3 p = new Vec3(tp.x + 0.5, tp.y + 1.15, tp.z + 0.5);
            if (p.distanceToSqr(cam) <= 32 * 32) {
                var meta = MapEditorClient.taskMeta(tp.taskType);
                String lbl = meta.name() + (tp.custom ? "*" : "");
                drawBillboard(mc, pose, cam, p, lbl,
                        ("task:" + i).equals(selected) ? 0xFFFFFF55 : (0xFF000000 | meta.color()));
                budget--;
            }
        }
        for (int i = 0; i < m.waypoints.size() && budget > 0; i++) {
            var wp = m.waypoints.get(i);
            Vec3 p = new Vec3(wp.x + 0.5, wp.y + 1.25, wp.z + 0.5);
            if (p.distanceToSqr(cam) <= 48 * 48) {
                drawBillboard(mc, pose, cam, p, "★ " + wp.name, 0xFF000000 | (wp.color & 0xFFFFFF));
                budget--;
            }
        }

        if (MapEditorClient.isGrabbing()) {
            Vec3 anchor = MapEditorClient.getObjectAnchor(m, MapEditorClient.grabTargetId());
            if (anchor != null) {
                Vec3 d = MapEditorClient.grabCurrentDelta();
                Vec3 p = anchor.add(d).add(0, 1.5, 0);
                String txt = String.format(Locale.ROOT, "Δ(%.2f, %.2f, %.2f)", d.x, d.y, d.z);
                drawBillboard(mc, pose, cam, p, txt, 0xFFFFFF44);
            }
        }
    }

    private static void drawBillboardIfNear(Minecraft mc, PoseStack pose, Vec3 cam, Vec3 pos, String text, int color) {
        if (pos.distanceToSqr(cam) <= 48 * 48) {
            drawBillboard(mc, pose, cam, pos, text, color);
        }
    }

    private static void drawBillboard(Minecraft mc, PoseStack pose, Vec3 cam, Vec3 pos, String text, int color) {
        pose.pushPose();
        pose.translate(pos.x, pos.y, pos.z);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(-0.02F, -0.02F, 0.02F);
        mc.font.drawInBatch(text, -mc.font.width(text) / 2.0F, 0, color, false,
                pose.last().pose(), BUFFER, Font.DisplayMode.SEE_THROUGH, 0x90000000, 15728880);
        pose.popPose();
    }
}
