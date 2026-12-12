package org.agmas.noellesroles.client.dream;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.content.item.SleepingBagManager;
import io.wifi.starrailexpress.event.client.ClientGameplayEvents;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.content.effects.DreamHallucinationAudio;
import org.agmas.noellesroles.content.effects.TrueDreamManager;
import org.agmas.noellesroles.content.effects.TrueDreamPolicy;
import org.agmas.noellesroles.game.modifier.NRModifiers;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.TrueDreamStateS2CPacket;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.voice.client.DreamerVoiceClientManager;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 真实梦境客户端总控制器：维护丝滑第一人称梦境行走、隐蔽视觉、破绽识破、濒碎耳鸣渐糊与惊醒喘息。
 */
@Environment(EnvType.CLIENT)
public final class TrueDreamClient {
    private static final int WAKE_ANIM_TICKS = 34;

    private static final Map<UUID, Float> CLIENT_LYING_YAW = new ConcurrentHashMap<>();

    private static boolean registered;
    private static byte localStage = TrueDreamPolicy.STAGE_AWAKE;
    private static long currentSeed;
    private static int drowsyTicks;
    private static int drowsyTotalTicks = TrueDreamPolicy.DEFAULT_DROWSY_TICKS;

    private static boolean shattering;
    private static int shatterElapsedTicks;
    private static int shatterTotalTicks = TrueDreamPolicy.SHATTER_PHASE_TICKS;
    private static int wakeAnimTicks;
    private static float shaderWeight;

    private static @Nullable DreamWalker walker;
    private static @Nullable DreamWorldDirector director;
    private static @Nullable DreamActor wakingApparition;
    private static int wakingHallucinationCooldown = 360;

    private static boolean inputForward;
    private static boolean inputBackward;
    private static boolean inputLeft;
    private static boolean inputRight;
    private static boolean inputJump;
    private static boolean inputSneak;

    private static boolean playingDreamSound;

    private TrueDreamClient() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        TrueDreamManager.clientLyingPredicate = player -> player != null && CLIENT_LYING_YAW.containsKey(player.getUUID());

        ClientPlayNetworking.registerGlobalReceiver(TrueDreamStateS2CPacket.ID,
                (packet, context) -> context.client().execute(() -> onPacket(context.client(), packet)));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> forceReset());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> forceReset());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            DreamerVoiceClientManager.clearAll();
            TrueDreamAudioClient.release();
        });
        ClientTickEvents.END_CLIENT_TICK.register(TrueDreamClient::tick);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(TrueDreamClient::renderWorld);
        CommonHudRenderCallback.EVENT.register((graphics, delta) -> renderHud(graphics));
        ClientGameplayEvents.WORLD_FOV.register((player, fov, partialTick) -> {
            if (!isImmersed() || walker == null || director == null) {
                return fov;
            }
            return fov + director.getFovOffset(walker);
        });
    }

    public static void forceReset() {
        CLIENT_LYING_YAW.clear();
        clearLocalDream(false);
        wakingApparition = null;
        wakingHallucinationCooldown = 360;
        wakeAnimTicks = 0;
        shaderWeight = 0.0F;
        DreamerVoiceClientManager.clearAll();
        TrueDreamAudioClient.stopTinnitus();
    }

    public static boolean isDrowsy() {
        return localStage == TrueDreamPolicy.STAGE_DROWSY;
    }

    public static boolean isImmersed() {
        return (localStage == TrueDreamPolicy.STAGE_IMMERSED || localStage == TrueDreamPolicy.STAGE_SHATTERING)
                && walker != null;
    }

    public static boolean isShattering() {
        return isImmersed() && shattering;
    }

    public static boolean isPlayingDreamSound() {
        return playingDreamSound;
    }

    public static float getDreamShaderWeight() {
        return shaderWeight;
    }

    public static float getShatteringBlurStrength() {
        if (!isShattering()) {
            return 0.0F;
        }
        return TrueDreamPolicy.shatterBlurStrength(shatterProgress());
    }

    public static float getShatteringBlurFocusBlocks() {
        if (!isShattering()) {
            return 64.0F;
        }
        return TrueDreamPolicy.shatterBlurFocusBlocks(shatterProgress());
    }

    public static float getShatteringMuffleStrength() {
        if (!isShattering()) {
            return 0.0F;
        }
        return TrueDreamPolicy.shatterMuffleStrength(shatterProgress());
    }

    public static float getWakeBreathPitchOffset(float partialTick) {
        if (wakeAnimTicks <= 0) {
            return 0.0F;
        }
        float elapsed = WAKE_ANIM_TICKS - wakeAnimTicks + partialTick;
        float progress = Mth.clamp(elapsed / WAKE_ANIM_TICKS, 0.0F, 1.0F);
        return TrueDreamPolicy.wakeBreathPitchOffset(progress);
    }

    public static @Nullable Float getLyingYaw(UUID playerUuid) {
        return playerUuid == null ? null : CLIENT_LYING_YAW.get(playerUuid);
    }

    public static Vec3 getActiveListenerPos(LocalPlayer fallback) {
        if (isImmersed() && walker != null) {
            return walker.getEyePosition();
        }
        return fallback.position();
    }

    public static boolean shouldRenderSleepingBody() {
        if (!isImmersed() || walker == null) {
            return false;
        }
        LocalPlayer self = Minecraft.getInstance().player;
        if (self == null) {
            return false;
        }
        if (walker.isAbyssPlunging()) {
            return true;
        }
        double dx = walker.getX() - self.getX();
        double dz = walker.getZ() - self.getZ();
        return dx * dx + dz * dz > 0.85D * 0.85D;
    }

    public static void captureInput(boolean forward, boolean backward, boolean left, boolean right,
                                    boolean jump, boolean sneak) {
        inputForward = forward;
        inputBackward = backward;
        inputLeft = left;
        inputRight = right;
        inputJump = jump;
        inputSneak = sneak;
    }

    public static void onMouseTurn(double deltaYaw, double deltaPitch) {
        if (walker != null) {
            walker.turnDreamView(deltaYaw, deltaPitch);
        }
    }

    public static void onLocalInteract() {
        Minecraft mc = Minecraft.getInstance();
        if (!isImmersed() || walker == null || director == null || mc.player == null) {
            return;
        }
        // 仅在本地触发空挥手感，绝不向服务端发攻击或右键包。
        mc.player.swinging = true;
        mc.player.swingTime = -1;
        mc.player.swingingArm = InteractionHand.MAIN_HAND;
        Vec3 eye = walker.getInterpolatedEyePos(1.0F);
        Vec3 look = Vec3.directionFromRotation(walker.getInterpolatedPitch(1.0F), walker.getInterpolatedYaw(1.0F));
        director.trySpotFlaw(mc, walker, eye, look);
    }

    public static Vec3 getCameraPos(float partialTick) {
        if (walker == null) {
            return Vec3.ZERO;
        }
        Vec3 pos = walker.getInterpolatedEyePos(partialTick);
        if (director != null) {
            float tremor = director.getTremorProgress();
            float shatter = isShattering() ? shatterProgress() * 0.35F : 0.0F;
            float shake = Math.max(tremor, shatter);
            if (shake > 0.005F) {
                float t = walker.tickCount + partialTick;
                double ox = Math.sin(t * 1.9D) * 0.065D * shake;
                double oy = Math.cos(t * 2.5D) * 0.05D * shake;
                double oz = Math.sin(t * 2.1D) * 0.065D * shake;
                pos = pos.add(ox, oy, oz);
            }
        }
        return pos;
    }

    public static float getCameraYaw(float partialTick) {
        return walker == null ? 0.0F : walker.getInterpolatedYaw(partialTick);
    }

    public static float getCameraPitch(float partialTick) {
        return walker == null ? 0.0F : walker.getInterpolatedPitch(partialTick);
    }

    public static float getDrowsyPitchOffset(float partialTick) {
        if (!isDrowsy()) {
            return 0.0F;
        }
        float p = drowsyTotalTicks <= 0 ? 0.0F : (float) drowsyTicks / drowsyTotalTicks;
        LocalPlayer player = Minecraft.getInstance().player;
        float t = player == null ? drowsyTicks : player.tickCount + partialTick;
        return TrueDreamPolicy.drowsyPitchDrop(p, t);
    }

    public static float getCameraRollRadians(float partialTick) {
        if (!isImmersed() || walker == null || director == null) {
            return 0.0F;
        }
        float t = walker.tickCount + partialTick;
        float deg = TrueDreamPolicy.dreamRollDegrees(
                t, director.getTremorProgress(), director.getAbyssProgress(walker));
        return (float) Math.toRadians(deg);
    }

    public static void playDreamSound(SoundEvent sound, Vec3 pos, float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || sound == null) {
            return;
        }
        playingDreamSound = true;
        try {
            mc.level.playLocalSound(pos.x, pos.y, pos.z, sound, SoundSource.AMBIENT, volume, pitch, false);
        } finally {
            playingDreamSound = false;
        }
    }

    private static float shatterProgress() {
        if (!shattering || shatterTotalTicks <= 0) {
            return 0.0F;
        }
        return Mth.clamp((float) shatterElapsedTicks / shatterTotalTicks, 0.0F, 1.0F);
    }

    private static void onPacket(Minecraft mc, TrueDreamStateS2CPacket packet) {
        if (packet.stage() == TrueDreamPolicy.STAGE_IMMERSED) {
            CLIENT_LYING_YAW.put(packet.playerUuid(), packet.lockedYaw());
        } else if (packet.stage() == TrueDreamPolicy.STAGE_AWAKE) {
            CLIENT_LYING_YAW.remove(packet.playerUuid());
        }

        if (mc.player == null || !mc.player.getUUID().equals(packet.playerUuid())) {
            return;
        }

        if (packet.stage() == TrueDreamPolicy.STAGE_DROWSY) {
            localStage = TrueDreamPolicy.STAGE_DROWSY;
            currentSeed = packet.seed();
            drowsyTicks = 0;
            drowsyTotalTicks = Math.max(15, packet.phaseTicks());
            shattering = false;
            TrueDreamAudioClient.stopTinnitus();
            playDreamSound(SoundEvents.WARDEN_HEARTBEAT, mc.player.position(), 0.55F, 0.72F);
        } else if (packet.stage() == TrueDreamPolicy.STAGE_IMMERSED) {
            // 服务端每 40 tick 重播躺姿，相同 seed 不得打断正在上演的梦境剧场。
            if (isImmersed() && currentSeed == packet.seed() && walker != null && director != null) {
                return;
            }
            enterLocalImmersed(mc, packet);
        } else if (packet.stage() == TrueDreamPolicy.STAGE_SHATTERING) {
            if (isImmersed()) {
                localStage = TrueDreamPolicy.STAGE_SHATTERING;
                shattering = true;
                shatterElapsedTicks = 0;
                shatterTotalTicks = Math.max(20, packet.phaseTicks());
            }
        } else {
            boolean wasImmersed = isImmersed();
            clearLocalDream(wasImmersed);
        }
    }

    private static void enterLocalImmersed(Minecraft mc, TrueDreamStateS2CPacket packet) {
        if (mc.level == null || mc.player == null) {
            return;
        }
        localStage = TrueDreamPolicy.STAGE_IMMERSED;
        currentSeed = packet.seed();
        drowsyTicks = 0;
        shattering = false;
        shatterElapsedTicks = 0;
        TrueDreamAudioClient.stopTinnitus();

        if (mc.screen != null) {
            mc.setScreen(null);
        }
        Vec3 startPos = (packet.startX() != 0.0D || packet.startY() != 0.0D || packet.startZ() != 0.0D)
                ? new Vec3(packet.startX(), packet.startY(), packet.startZ())
                : mc.player.position();
        walker = new DreamWalker(mc.level, startPos, mc.player.getYRot(), mc.player.getXRot(),
                packet.seamlessStart());
        director = new DreamWorldDirector(mc, packet.seed());
        if (!packet.seamlessStart()) {
            playDreamSound(SoundEvents.AMETHYST_BLOCK_CHIME, startPos, 0.35F, 0.55F);
        }
    }

    private static void clearLocalDream(boolean triggerWakeGasp) {
        localStage = TrueDreamPolicy.STAGE_AWAKE;
        currentSeed = 0L;
        drowsyTicks = 0;
        shattering = false;
        shatterElapsedTicks = 0;
        walker = null;
        director = null;
        inputForward = false;
        inputBackward = false;
        inputLeft = false;
        inputRight = false;
        inputJump = false;
        inputSneak = false;
        DreamerVoiceClientManager.stopPlayback();
        TrueDreamAudioClient.stopTinnitus();

        if (triggerWakeGasp) {
            wakeAnimTicks = WAKE_ANIM_TICKS;
            wakingHallucinationCooldown = 150 + Minecraft.getInstance().level.random.nextInt(91);
            TrueDreamAudioClient.playWakeGasp();
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                playDreamSound(SoundEvents.WARDEN_HEARTBEAT, mc.player.position(), 0.85F, 1.15F);
            }
        }
    }

    private static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            forceReset();
            return;
        }
        if (wakeAnimTicks > 0) {
            wakeAnimTicks--;
        }

        if ((isDrowsy() || isImmersed()) && (!player.isAlive() || player.isSpectator()
                || !player.hasEffect(ModEffects.TRUE_DREAM))) {
            boolean wasImmersed = isImmersed();
            clearLocalDream(wasImmersed);
        }

        boolean isDreamer = RoleUtils.isPlayerTheModifier(player, NRModifiers.DREAMER);
        DreamerVoiceClientManager.updateClientTick(mc, isDreamer, isImmersed());

        float targetShader = 0.0F;
        if (isDrowsy()) {
            targetShader = 0.25F;
        } else if (isImmersed() && director != null && walker != null) {
            float tremor = director.getTremorProgress();
            float abyss = director.getAbyssProgress(walker);
            float shatter = isShattering() ? shatterProgress() : 0.0F;
            targetShader = Mth.clamp(Math.max(0.03F, Math.max(tremor * 0.72F, Math.max(abyss * 0.85F, shatter * 0.9F))),
                    0.0F, 1.0F);
        }
        shaderWeight = Mth.lerp(0.14F, shaderWeight, targetShader);
        if (shaderWeight < 0.005F && targetShader == 0.0F) {
            shaderWeight = 0.0F;
        }

        if (isDrowsy()) {
            drowsyTicks++;
            if (drowsyTicks == drowsyTotalTicks / 2) {
                playDreamSound(SoundEvents.WARDEN_HEARTBEAT, player.position(), 0.5F, 0.65F);
            }
            return;
        }

        if (isImmersed() && walker != null && director != null) {
            wakingApparition = null;
            if (shattering) {
                shatterElapsedTicks = Math.min(shatterTotalTicks, shatterElapsedTicks + 1);
                TrueDreamAudioClient.updateTinnitus(TrueDreamPolicy.shatterTinnitusGain(shatterProgress()));
            }
            boolean sprint = mc.options.keySprint.isDown();
            walker.tickMove(inputForward, inputBackward, inputLeft, inputRight, inputJump, inputSneak, sprint);
            director.tick(mc, walker, shattering);
            return;
        }

        tickWakingDreamerHallucinations(mc, player, isDreamer);
    }

    private static void tickWakingDreamerHallucinations(Minecraft mc, LocalPlayer player, boolean isDreamer) {
        if (wakingApparition != null) {
            wakingApparition.tickActor(player.getEyePosition(1.0F), player.getLookAngle(), mc.level.random);
            if (wakingApparition.consumeJustStartedDissolving()) {
                DreamerVoiceClientManager.fadeOutActivePlayback();
                Vec3 p = wakingApparition.position().add(0.0D, 1.0D, 0.0D);
                for (int i = 0; i < 10; i++) {
                    mc.level.addParticle(i % 2 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.PORTAL,
                            p.x + (mc.level.random.nextDouble() - 0.5D) * 0.6D,
                            p.y + (mc.level.random.nextDouble() - 0.5D) * 0.9D,
                            p.z + (mc.level.random.nextDouble() - 0.5D) * 0.6D,
                            0.0D, 0.03D, 0.0D);
                }
            }
            if (wakingApparition.isPendingRemoval() || !isDreamer || !player.isAlive() || player.isSpectator()) {
                wakingApparition = null;
            }
        }

        if (!isDreamer || !player.isAlive() || player.isSpectator()
                || player.isSleeping()
                || SleepingBagManager.isSleeping(player.getUUID())
                || CLIENT_LYING_YAW.containsKey(player.getUUID())
                || ModEffects.isInAnyDomain(player)) {
            return;
        }

        if (--wakingHallucinationCooldown > 0) {
            return;
        }
        RandomSource rng = mc.level.random;
        wakingHallucinationCooldown = 500 + rng.nextInt(381);

        if (wakingApparition != null) {
            return;
        }

        if (DreamerVoiceClientManager.hasSavedClips()) {
            DreamHallucinationAudio.SavedVoiceClip clip = DreamerVoiceClientManager.pickClip(
                    rng.nextFloat() < 0.25F, rng.nextInt());
            if (clip == null) {
                return;
            }
            if (rng.nextFloat() < 0.70F) {
                DreamActor phantom = spawnWakingApparition(mc, player, clip.speakerUuid(), rng);
                if (phantom != null) {
                    wakingApparition = phantom;
                    DreamerVoiceClientManager.playHallucination(
                            clip,
                            DreamHallucinationAudio.Style.EERIE_WHISPER,
                            phantom.position().add(0.0D, 1.5D, 0.0D),
                            () -> phantom.position().add(0.0D, 1.5D, 0.0D),
                            16.0F,
                            rng.nextLong()
                    );
                    return;
                }
            }
            Vec3 flatLook = Vec3.directionFromRotation(0.0F, player.getYRot());
            Vec3 side = new Vec3(-flatLook.z, 0.0D, flatLook.x).scale(rng.nextBoolean() ? 1.45D : -1.45D);
            Vec3 offset = flatLook.scale(-1.55D - rng.nextDouble() * 0.7D).add(side);
            DreamerVoiceClientManager.playHallucination(
                    clip,
                    DreamHallucinationAudio.Style.EERIE_WHISPER,
                    player.getEyePosition(1.0F).add(offset),
                    () -> player.getEyePosition(1.0F).add(offset),
                    12.0F,
                    rng.nextLong()
            );
            return;
        }

        if (rng.nextFloat() < 0.40F) {
            wakingApparition = spawnWakingApparition(mc, player, null, rng);
        }
    }

    private static @Nullable DreamActor spawnWakingApparition(Minecraft mc, LocalPlayer player,
                                                            @Nullable UUID preferredUuid, RandomSource rng) {
        if (mc.level == null) {
            return null;
        }
        Vec3 flatLook = Vec3.directionFromRotation(0.0F, player.getYRot());
        double baseAngle = Math.atan2(flatLook.z, flatLook.x);
        double sideSign = rng.nextBoolean() ? 1.0D : -1.0D;
        double offsetAngle = Math.toRadians(45.0D + rng.nextDouble() * 40.0D) * sideSign;
        Vec3 periphDir = new Vec3(Math.cos(baseAngle + offsetAngle), 0.0D, Math.sin(baseAngle + offsetAngle));
        Vec3 spot = DreamWorldDirector.findWalkableSpot(
                mc.level, player.position(), 5.5D, 12.0D, true, periphDir, rng);
        if (spot == null) {
            return null;
        }
        for (Player other : mc.level.players()) {
            if (other != player && other.position().distanceToSqr(spot) < 16.0D) {
                return null;
            }
        }
        float yaw = (float) (Math.toDegrees(Math.atan2(player.getZ() - spot.z, player.getX() - spot.x)) - 90.0D);
        return DreamWorldDirector.createApparitionActor(mc, mc.level, preferredUuid, spot, yaw, 70 + rng.nextInt(35));
    }

    private static void renderWorld(WorldRenderContext context) {
        if (context.consumers() == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        boolean hasImmersedActors = isImmersed() && director != null;
        boolean hasWakingPhantom = !hasImmersedActors && wakingApparition != null;
        if (!hasImmersedActors && !hasWakingPhantom) {
            return;
        }

        float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(false);
        Vec3 camera = context.camera().getPosition();
        PoseStack poseStack = context.matrixStack();

        if (hasImmersedActors) {
            for (DreamActor actor : director.getActors()) {
                renderDreamActor(mc, context, poseStack, actor, camera, partialTick);
            }
        } else if (wakingApparition != null) {
            renderDreamActor(mc, context, poseStack, wakingApparition, camera, partialTick);
        }
    }

    private static void renderDreamActor(Minecraft mc, WorldRenderContext context, PoseStack poseStack,
                                         DreamActor actor, Vec3 camera, float partialTick) {
        boolean phantom = actor.isPhantomApparition();
        if (phantom && actor.isDissolving() && (actor.getAgeTicks() / 2) % 2 != 0) {
            return;
        }

        double rx = Mth.lerp(partialTick, actor.xo, actor.getX());
        double ry = Mth.lerp(partialTick, actor.yo, actor.getY());
        double rz = Mth.lerp(partialTick, actor.zo, actor.getZ());
        int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(rx, ry + 1.0D, rz));
        float yaw = Mth.rotLerp(partialTick, actor.yRotO, actor.getYRot());

        double renderX = rx - camera.x;
        double renderY = ry - camera.y;
        double renderZ = rz - camera.z;

        if (phantom) {
            double shift = actor.isDissolving()
                    ? (actor.getDissolveProgress(partialTick) * 0.34D) * Math.sin(actor.getAgeTicks() * 1.9D)
                    : Math.sin(actor.getAgeTicks() * 0.45D) * 0.045D;
            double rad = Math.toRadians(yaw);
            renderX += Math.cos(rad) * shift;
            renderZ += Math.sin(rad) * shift;
        }

        poseStack.pushPose();
        try {
            mc.getEntityRenderDispatcher().render(actor,
                    renderX, renderY, renderZ,
                    yaw, partialTick, poseStack, context.consumers(), light);
        } finally {
            poseStack.popPose();
        }

        Component bubble = actor.getSpeechBubble();
        if (bubble != null) {
            renderSpeechBubble(mc, poseStack, context.consumers(), camera,
                    new Vec3(rx, ry + actor.getBbHeight() + 0.55D, rz), bubble);
        }
    }

    private static void renderSpeechBubble(Minecraft mc, PoseStack poseStack,
                                           net.minecraft.client.renderer.MultiBufferSource buffers,
                                           Vec3 camera, Vec3 worldPos, Component text) {
        poseStack.pushPose();
        try {
            poseStack.translate(worldPos.x - camera.x, worldPos.y - camera.y, worldPos.z - camera.z);
            poseStack.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
            poseStack.scale(-0.025F, -0.025F, 0.025F);
            Matrix4f matrix = poseStack.last().pose();
            float xOffset = -mc.font.width(text) / 2.0F;
            mc.font.drawInBatch(text, xOffset, 0.0F, 0xFFE9DBFF, false, matrix, buffers,
                    Font.DisplayMode.SEE_THROUGH, 0x99160E24, LightTexture.FULL_BRIGHT);
        } finally {
            poseStack.popPose();
        }
    }

    private static void renderHud(FakeGuiGraphics graphics) {
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();

        if (wakeAnimTicks > 0) {
            float progress = Mth.clamp((float) (WAKE_ANIM_TICKS - wakeAnimTicks) / WAKE_ANIM_TICKS, 0.0F, 1.0F);
            float darkness = TrueDreamPolicy.wakeGaspEyelidDarkness(progress);
            if (darkness > 0.005F) {
                int lidH = (int) (h * 0.54F * darkness);
                graphics.fill(0, 0, w, lidH, 0xFF030206);
                graphics.fill(0, h - lidH, w, h, 0xFF030206);
                int hazeAlpha = Mth.clamp((int) (darkness * 170.0F), 0, 255);
                graphics.fill(0, 0, w, h, (hazeAlpha << 24) | 0x05030A);
            }
        }

        if (isDrowsy()) {
            float progress = drowsyTotalTicks <= 0 ? 0.0F : (float) drowsyTicks / drowsyTotalTicks;
            float blink = TrueDreamPolicy.drowsyBlinkAlpha(progress);
            if (blink > 0.01F) {
                int lidH = (int) (h * 0.52F * blink);
                graphics.fill(0, 0, w, lidH, 0xFF040208);
                graphics.fill(0, h - lidH, w, h, 0xFF040208);
                int hazeAlpha = Mth.clamp((int) (blink * 155.0F), 0, 255);
                graphics.fill(0, 0, w, h, (hazeAlpha << 24) | 0x0D071A);
            }
            return;
        }

        if (!isImmersed() || walker == null || director == null) {
            return;
        }

        float murderAlpha = director.getMurderFlashAlpha();
        if (murderAlpha > 0.01F) {
            int ma = Mth.clamp((int) (murderAlpha * 255.0F), 0, 255);
            graphics.fill(0, 0, w, h, (ma << 24) | 0x6E0A16);
        }

        float shiftFlash = director.getShiftFlashAlpha();
        if (shiftFlash > 0.01F) {
            int sa = Mth.clamp((int) (shiftFlash * 255.0F), 0, 255);
            graphics.fill(0, 0, w, h, (sa << 24) | 0xDCCEFF);
            int barY = (walker.tickCount * 37) % Math.max(24, h);
            graphics.fill(0, barY, w, Math.min(h, barY + 14), 0x88140826);
        }

        float abyss = director.getAbyssProgress(walker);
        if (abyss > 0.01F) {
            float dark = Mth.clamp(abyss * abyss * 1.15F, 0.0F, 0.96F);
            int aa = Mth.clamp((int) (dark * 255.0F), 0, 255);
            graphics.fill(0, 0, w, h, (aa << 24) | 0x030106);
        }

        if (shattering) {
            float sp = shatterProgress();
            int veilAlpha = Mth.clamp((int) (sp * sp * 185.0F), 0, 220);
            if (veilAlpha > 1) {
                graphics.fill(0, 0, w, h, (veilAlpha << 24) | 0x100C18);
            }
        }
    }
}
