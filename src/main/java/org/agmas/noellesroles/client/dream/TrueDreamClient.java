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
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.gui.Font;
import io.wifi.starrailexpress.event.client.OnRenderRoleName;
import io.wifi.starrailexpress.util.TrueFalseResult;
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
    private static final int WAKE_ANIM_TICKS = 48;
    private static float memoryTint;

    public static float getMemoryTint() {
        return memoryTint;
    }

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
    private static @Nullable DreamMemories memories;
    private static @Nullable UUID memoryOwner;
    private static int memoryGrace;

    public static boolean replaying() {
        return memories != null && memories.playing();
    }

    public static net.minecraft.world.item.ItemStack replayItem(InteractionHand hand, net.minecraft.world.item.ItemStack fallback) {
        return replaying() ? memories.heldItem(hand) : fallback;
    }

    public static @Nullable InteractionHand replayUsingHand() {
        return replaying() ? memories.usingHand() : null;
    }

    public static int replayUseTicks() {
        return replaying() ? memories.useTicksRemaining() : 0;
    }

    static @Nullable DreamMemories memories() {
        return memories;
    }
    private static @Nullable DreamActor wakingApparition;
    private static final DreamAfterimage afterimage = new DreamAfterimage();
    private static int wakingHallucinationCooldown = 360;

    private static boolean inputForward;
    private static boolean inputBackward;
    private static boolean inputLeft;
    private static boolean inputRight;
    private static boolean inputJump;
    private static boolean inputSneak;

    private static boolean playingDreamSound;
    private static final java.util.List<SimpleSoundInstance> dreamSounds = new java.util.ArrayList<>();

    private TrueDreamClient() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        OnRenderRoleName.RENDER_ALL.register((self, graphics, delta, font) ->
                isImmersed() ? TrueFalseResult.FALSE : TrueFalseResult.PASS);
        net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare().put("noellesroles:death_dream",
                (java.util.function.BooleanSupplier) TrueDreamClient::isPermanentDream);
        io.wifi.starrailexpress.event.client.OnGameFinishedClient.EVENT.register(() ->
                Minecraft.getInstance().execute(TrueDreamClient::forceReset));
        io.wifi.starrailexpress.event.client.OnGameStartedClient.EVENT.register(() ->
                Minecraft.getInstance().execute(TrueDreamClient::forceReset));
        TrueDreamManager.clientLyingPredicate = player -> player != null && CLIENT_LYING_YAW.containsKey(player.getUUID());

        ClientPlayNetworking.registerGlobalReceiver(TrueDreamStateS2CPacket.ID,
                (packet, context) -> context.client().execute(() -> onPacket(context.client(), packet)));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> forceReset());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> forceReset());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            forceReset();
            TrueDreamAudioClient.release();
        });
        ClientTickEvents.END_CLIENT_TICK.register(TrueDreamClient::tick);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(TrueDreamClient::renderWorld);
        CommonHudRenderCallback.EVENT.register((graphics, delta) -> renderHud(graphics, delta.getGameTimeDeltaPartialTick(false)));
        ClientGameplayEvents.WORLD_FOV.register((player, fov, partialTick) -> {
            if (!isImmersed() || walker == null || director == null) {
                return fov;
            }
            return fov + director.getFovOffset(walker) + loop.fovOffset(partialTick);
        });
    }

    private static final DreamLoopClient loop = new DreamLoopClient();
    private static final DreamGlimpse glimpse = new DreamGlimpse();

    static boolean showingReality() {
        return glimpse.active();
    }

    public static boolean canSeeRealPlayer(Player player) {
        return isImmersed() && !loop.busy() && glimpse.shows(player, Minecraft.getInstance().player);
    }

    public static boolean isPermanentDream() {
        return loop.permanent;
    }

    public static boolean isAudioIsolated() {
        return isImmersed() || loop.deafened();
    }

    public static void forceReset() {
        if (memories != null) memories.clear();
        memoryOwner = null;
        memoryGrace = 0;
        memories = null;
        CLIENT_LYING_YAW.clear();
        clearLocalDream(false);
        wakingApparition = null;
        wakingHallucinationCooldown = 360;
        wakeAnimTicks = 0;
        shaderWeight = 0.0F;
        memoryTint = 0.0F;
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
        if (loop.pressure() > 0) return loop.defocus() * 0.88F;
        if (!isShattering()) {
            return 0.0F;
        }
        return TrueDreamPolicy.shatterBlurStrength(shatterProgress());
    }

    public static float getShatteringBlurFocusBlocks() {
        if (loop.pressure() > 0) return TrueDreamPolicy.shatterBlurFocusBlocks(loop.defocus());
        if (!isShattering()) {
            return 64.0F;
        }
        return TrueDreamPolicy.shatterBlurFocusBlocks(shatterProgress());
    }

    public static float getShatteringMuffleStrength() {
        if (loop.pressure() > 0) return 0.92F * loop.defocus();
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
        if (loop.permanent) return false;
        if (!isImmersed() || walker == null || walker.tickCount < 60 || (director != null && director.playingMemory())) {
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

    static boolean isWalking() {
        return walker != null && (inputForward != inputBackward || inputLeft != inputRight)
                && Math.hypot(walker.getX() - walker.xo, walker.getZ() - walker.zo) > 0.02D;
    }

    public static void onMouseTurn(double deltaYaw, double deltaPitch) {
        if (walker != null) {
            if (!loop.falling() && (director == null || !director.playingMemory())) walker.turnDreamView(deltaYaw, deltaPitch);
        }
    }

    public static void onServerBlockUpdate(net.minecraft.client.multiplayer.ClientLevel level, BlockPos pos) {
        if (director != null && walker != null && walker.level() == level) {
            director.doors.forget(pos);
        }
    }

    public static void onLocalInteract(boolean use) {
        if (loop.busy()) return;
        Minecraft mc = Minecraft.getInstance();
        if (director != null && director.playingMemory()) {
            director.stopPlayback();
            return;
        }
        if (!isImmersed() || walker == null || director == null || mc.player == null) {
            return;
        }
        if (use && !director.beginUse()) {
            return;
        }
        // 仅在本地触发空挥手感，绝不向服务端发攻击或右键包。
        mc.player.swinging = true;
        mc.player.swingTime = -1;
        mc.player.swingingArm = InteractionHand.MAIN_HAND;
        Vec3 eye = walker.getInterpolatedEyePos(1.0F);
        Vec3 look = Vec3.directionFromRotation(walker.getInterpolatedPitch(1.0F), walker.getInterpolatedYaw(1.0F));
        if (use && director.doors.tryUse(walker, eye, look)) {
            return;
        }
        director.trySpotFlaw(mc, walker, eye, look);
    }

    public static Vec3 getCameraPos(float partialTick) {
        if (walker == null) {
            return Vec3.ZERO;
        }
        Vec3 pos = walker.getInterpolatedEyePos(partialTick);
        if (loop.falling()) {
            double floor = Mth.lerp(partialTick, walker.yo, walker.getY());
            return new Vec3(pos.x, Mth.lerp(loop.collapse(partialTick), pos.y, floor + 0.22D), pos.z);
        }
        if (director != null && loop.pressure() == 0F) {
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
        if (walker == null) return 0F;
        float view = walker.getInterpolatedPitch(partialTick) + (loop.permanent ? getWakeBreathPitchOffset(partialTick) : 0F);
        return Mth.clamp(loop.pitch(partialTick, view), -89F, 89F);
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
        float sway = deg * Mth.clamp((t - 60) / 100, 0, 1);
        return (float) Math.toRadians(Mth.lerp(loop.collapse(partialTick), sway, 78F));
    }

    public static void applyHandSway(PoseStack pose, float partial) {
        if (isImmersed() && walker != null && Minecraft.getInstance().options.bobView().get()) {
            walker.applyHandSway(pose, partial);
        }
    }

    public static void playDreamSound(SoundEvent sound, Vec3 pos, float volume, float pitch) {
        playDreamSound(sound, SoundSource.AMBIENT, pos, volume, pitch);
    }

    static void playDreamSound(SoundEvent sound, SoundSource source, Vec3 pos, float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || sound == null) {
            return;
        }
        playingDreamSound = true;
        try {
            var instance = new SimpleSoundInstance(sound, source, volume, pitch,
                    mc.level.random, pos.x, pos.y, pos.z);
            var manager = mc.getSoundManager();
            dreamSounds.removeIf(previous -> !manager.isActive(previous));
            dreamSounds.add(instance);
            manager.play(instance);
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

        if (packet.stage() == TrueDreamPolicy.STAGE_RELEASE) {
            CLIENT_LYING_YAW.remove(packet.playerUuid());
            clearLocalDream(false);
            loop.release();
            return;
        }
        if (packet.stage() == TrueDreamPolicy.STAGE_LOOP) {
            CLIENT_LYING_YAW.remove(packet.playerUuid());
            io.wifi.starrailexpress.client.DeathCinematicClient.cancel();
            enterLocalImmersed(mc, packet);
            return;
        }
        if (packet.stage() >= TrueDreamPolicy.STAGE_HUNT) {
            if (isImmersed() && director != null && mc.level != null) loop.packet(mc, packet, director, walker);
            return;
        }
        if (loop.permanent) return;
        if (packet.stage() == TrueDreamPolicy.STAGE_DROWSY) {
            clearLocalDream(false);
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
        DreamWorldDirector previous = loop.permanent ? director : null;
        clearLocalDream(false);
        localStage = TrueDreamPolicy.STAGE_IMMERSED;
        loop.permanent = packet.stage() == TrueDreamPolicy.STAGE_LOOP;
        if (loop.permanent && previous != null) loop.startReopening();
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
        walker = new DreamWalker(mc.level, startPos, mc.player.getYRot(), loop.permanent ? 4F : mc.player.getXRot(),
                packet.seamlessStart());
        director = new DreamWorldDirector(mc, packet.seed());
        if (loop.permanent) {
            director.rememberPursuer(mc, packet.pursuer() != null ? packet.pursuer() : packet.playerUuid(), previous);
            wakeAnimTicks = WAKE_ANIM_TICKS;
            TrueDreamAudioClient.playWakeGasp();
        } else if (!packet.seamlessStart()) {
            playDreamSound(SoundEvents.AMETHYST_BLOCK_CHIME, startPos, 0.35F, 0.55F);
        }
    }

    private static void clearLocalDream(boolean triggerWakeGasp) {
        loop.reset();
        glimpse.reset();
        afterimage.onExit(triggerWakeGasp, Minecraft.getInstance().player);
        localStage = TrueDreamPolicy.STAGE_AWAKE;
        currentSeed = 0L;
        drowsyTicks = 0;
        shattering = false;
        shatterElapsedTicks = 0;
        if (director != null) {
            director.close();
        }
        wakingApparition = null;
        wakeAnimTicks = 0;
        walker = null;
        director = null;
        inputForward = false;
        inputBackward = false;
        inputLeft = false;
        inputRight = false;
        inputJump = false;
        inputSneak = false;
        if (!dreamSounds.isEmpty()) {
            var manager = Minecraft.getInstance().getSoundManager();
            dreamSounds.forEach(manager::stop);
            dreamSounds.clear();
        }
        DreamerVoiceClientManager.stopPlayback();
        org.agmas.noellesroles.client.MuffledHearingClientHandle.clearDreamFilter();
        TrueDreamAudioClient.stopTinnitus();

        if (triggerWakeGasp && Minecraft.getInstance().level != null) {
            wakeAnimTicks = WAKE_ANIM_TICKS;
            wakingHallucinationCooldown = 500 + Minecraft.getInstance().level.random.nextInt(381);
            TrueDreamAudioClient.playWakeGasp();
        }
    }

    private static void tick(Minecraft mc) {
        loop.tickTransition();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            forceReset();
            return;
        }
        if (wakeAnimTicks > 0) {
            wakeAnimTicks--;
        }

        if (walker != null && walker.level() != mc.level) {
            forceReset();
            return;
        }
        if (!loop.permanent && (isDrowsy() || isImmersed()) && (!player.isAlive() || player.isSpectator()
                || !player.hasEffect(ModEffects.TRUE_DREAM))) {
            boolean wasImmersed = isImmersed();
            CLIENT_LYING_YAW.remove(player.getUUID());
            clearLocalDream(wasImmersed);
        }

        boolean isDreamer = loop.permanent || RoleUtils.isPlayerTheModifier(player, NRModifiers.DREAMER);
        boolean running = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(mc.level).getGameStatus()
                == io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus.ACTIVE;
        boolean eligible = running && isDreamer && player.isAlive() && !player.isSpectator();
        boolean switching = !player.isAlive() || player.isSpectator();
        if (eligible || loop.permanent) memoryGrace = 40;
        else if (memoryGrace > 0) memoryGrace--;
        boolean retain = running && (eligible || loop.permanent || (switching && memoryGrace > 0));
        if (memoryOwner != null && (!retain || !memoryOwner.equals(player.getUUID()))) {
            if (director != null) director.stopPlayback();
            if (memories != null) memories.clear();
            memories = null;
            memoryOwner = null;
        }
        if (eligible && localStage == TrueDreamPolicy.STAGE_AWAKE && wakeAnimTicks == 0 && !loop.deafened()
                && !mc.isPaused() && mc.screen == null && !SleepingBagManager.isSleeping(player.getUUID())) {
            if (memories == null) {
                memoryOwner = player.getUUID();
                memories = new DreamMemories();
            }
            memories.record(mc.level, player);
        }
        DreamerVoiceClientManager.updateClientTick(mc, isDreamer, isAudioIsolated());

        memoryTint = Mth.lerp(0.16F, memoryTint, director != null && director.playingMemory() ? 1F : 0F);
        float wake = (float) wakeAnimTicks / WAKE_ANIM_TICKS;
        float targetShader = 0.56F * wake * wake;
        if (isDrowsy()) {
            targetShader = 0.25F;
        } else if (isImmersed() && director != null && walker != null) {
            float tremor = director.getTremorProgress();
            float abyss = director.getAbyssProgress(walker);
            float shatter = isShattering() ? shatterProgress() : 0.0F;
            float drift = Mth.clamp((walker.tickCount - 60) / 160F, 0F, 1F);
            float base = drift * (0.26F + 0.035F * Mth.sin(walker.tickCount * 0.046F));
            targetShader = Math.max(Math.max(base, memoryTint * 0.76F),
                    Math.max(tremor * 0.6F, Math.max(abyss * 0.85F, shatter * 0.95F)));
        }
        targetShader = Math.max(targetShader, loop.pressure() * 0.9F);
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
            glimpse.tick(mc, walker, loop.busy() || shattering || director.blocksGlimpse() || walker.isAbyssPlunging());
            if (loop.tick(mc, walker, director, (inputForward ? 1 : 0) - (inputBackward ? 1 : 0),
                    (inputLeft ? 1 : 0) - (inputRight ? 1 : 0))) return;
            boolean sprint = mc.options.keySprint.isDown();
            if (!director.playingMemory()) {
                walker.tickMove(inputForward, inputBackward, inputLeft, inputRight, inputJump, inputSneak, sprint);
            }
            director.tick(mc, walker, shattering);
            afterimage.observe(director, walker);
            return;
        }

        if (loop.deafened()) return;
        if (wakeAnimTicks == 0) afterimage.tick(mc, player);
        if (afterimage.visible() != null) return;
        tickWakingDreamerHallucinations(mc, player, isDreamer);
    }

    private static void tickWakingDreamerHallucinations(Minecraft mc, LocalPlayer player, boolean isDreamer) {
        if (wakeAnimTicks > 0 || (wakingApparition != null && wakingApparition.level() != mc.level)) {
            wakingApparition = null;
            return;
        }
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
        boolean hasWakingPhantom = localStage == TrueDreamPolicy.STAGE_AWAKE && wakeAnimTicks == 0
                && (wakingApparition != null || afterimage.visible() != null);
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
        } else if (afterimage.visible() != null) {
            renderDreamActor(mc, context, poseStack, afterimage.visible(), camera, partialTick);
        } else if (wakingApparition != null) {
            renderDreamActor(mc, context, poseStack, wakingApparition, camera, partialTick);
        }
    }

    private static void renderDreamActor(Minecraft mc, WorldRenderContext context, PoseStack poseStack,
                                         DreamActor actor, Vec3 camera, float partialTick) {
        if (actor.level() != mc.level || actor.isPendingRemoval()) {
            return;
        }
        boolean phantom = actor.isPhantomApparition();
        float opacity = actor.opacity(partialTick);
        if (opacity < 0.025F) {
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
            double shift = Math.sin((actor.getAgeTicks() + partialTick) * 0.16D) * 0.02D;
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
        if (bubble != null && opacity > 0.75F) {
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
                    Font.DisplayMode.NORMAL, 0x99160E24, LightTexture.FULL_BRIGHT);
        } finally {
            poseStack.popPose();
        }
    }

    static void eyelids(FakeGuiGraphics graphics, int w, int h, float amount) {
        int height = Math.round(h * 0.53F * amount);
        int feather = Math.max(2, Math.round(h * 0.11F));
        int color = (Math.min(255, (int) (amount * 1600)) << 24) | 0x05030A;
        graphics.fill(0, 0, w, height, color);
        graphics.fillGradient(0, height, w, height + feather, color, 0x0005030A);
        graphics.fillGradient(0, h - height - feather, w, h - height, 0x0005030A, color);
        graphics.fill(0, h - height, w, h, color);
    }

    private static void renderHud(FakeGuiGraphics graphics, float partialTick) {
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        if (!isImmersed()) loop.overlay(graphics, partialTick);

        if (wakeAnimTicks > 0) {
            float progress = Mth.clamp((WAKE_ANIM_TICKS - wakeAnimTicks + partialTick) / WAKE_ANIM_TICKS, 0.0F, 1.0F);
            float darkness = TrueDreamPolicy.wakeGaspEyelidDarkness(progress);
            if (darkness > 0.005F) {
                eyelids(graphics, w, h, darkness);
                float light = Mth.sin(progress * 3.141593F / 0.65F);
                graphics.fill(0, 0, w, h, ((int) (light * light * 32) << 24) | 0xFCE4CB);
            }
        }

        if (isDrowsy()) {
            float progress = drowsyTotalTicks <= 0 ? 0.0F : (float) drowsyTicks / drowsyTotalTicks;
            float blink = TrueDreamPolicy.drowsyBlinkAlpha(progress);
            if (blink > 0.01F) {
                eyelids(graphics, w, h, blink);
            }
            return;
        }

        if (!isImmersed() || walker == null || director == null) {
            return;
        }

        loop.overlay(graphics, partialTick);
        if (loop.falling()) return;
        float murderAlpha = director.getMurderFlashAlpha();
        if (murderAlpha > 0.01F) {
            int ma = Mth.clamp((int) (murderAlpha * 255.0F), 0, 255);
            graphics.fill(0, 0, w, h, (ma << 24) | 0x6E0A16);
        }

        float shiftFlash = director.getShiftFlashAlpha();
        if (shiftFlash > 0.01F) {
            int sa = Mth.clamp((int) (shiftFlash * 255.0F), 0, 255);
            graphics.fillGradient(0, 0, w, h, (sa << 24) | 0xEADFFF, ((sa / 2) << 24) | 0x9DB1CB);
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
