package org.agmas.noellesroles.game.modes.biohazard.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Environment(EnvType.CLIENT)
public final class BioGunClientAnimState {
    public static final ThreadLocal<LivingEntity> CURRENT_RENDER_OWNER = new ThreadLocal<>();

    public static final class SampledAnim {
        public final float recoil;
        public final float boltTravel;
        public final float muzzleFlash;
        public final float reloadProgress;
        public final boolean reloading;
        public final float spreadBloom;
        public final float barrelHeat;
        public final int shotSeq;
        public final float equipProgress;
        public final float braceProgress;
        public final float swayX;
        public final float swayY;
        public final float swayRoll;

        SampledAnim(
                float recoil,
                float boltTravel,
                float muzzleFlash,
                float reloadProgress,
                boolean reloading,
                float spreadBloom,
                float barrelHeat,
                int shotSeq,
                float equipProgress,
                float braceProgress,
                float swayX,
                float swayY,
                float swayRoll) {
            this.recoil = recoil;
            this.boltTravel = boltTravel;
            this.muzzleFlash = muzzleFlash;
            this.reloadProgress = reloadProgress;
            this.reloading = reloading;
            this.spreadBloom = spreadBloom;
            this.barrelHeat = barrelHeat;
            this.shotSeq = shotSeq;
            this.equipProgress = equipProgress;
            this.braceProgress = braceProgress;
            this.swayX = swayX;
            this.swayY = swayY;
            this.swayRoll = swayRoll;
        }
    }

    private static final class Track {
        long lastShotMs;
        long reloadStartMs;
        long reloadDurationMs;
        boolean reloadInPlayed;
        boolean reloadLocal;
        long equipStartMs;
        BiohazardGunSpec lastSpec = BiohazardGunSpec.PISTOL;
        BiohazardGunSpec heldSpec = BiohazardGunSpec.PISTOL;
        float spreadBloom;
        float barrelHeat;
        int shotSeq;
        float braceProgress;
        float swayX;
        float swayY;
        float swayRoll;
        float lastYaw;
        float lastPitch;
        boolean rotInit;
        long lastUpdateMs = System.currentTimeMillis();
    }

    private static final Map<UUID, Track> TRACKS = new ConcurrentHashMap<>();
    private static float cameraPitchOffset = 0.0F;
    private static float cameraYawOffset = 0.0F;
    private static float cameraRollTarget = 0.0F;
    private static long lastCamUpdateMs = System.currentTimeMillis();

    private BioGunClientAnimState() {}

    public static void onShot(UUID entityUuid, BiohazardGunSpec spec, boolean isLocal) {
        long now = System.currentTimeMillis();
        Track t = TRACKS.computeIfAbsent(entityUuid, k -> new Track());
        t.lastShotMs = now;
        t.lastSpec = spec;
        t.heldSpec = spec;
        t.reloadDurationMs = 0L;
        t.shotSeq++;
        t.spreadBloom = Math.min(1.0F, t.spreadBloom + (spec == BiohazardGunSpec.SMG || spec == BiohazardGunSpec.M4A1 ? 0.22F : 0.45F));
        float heatStep = spec == BiohazardGunSpec.LMG ? 0.055F : (spec == BiohazardGunSpec.PLASMA_RIFLE ? 0.12F : 0.08F);
        t.barrelHeat = Math.min(1.0F, t.barrelHeat + heatStep);
        t.lastUpdateMs = now;

        if (isLocal) {
            cameraPitchOffset = Mth.clamp(cameraPitchOffset - spec.recoilPitch, -14.0F, 0.0F);
            float jitter = ((now & 1L) == 0L ? 1.0F : -1.0F) * spec.recoilYaw * 0.65F;
            cameraYawOffset = Mth.clamp(cameraYawOffset + jitter, -6.0F, 6.0F);
            cameraRollTarget = Mth.clamp(spec.recoilPitch * 0.45F, 0.2F, 2.5F);
        }
    }

    public static void onReload(UUID entityUuid, BiohazardGunSpec spec, int reloadTicks) {
        long now = System.currentTimeMillis();
        Track t = TRACKS.computeIfAbsent(entityUuid, k -> new Track());
        t.lastSpec = spec;
        t.heldSpec = spec;
        t.reloadStartMs = now;
        t.reloadDurationMs = Math.max(200L, reloadTicks * 50L);
        t.reloadInPlayed = false;
        Minecraft mc = Minecraft.getInstance();
        t.reloadLocal = mc.player != null && mc.player.getUUID().equals(entityUuid);
        t.spreadBloom = 0.0F;
        t.lastUpdateMs = now;
    }

    public static void updateLocalPose(AbstractClientPlayer player, BiohazardGunSpec spec) {
        long now = System.currentTimeMillis();
        Track t = TRACKS.computeIfAbsent(player.getUUID(), k -> new Track());
        if (t.heldSpec != spec) {
            t.heldSpec = spec;
            t.equipStartMs = now;
            t.braceProgress = 0.0F;
        }
        float dt = Mth.clamp((now - t.lastUpdateMs) / 1000.0F, 0.001F, 0.06F);
        float targetBrace = (player.isShiftKeyDown() && !player.isSprinting()) ? 1.0F : 0.0F;
        t.braceProgress = Mth.lerp(Math.min(1.0F, dt * 11.0F), t.braceProgress, targetBrace);

        float yaw = player.getYRot();
        float pitch = player.getXRot();
        if (!t.rotInit) {
            t.rotInit = true;
            t.lastYaw = yaw;
            t.lastPitch = pitch;
        } else {
            float dy = Mth.wrapDegrees(yaw - t.lastYaw);
            float dp = pitch - t.lastPitch;
            t.lastYaw = yaw;
            t.lastPitch = pitch;
            t.swayX = Mth.clamp(t.swayX - dy * 0.0022F, -0.045F, 0.045F);
            t.swayY = Mth.clamp(t.swayY + dp * 0.0022F, -0.045F, 0.045F);
            t.swayRoll = Mth.clamp(t.swayRoll - dy * 0.16F, -6.5F, 6.5F);
            float damp = (float) Math.exp(-12.0D * dt);
            t.swayX *= damp;
            t.swayY *= damp;
            t.swayRoll *= damp;
        }
    }

    public static SampledAnim sample(@Nullable UUID entityUuid) {
        if (entityUuid == null) {
            return new SampledAnim(0, 0, 0, 0, false, 0, 0, 0, 1, 0, 0, 0, 0);
        }
        Track t = TRACKS.get(entityUuid);
        if (t == null) {
            return new SampledAnim(0, 0, 0, 0, false, 0, 0, 0, 1, 0, 0, 0, 0);
        }
        long now = System.currentTimeMillis();
        float dt = Math.max(0.0F, (now - t.lastUpdateMs) / 1000.0F);
        t.lastUpdateMs = now;
        t.spreadBloom = Math.max(0.0F, t.spreadBloom - dt * 2.4F);
        t.barrelHeat = Math.max(0.0F, t.barrelHeat - dt * 0.28F);

        float shotAgeMs = Math.max(0L, now - t.lastShotMs);
        float recoilWindowMs = Math.max(130.0F, t.lastSpec.fireIntervalTicks * 50.0F + 100.0F);
        float recoil = 0.0F;
        float bolt = 0.0F;
        float muzzle = 0.0F;
        if (shotAgeMs < recoilWindowMs) {
            float u = shotAgeMs / recoilWindowMs;
            // 欠阻尼弹簧回弹：先强踢上抬再轻微回沉锁定
            recoil = (1.0F - u) * (float) Math.exp(-2.8D * u) * Mth.cos(u * (float) Math.PI * 1.15F);
            float boltCycle = Math.min(1.0F, shotAgeMs / Math.min(240.0F, recoilWindowMs));
            bolt = Mth.sin(boltCycle * (float) Math.PI);
        }
        if (shotAgeMs < 58.0F) {
            muzzle = 1.0F - (shotAgeMs / 58.0F);
        }

        boolean reloading = false;
        float reloadProgress = 0.0F;
        if (t.reloadDurationMs > 0L) {
            long rAge = now - t.reloadStartMs;
            if (rAge >= 0L && rAge < t.reloadDurationMs) {
                reloading = true;
                reloadProgress = (float) rAge / (float) t.reloadDurationMs;
                if (reloadProgress >= 0.66F && !t.reloadInPlayed) {
                    t.reloadInPlayed = true;
                    Minecraft mc = Minecraft.getInstance();
                    if (t.reloadLocal && mc.player != null) {
                        BioGunAudioClient.playReload(t.lastSpec, mc.player.position(), true);
                    }
                }
            } else {
                t.reloadDurationMs = 0L;
            }
        }

        float equipProgress = 1.0F;
        if (t.equipStartMs > 0L) {
            long eqAge = now - t.equipStartMs;
            if (eqAge < 240L) {
                equipProgress = Mth.clamp((float) eqAge / 240.0F, 0.0F, 1.0F);
            } else {
                t.equipStartMs = 0L;
            }
        }

        return new SampledAnim(recoil, bolt, muzzle, reloadProgress, reloading, t.spreadBloom,
                t.barrelHeat, t.shotSeq, equipProgress, t.braceProgress, t.swayX, t.swayY, t.swayRoll);
    }

    public static float[] sampleCameraOffsets() {
        long now = System.currentTimeMillis();
        float dt = Mth.clamp((now - lastCamUpdateMs) / 1000.0F, 0.0F, 0.1F);
        lastCamUpdateMs = now;
        float decay = (float) Math.exp(-11.5D * dt);
        cameraPitchOffset *= decay;
        cameraYawOffset *= decay;
        cameraRollTarget *= decay;
        if (Math.abs(cameraPitchOffset) < 0.005F) cameraPitchOffset = 0.0F;
        if (Math.abs(cameraYawOffset) < 0.005F) cameraYawOffset = 0.0F;
        return new float[]{cameraPitchOffset, cameraYawOffset, cameraRollTarget};
    }

    public static void clear() {
        TRACKS.clear();
        cameraPitchOffset = 0.0F;
        cameraYawOffset = 0.0F;
        cameraRollTarget = 0.0F;
    }
}
