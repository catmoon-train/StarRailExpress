package io.wifi.starrailexpress.client.cinematic;

import com.mojang.math.Axis;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.DeathCinematicClient;
import io.wifi.starrailexpress.client.gui.ScopeOverlayRenderer;
import io.wifi.starrailexpress.settlement.client.SettlementClient;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import io.wifi.starrailexpress.client.ReporterTerminalClient;
import org.agmas.noellesroles.client.CommandBlockFinaleClient;
import org.joml.Quaternionf;

/**
 * 旁观者电影级平滑运镜导演：近距目标切换 280ms 鞭摇过渡，自由飞行阻尼消抖与疾跑 FOV 微张。
 */
@Environment(EnvType.CLIENT)
public final class SpectatorCameraDirector {
    public static final double MAX_WHIP_PAN_DISTANCE = 32.0;
    public static final long WHIP_PAN_DURATION_MS = 280L;
    private static final double MAX_FREE_LAG = 0.20;

    private static int lastEntityId = Integer.MIN_VALUE;
    private static ResourceKey<Level> lastDimension;
    private static boolean hasLastPos;
    private static Vec3 lastPos = Vec3.ZERO;

    private static Vec3 panStartPos = Vec3.ZERO;
    private static long panStartMs;
    private static double panDistance;

    private static boolean hasSmoothFree;
    private static double smoothFreeX;
    private static double smoothFreeY;
    private static double smoothFreeZ;

    private static float strafeRoll;
    private static float sprintFovOffset;
    private static long lastFrameNanos;

    private SpectatorCameraDirector() {
    }

    public static float computeWhipPanFactor(long elapsedMs, long durationMs, double distance) {
        if (distance > MAX_WHIP_PAN_DISTANCE || durationMs <= 0L || elapsedMs >= durationMs) {
            return 1.0f;
        }
        if (elapsedMs <= 0L) {
            return 0.0f;
        }
        float t = elapsedMs / (float) durationMs;
        float inv = 1.0f - t;
        return 1.0f - inv * inv * inv * inv;
    }

    public static double dampAxis(double current, double target, float smoothing, float dtSeconds) {
        if (dtSeconds <= 0.0f || smoothing <= 0.0f) {
            return current;
        }
        float factor = 1.0f - (float) Math.exp(-smoothing * Math.min(0.05f, dtSeconds));
        return current + (target - current) * factor;
    }

    public static float computeSprintFovOffset(float currentOffset, boolean sprinting, float dtSeconds) {
        float target = sprinting ? 2.2f : 0.0f;
        if (dtSeconds <= 0.0f) {
            return currentOffset;
        }
        float factor = 1.0f - (float) Math.exp(-10.0f * Math.min(0.05f, dtSeconds));
        float next = currentOffset + (target - currentOffset) * factor;
        return Math.abs(next) < 0.001f ? 0.0f : next;
    }

    public static void applyCamera(Camera camera, Quaternionf rotation, boolean thirdPerson, float tickDelta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (!SREClientConfig.instance().cinematicFeel || player == null || mc.level == null
                || !player.isSpectator() || isSuppressed()) {
            clear();
            return;
        }

        long nowNanos = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : Mth.clamp((nowNanos - lastFrameNanos) / 1_000_000_000.0f, 0.0f, 0.05f);
        lastFrameNanos = nowNanos;

        Entity target = mc.getCameraEntity() != null ? mc.getCameraEntity() : player;
        Vec3 targetPos = camera.getPosition();
        ResourceKey<Level> dim = mc.level.dimension();

        if (!hasLastPos || !dim.equals(lastDimension)) {
            lastDimension = dim;
            lastEntityId = target.getId();
            lastPos = targetPos;
            hasLastPos = true;
            smoothFreeX = targetPos.x;
            smoothFreeY = targetPos.y;
            smoothFreeZ = targetPos.z;
            hasSmoothFree = true;
            panDistance = 0.0;
            strafeRoll = 0.0f;
            sprintFovOffset = 0.0f;
            return;
        }

        if (target.getId() != lastEntityId) {
            double dist = lastPos.distanceTo(targetPos);
            if (dist > 0.25 && dist <= MAX_WHIP_PAN_DISTANCE) {
                panStartPos = lastPos;
                panStartMs = System.currentTimeMillis();
                panDistance = dist;
            } else {
                panDistance = 0.0;
            }
            lastEntityId = target.getId();
            hasSmoothFree = false;
        }

        if (panDistance > 0.0) {
            float factor = computeWhipPanFactor(System.currentTimeMillis() - panStartMs, WHIP_PAN_DURATION_MS, panDistance);
            if (factor < 0.999f) {
                Vec3 blended = panStartPos.lerp(targetPos, factor);
                camera.setPosition(blended);
                lastPos = blended;
                sprintFovOffset = computeSprintFovOffset(sprintFovOffset, false, dt);
                return;
            }
            panDistance = 0.0;
        }

        if (target == player && !thirdPerson) {
            if (!hasSmoothFree) {
                smoothFreeX = targetPos.x;
                smoothFreeY = targetPos.y;
                smoothFreeZ = targetPos.z;
                hasSmoothFree = true;
            } else {
                float smoothing = player.isSprinting() ? 32.0f : 18.0f;
                smoothFreeX = dampAxis(smoothFreeX, targetPos.x, smoothing, dt);
                smoothFreeY = dampAxis(smoothFreeY, targetPos.y, smoothing, dt);
                smoothFreeZ = dampAxis(smoothFreeZ, targetPos.z, smoothing, dt);

                double dx = smoothFreeX - targetPos.x;
                double dy = smoothFreeY - targetPos.y;
                double dz = smoothFreeZ - targetPos.z;
                double lagLenSq = dx * dx + dy * dy + dz * dz;
                if (lagLenSq > MAX_FREE_LAG * MAX_FREE_LAG) {
                    double scale = MAX_FREE_LAG / Math.sqrt(lagLenSq);
                    smoothFreeX = targetPos.x + dx * scale;
                    smoothFreeY = targetPos.y + dy * scale;
                    smoothFreeZ = targetPos.z + dz * scale;
                }
                camera.setPosition(new Vec3(smoothFreeX, smoothFreeY, smoothFreeZ));
            }

            Vec3 vel = player.getDeltaMovement();
            double yawRad = Math.toRadians(player.getYRot());
            double rightX = Math.cos(yawRad);
            double rightZ = Math.sin(yawRad);
            double lateralSpeed = vel.x * rightX + vel.z * rightZ;
            // 「禁用屏幕抖动」/「防止晕 3D」：旁观模式的横移侧倾一并取消。
            float targetRoll = SREClientConfig.screenShakeDisabled()
                    ? 0.0f
                    : Mth.clamp((float) (-lateralSpeed * 2.4), -1.5f, 1.5f);
            float rollFactor = 1.0f - (float) Math.exp(-12.0f * dt);
            strafeRoll += (targetRoll - strafeRoll) * rollFactor;
            if (Math.abs(strafeRoll) > 0.01f) {
                rotation.mul(Axis.ZP.rotationDegrees(strafeRoll));
            }
            sprintFovOffset = computeSprintFovOffset(sprintFovOffset, player.isSprinting(), dt);
        } else {
            hasSmoothFree = false;
            strafeRoll = 0.0f;
            sprintFovOffset = computeSprintFovOffset(sprintFovOffset, false, dt);
        }

        lastPos = camera.getPosition();
    }

    public static float getFovOffset(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (!SREClientConfig.instance().cinematicFeel || mc.player == null || !mc.player.isSpectator()
                || isSuppressed()) {
            return 0.0f;
        }
        return sprintFovOffset;
    }

    public static void clear() {
        lastEntityId = Integer.MIN_VALUE;
        lastDimension = null;
        hasLastPos = false;
        lastPos = Vec3.ZERO;
        panStartPos = Vec3.ZERO;
        panStartMs = 0L;
        panDistance = 0.0;
        hasSmoothFree = false;
        strafeRoll = 0.0f;
        sprintFovOffset = 0.0f;
        lastFrameNanos = 0L;
    }

    private static boolean isSuppressed() {
        return AdvancedCameraDirector.shouldOverride()
                || CommandBlockFinaleClient.isActive()
                || SettlementClient.isPlaying()
                || DeathCinematicClient.isActive()
                || ReporterTerminalClient.isActive()
                || ScopeOverlayRenderer.getScopeProgress() > 0.2f;
    }
}
