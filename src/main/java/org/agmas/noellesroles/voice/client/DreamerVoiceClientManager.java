package org.agmas.noellesroles.voice.client;

import de.maxhenkel.voicechat.VoicechatClient;
import de.maxhenkel.voicechat.api.VoicechatClientApi;
import de.maxhenkel.voicechat.api.events.ClientEvent;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientVoicechatConnectionEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.voice.client.ClientManager;
import net.exmo.sre.meeting.client.MeetingClientHandler;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.dream.TrueDreamAudioClient;
import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.agmas.noellesroles.content.effects.DreamHallucinationAudio;
import org.agmas.noellesroles.content.effects.DreamHallucinationAudio.SavedVoiceClip;
import org.agmas.noellesroles.game.halloween.village.VillageGhostAudio;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** SVC 线程仅在画面窗口内复制获准的 PCM。记忆和旧幻听均只在游戏线程本地播放。 */
@Environment(EnvType.CLIENT)
public final class DreamerVoiceClientManager {
    public static final int MEMORY_TICKS = 80;
    private static final int TICK_SAMPLES = DreamHallucinationAudio.SAMPLE_RATE / 20;
    private static final int FRAME = DreamHallucinationAudio.FRAME_SAMPLES;
    private static final int MAX_MEMORIES = 4;
    private static final long EXPIRE_NS = 90_000_000_000L;
    private static final int FADE_TICKS = 4;
    private static final LinkedHashMap<UUID, Memory> memories = new LinkedHashMap<>();
    private static Memory capture;
    private static volatile boolean immersed;
    private static VoicechatClientApi api;
    private static UUID owner;
    private static UUID playing;
    private static SavedVoiceClip hallucination;
    private static Supplier<Vec3> follow;
    private static int fade = -1;
    private static int remaining;

    private static final class Memory {
        final UUID id;
        final UUID self;
        final long started = System.nanoTime();
        final Map<UUID, Track> tracks = new HashMap<>();
        Map<UUID, Double> distances = Map.of();
        int tick = -1;
        int playerTick;
        long frameTime;

        Memory(UUID id, UUID self) {
            this.id = id;
            this.self = self;
        }
    }

    private static final class Track {
        final SavedVoiceClip clip;
        int cursor;

        Track(UUID speaker, boolean self) {
            clip = new SavedVoiceClip(speaker, self, new short[MEMORY_TICKS * TICK_SAMPLES]);
        }

        void append(short[] pcm, int offset) {
            // 保留停顿和重叠发言，连续包消除小幅到达抖动，不把沉默裁掉后拼接。
            if (cursor == 0 || offset - cursor > FRAME) cursor = offset;
            if (cursor - offset > FRAME * 2 || cursor >= clip.pcm().length) return;
            int count = Math.min(pcm.length, clip.pcm().length - cursor);
            System.arraycopy(pcm, 0, clip.pcm(), cursor, count);
            cursor += count;
        }
    }

    private DreamerVoiceClientManager() {}

    public static void registerVoicechat(EventRegistration registration) {
        registration.registerEvent(ClientVoicechatConnectionEvent.class, event -> {
            synchronized (DreamerVoiceClientManager.class) {
                api = event.isConnected() ? event.getVoicechat() : null;
                if (capture != null) capture.tracks.clear();
                memories.values().forEach(m -> m.tracks.clear());
            }
            if (!event.isConnected()) Minecraft.getInstance().execute(DreamerVoiceClientManager::stopPlayback);
        });
        // SVC 2.6 接收事件不可取消；在其他效果之后覆写最终 PCM。不能只拦实体声。
        registration.registerEvent(ClientReceiveSoundEvent.EntitySound.class, DreamerVoiceClientManager::onReceiveSound, Integer.MIN_VALUE);
        registration.registerEvent(ClientReceiveSoundEvent.LocationalSound.class, DreamerVoiceClientManager::onReceiveSound, Integer.MIN_VALUE);
        registration.registerEvent(ClientReceiveSoundEvent.StaticSound.class, DreamerVoiceClientManager::onReceiveSound, Integer.MIN_VALUE);
        registration.registerEvent(ClientSoundEvent.class, DreamerVoiceClientManager::onLocalMicSound, Integer.MIN_VALUE);
    }

    private static void onReceiveSound(ClientReceiveSoundEvent event) {
        if (immersed || TrueDreamClient.isAudioIsolated()) {
            short[] pcm = event.getRawAudio();
            if (pcm != null) Arrays.fill(pcm, (short) 0);
            return;
        }
        if (event.isCancelled() || !(event instanceof ClientReceiveSoundEvent.EntitySound entity)) return;
        UUID speaker = entity.getEntityId();
        if (speaker == null || !speaker.equals(entity.getId()) || DreamHallucinationAudio.isHallucinationChannel(speaker)
                || VillageGhostAudio.isGhostChannel(speaker)) return;
        append(speaker, entity.getDistance(), event);
    }

    private static void onLocalMicSound(ClientSoundEvent event) {
        if (!event.isCancelled()) append(null, 0, event);
    }

    private static synchronized void append(@Nullable UUID speaker, float range, ClientEvent event) {
        Memory m = capture;
        if (m == null || api == null || immersed || TrueDreamClient.isAudioIsolated() || TrueDreamClient.isDrowsy()) return;
        long elapsed = System.nanoTime() - m.frameTime;
        if (elapsed < 0 || elapsed >= 100_000_000L) return;
        boolean self = speaker == null;
        if (self) speaker = m.self;
        else if (speaker.equals(m.self) || !Float.isFinite(range) || range <= 0
                || m.distances.getOrDefault(speaker, Double.MAX_VALUE) >= range * range) return;
        if (gain(speaker, self) <= 0) return;
        try {
            // 2.6.18 的 isTalking(UUID) 丢弃了 TalkCache 的返回值；直接读同一份 SVC 状态。
            if (self ? !api.isTalking() : !ClientManager.getClient().getTalkCache().isTalking(speaker)) return;
        } catch (RuntimeException | LinkageError unavailable) {
            return;
        }
        short[] pcm = event instanceof ClientSoundEvent mic ? mic.getRawAudio() : ((ClientReceiveSoundEvent) event).getRawAudio();
        if (pcm == null || pcm.length != FRAME) return;
        Track track = m.tracks.get(speaker);
        if (track == null) {
            // 最多八名旁人；人员进出也不能挤掉本人的轨道。
            if (!self && m.tracks.size() >= (m.tracks.containsKey(m.self) ? 9 : 8)) return;
            track = new Track(speaker, self);
            m.tracks.put(speaker, track);
        }
        int withinTick = (int) (Math.min(elapsed, 49_999_999L) * TICK_SAMPLES / 50_000_000L);
        track.append(pcm, m.tick * TICK_SAMPLES + withinTick);
    }

    /** 接收回调发生在 SVC 音量处理前，因此采集和回放都须检查个人音量。状态未知则静默。 */
    private static float gain(UUID speaker, boolean self) {
        try {
            if (api == null || api.isDisabled() || api.isDisconnected()) return 0;
            double gain = VoicechatClient.CLIENT_CONFIG.voiceChatVolume.get();
            if (self) {
                if (api.isMuted()) return 0;
            } else {
                if (api.isDisabled(speaker) || api.isDisconnected(speaker) || !VoicechatClient.USERNAME_CACHE.has(speaker)) return 0;
                gain *= VoicechatClient.PLAYER_VOLUME_CONFIG.getVolume(speaker);
            }
            return gain > 0 ? (float) Math.min(1, gain) : 0;
        } catch (RuntimeException | LinkageError unavailable) {
            return 0;
        }
    }

    /** 仅由清醒的 DreamMemories.record 驱动。没有 SVC 时仍可生成无声片段。 */
    public static synchronized boolean captureFrame(UUID id, UUID self, int playerTick, int tick, Map<UUID, Double> distances) {
        long now = System.nanoTime();
        Minecraft mc = Minecraft.getInstance();
        if (immersed || !self.equals(owner) || mc.isPaused() || mc.screen != null
                || MeetingClientHandler.participants.contains(self)) return false;
        if (tick == 0) capture = new Memory(id, self);
        Memory m = capture;
        if (m == null || !m.id.equals(id) || tick != m.tick + 1 || tick > MEMORY_TICKS
                || (tick != 0 && now - m.frameTime > 250_000_000L)) return false;
        m.frameTime = now;
        m.tick = tick;
        m.playerTick = playerTick;
        m.distances = Map.copyOf(distances);
        if (tick == MEMORY_TICKS) {
            capture = null;
            memories.put(id, m);
            if (memories.size() > MAX_MEMORIES) memories.pollFirstEntry();
        }
        return true;
    }

    public static synchronized void discardCapture(UUID id) {
        if (capture != null && capture.id.equals(id)) capture = null;
    }

    public static synchronized boolean hasMemory(UUID id) {
        return memories.containsKey(id);
    }

    public static synchronized boolean hasMemoryAudio(UUID id) {
        Memory m = memories.get(id);
        return m != null && !m.tracks.isEmpty();
    }

    public static synchronized void updateClientTick(Minecraft mc, boolean hasDreamerModifier, boolean inDream) {
        boolean wake = immersed && !inDream;
        boolean entering = !immersed && inDream;
        if (mc.player == null || mc.level == null || !hasDreamerModifier
                || (!inDream && (!mc.player.isAlive() || mc.player.isSpectator()))) {
            if (owner != null) clearAll();
            immersed = inDream;
            return;
        }
        UUID self = mc.player.getUUID();
        if (wake || !self.equals(owner)) clearAll();
        else if (entering) stopPlayback();
        immersed = inDream;
        owner = self;
        if (capture != null && (inDream || mc.isPaused() || mc.screen != null || TrueDreamClient.isDrowsy()
                || capture.playerTick != mc.player.tickCount)) capture = null;
        long now = System.nanoTime();
        for (Memory m : memories.values()) {
            if (!inDream && now - m.started > EXPIRE_NS) m.tracks.clear();
        }
        if (playing != null && !hasMemoryAudio(playing)) TrueDreamAudioClient.stopMemoryVoices();
        if (hallucination != null) {
            float volume = gain(hallucination.speakerUuid(), hallucination.selfVoice());
            if (volume <= 0 || --remaining <= 0 || fade == 0 || !saved(hallucination)) {
                stopPlayback();
                return;
            }
            if (fade > 0) volume *= (float) fade-- / FADE_TICKS;
            TrueDreamAudioClient.updateSpatialHallucination(follow == null ? null : follow.get(), volume);
        }
    }

    public static synchronized void startMemory(UUID id, Map<UUID, Vec3> positions) {
        stopPlayback();
        if (!immersed || !hasMemory(id)) return;
        playing = id;
        advanceMemory(id, 0, positions);
    }

    public static synchronized void advanceMemory(UUID id, int tick, Map<UUID, Vec3> positions) {
        if (!id.equals(playing) || !immersed) return;
        Memory m = memories.get(id);
        if (m == null || tick >= MEMORY_TICKS) {
            stopPlayback();
            return;
        }
        for (Track track : m.tracks.values()) {
            SavedVoiceClip clip = track.clip;
            UUID speaker = clip.speakerUuid();
            Vec3 pos = clip.selfVoice() ? Vec3.ZERO : positions.get(speaker);
            float volume = gain(speaker, clip.selfVoice());
            TrueDreamAudioClient.syncMemoryVoice(speaker, clip.pcm(), clip.selfVoice(), pos,
                    volume * 0.8F, tick * TICK_SAMPLES);
        }
    }

    // 旧幻听接口只引用已完成窗口中的轨道，不再维护另一份连续录音缓存。
    public static synchronized boolean hasSavedClips() {
        return pickClip(false, 0) != null;
    }

    public static synchronized @Nullable SavedVoiceClip pickClip(boolean preferSelf, int randomBits) {
        List<SavedVoiceClip> candidates = new ArrayList<>();
        for (Memory memory : memories.values()) {
            for (Track track : memory.tracks.values()) {
                SavedVoiceClip clip = track.clip;
                if (gain(clip.speakerUuid(), clip.selfVoice()) > 0) candidates.add(clip);
            }
        }
        if (candidates.isEmpty()) return null;
        if (candidates.stream().anyMatch(c -> c.selfVoice() == preferSelf)) candidates.removeIf(c -> c.selfVoice() != preferSelf);
        return candidates.get(Math.floorMod(randomBits, candidates.size()));
    }

    private static boolean saved(SavedVoiceClip clip) {
        for (Memory memory : memories.values()) {
            Track track = memory.tracks.get(clip.speakerUuid());
            if (track != null && track.clip == clip) return true;
        }
        return false;
    }

    public static synchronized boolean playHallucination(@Nullable SavedVoiceClip clip, DreamHallucinationAudio.Style style,
            Vec3 initialPos, @Nullable Supplier<Vec3> livePosSupplier, float maxDistance, long seed) {
        if (playing != null || clip == null || initialPos == null || !saved(clip)) return false;
        float volume = gain(clip.speakerUuid(), clip.selfVoice());
        if (volume <= 0) return false;
        short[] pcm = DreamHallucinationAudio.processHallucinationPcm(clip.pcm(), style, seed);
        if (pcm.length == 0) return false;
        stopPlayback();
        hallucination = clip;
        follow = livePosSupplier;
        remaining = (pcm.length + TICK_SAMPLES - 1) / TICK_SAMPLES + 1;
        float base = style == DreamHallucinationAudio.Style.EERIE_WHISPER ? 0.72F : 0.9F;
        TrueDreamAudioClient.playSpatialHallucinationPcm(pcm, initialPos, base, maxDistance);
        TrueDreamAudioClient.updateSpatialHallucination(initialPos, volume);
        return true;
    }

    public static synchronized void fadeOutActivePlayback() {
        if (hallucination != null && fade < 0) fade = FADE_TICKS;
    }

    public static synchronized void stopPlayback() {
        playing = null;
        hallucination = null;
        follow = null;
        fade = -1;
        TrueDreamAudioClient.stopMemoryVoices();
        TrueDreamAudioClient.stopSpatialHallucination();
    }

    public static synchronized void clearAll() {
        immersed = TrueDreamClient.isAudioIsolated();
        owner = null;
        capture = null;
        memories.clear();
        stopPlayback();
    }
}
