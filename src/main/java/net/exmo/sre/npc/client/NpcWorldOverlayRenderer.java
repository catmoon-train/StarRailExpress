package net.exmo.sre.npc.client;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.index.DevItems;
import io.wifi.starrailexpress.index.SREBlocks;
import net.exmo.sre.npc.block.NpcSpawnBlock;
import net.exmo.sre.npc.block.NpcSpawnBlockEntity;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.data.NpcWaypoint;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.exmo.sre.npc.item.NpcEditorToolItem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.TaskBlockOverlayRenderer;
import org.joml.Matrix4f;

import java.util.List;

/**
 * 创造模式手持 NPC 工具或生成方块时，在 3D 世界中透视绘制生成点、朝向箭头、巡逻路径连线与目击/逃跑半径圈。
 */
@Environment(EnvType.CLIENT)
public final class NpcWorldOverlayRenderer {

    private static final MultiBufferSource.BufferSource BUFFER =
            MultiBufferSource.immediate(new ByteBufferBuilder(65536));

    private NpcWorldOverlayRenderer() {
    }

    public static void register() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(NpcWorldOverlayRenderer::render);
    }

    private static void render(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || context.matrixStack() == null) return;
        if (!mc.player.isCreative()) return;

        ItemStack main = mc.player.getMainHandItem();
        ItemStack off = mc.player.getOffhandItem();
        boolean holdingTool = main.is(DevItems.NPC_TOOL) || off.is(DevItems.NPC_TOOL)
                || main.is(SREBlocks.NPC_SPAWN_BLOCK.asItem()) || off.is(SREBlocks.NPC_SPAWN_BLOCK.asItem());
        if (!holdingTool) return;

        PoseStack pose = context.matrixStack();
        Vec3 cam = context.camera().getPosition();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);

        VertexConsumer vc = BUFFER.getBuffer(TaskBlockOverlayRenderer.ALWAYS_VISIBLE_THICK_LINES);
        BlockPos playerPos = mc.player.blockPosition();
        List<PendingLabel> pendingLabels = new java.util.ArrayList<>();
        int minCx = (playerPos.getX() - 48) >> 4;
        int maxCx = (playerPos.getX() + 48) >> 4;
        int minCz = (playerPos.getZ() - 48) >> 4;
        int maxCz = (playerPos.getZ() + 48) >> 4;

        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                if (!mc.level.hasChunk(cx, cz)) continue;
                LevelChunk chunk = mc.level.getChunk(cx, cz);
                for (var entry : chunk.getBlockEntities().entrySet()) {
                    BlockEntity be = entry.getValue();
                    if (!(be instanceof NpcSpawnBlockEntity npcBe)) continue;
                    BlockPos pos = entry.getKey();
                    if (pos.distSqr(playerPos) > 48 * 48) continue;

                    boolean selected = NpcEditorToolItem.isSelectedBlock(mc.player, pos);
                    int boxColor = selected ? 0xFFF0C878 : 0xFF5EB7D8;
                    drawBox(pose, vc, new AABB(pos).deflate(0.02), boxColor);

                    float yaw = npcBe.getBlockState().hasProperty(NpcSpawnBlock.FACING)
                            ? npcBe.getBlockState().getValue(NpcSpawnBlock.FACING).toYRot()
                            : 0.0f;
                    Vec3 anchor = new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    drawFacingArrow(pose, vc, anchor, yaw, 0xFFD9A441);
                    NpcConfigData cfg = npcBe.getConfig();
                    drawConfigPathAndRings(pose, vc, anchor, cfg, selected);
                    if ((selected || pos.distSqr(playerPos) <= 24 * 24) && cfg.waypoints != null) {
                        collectWaypointLabels(pendingLabels, cfg.waypoints, selected);
                    }
                }
            }
        }

        // 同步绘制视野范围内的真实 SreNpcEntity 路径、补丁半径圈与当前选中的实体高亮
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof SreNpcEntity npc)) continue;
            if (npc.distanceToSqr(mc.player) > 48.0 * 48.0) continue;
            boolean selected = NpcEditorToolItem.isSelectedEntity(mc.player, npc.getId());
            if (selected) {
                drawBox(pose, vc, npc.getBoundingBox().inflate(0.06), 0xFFF0C878);
            }
            NpcConfigData.OverlayMeta meta = npc.getClientOverlayMeta();
            if (!meta.waypoints.isEmpty()) {
                drawWaypoints(pose, vc, npc.position().add(0, 0.25, 0), meta.waypoints,
                        "PATROL_LOOP".equals(meta.movementMode));
                if (selected || npc.distanceToSqr(mc.player) <= 24.0 * 24.0) {
                    collectWaypointLabels(pendingLabels, meta.waypoints, selected);
                }
            }
            if (selected) {
                if (meta.witnessEnabled) {
                    drawCircle(pose, vc, npc.getX(), npc.getY() + 0.1, npc.getZ(), meta.witnessRadius, 0xFFE06B65);
                }
                if (meta.fleeEnabled) {
                    drawCircle(pose, vc, npc.getX(), npc.getY() + 0.1, npc.getZ(), meta.fleeRadius, 0xFFE0AD5B);
                }
                if (meta.guardEnabled) {
                    drawCircle(pose, vc, npc.getX(), npc.getY() + 0.1, npc.getZ(), meta.guardRadius, 0xFF5EB7D8);
                }
                if (meta.medicAuraEnabled) {
                    drawCircle(pose, vc, npc.getX(), npc.getY() + 0.1, npc.getZ(), meta.medicAuraRadius, 0xFF72C17B);
                }
                if (meta.coronerEnabled) {
                    drawCircle(pose, vc, npc.getX(), npc.getY() + 0.1, npc.getZ(), meta.coronerRadius, 0xFFC78CFF);
                }
                if (meta.surveillanceEnabled) {
                    drawCircle(pose, vc, npc.getX(), npc.getY() + 0.1, npc.getZ(), meta.surveillanceRadius, 0xFFD9A441);
                }
            }
        }

        BUFFER.endBatch();

        if (!pendingLabels.isEmpty()) {
            renderWaypointLabels(mc, pose, pendingLabels);
            BUFFER.endBatch();
        }
        pose.popPose();
    }

    private record PendingLabel(double x, double y, double z, String text, int color) {
    }

    private static void collectWaypointLabels(List<PendingLabel> out, List<NpcWaypoint> wps, boolean selected) {
        for (int i = 0; i < wps.size(); i++) {
            NpcWaypoint wp = wps.get(i);
            String label = "#" + (i + 1);
            if (selected && wp.action != null && !wp.action.isEmpty()) {
                String shortAct = wp.action.length() > 18 ? wp.action.substring(0, 18) + "…" : wp.action;
                label += " [" + shortAct + "]";
            }
            out.add(new PendingLabel(wp.x, wp.y + 0.9, wp.z, label, selected ? 0xFFF0C878 : 0xFF72C17B));
        }
    }

    private static void renderWaypointLabels(Minecraft mc, PoseStack pose, List<PendingLabel> labels) {
        Font font = mc.font;
        var camRot = mc.getEntityRenderDispatcher().cameraOrientation();
        for (PendingLabel lb : labels) {
            pose.pushPose();
            pose.translate(lb.x(), lb.y(), lb.z());
            pose.mulPose(camRot);
            pose.scale(-0.025F, -0.025F, 0.025F);
            float x = -font.width(lb.text()) / 2.0F;
            font.drawInBatch(lb.text(), x, 0, lb.color(), false,
                    pose.last().pose(), BUFFER, Font.DisplayMode.SEE_THROUGH,
                    0x70000000, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
    }

    private static void drawConfigPathAndRings(PoseStack pose, VertexConsumer vc, Vec3 origin,
                                               NpcConfigData cfg, boolean drawRings) {
        if (cfg == null) return;
        if (cfg.waypoints != null && !cfg.waypoints.isEmpty()) {
            drawWaypoints(pose, vc, origin, cfg.waypoints, "PATROL_LOOP".equals(cfg.movementMode));
        }
        if (drawRings) {
            if (cfg.witness != null && cfg.witness.enabled) {
                drawCircle(pose, vc, origin.x, origin.y - 0.35, origin.z, cfg.witness.detectRadius, 0xFFE06B65);
            }
            if (cfg.flee != null && cfg.flee.enabled) {
                drawCircle(pose, vc, origin.x, origin.y - 0.35, origin.z, cfg.flee.triggerRadius, 0xFFE0AD5B);
            }
            if (cfg.guard != null && cfg.guard.enabled) {
                drawCircle(pose, vc, origin.x, origin.y - 0.35, origin.z, cfg.guard.guardRadius, 0xFF5EB7D8);
            }
            if (cfg.medic != null && cfg.medic.enabled && cfg.medic.passiveAura) {
                drawCircle(pose, vc, origin.x, origin.y - 0.35, origin.z, cfg.medic.auraRadius, 0xFF72C17B);
            }
            if (cfg.coroner != null && cfg.coroner.enabled) {
                drawCircle(pose, vc, origin.x, origin.y - 0.35, origin.z, cfg.coroner.autopsyRadius, 0xFFC78CFF);
            }
            if (cfg.surveillance != null && cfg.surveillance.enabled) {
                drawCircle(pose, vc, origin.x, origin.y - 0.35, origin.z, cfg.surveillance.scanRadius, 0xFFD9A441);
            }
        }
    }

    private static void drawWaypoints(PoseStack pose, VertexConsumer vc, Vec3 origin,
                                      List<NpcWaypoint> waypoints, boolean loop) {
        if (waypoints.isEmpty()) return;
        Vec3 prev = origin;
        for (int i = 0; i < waypoints.size(); i++) {
            NpcWaypoint wp = waypoints.get(i);
            Vec3 cur = new Vec3(wp.x, wp.y + 0.35, wp.z);
            drawLine(pose, vc, prev, cur, 0xFF72C17B);
            drawSegmentChevron(pose, vc, prev, cur, 0xFF72C17B);
            drawBox(pose, vc, new AABB(wp.x - 0.18, wp.y, wp.z - 0.18, wp.x + 0.18, wp.y + 0.55, wp.z + 0.18), 0xFF72C17B);
            drawFacingArrow(pose, vc, cur, wp.yaw, 0xFFD9A441);
            prev = cur;
        }
        if (loop && waypoints.size() > 1) {
            NpcWaypoint first = waypoints.get(0);
            Vec3 firstPos = new Vec3(first.x, first.y + 0.35, first.z);
            drawLine(pose, vc, prev, firstPos, 0xFF5EB7D8);
            drawSegmentChevron(pose, vc, prev, firstPos, 0xFF5EB7D8);
        }
    }

    private static void drawSegmentChevron(PoseStack pose, VertexConsumer vc, Vec3 from, Vec3 to, int argb) {
        Vec3 delta = to.subtract(from);
        double len = delta.length();
        if (len < 0.8) return;
        Vec3 mid = from.add(delta.scale(0.55));
        Vec3 dir = delta.normalize();
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        if (side.lengthSqr() < 0.001) return;
        side = side.normalize().scale(0.18);
        Vec3 back = mid.subtract(dir.scale(0.28));
        drawLine(pose, vc, mid, back.add(side), argb);
        drawLine(pose, vc, mid, back.subtract(side), argb);
    }

    private static void drawBox(PoseStack pose, VertexConsumer vc, AABB box, int argb) {
        float a = ((argb >>> 24) & 0xFF) / 255.0F;
        float r = ((argb >>> 16) & 0xFF) / 255.0F;
        float g = ((argb >>> 8) & 0xFF) / 255.0F;
        float b = (argb & 0xFF) / 255.0F;
        LevelRenderer.renderLineBox(pose, vc, box, r, g, b, a);
    }

    private static void drawFacingArrow(PoseStack pose, VertexConsumer vc, Vec3 origin, float yaw, int argb) {
        float rad = yaw * Mth.DEG_TO_RAD;
        Vec3 dir = new Vec3(-Mth.sin(rad), 0.0, Mth.cos(rad));
        Vec3 tip = origin.add(dir.scale(0.85));
        drawLine(pose, vc, origin, tip, argb);
    }

    private static void drawCircle(PoseStack pose, VertexConsumer vc, double cx, double y, double cz,
                                   double radius, int argb) {
        int segs = 32;
        Vec3 prev = null;
        for (int i = 0; i <= segs; i++) {
            double ang = (Math.PI * 2.0 * i) / segs;
            Vec3 cur = new Vec3(cx + Math.cos(ang) * radius, y, cz + Math.sin(ang) * radius);
            if (prev != null) {
                drawLine(pose, vc, prev, cur, argb);
            }
            prev = cur;
        }
    }

    private static void drawLine(PoseStack pose, VertexConsumer vc, Vec3 a, Vec3 b, int argb) {
        Matrix4f mat = pose.last().pose();
        float alpha = ((argb >>> 24) & 0xFF) / 255.0F;
        float r = ((argb >>> 16) & 0xFF) / 255.0F;
        float g = ((argb >>> 8) & 0xFF) / 255.0F;
        float bl = (argb & 0xFF) / 255.0F;
        Vec3 dir = b.subtract(a);
        float len = (float) Math.max(0.0001, dir.length());
        float nx = (float) (dir.x / len);
        float ny = (float) (dir.y / len);
        float nz = (float) (dir.z / len);
        vc.addVertex(mat, (float) a.x, (float) a.y, (float) a.z).setColor(r, g, bl, alpha).setNormal(nx, ny, nz);
        vc.addVertex(mat, (float) b.x, (float) b.y, (float) b.z).setColor(r, g, bl, alpha).setNormal(nx, ny, nz);
    }
}
