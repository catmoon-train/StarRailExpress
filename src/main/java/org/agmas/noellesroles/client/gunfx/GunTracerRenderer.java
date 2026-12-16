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

package org.agmas.noellesroles.client.gunfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 枪械射击轨迹：弹头沿弹道快速掠过，尾迹渐隐，并参与深度测试。
 */
public final class GunTracerRenderer {
    private static final double LIFE_TICKS = 8.0D;
    private static final int GRADIENT_SEGMENTS = 10;
    private static final List<Tracer> TRACERS = new ArrayList<>();

    private record Tracer(Vec3 from, Vec3 to, double travelTicks, double bornGameTime, boolean breach, boolean scatter) {
    }

    private GunTracerRenderer() {
    }

    /** 客户端收包：本地第一人称用镜头侧枪口，避免弹道从脸旁飞出。 */
    public static void onPacket(GunTracerS2CPacket packet) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return;
        }
        Vec3 from = new Vec3(packet.fromX(), packet.fromY(), packet.fromZ());
        Vec3 to = new Vec3(packet.toX(), packet.toY(), packet.toZ());
        if (client.player != null && client.player.getId() == packet.shooterId()
                && client.options.getCameraType().isFirstPerson()) {
            Vec3 eye = client.player.getEyePosition(1.0F);
            Vec3 view = client.player.getViewVector(1.0F).normalize();
            from = WeaponTrailGeometry.firstPersonMuzzle(eye, view, client.player.getMainArm());
        }
        if (to.distanceToSqr(from) < 0.04D) {
            return;
        }
        // 狙击枪样式：额外沿弹道生成烟雾（与狙击枪开火一致）
        if (packet.style() == GunTracerS2CPacket.STYLE_SNIPER) {
            SniperRifleItem.spawnSmokeTrail(client.level, from, to);
        }
        double distance = from.distanceTo(to);
        double travelTicks = Mth.clamp(0.85D + distance / 38.0D, 1.15D, 3.4D);
        TRACERS.add(new Tracer(from, to, travelTicks, client.level.getGameTime(), packet.style() == GunTracerS2CPacket.STYLE_BREACH, false));
    }

    public static void clearBreach() {
        TRACERS.removeIf(Tracer::breach);
    }

    /** 同一发散射共享时间和起点。远处尚未追踪到射手，也能按服务端位置还原。 */
    public static void breachShot(java.util.UUID actor, net.minecraft.nbt.CompoundTag data, int pellets) {
        var client = Minecraft.getInstance();
        var shot = org.agmas.noellesroles.game.modes.breach.ShotTrails.read(data, pellets);
        if (client.level == null || shot == null) return;
        Vec3 from = shot.from();
        if (client.getCameraEntity() instanceof net.minecraft.world.entity.player.Player viewer
                && actor.equals(viewer.getUUID()) && client.options.getCameraType().isFirstPerson()) {
            var camera = client.gameRenderer.getMainCamera();
            if (camera.getPosition().distanceToSqr(from) < 9) {
                Vec3 view = Vec3.directionFromRotation(camera.getXRot(),camera.getYRot());
                from = WeaponTrailGeometry.firstPersonMuzzle(camera.getPosition(),view,viewer.getMainArm());
            }
        }
        double now = (double)client.level.getGameTime() + client.getTimer().getGameTimeDeltaPartialTick(false);
        for (int i=0;i<pellets;i++) {
            Vec3 to = shot.end(i);
            double distance = from.distanceTo(to);
            if (distance < .001) continue;
            double travel = Mth.clamp(.85 + distance/38, 1.15, 3.4);
            TRACERS.add(new Tracer(from,to,travel,now,true,pellets>1));
        }
    }

    public static void render(WorldRenderContext context) {
        if (TRACERS.isEmpty()) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            TRACERS.clear();
            return;
        }
        double now = (double)client.level.getGameTime()
                + client.getTimer().getGameTimeDeltaPartialTick(false);
        pruneExpired(now);
        if (TRACERS.isEmpty()) {
            return;
        }
        Vec3 cameraPos = context.camera().getPosition();
        PoseStack matrices = context.matrixStack();
        if (matrices == null) return;
        boolean normal = false, breach = false;
        for (Tracer tracer : TRACERS) {
            if (tracer.breach) breach = true;
            else normal = true;
        }
        if (normal) passes(matrices, cameraPos, now, false);
        if (breach) passes(matrices, cameraPos, now, true);
    }

    private static void passes(PoseStack matrices, Vec3 cameraPos, double now, boolean breach) {
        WeaponTrailImmediateDraw.drawLines(breach ? 5.6F : 3.6F,
                consumer -> drawPass(matrices, cameraPos, now, consumer, true, breach));
        WeaponTrailImmediateDraw.drawLines(breach ? 2.15F : 1.05F,
                consumer -> drawPass(matrices, cameraPos, now, consumer, false, breach));
    }

    private static void pruneExpired(double now) {
        for (Iterator<Tracer> it = TRACERS.iterator(); it.hasNext();) {
            double age = now - it.next().bornGameTime();
            if (age >= LIFE_TICKS || age < -1) {
                it.remove();
            }
        }
    }

    private static void drawPass(PoseStack matrices, Vec3 cameraPos, double now,
            VertexConsumer consumer, boolean glow, boolean breach) {
        for (Tracer tracer : TRACERS) {
            if (tracer.breach != breach) continue;
            double age = now - tracer.bornGameTime();
            double distance = tracer.from().distanceTo(tracer.to());
            double linearHead = clamp(age / tracer.travelTicks());
            double head = 1.0D - Math.pow(1.0D - linearHead, 2.4D);
            double streakLength = breach ? Math.clamp(distance*.36,1.5,14)
                    : Math.max(1.05D, Math.min(5.8D, distance * 0.22D));
            double tail = Math.max(0.0D, head - streakLength / distance);
            if (age > tracer.travelTicks()) {
                double shrink = clamp((age - tracer.travelTicks()) / (LIFE_TICKS - tracer.travelTicks()));
                tail += (head - tail) * (breach ? shrink * shrink : 0.35D + 0.65D * shrink);
            }
            float fade = (float) Math.pow(1.0D - clamp(age / LIFE_TICKS), 0.55D);
            matrices.pushPose();
            matrices.translate(tracer.from().x - cameraPos.x, tracer.from().y - cameraPos.y,
                    tracer.from().z - cameraPos.z);
            Vec3 delta = tracer.to().subtract(tracer.from());
            if (breach) {
                // 细光芯从第一帧贯通整段；亮梭与外晕沿各自轨迹移动，散射交叠时降低亮度。
                float strength = tracer.scatter ? .58f : 1f;
                if (!glow) {
                    Vec3 n = delta.normalize();
                    float alpha = fade*fade*strength;
                    consumer.addVertex(matrices.last(),0,0,0).setColor(1f,.73f,.29f,.58f*alpha)
                            .setNormal(matrices.last(),(float)n.x,(float)n.y,(float)n.z);
                    consumer.addVertex(matrices.last(),(float)delta.x,(float)delta.y,(float)delta.z)
                            .setColor(1f,.94f,.66f,.82f*alpha).setNormal(matrices.last(),(float)n.x,(float)n.y,(float)n.z);
                }
                if (head > tail) gradientLine(matrices.last(), consumer, delta, tail, head, 1f,
                        glow ? .55f : 1f, glow ? .1f : .93f, fade * strength * (glow ? .65f : 1f));
            } else {
                gradientLine(matrices.last(), consumer, delta, tail, head, 1f, glow ? .78f : .96f,
                        glow ? .38f : .82f, fade * (glow ? .2f : .9f));
            }
            matrices.popPose();
        }
    }

    private static void gradientLine(PoseStack.Pose pose, VertexConsumer consumer, Vec3 delta,
            double tail, double head, float r, float g, float b, float alpha) {
        Vec3 normal = delta.normalize();
        for (int segment = 0; segment < GRADIENT_SEGMENTS; segment++) {
            double startFactor = segment / (double) GRADIENT_SEGMENTS;
            double endFactor = (segment + 1.0D) / GRADIENT_SEGMENTS;
            double start = tail + (head - tail) * startFactor;
            double end = tail + (head - tail) * endFactor;
            float startAlpha = alpha * (0.04F + 0.96F * (float) Math.pow(startFactor, 1.35D));
            float endAlpha = alpha * (0.04F + 0.96F * (float) Math.pow(endFactor, 1.35D));
            consumer.addVertex(pose, (float) (delta.x * start), (float) (delta.y * start),
                    (float) (delta.z * start)).setColor(r, g, b, startAlpha)
                    .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
            consumer.addVertex(pose, (float) (delta.x * end), (float) (delta.y * end),
                    (float) (delta.z * end)).setColor(r, g, b, endAlpha)
                    .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
        }
    }

    private static double clamp(double value) {
        return Math.max(0.0D, Math.min(1.0D, value));
    }
}
