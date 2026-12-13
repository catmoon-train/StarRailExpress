package org.agmas.noellesroles.voice.client;

import de.maxhenkel.voicechat.api.VoicechatClientApi;
import de.maxhenkel.voicechat.api.audiochannel.ClientLocationalAudioChannel;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientVoicechatConnectionEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.dream.TrueDreamAudioClient;
import org.agmas.noellesroles.content.effects.DreamHallucinationAudio;
import org.agmas.noellesroles.game.halloween.village.VillageGhostAudio;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * 「梦者」客户端 SVC 语音切片记录器与 3D 空间幻听回放管理器。
 */
@Environment(EnvType.CLIENT)
public final class DreamerVoiceClientManager {
    private static final long IDLE_FLUSH_NANOS = 350_000_000L;
    private static final int FADE_OUT_FRAMES = 9; // ~180 ms

    private static final DreamHallucinationAudio.ClipRingBuffer CLIP_BUFFER = new DreamHallucinationAudio.ClipRingBuffer();
    private static final AtomicLong CHANNEL_NONCE = new AtomicLong(1L);
    private static final Object PLAYBACK_LOCK = new Object();

    private static final ScheduledExecutorService SCHEDULER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "SRE-DreamerVoicePlayback");
        t.setDaemon(true);
        return t;
    });

    private static volatile boolean recordingEnabled;
    private static volatile @Nullable UUID localPlayerUuid;
    private static volatile @Nullable VoicechatClientApi clientApi;
    private static volatile boolean svcConnected;

    private static @Nullable ActivePlayback activePlayback;

    private static final class ActivePlayback {
        final short[] pcm;
        final @Nullable ClientLocationalAudioChannel channel;
        final boolean usesOpenAl;
        volatile Vec3 worldPos;
        @Nullable Supplier<Vec3> livePosSupplier;
        @Nullable ScheduledFuture<?> future;
        int cursor;
        volatile int fadeFramesRemaining = -1;
        volatile boolean stopped;

        ActivePlayback(short[] pcm, @Nullable ClientLocationalAudioChannel channel,
                       boolean usesOpenAl, Vec3 initialPos, @Nullable Supplier<Vec3> livePosSupplier) {
            this.pcm = pcm;
            this.channel = channel;
            this.usesOpenAl = usesOpenAl;
            this.worldPos = initialPos;
            this.livePosSupplier = livePosSupplier;
        }
    }

    private DreamerVoiceClientManager() {
    }

    public static void registerVoicechat(EventRegistration registration) {
        registration.registerEvent(ClientVoicechatConnectionEvent.class, event -> {
            clientApi = event.getVoicechat();
            svcConnected = event.isConnected();
            if (!svcConnected) {
                stopPlayback();
            }
        });
        registration.registerEvent(ClientReceiveSoundEvent.EntitySound.class, DreamerVoiceClientManager::onReceiveSound);
        registration.registerEvent(ClientReceiveSoundEvent.LocationalSound.class, DreamerVoiceClientManager::onReceiveSound);
        registration.registerEvent(ClientReceiveSoundEvent.StaticSound.class, DreamerVoiceClientManager::onReceiveSound);
        registration.registerEvent(ClientSoundEvent.class, DreamerVoiceClientManager::onLocalMicSound);
    }

    private static void onReceiveSound(ClientReceiveSoundEvent event) {
        if (!recordingEnabled || event.isCancelled()) {
            return;
        }
        UUID speaker = event.getId();
        if (speaker == null
                || DreamHallucinationAudio.isHallucinationChannel(speaker)
                || VillageGhostAudio.isGhostChannel(speaker)) {
            return;
        }
        short[] pcm = event.getRawAudio();
        if (pcm == null || pcm.length == 0) {
            return;
        }
        CLIP_BUFFER.appendFrame(speaker, false, pcm, System.nanoTime());
    }

    private static void onLocalMicSound(ClientSoundEvent event) {
        if (!recordingEnabled || event.isCancelled()) {
            return;
        }
        UUID self = localPlayerUuid;
        if (self == null) {
            return;
        }
        short[] pcm = event.getRawAudio();
        if (pcm == null || pcm.length == 0) {
            return;
        }
        CLIP_BUFFER.appendFrame(self, true, pcm, System.nanoTime());
    }

    /**
     * 每客户端 tick 同步「梦者」录制开关、清理无词条缓存并跟踪活跃幻听声源坐标。
     */
    public static void updateClientTick(Minecraft mc, boolean hasDreamerModifier, boolean immersed) {
        if (mc.player == null || mc.level == null) {
            recordingEnabled = false;
            localPlayerUuid = null;
            CLIP_BUFFER.clear();
            stopPlayback();
            return;
        }
        localPlayerUuid = mc.player.getUUID();
        if (!hasDreamerModifier) {
            recordingEnabled = false;
            CLIP_BUFFER.clear();
            return;
        }

        // 仅在梦者存活且非旁观的清醒期间记录听到的语音，避免在梦中录到虚假幻觉。
        boolean canRecord = !immersed && mc.player.isAlive() && !mc.player.isSpectator();
        recordingEnabled = canRecord;
        if (canRecord) {
            CLIP_BUFFER.flushIdleSpeakers(System.nanoTime(), IDLE_FLUSH_NANOS);
        }

        ActivePlayback current;
        synchronized (PLAYBACK_LOCK) {
            current = activePlayback;
        }
        if (current != null && !current.stopped) {
            Vec3 updated = current.worldPos;
            if (current.livePosSupplier != null) {
                Vec3 next = current.livePosSupplier.get();
                if (next != null) {
                    updated = next;
                    current.worldPos = next;
                }
            }
            if (current.usesOpenAl) {
                float gainScale = current.fadeFramesRemaining >= 0
                        ? Math.max(0.0F, (float) current.fadeFramesRemaining / FADE_OUT_FRAMES)
                        : 1.0F;
                if (current.fadeFramesRemaining > 0) {
                    current.fadeFramesRemaining--;
                } else if (current.fadeFramesRemaining == 0) {
                    stopPlayback();
                    return;
                }
                TrueDreamAudioClient.updateSpatialHallucination(updated, gainScale);
            }
        }
    }

    public static boolean hasSavedClips() {
        return !CLIP_BUFFER.isEmpty();
    }

    public static @Nullable DreamHallucinationAudio.SavedVoiceClip pickClip(boolean preferSelf, int randomBits) {
        return CLIP_BUFFER.pickClip(preferSelf, randomBits);
    }

    public static boolean playHallucination(
            @Nullable DreamHallucinationAudio.SavedVoiceClip clip,
            DreamHallucinationAudio.Style style,
            Vec3 initialPos,
            @Nullable Supplier<Vec3> livePosSupplier,
            float maxDistance,
            long seed
    ) {
        if (clip == null || clip.pcm() == null || clip.pcm().length == 0 || initialPos == null) {
            return false;
        }
        short[] processed = DreamHallucinationAudio.processHallucinationPcm(clip.pcm(), style, seed);
        if (processed.length == 0) {
            return false;
        }

        stopPlayback();

        VoicechatClientApi api = clientApi;
        if (api != null && svcConnected && !api.isDisabled()) {
            try {
                UUID channelId = DreamHallucinationAudio.createHallucinationChannelId(CHANNEL_NONCE.getAndIncrement());
                ClientLocationalAudioChannel channel = api.createLocationalAudioChannel(
                        channelId,
                        api.createPosition(initialPos.x, initialPos.y, initialPos.z)
                );
                if (channel != null) {
                    channel.setDistance(Math.max(4.0F, maxDistance));
                    ActivePlayback playback = new ActivePlayback(processed, channel, false, initialPos, livePosSupplier);
                    synchronized (PLAYBACK_LOCK) {
                        activePlayback = playback;
                        playback.future = SCHEDULER.scheduleAtFixedRate(
                                () -> pushSvcFrame(playback, api),
                                0L, 20L, TimeUnit.MILLISECONDS
                        );
                    }
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }

        float fallbackGain = style == DreamHallucinationAudio.Style.EERIE_WHISPER ? 0.72F : 0.90F;
        TrueDreamAudioClient.playSpatialHallucinationPcm(processed, initialPos, fallbackGain, maxDistance);
        ActivePlayback fallback = new ActivePlayback(processed, null, true, initialPos, livePosSupplier);
        synchronized (PLAYBACK_LOCK) {
            activePlayback = fallback;
        }
        return true;
    }

    private static void pushSvcFrame(ActivePlayback playback, VoicechatClientApi api) {
        if (playback.stopped || playback.channel == null) {
            cancelPlayback(playback);
            return;
        }
        if (playback.cursor >= playback.pcm.length) {
            cancelPlayback(playback);
            return;
        }

        Vec3 pos = playback.worldPos;
        try {
            playback.channel.setLocation(api.createPosition(pos.x, pos.y, pos.z));
        } catch (Throwable ignored) {
        }

        int frameLen = Math.min(DreamHallucinationAudio.FRAME_SAMPLES, playback.pcm.length - playback.cursor);
        short[] frame = new short[DreamHallucinationAudio.FRAME_SAMPLES];
        System.arraycopy(playback.pcm, playback.cursor, frame, 0, frameLen);
        playback.cursor += frameLen;

        int fadeRem = playback.fadeFramesRemaining;
        if (fadeRem >= 0) {
            double startScale = Math.max(0.0D, (double) fadeRem / FADE_OUT_FRAMES);
            double endScale = Math.max(0.0D, (double) Math.max(0, fadeRem - 1) / FADE_OUT_FRAMES);
            for (int i = 0; i < frame.length; i++) {
                double t = (double) i / frame.length;
                double s = startScale + (endScale - startScale) * t;
                frame[i] = (short) Math.round(frame[i] * s);
            }
            playback.fadeFramesRemaining = Math.max(0, fadeRem - 1);
            if (fadeRem == 0) {
                cancelPlayback(playback);
                return;
            }
        }

        try {
            synchronized (PLAYBACK_LOCK) {
                if (activePlayback != playback || playback.stopped) return;
                playback.channel.play(frame);
            }
        } catch (Throwable ignored) {
            cancelPlayback(playback);
        }
    }

    public static void fadeOutActivePlayback() {
        synchronized (PLAYBACK_LOCK) {
            if (activePlayback != null && !activePlayback.stopped && activePlayback.fadeFramesRemaining < 0) {
                activePlayback.fadeFramesRemaining = FADE_OUT_FRAMES;
            }
        }
    }

    public static void stopPlayback() {
        ActivePlayback prev;
        synchronized (PLAYBACK_LOCK) {
            prev = activePlayback;
            activePlayback = null;
        }
        if (prev != null) {
            prev.stopped = true;
            if (prev.future != null) {
                prev.future.cancel(false);
            }
        }
        TrueDreamAudioClient.stopSpatialHallucination();
    }

    public static void clearAll() {
        recordingEnabled = false;
        localPlayerUuid = null;
        CLIP_BUFFER.clear();
        stopPlayback();
    }

    private static void cancelPlayback(ActivePlayback playback) {
        playback.stopped = true;
        if (playback.future != null) {
            playback.future.cancel(false);
        }
        synchronized (PLAYBACK_LOCK) {
            if (activePlayback == playback) {
                activePlayback = null;
            }
        }
    }
}
