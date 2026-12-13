package io.wifi.starrailexpress.client;
import io.wifi.utils.SreI18n;

import dev.doctor4t.ratatouille.client.lib.render.helpers.Easing;
import io.wifi.starrailexpress.client.gui.anim.GuiAnim;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.network.DeathCinematicPayload;
import io.wifi.starrailexpress.network.JoinSpecGroupPayload;
import io.wifi.starrailexpress.settlement.client.SettlementClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.UUID;

/**
 * 玩家真正死亡转旁观前的客户端死亡演出：
 * <ol>
 *   <li>0 – 650 ms：心脏骤停与世界定格（暗红冲击脉冲 + 视野收窄 + 心跳声）</li>
 *   <li>650 – 1350 ms：视野逐渐坠入全黑</li>
 *   <li>1350 – 3550 ms：隐藏其他玩家并聚焦自身尸体，镜头缓慢推进放大</li>
 *   <li>3550 – 4200 ms：快速眨眼闭目，在全黑瞬间切回旁观并加入死亡语音频道，随后睁眼</li>
 * </ol>
 *
 * <p>一旦玩家不再处于旁观状态（例如被复活）或对局结束，立即取消演出并恢复所有渲染状态。
 */
@Environment(EnvType.CLIENT)
public final class DeathCinematicClient {

    private static final long PHASE_FREEZE_END_MS = 650L;
    private static final long PHASE_BLACKOUT_END_MS = 1350L;
    private static final long PHASE_CORPSE_END_MS = 3550L;
    private static final long BLINK_CLOSED_MS = 3800L;
    private static final long TOTAL_DURATION_MS = 4200L;

    private static boolean active = false;
    private static long startTimeMs = 0L;
    private static boolean voiceJoinSent = false;
    private static boolean spaceWasDown = false;

    private static int corpseEntityId = -1;
    private static boolean hasCorpse = false;
    private static Vec3 deathPos = Vec3.ZERO;

    private static Vec3 freezeCamPos = Vec3.ZERO;
    private static float freezeYaw = 0f;
    private static float freezePitch = 0f;
    private static float orbitBaseYaw = 0f;

    private DeathCinematicClient() {
    }

    public static void start(DeathCinematicPayload payload) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || SettlementClient.isActive()) {
            return;
        }
        active = true;
        startTimeMs = System.currentTimeMillis();
        voiceJoinSent = false;
        spaceWasDown = GLFW.glfwGetKey(client.getWindow().getWindow(), GLFW.GLFW_KEY_SPACE) == GLFW.GLFW_PRESS;
        if (client.screen != null && !client.screen.isPauseScreen()) {
            client.setScreen(null);
        }

        corpseEntityId = payload.corpseEntityId();
        hasCorpse = payload.hasCorpse();
        deathPos = new Vec3(payload.deathX(), payload.deathY(), payload.deathZ());

        Camera cam = client.gameRenderer != null ? client.gameRenderer.getMainCamera() : null;
        if (cam != null && cam.isInitialized()) {
            freezeCamPos = cam.getPosition();
            freezeYaw = cam.getYRot();
            freezePitch = cam.getXRot();
        } else {
            freezeCamPos = client.player.getEyePosition(1.0f);
            freezeYaw = client.player.getYRot();
            freezePitch = client.player.getXRot();
        }
        orbitBaseYaw = freezeYaw + 35.0f;

        client.level.playLocalSound(
                client.player.getX(), client.player.getY(), client.player.getZ(),
                SoundEvents.WARDEN_HEARTBEAT, SoundSource.MASTER, 1.0f, 0.65f, false
        );
    }

    public static void cancel() {
        active = false;
        voiceJoinSent = false;
        spaceWasDown = false;
        corpseEntityId = -1;
        hasCorpse = false;
    }

    private static void skip(Minecraft client) {
        if (!voiceJoinSent && client.player != null && client.player.isSpectator()) {
            voiceJoinSent = true;
            ClientPlayNetworking.send(new JoinSpecGroupPayload(true));
        }
        cancel();
    }

    public static boolean isActive() {
        return active;
    }

    private static long elapsedMs() {
        return Math.max(0L, System.currentTimeMillis() - startTimeMs);
    }

    public static boolean isCameraLocked() {
        return active && elapsedMs() < BLINK_CLOSED_MS;
    }

    public static boolean shouldHideHud() {
        return active && elapsedMs() < BLINK_CLOSED_MS;
    }

    public static boolean shouldHideEntity(Entity entity) {
        if (!active) {
            return false;
        }
        long elapsed = elapsedMs();
        if (elapsed >= BLINK_CLOSED_MS) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        UUID selfId = client.player != null ? client.player.getUUID() : null;
        if (elapsed < PHASE_BLACKOUT_END_MS) {
            // 第一阶段视角随尸体一同倒下：隐藏自身幽灵与自身尸体模型，避免第一人称镜头穿入尸体头部
            if (entity == client.player) {
                return true;
            }
            return isOwnCorpse(entity, selfId);
        }
        if (entity instanceof Player) {
            return true;
        }
        if (entity instanceof PlayerBodyEntity body) {
            return !isOwnCorpse(body, selfId);
        }
        return false;
    }

    private static boolean isOwnCorpse(Entity entity, UUID selfId) {
        if (!(entity instanceof PlayerBodyEntity body)) {
            return false;
        }
        if (corpseEntityId >= 0 && body.getId() == corpseEntityId) {
            return true;
        }
        return selfId != null && selfId.equals(body.getPlayerUuid());
    }

    public static void tick(Minecraft client) {
        if (!active) {
            return;
        }
        if (client.player == null || client.level == null
                || !client.player.isSpectator()
                || SREClient.gameComponent == null
                || !SREClient.gameComponent.isRunning()
                || SettlementClient.isActive()) {
            cancel();
            return;
        }

        long elapsed = elapsedMs();
        boolean spaceDown = client.screen == null
                && GLFW.glfwGetKey(client.getWindow().getWindow(), GLFW.GLFW_KEY_SPACE) == GLFW.GLFW_PRESS;
        if (elapsed >= 250L && spaceDown && !spaceWasDown) {
            skip(client);
            return;
        }
        spaceWasDown = spaceDown;

        if (elapsed < BLINK_CLOSED_MS) {
            client.player.setDeltaMovement(Vec3.ZERO);
        }
        if (elapsed >= BLINK_CLOSED_MS && !voiceJoinSent) {
            voiceJoinSent = true;
            ClientPlayNetworking.send(new JoinSpecGroupPayload(true));
        }
        if (elapsed >= TOTAL_DURATION_MS) {
            cancel();
        }
    }

    public static double modifyFov(double currentFov) {
        if (!active) {
            return currentFov;
        }
        long elapsed = elapsedMs();
        if (elapsed < PHASE_FREEZE_END_MS) {
            float t = GuiAnim.easeOutCubic(elapsed / (float) PHASE_FREEZE_END_MS);
            return currentFov - 6.5 * t;
        }
        if (elapsed < PHASE_BLACKOUT_END_MS) {
            return currentFov - 6.5;
        }
        if (elapsed < BLINK_CLOSED_MS) {
            float zoomT = GuiAnim.easeInOutCubic(
                    Mth.clamp((elapsed - PHASE_BLACKOUT_END_MS) / (float) (PHASE_CORPSE_END_MS - PHASE_BLACKOUT_END_MS), 0f, 1f));
            return currentFov * Mth.lerp(zoomT, 1.0f, 0.78f);
        }
        return currentFov;
    }

    public static CameraPose computeCamera() {
        long elapsed = elapsedMs();
        if (elapsed < PHASE_BLACKOUT_END_MS) {
            // 与 PlayerBodyEntityRenderer 一致：20 tick (1000ms) 使用 BOUNCE_OUT 侧翻倒地
            float fallT = Mth.clamp(elapsed / 1000.0f, 0f, 1f);
            float fallProgress = Mth.clamp(Easing.BOUNCE_OUT.ease(fallT, 0, 1, 1), 0f, 1.05f);

            double yawRad = Math.toRadians(freezeYaw);
            double rightX = Math.cos(yawRad);
            double rightZ = Math.sin(yawRad);
            double backX = Math.sin(yawRad);
            double backZ = -Math.cos(yawRad);

            double targetX = freezeCamPos.x + (rightX * 0.65 + backX * 0.45) * fallProgress;
            double targetZ = freezeCamPos.z + (rightZ * 0.65 + backZ * 0.45) * fallProgress;
            double targetY = Mth.lerp(fallProgress, freezeCamPos.y, deathPos.y + 0.24);
            Vec3 desiredPos = new Vec3(targetX, targetY, targetZ);
            Vec3 camPos = clipCameraPath(freezeCamPos, desiredPos);

            float yaw = freezeYaw + fallProgress * 12.0f;
            float targetPitch = Mth.clamp(freezePitch - 18.0f, -55.0f, 25.0f);
            float pitch = Mth.lerp(fallProgress, freezePitch, targetPitch);
            float rollDeg = fallProgress * 82.0f;
            return new CameraPose(camPos, yaw, pitch, rollDeg);
        }

        Vec3 target = resolveCorpseFocusPoint();
        float t = Mth.clamp((elapsed - PHASE_BLACKOUT_END_MS) / (float) (PHASE_CORPSE_END_MS - PHASE_BLACKOUT_END_MS), 0f, 1f);
        float eased = GuiAnim.easeInOutCubic(t);

        double dist = Mth.lerp(eased, 3.8, 2.05);
        double heightOffset = Mth.lerp(eased, 2.15, 1.30);
        float yawDeg = orbitBaseYaw + eased * 7.0f;
        double yawRad = Math.toRadians(yawDeg);

        Vec3 desiredOffset = new Vec3(-Math.sin(yawRad) * dist, heightOffset, Math.cos(yawRad) * dist);
        Vec3 camPos = clipCameraPath(target, target.add(desiredOffset));

        Vec3 look = target.subtract(camPos);
        double horiz = Math.sqrt(look.x * look.x + look.z * look.z);
        float yaw = (float) (Math.atan2(-look.x, look.z) * (180.0 / Math.PI));
        float pitch = (float) (-Math.atan2(look.y, Math.max(0.001, horiz)) * (180.0 / Math.PI));
        return new CameraPose(camPos, yaw, pitch, 0.0f);
    }

    private static Vec3 resolveCorpseFocusPoint() {
        Minecraft client = Minecraft.getInstance();
        if (client.level != null && hasCorpse) {
            if (corpseEntityId >= 0) {
                Entity entity = client.level.getEntity(corpseEntityId);
                if (entity != null && entity.isAlive()) {
                    return entity.position().add(0.0, 0.28, 0.0);
                }
            }
            if (client.player != null) {
                UUID selfId = client.player.getUUID();
                List<PlayerBodyEntity> bodies = client.level.getEntitiesOfClass(
                        PlayerBodyEntity.class,
                        new AABB(deathPos, deathPos).inflate(8.0),
                        body -> selfId.equals(body.getPlayerUuid())
                );
                if (!bodies.isEmpty()) {
                    PlayerBodyEntity body = bodies.get(0);
                    corpseEntityId = body.getId();
                    return body.position().add(0.0, 0.28, 0.0);
                }
            }
        }
        return deathPos.add(0.0, 0.28, 0.0);
    }

    private static Vec3 clipCameraPath(Vec3 from, Vec3 to) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return to;
        }
        HitResult hit = client.level.clip(new ClipContext(
                from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player));
        if (hit.getType() != HitResult.Type.MISS) {
            Vec3 dir = to.subtract(from);
            double len = dir.length();
            if (len > 0.35) {
                double hitDist = hit.getLocation().distanceTo(from);
                double safeDist = Math.max(0.45, hitDist - 0.25);
                return from.add(dir.scale(safeDist / len));
            }
        }
        return to;
    }

    public static void renderOverlay(GuiGraphics graphics) {
        if (!active) {
            return;
        }
        long elapsed = elapsedMs();
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();

        // 阶段 1：心脏骤停红黑脉冲 + 暗角渐黑
        if (elapsed < PHASE_FREEZE_END_MS) {
            float p = elapsed / (float) PHASE_FREEZE_END_MS;
            if (elapsed < 220L) {
                float flashAlpha = (1.0f - elapsed / 220.0f) * 0.42f;
                fillFull(graphics, w, h, argb(flashAlpha, 0x8A, 0x0B, 0x10));
            }
            float darkAlpha = GuiAnim.easeOutCubic(p) * 0.45f;
            fillFull(graphics, w, h, argb(darkAlpha, 0x05, 0x05, 0x08));
            drawVignette(graphics, w, h, 0.35f + 0.45f * p);
            return;
        }

        // 阶段 2：视野沉入全黑
        if (elapsed < PHASE_BLACKOUT_END_MS) {
            float p = (elapsed - PHASE_FREEZE_END_MS) / (float) (PHASE_BLACKOUT_END_MS - PHASE_FREEZE_END_MS);
            float ease = p * p * p;
            float darkAlpha = Mth.lerp(ease, 0.45f, 1.0f);
            fillFull(graphics, w, h, argb(darkAlpha, 0x00, 0x00, 0x00));
            drawSkipHint(graphics, w, h, 14, elapsed);
            return;
        }

        // 阶段 3：聚焦自身尸体，缓入亮起并附带上下电影宽银幕黑边
        if (elapsed < PHASE_CORPSE_END_MS) {
            long segElapsed = elapsed - PHASE_BLACKOUT_END_MS;
            if (segElapsed < 420L) {
                float openAlpha = 1.0f - GuiAnim.easeOutCubic(segElapsed / 420.0f);
                fillFull(graphics, w, h, argb(openAlpha, 0x00, 0x00, 0x00));
            }
            int barH = Math.max(12, Math.round(h * 0.085f));
            graphics.fill(RenderType.guiOverlay(), 0, 0, w, barH, 0xFF000000);
            graphics.fill(RenderType.guiOverlay(), 0, h - barH, w, h, 0xFF000000);
            drawVignette(graphics, w, h, 0.52f);
            drawSkipHint(graphics, w, h, barH, elapsed);
            return;
        }

        // 阶段 4：快速眨眼闭目 -> 在全黑瞬间切回旁观 -> 睁眼
        int baseBarH = Math.max(12, Math.round(h * 0.085f));
        if (elapsed < BLINK_CLOSED_MS) {
            float closeT = (elapsed - PHASE_CORPSE_END_MS) / (float) (BLINK_CLOSED_MS - PHASE_CORPSE_END_MS);
            float ease = closeT * closeT * closeT;
            int curtainH = Math.round(Mth.lerp(ease, baseBarH, h / 2.0f + 2.0f));
            graphics.fill(RenderType.guiOverlay(), 0, 0, w, curtainH, 0xFF000000);
            graphics.fill(RenderType.guiOverlay(), 0, h - curtainH, w, h, 0xFF000000);
            if (closeT > 0.65f) {
                float extra = (closeT - 0.65f) / 0.35f;
                fillFull(graphics, w, h, argb(extra * 0.55f, 0x00, 0x00, 0x00));
            }
        } else {
            float openT = Mth.clamp((elapsed - BLINK_CLOSED_MS) / (float) (TOTAL_DURATION_MS - BLINK_CLOSED_MS), 0f, 1f);
            float ease = GuiAnim.easeOutCubic(openT);
            int curtainH = Math.round(Mth.lerp(ease, h / 2.0f + 2.0f, 0.0f));
            if (curtainH > 0) {
                graphics.fill(RenderType.guiOverlay(), 0, 0, w, curtainH, 0xFF000000);
                graphics.fill(RenderType.guiOverlay(), 0, h - curtainH, w, h, 0xFF000000);
            }
            float fade = 1.0f - ease;
            if (fade > 0.02f) {
                fillFull(graphics, w, h, argb(fade * 0.45f, 0x00, 0x00, 0x00));
            }
        }
    }

    private static void drawSkipHint(GuiGraphics g, int w, int h, int barH, long elapsed) {
        if (elapsed < 450L) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        float fade = Mth.clamp((elapsed - 450L) / 350.0f, 0f, 1f);
        int alpha = Mth.clamp(Math.round(165.0f * fade), 0, 255);
        if (alpha <= 4) {
            return;
        }
        String text = SreI18n.tr("sre.auto.560755eb3162");
        int textY = h - Math.max(12, barH / 2 + client.font.lineHeight / 2);
        g.drawCenteredString(client.font, text, w / 2, textY, (alpha << 24) | 0xD8D0C0);
    }

    private static void fillFull(GuiGraphics g, int w, int h, int argb) {
        if ((argb >>> 24) > 2) {
            g.fill(RenderType.guiOverlay(), 0, 0, w, h, argb);
        }
    }

    private static void drawVignette(GuiGraphics g, int w, int h, float strength) {
        int bandY = Math.max(24, Math.round(h * 0.22f));
        int edgeCol = argb(Mth.clamp(strength * 0.72f, 0f, 1f), 0x04, 0x04, 0x07);
        g.fillGradient(0, 0, w, bandY, edgeCol, 0x00040407);
        g.fillGradient(0, h - bandY, w, h, 0x00040407, edgeCol);
    }

    private static int argb(float alpha, int r, int g, int b) {
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        return (a << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    public record CameraPose(Vec3 pos, float yaw, float pitch, float rollDeg) {
    }
}
