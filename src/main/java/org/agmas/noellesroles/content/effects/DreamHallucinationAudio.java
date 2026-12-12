package org.agmas.noellesroles.content.effects;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * 「梦者」SVC 语音切片录制、双风格幻听 DSP 与幻视凝视消散的纯算法核心（Common 安全）。
 */
public final class DreamHallucinationAudio {
    public static final long HALLUCINATION_CHANNEL_MSB = 0x445245414D535643L;

    public static final int SAMPLE_RATE = 48000;
    public static final int FRAME_SAMPLES = 960;
    public static final int MIN_CLIP_SAMPLES = 26400;
    public static final int MAX_CLIP_SAMPLES = 192000;
    public static final int MAX_SILENCE_GAP_FRAMES = 14;
    public static final double RMS_SPEECH_THRESHOLD = 360.0D;
    public static final int MAX_SAVED_CLIPS = 16;
    public static final int WHISPER_TAIL_SAMPLES = 26400;

    private static final int FADE_SAMPLES = 720;
    private static final double CLOSE_DISSOLVE_DIST_SQR = 5.29D;
    private static final double DIRECT_GAZE_DOT = 0.90D;
    private static final int DIRECT_GAZE_TICKS = 8;

    private DreamHallucinationAudio() {
    }

    public enum Style {
        DECEPTIVE,
        EERIE_WHISPER
    }

    public record SavedVoiceClip(UUID speakerUuid, boolean selfVoice, short[] pcm) {
    }

    public static UUID createHallucinationChannelId(long nonce) {
        return new UUID(HALLUCINATION_CHANNEL_MSB, nonce);
    }

    public static boolean isHallucinationChannel(UUID channelId) {
        return channelId != null && channelId.getMostSignificantBits() == HALLUCINATION_CHANNEL_MSB;
    }

    public static boolean shouldDissolveApparition(double distSqr, double lookDot, int directGazeTicks,
                                                 int ageTicks, int maxLifeTicks) {
        if (maxLifeTicks > 0 && ageTicks >= maxLifeTicks) {
            return true;
        }
        if (distSqr <= CLOSE_DISSOLVE_DIST_SQR) {
            return true;
        }
        return lookDot > DIRECT_GAZE_DOT && directGazeTicks >= DIRECT_GAZE_TICKS;
    }

    public static double computeRms(short[] pcm) {
        if (pcm == null || pcm.length == 0) {
            return 0.0D;
        }
        double sum = 0.0D;
        for (short s : pcm) {
            sum += (double) s * (double) s;
        }
        return Math.sqrt(sum / pcm.length);
    }

    public static final class ClipRingBuffer {
        private static final class SpeakerAccumulator {
            final UUID speakerUuid;
            final boolean selfVoice;
            final List<short[]> frames = new ArrayList<>();
            int totalSamples;
            int trailingSilentFrames;
            long lastVoiceNanos;

            SpeakerAccumulator(UUID speakerUuid, boolean selfVoice) {
                this.speakerUuid = speakerUuid;
                this.selfVoice = selfVoice;
            }
        }

        private final Deque<SavedVoiceClip> saved = new ArrayDeque<>(MAX_SAVED_CLIPS);
        private final Map<UUID, SpeakerAccumulator> active = new HashMap<>();

        public synchronized void appendFrame(UUID speakerUuid, boolean selfVoice, short[] frame, long nowNanos) {
            if (speakerUuid == null || frame == null || frame.length == 0) {
                return;
            }
            if (isHallucinationChannel(speakerUuid)) {
                return;
            }

            boolean hasSpeech = computeRms(frame) >= RMS_SPEECH_THRESHOLD;
            SpeakerAccumulator acc = this.active.get(speakerUuid);

            if (hasSpeech) {
                if (acc == null || acc.selfVoice != selfVoice) {
                    acc = new SpeakerAccumulator(speakerUuid, selfVoice);
                    this.active.put(speakerUuid, acc);
                }
                acc.frames.add(Arrays.copyOf(frame, frame.length));
                acc.totalSamples += frame.length;
                acc.trailingSilentFrames = 0;
                acc.lastVoiceNanos = nowNanos;
                if (acc.totalSamples >= MAX_CLIP_SAMPLES) {
                    commitAccumulator(speakerUuid);
                }
                return;
            }

            if (acc == null) {
                return;
            }
            acc.trailingSilentFrames++;
            if (acc.trailingSilentFrames > MAX_SILENCE_GAP_FRAMES) {
                commitAccumulator(speakerUuid);
                return;
            }
            acc.frames.add(Arrays.copyOf(frame, frame.length));
            acc.totalSamples += frame.length;
            if (acc.totalSamples >= MAX_CLIP_SAMPLES) {
                commitAccumulator(speakerUuid);
            }
        }

        public synchronized void flushIdleSpeakers(long nowNanos, long idleTimeoutNanos) {
            if (this.active.isEmpty()) {
                return;
            }
            List<UUID> toFlush = new ArrayList<>();
            for (Map.Entry<UUID, SpeakerAccumulator> entry : this.active.entrySet()) {
                SpeakerAccumulator acc = entry.getValue();
                if (nowNanos - acc.lastVoiceNanos >= idleTimeoutNanos) {
                    toFlush.add(entry.getKey());
                }
            }
            for (UUID id : toFlush) {
                commitAccumulator(id);
            }
        }

        public synchronized SavedVoiceClip pickClip(boolean preferSelf, int randomBits) {
            if (this.saved.isEmpty()) {
                return null;
            }
            List<SavedVoiceClip> preferred = new ArrayList<>();
            List<SavedVoiceClip> all = new ArrayList<>(this.saved);
            for (SavedVoiceClip clip : all) {
                if (preferSelf ? clip.selfVoice() : !clip.selfVoice()) {
                    preferred.add(clip);
                }
            }
            List<SavedVoiceClip> pool = preferred.isEmpty() ? all : preferred;
            return pool.get(Math.floorMod(randomBits, pool.size()));
        }

        public synchronized void clear() {
            this.saved.clear();
            this.active.clear();
        }

        public synchronized boolean isEmpty() {
            return this.saved.isEmpty();
        }

        public synchronized int size() {
            return this.saved.size();
        }

        private void commitAccumulator(UUID speakerUuid) {
            SpeakerAccumulator acc = this.active.remove(speakerUuid);
            if (acc == null || acc.frames.isEmpty()) {
                return;
            }
            int keepFrames = acc.frames.size() - Math.min(acc.trailingSilentFrames, acc.frames.size());
            if (keepFrames <= 0) {
                return;
            }
            int sampleCount = 0;
            for (int i = 0; i < keepFrames; i++) {
                sampleCount += acc.frames.get(i).length;
            }
            sampleCount = Math.min(sampleCount, MAX_CLIP_SAMPLES);
            if (sampleCount < MIN_CLIP_SAMPLES) {
                return;
            }

            short[] merged = new short[sampleCount];
            int cursor = 0;
            for (int i = 0; i < keepFrames && cursor < sampleCount; i++) {
                short[] chunk = acc.frames.get(i);
                int copyLen = Math.min(chunk.length, sampleCount - cursor);
                System.arraycopy(chunk, 0, merged, cursor, copyLen);
                cursor += copyLen;
            }

            int fade = Math.min(FADE_SAMPLES, merged.length / 4);
            for (int i = 0; i < fade; i++) {
                double factor = 0.5D * (1.0D - Math.cos(Math.PI * (i + 1) / (fade + 1)));
                merged[i] = clampSample(merged[i] * factor);
                int tailIdx = merged.length - 1 - i;
                merged[tailIdx] = clampSample(merged[tailIdx] * factor);
            }

            if (this.saved.size() >= MAX_SAVED_CLIPS) {
                this.saved.pollFirst();
            }
            this.saved.addLast(new SavedVoiceClip(acc.speakerUuid, acc.selfVoice, merged));
        }
    }

    public static short[] processHallucinationPcm(short[] raw, Style style, long seed) {
        if (raw == null || raw.length == 0) {
            return new short[0];
        }
        if (style == Style.EERIE_WHISPER) {
            return processEerieWhisper(raw, seed);
        }
        return processDeceptive(raw, seed);
    }

    private static short[] processDeceptive(short[] raw, long seed) {
        Random rng = new Random(seed ^ 0x5DEECE66DL);
        double rate = 0.985D + rng.nextDouble() * 0.030D;
        int outLen = Math.max(1, (int) Math.round(raw.length / rate));
        short[] resampled = new short[outLen];
        for (int i = 0; i < outLen; i++) {
            double srcPos = i * rate;
            int idx0 = Math.min(raw.length - 1, (int) srcPos);
            int idx1 = Math.min(raw.length - 1, idx0 + 1);
            double frac = srcPos - idx0;
            resampled[i] = clampSample(raw[idx0] * (1.0D - frac) + raw[idx1] * frac);
        }

        BiquadFilter lp = new BiquadFilter(4200.0D, SAMPLE_RATE);
        float[] delay = new float[2640]; // 55 ms
        int cursor = 0;
        short[] out = new short[outLen];
        for (int i = 0; i < outLen; i++) {
            double filtered = lp.process(resampled[i]);
            float reflected = delay[cursor];
            delay[cursor] = (float) filtered;
            cursor = (cursor + 1) % delay.length;
            double mixed = filtered * 0.88D + reflected * 0.12D;
            out[i] = clampSample(mixed);
        }
        applyEdgeFade(out, 240);
        return out;
    }

    private static short[] processEerieWhisper(short[] raw, long seed) {
        Random rng = new Random(seed ^ 0x243F6A8885A308D3L);
        double phaseOffset = rng.nextDouble() * Math.PI * 2.0D;

        BiquadFilter lp1 = new BiquadFilter(2150.0D, SAMPLE_RATE);
        BiquadFilter lp2 = new BiquadFilter(2150.0D, SAMPLE_RATE);

        int tap1 = 6960;   // 145 ms
        int tap2 = 13920;  // 290 ms
        float[] echoLine = new float[tap2 + 16];
        int echoCursor = 0;

        float[] wowLine = new float[1024];
        int wowCursor = 0;

        int totalLen = raw.length + WHISPER_TAIL_SAMPLES;
        short[] out = new short[totalLen];
        for (int i = 0; i < totalLen; i++) {
            double dryIn = i < raw.length ? raw[i] : 0.0D;
            double filtered = lp2.process(lp1.process(dryIn));

            // 慢速 0.85 Hz 磁带抖晃调制，制造遥远不真实的呼吸漂浮感。
            wowLine[wowCursor] = (float) filtered;
            double wowMod = 180.0D + 95.0D * Math.sin(2.0D * Math.PI * 0.85D * i / SAMPLE_RATE + phaseOffset);
            double readIdx = wowCursor - wowMod;
            if (readIdx < 0.0D) {
                readIdx += wowLine.length;
            }
            int w0 = ((int) readIdx) % wowLine.length;
            int w1 = (w0 + 1) % wowLine.length;
            double wFrac = readIdx - (int) readIdx;
            double wobbled = wowLine[w0] * (1.0D - wFrac) + wowLine[w1] * wFrac;
            wowCursor = (wowCursor + 1) % wowLine.length;

            int r1 = (echoCursor - tap1 + echoLine.length) % echoLine.length;
            int r2 = (echoCursor - tap2 + echoLine.length) % echoLine.length;
            double delayed1 = echoLine[r1];
            double delayed2 = echoLine[r2];

            echoLine[echoCursor] = (float) (wobbled + delayed1 * 0.34D);
            echoCursor = (echoCursor + 1) % echoLine.length;

            double combined = wobbled * 0.68D + delayed1 * 0.38D + delayed2 * 0.24D;
            double normalized = combined / 24500.0D;
            double soft = Math.tanh(normalized * 1.18D) * 24500.0D;

            if (i >= raw.length) {
                double tailProgress = (double) (i - raw.length) / WHISPER_TAIL_SAMPLES;
                soft *= Math.max(0.0D, 1.0D - tailProgress);
            }
            out[i] = clampSample(soft);
        }
        applyEdgeFade(out, 360);
        return out;
    }

    private static void applyEdgeFade(short[] pcm, int maxFade) {
        int fade = Math.min(maxFade, pcm.length / 4);
        for (int i = 0; i < fade; i++) {
            double f = (double) (i + 1) / (fade + 1);
            pcm[i] = clampSample(pcm[i] * f);
            int tail = pcm.length - 1 - i;
            pcm[tail] = clampSample(pcm[tail] * f);
        }
    }

    private static short clampSample(double v) {
        if (v > 32767.0D) {
            return Short.MAX_VALUE;
        }
        if (v < -32768.0D) {
            return Short.MIN_VALUE;
        }
        return (short) Math.round(v);
    }

    private static final class BiquadFilter {
        private final double b0;
        private final double b1;
        private final double b2;
        private final double a1;
        private final double a2;
        private double x1;
        private double x2;
        private double y1;
        private double y2;

        BiquadFilter(double cutoffHz, double sampleRate) {
            double omega = 2.0D * Math.PI * cutoffHz / sampleRate;
            double cos = Math.cos(omega);
            double sin = Math.sin(omega);
            double alpha = sin / (2.0D * Math.sqrt(0.5D));
            double a0 = 1.0D + alpha;
            this.b0 = ((1.0D - cos) * 0.5D) / a0;
            this.b1 = (1.0D - cos) / a0;
            this.b2 = this.b0;
            this.a1 = (-2.0D * cos) / a0;
            this.a2 = (1.0D - alpha) / a0;
        }

        double process(double x) {
            double y = this.b0 * x + this.b1 * this.x1 + this.b2 * this.x2 - this.a1 * this.y1 - this.a2 * this.y2;
            this.x2 = this.x1;
            this.x1 = x;
            this.y2 = this.y1;
            this.y1 = y;
            return y;
        }
    }
}
