package io.wifi.starrailexpress.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.content.entity.PhasePearlEntity;
import io.wifi.starrailexpress.content.item.PhasePearlItem;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public final class PhasePearlTrajectoryRenderer {
    private static final int MAX_PREVIEW_STEPS = 80;
    private static final int MAX_TRAIL_POINTS = 32;
    private static final long TRAIL_LINGER_TICKS = 24L;
    private static final float DRAG_AIR = 0.99F;
    private static final float DRAG_WATER = 0.98F;

    private static final Map<Integer, TrailBuffer> TRAILS = new HashMap<>();
    private static ClientLevel lastLevel;

    private PhasePearlTrajectoryRenderer() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(PhasePearlTrajectoryRenderer::tick);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(PhasePearlTrajectoryRenderer::render);
    }

    private static void tick(Minecraft client) {
        ClientLevel level = client.level;
        if (level == null) {
            TRAILS.clear();
            lastLevel = null;
            return;
        }
        if (level != lastLevel) {
            TRAILS.clear();
            lastLevel = level;
        }
        long now = level.getGameTime();
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof PhasePearlEntity pearl && !pearl.isRemoved()) {
                TrailBuffer buffer = TRAILS.computeIfAbsent(pearl.getId(), id -> new TrailBuffer());
                buffer.record(pearl.position(), now);
            }
        }
        Iterator<Map.Entry<Integer, TrailBuffer>> it = TRAILS.entrySet().iterator();
        while (it.hasNext()) {
            if (now - it.next().getValue().lastSeenTick > TRAIL_LINGER_TICKS) {
                it.remove();
            }
        }
    }

    private static void render(WorldRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        ClientLevel level = client.level;
        PoseStack poseStack = context.matrixStack();
        if (player == null || level == null || poseStack == null || context.consumers() == null) {
            return;
        }

        boolean showPreview = isHoldingReadyPearl(player);
        if (!showPreview && TRAILS.isEmpty()) {
            return;
        }

        Vec3 cam = context.camera().getPosition();
        float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(false);
        float timePhase = (level.getGameTime() + partialTick) * 0.04F;
        var buffers = client.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(RenderType.lines());
        Matrix4f matrix = poseStack.last().pose();

        if (showPreview) {
            renderPreviewArc(level, player, partialTick, timePhase, cam, matrix, consumer);
        }
        if (!TRAILS.isEmpty()) {
            renderActiveTrails(level.getGameTime(), partialTick, timePhase, cam, matrix, consumer);
        }
        buffers.endBatch(RenderType.lines());
    }

    private static boolean isHoldingReadyPearl(LocalPlayer player) {
        if (player.isSpectator() || player.getCooldowns().isOnCooldown(TMMItems.PHASE_PEARL)) {
            return false;
        }
        return player.getMainHandItem().is(TMMItems.PHASE_PEARL)
                || player.getOffhandItem().is(TMMItems.PHASE_PEARL);
    }

    private static void renderPreviewArc(ClientLevel level, LocalPlayer player, float partialTick, float timePhase,
            Vec3 cam, Matrix4f matrix, VertexConsumer consumer) {
        Vec3 eyePos = player.getEyePosition(partialTick);
        Vec3 pos = new Vec3(eyePos.x, eyePos.y - 0.1, eyePos.z);

        float pitch = player.getViewXRot(partialTick);
        float yaw = player.getViewYRot(partialTick);
        float f = -Mth.sin(yaw * Mth.DEG_TO_RAD) * Mth.cos(pitch * Mth.DEG_TO_RAD);
        float g = -Mth.sin(pitch * Mth.DEG_TO_RAD);
        float h = Mth.cos(yaw * Mth.DEG_TO_RAD) * Mth.cos(pitch * Mth.DEG_TO_RAD);
        Vec3 dir = new Vec3(f, g, h).normalize().scale(PhasePearlItem.THROW_SPEED);
        Vec3 ownerMotion = player.getDeltaMovement();
        Vec3 vel = dir.add(ownerMotion.x, player.onGround() ? 0.0 : ownerMotion.y, ownerMotion.z);

        Vec3 hitPos = null;
        for (int i = 0; i < MAX_PREVIEW_STEPS; i++) {
            Vec3 next = pos.add(vel);
            BlockHitResult hit = level.clip(new ClipContext(
                    pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (hit.getType() != HitResult.Type.MISS) {
                next = hit.getLocation();
                hitPos = next;
            }
            float hue = (timePhase + i * 0.035F) % 1.0F;
            int rgb = Mth.hsvToRgb(Mth.frac(hue), 0.85F, 1.0F);
            float alpha = Math.max(0.18F, 0.82F - i * 0.008F);
            emitLine(consumer, matrix, pos, next, cam, rgb, alpha);
            if (hitPos != null) {
                break;
            }
            float drag = player.isInWater() ? DRAG_WATER : DRAG_AIR;
            vel = vel.scale(drag).add(0.0, -PhasePearlItem.THROW_GRAVITY, 0.0);
            pos = next;
        }
        if (hitPos != null) {
            renderLandingRing(hitPos, timePhase, cam, matrix, consumer);
        }
    }

    private static void renderLandingRing(Vec3 center, float timePhase, Vec3 cam, Matrix4f matrix,
            VertexConsumer consumer) {
        int segments = 16;
        double radius = 0.42;
        Vec3 prev = null;
        for (int i = 0; i <= segments; i++) {
            double angle = (Math.PI * 2.0 * i) / segments;
            Vec3 current = new Vec3(
                    center.x + Math.cos(angle) * radius,
                    center.y + 0.04,
                    center.z + Math.sin(angle) * radius);
            if (prev != null) {
                float hue = (timePhase + i / (float) segments) % 1.0F;
                int rgb = Mth.hsvToRgb(Mth.frac(hue), 0.9F, 1.0F);
                emitLine(consumer, matrix, prev, current, cam, rgb, 0.95F);
            }
            prev = current;
        }
    }

    private static void renderActiveTrails(long now, float partialTick, float timePhase, Vec3 cam,
            Matrix4f matrix, VertexConsumer consumer) {
        for (TrailBuffer buffer : TRAILS.values()) {
            List<Vec3> pts = buffer.points;
            if (pts.size() < 2) {
                continue;
            }
            float age = Math.max(0.0F, (now - buffer.lastSeenTick) + partialTick);
            float lingerAlpha = Math.clamp(1.0F - age / TRAIL_LINGER_TICKS, 0.0F, 1.0F);
            if (lingerAlpha <= 0.01F) {
                continue;
            }
            int count = pts.size();
            for (int i = 1; i < count; i++) {
                float t = i / (float) (count - 1);
                float alpha = lingerAlpha * t * 0.95F;
                if (alpha <= 0.02F) {
                    continue;
                }
                float hue = (timePhase * 1.4F + t * 0.85F) % 1.0F;
                int rgb = Mth.hsvToRgb(Mth.frac(hue), 0.95F, 1.0F);
                emitLine(consumer, matrix, pts.get(i - 1), pts.get(i), cam, rgb, alpha);
            }
        }
    }

    private static void emitLine(VertexConsumer consumer, Matrix4f matrix, Vec3 a, Vec3 b, Vec3 cam,
            int rgb, float alpha) {
        float x1 = (float) (a.x - cam.x);
        float y1 = (float) (a.y - cam.y);
        float z1 = (float) (a.z - cam.z);
        float x2 = (float) (b.x - cam.x);
        float y2 = (float) (b.y - cam.y);
        float z2 = (float) (b.z - cam.z);
        float dx = x2 - x1;
        float dy = y2 - y1;
        float dz = z2 - z1;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0E-5F) {
            return;
        }
        float nx = dx / len;
        float ny = dy / len;
        float nz = dz / len;
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float bl = (rgb & 0xFF) / 255.0F;
        consumer.addVertex(matrix, x1, y1, z1).setColor(r, g, bl, alpha).setNormal(nx, ny, nz);
        consumer.addVertex(matrix, x2, y2, z2).setColor(r, g, bl, alpha).setNormal(nx, ny, nz);
    }

    private static final class TrailBuffer {
        final List<Vec3> points = new ArrayList<>();
        long lastSeenTick;

        void record(Vec3 pos, long tick) {
            if (points.isEmpty() || points.get(points.size() - 1).distanceToSqr(pos) > 0.0025) {
                points.add(pos);
                if (points.size() > MAX_TRAIL_POINTS) {
                    points.remove(0);
                }
            }
            lastSeenTick = tick;
        }
    }
}
