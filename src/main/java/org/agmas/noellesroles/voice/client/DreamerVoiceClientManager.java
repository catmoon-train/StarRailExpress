package org.agmas.noellesroles.voice.client;

import de.maxhenkel.voicechat.VoicechatClient;
import de.maxhenkel.voicechat.api.VoicechatClientApi;
import de.maxhenkel.voicechat.api.events.ClientEvent;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientVoicechatConnectionEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.voice.client.ClientManager;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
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
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** SVC 线程仅在画面窗口内复制获准的 PCM。记忆和旧幻听均只在游戏线程本地播放。 */
@Environment(EnvType.CLIENT)
public final class DreamerVoiceClientManager {
    public static final int MEMORY_TICKS = 8 * 20;
    private static final int TICK_SAMPLES = DreamHallucinationAudio.SAMPLE_RATE / 20;
    private static final int FRAME = DreamHallucinationAudio.FRAME_SAMPLES;
    // 限制所有片段的总时长，避免延长单段后语音缓冲翻倍。
    private static final int MAX_MEMORIES = 48 * 20 / MEMORY_TICKS;
    private static final int DEATH_GRACE_TICKS = 40;
    private static final int FADE_TICKS = 4;
    private static final LinkedHashMap<UUID, Memory> memories = new LinkedHashMap<>();
    private static Memory capture;
    private static volatile boolean immersed;
    private static VoicechatClientApi api;
    private static UUID owner;
    private static int deathTicks;
    private static UUID playing;
    private static int playFrom, playUntil;
    private static SavedVoiceClip hallucination;
    private static Supplier<Vec3> follow;
    private static int fade = -1;
    private static int remaining;

    private static final class Memory {
        final UUID id;
        final UUID self;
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
        final BitSet voiced = new BitSet(MEMORY_TICKS);
        int cursor;

        Track(UUID speaker, boolean self) {
            clip = new SavedVoiceClip(speaker, self, new short[MEMORY_TICKS * TICK_SAMPLES]);
        }

        void append(short[] pcm, int offset) {
            // 保留停顿和重叠发言，连续包消除小幅到达抖动，不把沉默裁掉后拼接。
            if (cursor == 0 || offset - cursor > FRAME) cursor = offset;
            if (cursor - offset > FRAME * 3 || cursor >= clip.pcm().length) return;
            int count = Math.min(pcm.length, clip.pcm().length - cursor);
            System.arraycopy(pcm, 0, clip.pcm(), cursor, count);
            for (int i = 0; i < count; i++) {
                if (pcm[i] != 0) {
                    voiced.set(cursor / TICK_SAMPLES, (cursor + count - 1) / TICK_SAMPLES + 1);
                    break;
                }
            }
            cursor += count;
        }
    }

    private DreamerVoiceClientManager() {}

    public static void registerVoicechat(EventRegistration registration) {
        registration.registerEvent(ClientVoicechatConnectionEvent.class, event -> {
            synchronized (DreamerVoiceClientManager.class) {
                api = event.isConnected() ? event.getVoicechat() : null;
                // SVC 单独重连不等于离开对局；未连接期间 gain 会阻止采集和播放。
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
        if (pcm == null || pcm.length == 0 || pcm.length > FRAME * 6) return;
        Track track = m.tracks.get(speaker);
        if (track == null) {
            // 最多八名旁人；人员进出也不能挤掉本人的轨道。
            if (!self && m.tracks.size() >= (m.tracks.containsKey(m.self) ? 9 : 8)) return;
            track = new Track(speaker, self);
            m.tracks.put(speaker, track);
        }
        int withinTick = (int) (elapsed * TICK_SAMPLES / 50_000_000L);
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
        if (immersed || !self.equals(owner) || mc.player == null || !mc.player.isAlive() || mc.player.isSpectator()
                || !self.equals(mc.player.getUUID()) || mc.isPaused() || mc.screen != null || TrueDreamClient.isDrowsy()
                || TrueDreamClient.isAudioIsolated() || TrueDreamClient.isPermanentDream()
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
            m.tracks.values().removeIf(track -> track.voiced.isEmpty());
            m.distances = Map.of();
            memories.put(id, m);
            if (memories.size() > MAX_MEMORIES) {
                // 保留最近的本人发言，避免后续无声窗口把它顶掉；其余按时间淘汰。
                Memory latestSelf = null;
                for (Memory saved : memories.values()) if (saved.tracks.containsKey(self)) latestSelf = saved;
                var it = memories.values().iterator();
                if (it.next() == latestSelf) it.next();
                it.remove();
            }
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

    /** 只返回可听的发言时间分布，供镜头选段；不向外暴露采样缓冲。 */
    public static synchronized int[] voiceActivity(UUID id) {
        int[] activity = new int[MEMORY_TICKS];
        Memory m = memories.get(id);
        if (m == null) return activity;
        for (Track track : m.tracks.values()) {
            boolean self = track.clip.selfVoice();
            if (gain(track.clip.speakerUuid(), self) <= 0) continue;
            for (int i = track.voiced.nextSetBit(0); i >= 0; i = track.voiced.nextSetBit(i + 1)) {
                activity[i] += self ? 3 : 1;
            }
        }
        return activity;
    }

    public static synchronized void updateClientTick(Minecraft mc, boolean hasDreamerModifier, boolean inDream) {
        boolean transition = immersed != inDream;
        immersed = inDream;
        if (mc.player == null || mc.level == null
                || SREGameWorldComponent.KEY.get(mc.level).getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            if (owner != null) clearAll();
            return;
        }
        UUID self = mc.player.getUUID();
        if (owner != null && !self.equals(owner)) clearAll();
        boolean permanent = TrueDreamClient.isPermanentDream();
        if (!permanent && (!mc.player.isAlive() || mc.player.isSpectator())) {
            // 死亡、旁观和永久梦包可能跨 tick 到达。宽限期只保留成片，绝不录制或播放。
            if (owner != null) {
                capture = null;
                if (playing != null || hallucination != null) stopPlayback();
                if (++deathTicks > DEATH_GRACE_TICKS) clearAll();
            }
            return;
        }
        deathTicks = 0;
        if (!permanent && !hasDreamerModifier) {
            if (owner != null) clearAll();
            return;
        }
        if (transition) stopPlayback();
        owner = self;
        if (capture != null && (inDream || permanent || mc.isPaused() || mc.screen != null || TrueDreamClient.isDrowsy()
                || capture.playerTick != mc.player.tickCount)) capture = null;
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

    public static synchronized void startMemory(UUID id, int from, int until, Map<UUID, Vec3> positions) {
        stopPlayback();
        if (!immersed || !hasMemory(id) || from < 0 || until > MEMORY_TICKS || from >= until) return;
        playing = id;
        playFrom = from;
        playUntil = until;
        advanceMemory(id, from, positions);
    }

    public static synchronized void advanceMemory(UUID id, int tick, Map<UUID, Vec3> positions) {
        if (!id.equals(playing) || !immersed) return;
        Memory m = memories.get(id);
        if (m == null || tick < playFrom || tick >= playUntil) {
            stopPlayback();
            return;
        }
        for (Track track : m.tracks.values()) {
            SavedVoiceClip clip = track.clip;
            UUID speaker = clip.speakerUuid();
            Vec3 pos = clip.selfVoice() ? Vec3.ZERO : positions.get(speaker);
            float volume = gain(speaker, clip.selfVoice());
            TrueDreamAudioClient.syncMemoryVoice(speaker, clip.pcm(), clip.selfVoice(), pos,
                    volume * 0.8F, playFrom * TICK_SAMPLES, playUntil * TICK_SAMPLES, (tick - playFrom) * TICK_SAMPLES);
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
        deathTicks = 0;
        capture = null;
        memories.clear();
        stopPlayback();
    }
}
