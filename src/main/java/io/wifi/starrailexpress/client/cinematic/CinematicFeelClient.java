package io.wifi.starrailexpress.client.cinematic;
import io.wifi.utils.SreI18n;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.DeathCinematicClient;
import io.wifi.starrailexpress.client.ReporterTerminalClient;
import io.wifi.starrailexpress.client.gui.ScopeOverlayRenderer;
import io.wifi.starrailexpress.compat.CrosshairaddonsCompat;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.settlement.client.SettlementClient;
import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import io.wifi.starrailexpress.game.MeleeHitFeedback;
import io.wifi.starrailexpress.util.MatrixParticleManager;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.CommandBlockFinaleClient;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Phase 1 全局电影感表现控制器（纯客户端、零操作干扰）。
 * 绝不修改玩家 yaw/pitch 与准星射线，所有相机偏移仅作用在世界 Y 缓冲、FOV 脉冲与 Z 轴微倾。
 */
@Environment(EnvType.CLIENT)
public final class CinematicFeelClient {
    private static final DustParticleOptions LANDING_DUST =
            new DustParticleOptions(new Vector3f(0.58f, 0.55f, 0.50f), 0.85f);
    private static final DustParticleOptions BLOOD_DARK =
            new DustParticleOptions(new Vector3f(0.62f, 0.03f, 0.06f), 1.25f);
    private static final DustParticleOptions BLOOD_BRIGHT =
            new DustParticleOptions(new Vector3f(0.90f, 0.09f, 0.11f), 0.95f);
    private static final DustParticleOptions MUZZLE_SPARK =
            new DustParticleOptions(new Vector3f(1.0f, 0.72f, 0.28f), 0.55f);

    private static final long MELEE_FOV_DURATION_MS = 150L;
    private static final long MELEE_ROLL_DURATION_MS = 160L;
    private static final long MELEE_HITSTOP_MS = 45L;
    private static final long MELEE_THROTTLE_MS = 60L;
    private static final long GUN_FOV_DURATION_MS = 130L;
    private static final long GUN_ROLL_DURATION_MS = 140L;
    private static final long KILL_VIGNETTE_DURATION_MS = 580L;
    private static final long KILL_FOV_DURATION_MS = 200L;
    private static final long KILL_ROLL_DURATION_MS = 210L;
    private static final long FINISHER_DURATION_MS = 1100L;

    private static boolean registered = false;

    // 移动与落地状态
    private static boolean wasOnGround = true;
    private static double minAirborneVelY = 0.0;
    private static double maxAirborneY = Double.NaN;
    private static float prevPlayerYaw = 0f;
    private static boolean hasPrevYaw = false;
    private static float prevBankRoll = 0f;
    private static float smoothBankRoll = 0f;
    private static float prevHandSwayX = 0f;
    private static float handSwayX = 0f;
    private static float prevHandSwayY = 0f;
    private static float handSwayY = 0f;
    private static float prevSprintVignette = 0f;
    private static float sprintVignette = 0f;

    // 瞬态脉冲时间戳
    private static long landingStartMs = 0L;
    private static float landingStrength = 0f;
    private static long handInteractStartMs = 0L;

    // 近战顿帧与冲击
    private static long lastMeleeTriggerMs = 0L;
    private static long meleeStartMs = 0L;
    private static float meleeRollSign = 1.0f;
    private static long hitstopUntilMs = 0L;
    private static float frozenSwing = -1.0f;
    private static long lastImpactAudioMs = 0L;

    // 枪械冲击
    private static long gunStartMs = 0L;

    // 处决电影反馈
    private static long killStartMs = 0L;
    private static float killIntensity = 0f;
    private static float killSlashDir = 1.0f;

    // 终局绝杀宽银幕推镜
    private static long finisherStartMs = 0L;

    // 里世界进出空间跃迁呼吸
    private static long otherworldTransStartMs = 0L;
    private static float otherworldTransFovPeak = 0f;

    // 示例巡礼状态
    private static boolean demoActive = false;
    private static long demoStartMs = 0L;
    private static int demoStage = 0;

    private CinematicFeelClient() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        CustomParticleHandlers.register(MeleeHitFeedback.ID, (level, origin, ticks, params) ->
                playMeleeHit(origin,
                        params.length > 0 && params[0] > 0.5F,
                        params.length > 1 && params[1] > 0.5F));
        CrosshairaddonsCompat.CLIENT_ATTACK_HOOK = CinematicFeelClient::onMeleeHit;
        CrosshairaddonsCompat.CLIENT_HITMARKER_HOOK = () -> io.wifi.starrailexpress.client.gui.CrosshairRenderer.triggerHitmarker(false);
        ClientTickEvents.END_CLIENT_TICK.register(CinematicFeelClient::onClientTick);
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (world.isClientSide && isEnabled()) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null && player == mc.player && !player.isSpectator() && !player.isUsingItem()) {
                    Block block = world.getBlockState(hitResult.getBlockPos()).getBlock();
                    if (isInteractiveDoorOrSwitch(block)) {
                        handInteractStartMs = System.currentTimeMillis();
                    }
                }
            }
            return InteractionResult.PASS;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clearAll());
    }

    private static boolean isInteractiveDoorOrSwitch(Block block) {
        if (block instanceof SmallDoorBlock || block instanceof DoorBlock || block instanceof TrapDoorBlock
                || block instanceof ButtonBlock || block instanceof LeverBlock) {
            return true;
        }
        String name = block.getClass().getSimpleName();
        return name.contains("Door");
    }

    public static boolean isEnabled() {
        SREClientConfig cfg = SREClientConfig.instance();
        return cfg != null && cfg.cinematicFeel && !cfg.ultraPerfMode;
    }

    public static boolean isCameraMotionAllowed() {
        // 「禁用屏幕抖动」或「防止晕 3D」开启时，侧倾 / 落地下沉 / FOV 脉冲一律不做。
        return isEnabled() && !SREClientConfig.screenShakeDisabled() && !isSuppressedByDirector();
    }

    public static boolean isSuppressedByDirector() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.isSleeping()) {
            return true;
        }
        return DeathCinematicClient.isActive()
                || SettlementClient.isPerforming()
                || AdvancedCameraDirector.shouldOverride()
                || ReporterTerminalClient.isActive()
                || CommandBlockFinaleClient.isActive()
                || ScopeOverlayRenderer.getScopeProgress() > 0.2f;
    }

    public static void clearAll() {
        wasOnGround = true;
        minAirborneVelY = 0.0;
        maxAirborneY = Double.NaN;
        hasPrevYaw = false;
        prevBankRoll = 0f;
        smoothBankRoll = 0f;
        prevHandSwayX = 0f;
        handSwayX = 0f;
        prevHandSwayY = 0f;
        handSwayY = 0f;
        prevSprintVignette = 0f;
        sprintVignette = 0f;
        SpectatorCameraDirector.clear();
        io.wifi.starrailexpress.client.gui.CrosshairRenderer.reset();
        net.exmo.sre.loading.WorldJoinProgressHud.reset();
        landingStartMs = 0L;
        landingStrength = 0f;
        handInteractStartMs = 0L;
        meleeStartMs = 0L;
        hitstopUntilMs = 0L;
        frozenSwing = -1.0f;
        gunStartMs = 0L;
        killStartMs = 0L;
        finisherStartMs = 0L;
        otherworldTransStartMs = 0L;
        otherworldTransFovPeak = 0f;
        demoActive = false;
        demoStage = 0;
        CinematicDynamicLights.clear();
        BlackoutCinematicClient.clear();
    }

    private static void onClientTick(Minecraft client) {
        LocalPlayer player = client.player;
        ClientLevel level = client.level;
        if (player == null || level == null) {
            clearAll();
            return;
        }
        if (!isEnabled()) {
            clearTransientOffsets();
            BlackoutCinematicClient.clear();
            CinematicDynamicLights.clear();
            demoActive = false;
            return;
        }

        BlackoutCinematicClient.tick(client);
        CinematicDynamicLights.tick(client);

        if (demoActive) {
            tickDemoTour(player);
        }

        if (isSuppressedByDirector()) {
            clearTransientOffsets();
            wasOnGround = player.onGround();
            minAirborneVelY = 0.0;
            maxAirborneY = player.getY();
            hasPrevYaw = false;
            return;
        }

        prevBankRoll = smoothBankRoll;
        prevHandSwayX = handSwayX;
        prevHandSwayY = handSwayY;
        prevSprintVignette = sprintVignette;

        // 1. 落地缓冲检测（排除旁观、飞行、水中与爬梯）
        boolean ignoreFall = player.isSpectator() || player.getAbilities().flying
                || player.isInWater() || player.onClimbable();
        if (ignoreFall) {
            wasOnGround = player.onGround();
            minAirborneVelY = 0.0;
            maxAirborneY = player.getY();
        } else {
            boolean onGround = player.onGround();
            if (!onGround) {
                minAirborneVelY = Math.min(minAirborneVelY, player.getDeltaMovement().y);
                maxAirborneY = Double.isNaN(maxAirborneY) ? player.getY() : Math.max(maxAirborneY, player.getY());
            } else if (!wasOnGround && minAirborneVelY < -0.22) {
                double fallBlocks = Double.isNaN(maxAirborneY) ? 0.0 : Math.max(0.0, maxAirborneY - player.getY());
                float strength = Mth.clamp((float) ((-minAirborneVelY - 0.20) / 0.65), 0.0f, 1.0f);
                triggerLanding(player, level, strength, CinematicSprings.shouldSpawnLandingParticles(fallBlocks));
                minAirborneVelY = 0.0;
                maxAirborneY = player.getY();
            } else {
                minAirborneVelY = 0.0;
                maxAirborneY = player.getY();
            }
            wasOnGround = onGround;
        }

        // 2. 横移与转头惯性侧倾 + 手部滞后偏移
        Vec3 vel = player.getDeltaMovement();
        float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
        double rightX = Math.cos(yawRad);
        double rightZ = Math.sin(yawRad);
        float strafe = (float) (vel.x * rightX + vel.z * rightZ);
        float yawDelta = 0f;
        if (hasPrevYaw) {
            yawDelta = Mth.wrapDegrees(player.getYRot() - prevPlayerYaw);
        }
        prevPlayerYaw = player.getYRot();
        hasPrevYaw = true;

        // 「取消转向时晃动视角」：丢掉转头速度项，只保留横移速度侧倾。
        float turnBank = SREClientConfig.turnViewSwayDisabled()
                ? 0.0f
                : Mth.clamp(yawDelta * 0.06f, -1.2f, 1.2f);
        float targetBank = Mth.clamp(strafe * 4.5f + turnBank, -2.1f, 2.1f);
        smoothBankRoll = Mth.lerp(0.32f, smoothBankRoll, targetBank);

        float targetHandX = Mth.clamp(-strafe * 0.08f - yawDelta * 0.0022f, -0.045f, 0.045f);
        float targetHandY = Mth.clamp((float) (-vel.y * 0.035), -0.035f, 0.035f);
        handSwayX = Mth.lerp(0.35f, handSwayX, targetHandX);
        handSwayY = Mth.lerp(0.35f, handSwayY, targetHandY);

        float targetSprint = player.isSprinting() && !player.isSpectator() ? 0.14f : 0.0f;
        sprintVignette = Mth.lerp(0.22f, sprintVignette, targetSprint);
    }

    private static void clearTransientOffsets() {
        prevBankRoll = 0f;
        smoothBankRoll = 0f;
        prevHandSwayX = 0f;
        handSwayX = 0f;
        prevHandSwayY = 0f;
        handSwayY = 0f;
        prevSprintVignette = 0f;
        sprintVignette = 0f;
    }

    public static void triggerLanding(Player player, ClientLevel level, float strength, boolean spawnParticles) {
        if (!isEnabled() || strength <= 0.01f) {
            return;
        }
        landingStrength = Mth.clamp(strength, 0f, 1f);
        landingStartMs = System.currentTimeMillis();
        if (landingStrength >= 0.35f && player != null && level != null) {
            if (spawnParticles) {
                double px = player.getX();
                double py = player.getY() + 0.05;
                double pz = player.getZ();
                for (int i = 0; i < 8; i++) {
                    double angle = (Math.PI * 2.0 * i) / 8.0;
                    double ox = Math.cos(angle) * 0.32;
                    double oz = Math.sin(angle) * 0.32;
                    level.addParticle(LANDING_DUST, px + ox, py, pz + oz, ox * 0.12, 0.02, oz * 0.12);
                    if (i % 2 == 0) {
                        level.addParticle(ParticleTypes.POOF, px + ox * 0.7, py, pz + oz * 0.7, ox * 0.06, 0.015, oz * 0.06);
                    }
                }
            }
            level.playLocalSound(player.getX(), player.getY(), player.getZ(),
                    SoundEvents.GENERIC_SMALL_FALL, SoundSource.PLAYERS,
                    0.32f * landingStrength, 0.72f, false);
        }
    }

    /**
     * 客户端即时的近战命中反馈（拿不到暴击信息，按普通命中处理）。
     *
     * <p>真正的左键命中由服务端确认后下发（见 {@code MeleeHitFeedback}），那条路径才有暴击判定。
     */
    public static void onMeleeHit(@Nullable Entity target) {
        playMeleeHit(target == null ? null : target.position().add(0.0, target.getBbHeight() * 0.58, 0.0),
                false, true);
    }

    /**
     * 近战命中演出。
     *
     * <p>左键攻击玩家<b>并不总是暴击</b>，所以这里按原版语义分开：
     * <ul>
     * <li>真暴击（蓄满 + 空中下劈等）：播「暴击」音（{@code attack.crit}）+ 暴击火花；</li>
     * <li>非暴击：播「重击」音（{@code attack.strong}，满蓄力）或「弱击」音（{@code attack.weak}），
     * 不生成暴击火花。</li>
     * </ul>
     *
     * <p>非近战命中（右键刺杀等自带音效的动作）不要走这里，否则会把「重击 / 暴击」音
     * 串到非近战动作上；它们只保留准星命中标记。
     *
     * @param hitPos     命中位置
     * @param crit       是否为原版暴击
     * @param fullCharge 是否满蓄力（决定非暴击时播「重击」还是「弱击」）
     */
    private static void playMeleeHit(@Nullable Vec3 hitPos, boolean crit, boolean fullCharge) {
        if (!isEnabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastMeleeTriggerMs < MELEE_THROTTLE_MS) {
            return;
        }
        lastMeleeTriggerMs = now;
        io.wifi.starrailexpress.client.gui.CrosshairRenderer.triggerHitmarker(false);
        meleeStartMs = now;
        meleeRollSign = -meleeRollSign;
        hitstopUntilMs = now + MELEE_HITSTOP_MS;
        frozenSwing = -1.0f;
        lastImpactAudioMs = now;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            return;
        }

        if (hitPos == null) {
            hitPos = player.getEyePosition(1.0f).add(player.getLookAngle().scale(1.8));
        }

        // 血雾（红色）每次近战命中都有；暴击火花只有真暴击才生成。
        spawnCrimsonImpactParticles(level, hitPos, player.getLookAngle(), 12, crit ? 5 : 0);
        level.playLocalSound(hitPos.x, hitPos.y, hitPos.z,
                crit ? SoundEvents.PLAYER_ATTACK_CRIT
                        : (fullCharge ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_WEAK),
                SoundSource.PLAYERS, 0.55f, 0.68f, false);
        level.playLocalSound(player.getX(), player.getY(), player.getZ(),
                SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 0.42f, 1.35f, false);
    }

    public static void onGunFire(Player shooter) {
        if (!isEnabled() || shooter == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        Vec3 look = shooter.getLookAngle();
        if (mc.player != null && shooter.getId() == mc.player.getId()) {
            gunStartMs = System.currentTimeMillis();
            Vec3 eye = shooter.getEyePosition(1.0f);
            Vec3 right = new Vec3(-look.z, 0.0, look.x);
            if (right.lengthSqr() > 1.0e-5) {
                right = right.normalize();
            }
            Vec3 fpMuzzle = eye.add(look.scale(0.55)).add(right.scale(0.22)).add(0.0, -0.08, 0.0);
            spawnGunSmoke(level, fpMuzzle, look);
            Vec3 flashWorldPos = eye.add(look.scale(0.85));
            CinematicDynamicLights.triggerMuzzleFlash(flashWorldPos);
            level.addParticle(MUZZLE_SPARK, fpMuzzle.x, fpMuzzle.y, fpMuzzle.z, look.x * 0.08, look.y * 0.08, look.z * 0.08);
            level.addParticle(MUZZLE_SPARK, fpMuzzle.x, fpMuzzle.y, fpMuzzle.z, look.x * 0.05, look.y * 0.05 + 0.02, look.z * 0.05);
        } else {
            Vec3 muzzlePos = MatrixParticleManager.muzzlePosForPlayer$get(shooter);
            if (muzzlePos != null) {
                spawnGunSmoke(level, muzzlePos, look);
                CinematicDynamicLights.triggerMuzzleFlash(muzzlePos);
                level.addParticle(MUZZLE_SPARK, muzzlePos.x, muzzlePos.y, muzzlePos.z, look.x * 0.06, look.y * 0.06, look.z * 0.06);
            }
        }
    }

    public static void onKillConfirmed(float intensity) {
        if (!isEnabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        killStartMs = now;
        killIntensity = Mth.clamp(intensity <= 0f ? 0.85f : intensity, 0.35f, 1.0f);
        killSlashDir = -killSlashDir;
        io.wifi.starrailexpress.client.gui.CrosshairRenderer.triggerHitmarker(true);

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            return;
        }
        if (now - lastImpactAudioMs > 120L) {
            level.playLocalSound(player.getX(), player.getY(), player.getZ(),
                    SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 0.65f, 0.85f, false);
        }
        Vec3 burstPos = player.getEyePosition(1.0f).add(player.getLookAngle().scale(1.65));
        spawnCrimsonImpactParticles(level, burstPos, player.getLookAngle(), 10, 4);
    }

    public static void onRoundFinishing() {
        if (!isEnabled()) {
            return;
        }
        finisherStartMs = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player != null && level != null) {
            level.playLocalSound(player.getX(), player.getY(), player.getZ(),
                    SoundEvents.WARDEN_HEARTBEAT, SoundSource.MASTER, 0.85f, 0.55f, false);
            level.playLocalSound(player.getX(), player.getY(), player.getZ(),
                    SoundEvents.TRIDENT_THUNDER.value(), SoundSource.MASTER, 0.18f, 0.55f, false);
        }
    }

    public static void onOtherworldTransition(boolean entering) {
        if (!isEnabled()) {
            return;
        }
        otherworldTransStartMs = System.currentTimeMillis();
        otherworldTransFovPeak = entering ? -3.4f : 2.2f;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.level != null) {
            mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                    SoundEvents.WARDEN_HEARTBEAT, SoundSource.AMBIENT,
                    0.55f, entering ? 0.58f : 0.92f, false);
        }
    }

    public static void applyCamera(Camera camera, Quaternionf rotation, boolean thirdPerson, float tickDelta) {
        if (camera == null || rotation == null || !isCameraMotionAllowed()) {
            return;
        }
        long now = System.currentTimeMillis();
        float dipY = CinematicSprings.landingDip(now - landingStartMs, landingStrength);
        if (!thirdPerson && Math.abs(dipY) > 1.0e-5f) {
            camera.setPosition(camera.getPosition().add(0.0, dipY, 0.0));
        }

        float bankRoll = thirdPerson ? 0f : Mth.lerp(tickDelta, prevBankRoll, smoothBankRoll);
        float meleeRoll = CinematicSprings.rollImpulse(now - meleeStartMs, MELEE_ROLL_DURATION_MS, 1.8f * meleeRollSign);
        float gunRoll = CinematicSprings.rollImpulse(now - gunStartMs, GUN_ROLL_DURATION_MS, 1.3f);
        float killRoll = CinematicSprings.rollImpulse(now - killStartMs, KILL_ROLL_DURATION_MS, 2.4f * killSlashDir);

        float totalRoll = Mth.clamp(bankRoll + meleeRoll + gunRoll + killRoll, -5.5f, 5.5f);
        if (Math.abs(totalRoll) > 0.005f) {
            rotation.rotateZ(totalRoll * Mth.DEG_TO_RAD);
        }
    }

    public static float getFovOffset(float partialTick) {
        if (!isCameraMotionAllowed()) {
            return 0f;
        }
        long now = System.currentTimeMillis();
        float meleeFov = CinematicSprings.fovPunch(now - meleeStartMs, MELEE_FOV_DURATION_MS, -3.2f);
        float gunFov = CinematicSprings.fovPunch(now - gunStartMs, GUN_FOV_DURATION_MS, 2.4f);
        float killFov = CinematicSprings.fovPunch(now - killStartMs, KILL_FOV_DURATION_MS, -4.5f);
        float finisherFov = CinematicSprings.fovPunch(now - finisherStartMs, FINISHER_DURATION_MS, -5.8f);
        float blackoutFov = BlackoutCinematicClient.getFovOffset();
        float otherworldFov = CinematicSprings.fovPunch(now - otherworldTransStartMs, 480L, otherworldTransFovPeak);
        float spectatorFov = SpectatorCameraDirector.getFovOffset(partialTick);
        float joinSettleFov = net.exmo.sre.loading.WorldJoinProgressHud.getFovOffset();
        return Mth.clamp(
                meleeFov + gunFov + killFov + finisherFov + blackoutFov + otherworldFov + spectatorFov + joinSettleFov,
                -9.5f, 5.5f);
    }

    public static boolean shouldAffectHand(@Nullable AbstractClientPlayer player) {
        if (player == null || !isEnabled() || isSuppressedByDirector()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && player == mc.player && !player.isSpectator();
    }

    public static float resolveHitstopSwing(InteractionHand hand, float swingProgress) {
        if (hand != InteractionHand.MAIN_HAND) {
            return swingProgress;
        }
        long now = System.currentTimeMillis();
        if (now < hitstopUntilMs) {
            if (frozenSwing < 0.0f) {
                frozenSwing = Math.max(0.18f, swingProgress);
            }
            return frozenSwing;
        }
        frozenSwing = -1.0f;
        return swingProgress;
    }

    public static void applyHandTransform(PoseStack poseStack, InteractionHand hand, float partialTick) {
        // 「禁用屏幕抖动」/「防止晕 3D」：手部滞后偏移与落地压手一并取消。
        if (SREClientConfig.screenShakeDisabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        float swayX = Mth.lerp(partialTick, prevHandSwayX, handSwayX);
        float swayY = Mth.lerp(partialTick, prevHandSwayY, handSwayY);
        float dipY = CinematicSprings.landingDip(now - landingStartMs, landingStrength) * 0.45f;
        poseStack.translate(swayX, swayY + dipY, 0.0f);

        if (hand == InteractionHand.MAIN_HAND) {
            float push = CinematicSprings.handInteractPush(now - handInteractStartMs);
            if (push > 0.001f) {
                poseStack.translate(-0.04f * push, 0.03f * push, -0.14f * push);
                poseStack.mulPose(Axis.XP.rotationDegrees(-14.0f * push));
            }
            long meleeElapsed = now - meleeStartMs;
            if (meleeElapsed >= 0L && meleeElapsed < MELEE_FOV_DURATION_MS) {
                float punch = CinematicSprings.fovPunch(meleeElapsed, MELEE_FOV_DURATION_MS, 1.0f);
                poseStack.translate(-0.03f * punch, -0.05f * punch, -0.08f * punch);
                poseStack.mulPose(Axis.ZP.rotationDegrees(9.0f * meleeRollSign * punch));
            }
        }
    }

    public static void renderWorldOverlay(GuiGraphics graphics, DeltaTracker deltaTracker) {
        if (!isEnabled() || DeathCinematicClient.isActive() || SettlementClient.isPerforming()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }

        long now = System.currentTimeMillis();
        float partial = deltaTracker == null ? 0f : Mth.clamp(deltaTracker.getGameTimeDeltaPartialTick(true), 0f, 1f);
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();

        // 1. 疾跑速度感淡暗角
        float sprintAlpha = Mth.lerp(partial, prevSprintVignette, sprintVignette);
        if (sprintAlpha > 0.005f) {
            drawSoftVignette(graphics, w, h, 0x05060A, sprintAlpha, 0.14f);
        }

        // 2. 处决深绯红四角压迫暗角
        float killAlpha = CinematicSprings.crimsonVignetteAlpha(now - killStartMs, KILL_VIGNETTE_DURATION_MS)
                * killIntensity * 0.62f;
        if (killAlpha > 0.005f) {
            drawSoftVignette(graphics, w, h, 0x6E040B, killAlpha, 0.22f);
        }

        // 3. 处决瞬间斜向刀光切痕高光
        float slashAlpha = CinematicSprings.slashFlashAlpha(now - meleeStartMs);
        long killElapsed = now - killStartMs;
        if (killElapsed >= 0L && killElapsed < CinematicSprings.SLASH_FLASH_DURATION_MS) {
            slashAlpha = Math.max(slashAlpha, CinematicSprings.slashFlashAlpha(killElapsed) * 1.15f);
        }
        if (slashAlpha > 0.01f) {
            drawDiagonalSlashFlash(graphics, w, h, slashAlpha, killSlashDir);
        }

        // 4. 终局绝杀宽银幕黑边
        float letterboxRatio = CinematicSprings.finisherLetterboxRatio(now - finisherStartMs, FINISHER_DURATION_MS);
        if (letterboxRatio > 0.001f) {
            int barH = Math.max(2, Math.round(h * letterboxRatio));
            graphics.fill(0, 0, w, barH, 0xFF000000);
            graphics.fill(0, h - barH, w, h, 0xFF000000);
        }

        // 5. 【停电】跳闸冷弧微闪与应急红灯环境漫反射边缘
        BlackoutCinematicClient.renderOverlay(graphics, w, h);
    }

    private static void drawSoftVignette(GuiGraphics g, int w, int h, int rgb, float alpha, float bandFrac) {
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        if (a <= 2) {
            return;
        }
        int edgeCol = (a << 24) | (rgb & 0x00FFFFFF);
        int zeroCol = rgb & 0x00FFFFFF;
        int bandY = Math.max(16, Math.round(h * bandFrac));
        g.fillGradient(0, 0, w, bandY, edgeCol, zeroCol);
        g.fillGradient(0, h - bandY, w, h, zeroCol, edgeCol);

        int sideW = Math.max(12, Math.round(w * (bandFrac * 0.72f)));
        int sideStep = Math.max(2, sideW / 12);
        for (int x = 0; x < sideW; x += sideStep) {
            float t = 1.0f - (x / (float) sideW);
            int sa = Mth.clamp(Math.round(alpha * 0.55f * t * t * 255.0f), 0, 255);
            if (sa <= 1) {
                continue;
            }
            int col = (sa << 24) | (rgb & 0x00FFFFFF);
            int sliceW = Math.min(sideStep, sideW - x);
            g.fill(x, 0, x + sliceW, h, col);
            g.fill(w - x - sliceW, 0, w - x, h, col);
        }
    }

    private static void drawDiagonalSlashFlash(GuiGraphics g, int w, int h, float alpha, float dir) {
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Matrix4f mat = g.pose().last().pose();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float len = (float) Math.hypot(w, h) * 0.45f;
        float angle = (dir >= 0f ? -0.46f : 0.46f);
        float dx = (float) Math.cos(angle);
        float dy = (float) Math.sin(angle);
        float nx = -dy;
        float ny = dx;

        float halfThick = Math.max(1.5f, h * 0.0045f) * (0.5f + 0.5f * alpha);
        int coreA = Mth.clamp(Math.round(alpha * 215.0f), 0, 255);
        int tipA = 0;

        float x1 = cx - dx * len;
        float y1 = cy - dy * len;
        float x2 = cx + dx * len;
        float y2 = cy + dy * len;

        // 主核心暖白锋刃
        buf.addVertex(mat, x1, y1, 0f).setColor(255, 240, 240, tipA);
        buf.addVertex(mat, cx - nx * halfThick, cy - ny * halfThick, 0f).setColor(255, 248, 248, coreA);
        buf.addVertex(mat, x2, y2, 0f).setColor(255, 240, 240, tipA);
        buf.addVertex(mat, cx + nx * halfThick, cy + ny * halfThick, 0f).setColor(255, 248, 248, coreA);

        // 外缘暗红光晕
        float glowThick = halfThick * 3.4f;
        int glowA = Mth.clamp(Math.round(alpha * 110.0f), 0, 255);
        buf.addVertex(mat, x1, y1, 0f).setColor(210, 24, 38, 0);
        buf.addVertex(mat, cx - nx * glowThick, cy - ny * glowThick, 0f).setColor(210, 24, 38, glowA);
        buf.addVertex(mat, x2, y2, 0f).setColor(210, 24, 38, 0);
        buf.addVertex(mat, cx + nx * glowThick, cy + ny * glowThick, 0f).setColor(210, 24, 38, glowA);

        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.disableBlend();
    }

    private static void spawnCrimsonImpactParticles(ClientLevel level, Vec3 pos, Vec3 lookDir,
            int bloodCount, int sparkCount) {
        Vec3 dir = lookDir.lengthSqr() > 1.0e-5 ? lookDir.normalize() : new Vec3(0.0, 0.0, 1.0);
        for (int i = 0; i < bloodCount; i++) {
            double jx = (level.random.nextDouble() - 0.5) * 0.45;
            double jy = (level.random.nextDouble() - 0.5) * 0.45;
            double jz = (level.random.nextDouble() - 0.5) * 0.45;
            Vec3 vel = dir.scale(0.14 + level.random.nextDouble() * 0.18).add(jx * 0.35, jy * 0.35 + 0.04, jz * 0.35);
            DustParticleOptions dust = (i % 3 == 0) ? BLOOD_BRIGHT : BLOOD_DARK;
            level.addParticle(dust, pos.x + jx * 0.35, pos.y + jy * 0.35, pos.z + jz * 0.35, vel.x, vel.y, vel.z);
        }
        for (int i = 0; i < sparkCount; i++) {
            double vx = (level.random.nextDouble() - 0.5) * 0.25;
            double vy = level.random.nextDouble() * 0.20 + 0.04;
            double vz = (level.random.nextDouble() - 0.5) * 0.25;
            level.addParticle(ParticleTypes.CRIT, pos.x, pos.y, pos.z, vx, vy, vz);
        }
    }

    private static void spawnGunSmoke(ClientLevel level, Vec3 pos, Vec3 look) {
        Vec3 dir = look.lengthSqr() > 1.0e-5 ? look.normalize() : new Vec3(0.0, 0.0, 1.0);
        for (int i = 0; i < 3; i++) {
            double jitterX = (level.random.nextDouble() - 0.5) * 0.03;
            double jitterY = (level.random.nextDouble() - 0.5) * 0.03 + 0.015;
            double jitterZ = (level.random.nextDouble() - 0.5) * 0.03;
            double speed = 0.04 + i * 0.025;
            level.addParticle(ParticleTypes.SMOKE, pos.x, pos.y, pos.z,
                    dir.x * speed + jitterX, dir.y * speed + jitterY, dir.z * speed + jitterZ);
        }
    }

    // ==================== 示例巡礼（Demo Tour） ====================

    public static void startDemoTour() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        demoActive = true;
        demoStartMs = System.currentTimeMillis();
        demoStage = 0;
        triggerDemoStage(mc.player, mc.level, 1);
    }

    private static void tickDemoTour(LocalPlayer player) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            demoActive = false;
            return;
        }
        long elapsed = System.currentTimeMillis() - demoStartMs;
        if (elapsed >= 900L && demoStage < 2) {
            triggerDemoStage(player, level, 2);
        } else if (elapsed >= 1900L && demoStage < 3) {
            triggerDemoStage(player, level, 3);
        } else if (elapsed >= 2900L && demoStage < 4) {
            triggerDemoStage(player, level, 4);
        } else if (elapsed >= 4150L) {
            demoActive = false;
            player.displayClientMessage(
                    Component.literal(SreI18n.tr("sre.auto.7975c0262fed")), true);
        }
    }

    private static void triggerDemoStage(LocalPlayer player, ClientLevel level, int stage) {
        demoStage = stage;
        switch (stage) {
            case 1 -> {
                player.displayClientMessage(
                        Component.literal(SreI18n.tr("sre.auto.eefb62bf65a7")), true);
                triggerLanding(player, level, 0.95f, true);
            }
            case 2 -> {
                player.displayClientMessage(
                        Component.literal(SreI18n.tr("sre.auto.21e22dc5bcfc")), true);
                player.swing(InteractionHand.MAIN_HAND);
                onMeleeHit(null);
            }
            case 3 -> {
                player.displayClientMessage(
                        Component.literal(SreI18n.tr("sre.auto.c7797be8eef3")), true);
                onKillConfirmed(0.95f);
            }
            case 4 -> {
                player.displayClientMessage(
                        Component.literal(SreI18n.tr("sre.auto.0252ab1e2e00")), true);
                onRoundFinishing();
            }
            default -> {
            }
        }
    }
}
