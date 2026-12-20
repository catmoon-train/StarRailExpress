package org.agmas.noellesroles.game.modes.biohazard.client;

import org.agmas.noellesroles.config.NoellesRolesConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.breach.Arsenal;
import org.agmas.noellesroles.client.gunfx.GunPoseTransition;
import org.agmas.noellesroles.game.modes.breach.BreachMode;
import org.agmas.noellesroles.game.modes.breach.BreachMovement;
import org.agmas.noellesroles.game.modes.breach.client.BreachClient;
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
        public final float inspectProgress;
        public final float walkBobX;
        public final float walkBobY;
        public final float verticalInertia;
        public final float adsProgress;
        public final float runProgress;
        public final float poseAim;
        public final float reloadWeight;
        public final float inspectWeight;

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
                float swayRoll,
                float inspectProgress,
                float walkBobX,
                float walkBobY,
                float verticalInertia,
                float adsProgress, @Nullable Track track, long now) {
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
            this.inspectProgress = inspectProgress;
            this.walkBobX = walkBobX;
            this.walkBobY = walkBobY;
            this.verticalInertia = verticalInertia;
            this.adsProgress = adsProgress;
            this.runProgress = track == null ? 0 : track.pose.run();
            this.poseAim = track == null ? 0 : track.pose.aim();
            this.reloadWeight = track == null ? 0 : track.reload.weight(now);
            this.inspectWeight = track == null ? 0 : track.inspect.weight(now);
        }
    }

    private static final class Track {
        long lastShotMs;
        final GunPoseTransition pose = new GunPoseTransition();
        final GunPoseTransition.Action reload = new GunPoseTransition.Action();
        final GunPoseTransition.Action inspect = new GunPoseTransition.Action();
        boolean reloadInPlayed;
        boolean reloadLocal;
        long equipStartMs;
        BiohazardGunSpec lastSpec = BiohazardGunSpec.PISTOL;
        BiohazardGunSpec heldSpec = BiohazardGunSpec.PISTOL;
        float spreadBloom;
        float barrelHeat;
        int shotSeq;
        float swayX;
        float swayY;
        float swayRoll;
        float walkPhase;
        float walkBobX;
        float walkBobY;
        float verticalInertia;
        float verticalVel;
        boolean wasOnGround = true;
        float lastYaw;
        float lastPitch;
        boolean rotInit;
        long lastUpdateMs = System.currentTimeMillis();
    }

    private static final Map<UUID, Track> TRACKS = new ConcurrentHashMap<>();
    private static float cameraPitchOffset = 0.0F;
    private static float cameraYawOffset = 0.0F;
    private static float cameraRollTarget = 0.0F;
    private static float recoverablePitch = 0.0F;
    private static long lastCamUpdateMs = System.currentTimeMillis();
    private static long lastLocalShotMs = 0L;
    private static final org.agmas.noellesroles.game.modes.breach.client.BreachAimInput BREACH_AIM =
            new org.agmas.noellesroles.game.modes.breach.client.BreachAimInput();
    private static boolean localAdsHeld = false;
    private static boolean adsPressConsumed;
    private static BiohazardGunSpec adsSpec;
    private static int adsSlot = -1;
    private static float localAdsProgress = 0.0F;
    private static long lastAdsUpdateMs = System.currentTimeMillis();

    private BioGunClientAnimState() {}

    public static void onShot(UUID entityUuid, BiohazardGunSpec spec, boolean isLocal) {
        onShot(entityUuid, spec, isLocal, -1);
    }

    /** 爆破由服务端确认连射段，生化传 -1，保持原有反馈。 */
    public static void onShot(UUID entityUuid, BiohazardGunSpec spec, boolean isLocal, int chain) {
        long now = System.currentTimeMillis();
        Track t = TRACKS.computeIfAbsent(entityUuid, k -> new Track());
        if (t.heldSpec != spec) {
            t.pose.reset();
            t.reload.clear();
            t.inspect.clear();
            t.shotSeq = 0;
            t.spreadBloom = t.barrelHeat = 0;
        }
        t.lastShotMs = now;
        t.lastSpec = spec;
        t.heldSpec = spec;
        t.pose.onShot(now, spec.fireIntervalTicks);
        t.reload.cancel(now);
        t.inspect.cancel(now);
        t.shotSeq++;
        t.spreadBloom = Math.min(1.0F, t.spreadBloom + (spec.profile == BiohazardGunSpec.SMG || spec.profile == BiohazardGunSpec.M4A1 ? 0.22F : 0.45F));
        float heatStep = spec.isDrumFed() ? 0.055F : (spec == BiohazardGunSpec.PLASMA_RIFLE ? 0.12F : 0.08F);
        t.barrelHeat = Math.min(1.0F, t.barrelHeat + heatStep);
        t.lastUpdateMs = now;

        if (isLocal) {
            Minecraft mc = Minecraft.getInstance();
            boolean crouched = mc.player != null && mc.player.isShiftKeyDown();
            float crouchMult = crouched ? (spec.isDrumFed() ? 0.55F : 0.75F) : 1.0F;
            float adsMult = 1.0F - 0.30F * localAdsProgress;
            float mult = crouchMult * adsMult;
            if (chain >= 0) mult *= .68f + .04f * Math.min(8, chain);

            // 连射时逐渐增加上抬，松开后沿用原有回正逻辑，不叠加第二次开火事件。
            float pitchKick = spec.recoilPitch * mult * (1.12F + (spec.fullAuto ? 0.18F * t.spreadBloom : 0.0F));
            float rndJit = mc.player != null ? (mc.player.getRandom().nextFloat() - 0.5F) * 0.7F : 0.0F;
            float dir = ((t.shotSeq & 1) == 0 ? 1.0F : -1.0F) + rndJit;
            float yawKick = spec.recoilYaw * mult * dir * (chain < 0 ? 1f : .3f + .07f*Math.min(8,chain));

            if (mc.player != null) {
                float pitch = mc.player.getXRot();
                float raised = Mth.clamp(pitch - pitchKick * 0.76F, -90.0F, 90.0F);
                mc.player.setXRot(raised);
                float recovery = chain < 0 ? .58f : chain < 3 ? .9f : .68f;
                recoverablePitch = Math.min(16.0F, recoverablePitch + (pitch - raised) * recovery);
                mc.player.setYRot(mc.player.getYRot() + yawKick * 0.72F);
            }
            cameraPitchOffset = Mth.clamp(cameraPitchOffset - pitchKick * 0.65F, -12.0F, 0.0F);
            cameraYawOffset = Mth.clamp(cameraYawOffset + yawKick * 0.55F, -6.0F, 6.0F);
            cameraRollTarget = Mth.clamp(pitchKick * 0.45F, 0.2F, 2.8F);
            lastLocalShotMs = now;
        }
    }

    public static boolean adsPressConsumed() {
        return adsPressConsumed;
    }

    private static boolean toggleAds() {
        var config = NoellesRolesConfig.instance();
        var mode = org.agmas.noellesroles.game.modes.breach.client.BreachClient.active()
                ? config.breachAdsMode : config.bioAdsMode;
        return mode == NoellesRolesConfig.BioAdsMode.TOGGLE;
    }

    public static void breachAimClick() { BREACH_AIM.click(); }

    public static void pressAds(BiohazardGunSpec spec, int slot) {
        if (adsSlot != slot || adsSpec != spec) resetAds();
        adsSlot = slot;
        adsSpec = spec;
        adsPressConsumed = true;
        setLocalAdsHeld(!toggleAds() || !localAdsHeld);
    }

    public static void tickAds(BiohazardGunSpec spec, int slot, boolean down) {
        if (org.agmas.noellesroles.game.modes.breach.client.BreachClient.active()) {
            var player = Minecraft.getInstance().player;
            if (player == null || !org.agmas.noellesroles.game.modes.breach.client.BreachClient.canAim()) {
                resetAds();
                return;
            }
            boolean drawing = org.agmas.noellesroles.game.modes.breach.client.BreachClient.drawing(player);
            if (drawing || adsSpec != spec || adsSlot != slot) localAdsProgress = 0;
            adsSpec = spec;
            adsSlot = slot;
            setLocalAdsHeld(BREACH_AIM.update(spec.ordinal(), toggleAds(), down, drawing));
            advanceBreachAds();
            return;
        }
        if (adsSpec != null && (adsSpec != spec || adsSlot != slot)) {
            resetAds();
            adsPressConsumed = down;
        }
        if (!down) {
            adsPressConsumed = false;
            if (!toggleAds()) {
                setLocalAdsHeld(false);
            }
        }
    }

    public static void resetAds() {
        BREACH_AIM.reset();
        adsSpec = null;
        adsSlot = -1;
        adsPressConsumed = false;
        localAdsHeld = false;
        localAdsProgress = 0.0F;
    }

    private static void setLocalAdsHeld(boolean held) {
        if (localAdsHeld != held) {
            localAdsHeld = held;
            BioGunAudioClient.playAdsToggle(held);
        }
        if (held) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                Track t = TRACKS.get(mc.player.getUUID());
                if (t != null) t.inspect.cancel(System.currentTimeMillis());
            }
        }
    }

    public static boolean isLocalAdsHeld() {
        return localAdsHeld;
    }

    public static float localAdsProgress() {
        if (org.agmas.noellesroles.game.modes.breach.client.BreachClient.active()) advanceBreachAds();
        return localAdsProgress;
    }

    // 爆破的镜头进度由输入帧和视野采样共同推进，隐藏手部或替换手持渲染也能开镜。
    private static void advanceBreachAds() {
        if (adsSpec == null) return;
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        long now = System.currentTimeMillis();
        float dt = Mth.clamp((now-lastAdsUpdateMs)/1000f, 0f, .06f);
        lastAdsUpdateMs = now;
        Track track = TRACKS.get(player.getUUID());
        boolean reloading = track != null && track.heldSpec == adsSpec && track.reload.active(now);
        boolean aim = localAdsHeld && !reloading && !player.isSprinting();
        float rate = 20f / Arsenal.kindOf(adsSpec).aimTicks;
        localAdsProgress = Mth.clamp(localAdsProgress + (aim ? 1 : -1.35f)*dt*rate, 0f, 1f);
    }

    public static void onReload(UUID entityUuid, BiohazardGunSpec spec, int reloadTicks) {
        long now = System.currentTimeMillis();
        Track t = TRACKS.computeIfAbsent(entityUuid, k -> new Track());
        t.lastSpec = spec;
        t.heldSpec = spec;
        t.reload.start(now, Math.max(200L, reloadTicks * 50L));
        t.reloadInPlayed = false;
        t.inspect.cancel(now);
        Minecraft mc = Minecraft.getInstance();
        t.reloadLocal = mc.player != null && mc.player.getUUID().equals(entityUuid);
        t.spreadBloom = 0.0F;
        t.lastUpdateMs = now;
    }

    public static void triggerInspect(UUID entityUuid) {
        Track t = TRACKS.computeIfAbsent(entityUuid, k -> new Track());
        long now = System.currentTimeMillis();
        if (localAdsHeld || t.reload.active(now) || t.inspect.weight(now) > 0) {
            return;
        }
        t.inspect.start(now, 1900L);
        BioGunAudioClient.playEquipFoley();
    }

    public static void updateLocalPose(AbstractClientPlayer player, BiohazardGunSpec spec) {
        long now = System.currentTimeMillis();
        Track t = TRACKS.computeIfAbsent(player.getUUID(), k -> new Track());
        boolean breach = BreachClient.active();
        if (t.heldSpec != spec) {
            t.heldSpec = spec;
            t.lastShotMs = 0L;
            t.shotSeq = 0;
            t.spreadBloom = t.barrelHeat = 0;
            t.equipStartMs = now;
            t.pose.reset();
            t.reload.clear();
            t.inspect.clear();
            if (!breach) localAdsProgress = 0.0F;
            BioGunAudioClient.playEquipFoley();
        }
        if (player.isSprinting()) t.inspect.cancel(now);
        boolean reloadingNow = t.reload.active(now);
        if (!breach) {
            float dtAds = Mth.clamp((now - lastAdsUpdateMs) / 1000.0F, 0.001F, 0.06F);
            lastAdsUpdateMs = now;
            boolean aim = localAdsHeld && !reloadingNow && !player.isSprinting();
            localAdsProgress = Mth.clamp(localAdsProgress + (aim ? 1 : -1)*dtAds*spec.adsSpeedPerSec(), 0f, 1f);
        }
        // 爆破禁用原版疾跑，按本帧实际步速区分默认跑动和静步。
        double hSpeed = breach ? BreachMovement.of(player).speed() : player.getDeltaMovement().horizontalDistance();
        boolean running = breach ? player.onGround() && hSpeed > BreachMode.runSpeed(player) * (BreachMovement.WALK + .1)
                : player.isSprinting();
        boolean busy = reloadingNow || t.inspect.active(now) || localAdsHeld || now - t.equipStartMs < 160L;
        float dt = t.pose.update(now, running, player.isShiftKeyDown(), busy, reloadingNow ? 0 : localAdsProgress);

        // 8字行走呼吸与落地回弹惯性
        float moveAmp = player.onGround() ? Mth.clamp((float) (hSpeed * 4.5D), 0.0F, 1.0F) * (1 - t.pose.run()) : 0;
        t.walkPhase += dt * (4.0F + moveAmp * 7.5F);
        float bobScale = moveAmp * 0.015F * (1.0F - t.pose.brace() * 0.65F);
        float targetBobX = Mth.sin(t.walkPhase) * bobScale;
        float targetBobY = -Math.abs(Mth.cos(t.walkPhase)) * bobScale * 0.78F;
        t.walkBobX = Mth.lerp(Math.min(1.0F, dt * 12.0F), t.walkBobX, targetBobX);
        t.walkBobY = Mth.lerp(Math.min(1.0F, dt * 12.0F), t.walkBobY, targetBobY);

        boolean onGround = player.onGround();
        if (!t.wasOnGround && onGround) {
            t.verticalVel -= 0.44F;
        } else if (t.wasOnGround && !onGround && player.getDeltaMovement().y > 0.12D) {
            t.verticalVel += 0.22F;
        }
        t.wasOnGround = onGround;
        t.verticalVel += (-t.verticalInertia * 72.0F - t.verticalVel * 11.5F) * dt;
        t.verticalInertia = Mth.clamp(t.verticalInertia + t.verticalVel * dt, -0.075F, 0.055F);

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
        Track t = entityUuid == null ? null : TRACKS.get(entityUuid);
        if (t == null) {
            return new SampledAnim(0, 0, 0, 0, false, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, null, 0);
        }
        long now = System.currentTimeMillis();
        float dt = Math.max(0.0F, (now - t.lastUpdateMs) / 1000.0F);
        t.lastUpdateMs = now;
        t.spreadBloom = Math.max(0.0F, t.spreadBloom - dt * 2.4F);
        t.barrelHeat = Math.max(0.0F, t.barrelHeat - dt * 0.28F);

        float shotAgeMs = Math.max(0L, now - t.lastShotMs);
        float recoilWindowMs = Mth.clamp(t.lastSpec.fireIntervalTicks * 40.0F + 128, 170, 650);
        float recoil = 0.0F;
        float bolt = 0.0F;
        float muzzle = 0.0F;
        if (shotAgeMs < recoilWindowMs) {
            float u = shotAgeMs / recoilWindowMs;
            // 欠阻尼弹簧回弹：先强踢上抬再轻微回沉锁定
            recoil = (1.0F - u) * (float) Math.exp(-2.8D * u) * Mth.cos(u * (float) Math.PI * 1.15F);
            boolean delayed = t.lastSpec.hasScopeOverlay() || t.lastSpec.pellets > 1;
            float cycle = delayed ? (shotAgeMs - 112) / 300 : shotAgeMs / (t.lastSpec.fullAuto ? 96 : 148);
            bolt = Mth.sin(Mth.clamp(cycle, 0, 1) * Mth.PI);
        }
        if (shotAgeMs < 58.0F) {
            muzzle = 1.0F - (shotAgeMs / 58.0F);
        }

        boolean reloading = t.reload.active(now);
        float reloadProgress = t.reload.progress(now);
        if (reloading && reloadProgress >= 0.66F && !t.reloadInPlayed) {
            t.reloadInPlayed = true;
            Minecraft mc = Minecraft.getInstance();
            if (t.reloadLocal && mc.player != null) {
                BioGunAudioClient.playReload(t.lastSpec, mc.player.position(), true, true);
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

        Minecraft mc = Minecraft.getInstance();
        float ads = (mc.player != null && mc.player.getUUID().equals(entityUuid) && !reloading)
                ? localAdsProgress : 0.0F;
        return new SampledAnim(recoil, bolt, muzzle, reloadProgress, reloading, t.spreadBloom,
                t.barrelHeat, t.shotSeq, equipProgress, t.pose.brace(), t.swayX, t.swayY, t.swayRoll,
                t.inspect.progress(now), t.walkBobX, t.walkBobY, t.verticalInertia, ads, t, now);
    }

    public static float[] sampleCameraOffsets() {
        long now = System.currentTimeMillis();
        float dt = Mth.clamp((now - lastCamUpdateMs) / 1000.0F, 0.0F, 0.1F);
        lastCamUpdateMs = now;
        float decay = (float) Math.exp(-12.0D * dt);
        cameraPitchOffset *= decay;
        cameraYawOffset *= decay;
        cameraRollTarget *= decay;
        if (Math.abs(cameraPitchOffset) < 0.005F) cameraPitchOffset = 0.0F;
        if (Math.abs(cameraYawOffset) < 0.005F) cameraYawOffset = 0.0F;
        if (now - lastLocalShotMs > 135L && recoverablePitch > 0.01F) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                float step = recoverablePitch * Math.min(1.0F, dt * 8.5F);
                recoverablePitch = Math.max(0.0F, recoverablePitch - step);
                mc.player.setXRot(Mth.clamp(mc.player.getXRot() + step, -89.5F, 89.5F));
            }
        }
        return new float[]{cameraPitchOffset, cameraYawOffset, cameraRollTarget};
    }

    public static void clear() {
        TRACKS.clear();
        cameraPitchOffset = 0.0F;
        cameraYawOffset = 0.0F;
        cameraRollTarget = 0.0F;
        recoverablePitch = 0.0F;
        resetAds();
    }
}
