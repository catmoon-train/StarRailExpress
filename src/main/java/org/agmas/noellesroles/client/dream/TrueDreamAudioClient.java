package org.agmas.noellesroles.client.dream;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.effects.DreamHallucinationAudio;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 真实梦境专用 OpenAL 程序化音效合成器：提供濒碎时的高频耳鸣持续音与惊醒瞬间的大口倒吸气喘息声。
 */
@Environment(EnvType.CLIENT)
public final class TrueDreamAudioClient {
    private static final int SAMPLE_RATE = 48000;

    private static boolean initialized;
    private static boolean unavailable;
    private static int tinnitusBuffer;
    private static int tinnitusSource;
    private static int gaspBuffer;
    private static int gaspSource;
    private static int spatialBuffer;
    private static int spatialSource;
    private static float spatialBaseGain = 0.85F;
    private record Voice(int source, int buffer) {
        void close() {
            deleteSource(source);
            deleteBuffer(buffer);
        }
    }
    private static final Map<UUID, Voice> voices = new HashMap<>();

    private TrueDreamAudioClient() {
    }

    private static void ensureInit() {
        if (initialized || unavailable) {
            return;
        }
        initialized = true;
        try {
            tinnitusBuffer = AL10.alGenBuffers();
            AL10.alBufferData(tinnitusBuffer, AL10.AL_FORMAT_MONO16, buildTinnitusPcm(), SAMPLE_RATE);
            tinnitusSource = AL10.alGenSources();
            AL10.alSourcei(tinnitusSource, AL10.AL_BUFFER, tinnitusBuffer);
            AL10.alSourcei(tinnitusSource, AL10.AL_LOOPING, AL10.AL_TRUE);
            AL10.alSourcei(tinnitusSource, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
            AL10.alSource3f(tinnitusSource, AL10.AL_POSITION, 0.0F, 0.0F, 0.0F);

            gaspBuffer = AL10.alGenBuffers();
            AL10.alBufferData(gaspBuffer, AL10.AL_FORMAT_MONO16, buildWakeGaspPcm(), SAMPLE_RATE);
            gaspSource = AL10.alGenSources();
            AL10.alSourcei(gaspSource, AL10.AL_BUFFER, gaspBuffer);
            AL10.alSourcei(gaspSource, AL10.AL_LOOPING, AL10.AL_FALSE);
            AL10.alSourcei(gaspSource, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
            AL10.alSource3f(gaspSource, AL10.AL_POSITION, 0.0F, 0.0F, 0.0F);
        } catch (Throwable ignored) {
            unavailable = true;
            release();
        }
    }

    public static void updateTinnitus(float gain) {
        if (gain <= 0.002F) {
            stopTinnitus();
            return;
        }
        ensureInit();
        if (unavailable || tinnitusSource == 0) {
            return;
        }
        try {
            AL10.alSourcef(tinnitusSource, AL10.AL_GAIN, Math.min(0.28F, gain));
            if (AL10.alGetSourcei(tinnitusSource, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) {
                AL10.alSourcePlay(tinnitusSource);
            }
        } catch (Throwable ignored) {
            unavailable = true;
        }
    }

    public static void stopTinnitus() {
        if (tinnitusSource == 0) {
            return;
        }
        try {
            if (AL10.alGetSourcei(tinnitusSource, AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING) {
                AL10.alSourceStop(tinnitusSource);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void playWakeGasp() {
        stopTinnitus();
        ensureInit();
        if (unavailable || gaspSource == 0) {
            return;
        }
        try {
            AL10.alSourceStop(gaspSource);
            AL10.alSourcef(gaspSource, AL10.AL_GAIN, 0.72F);
            AL10.alSourcePlay(gaspSource);
        } catch (Throwable ignored) {
            unavailable = true;
        }
    }

    /** 每人一条本地音轨。本人始终在听者中心，其他声音随回忆人物移动，不创建 SVC 频道。 */
    public static void syncMemoryVoice(UUID speaker, short[] pcm, boolean self, Vec3 pos, float gain,
                                       int from, int until, int offset) {
        Voice voice = voices.get(speaker);
        if (pos == null || gain <= 0 || unavailable || from < 0 || until > pcm.length
                || offset < 0 || offset >= until - from) {
            if (voice != null) voices.remove(speaker).close();
            return;
        }
        int source = 0, buffer = 0;
        try {
            if (voice == null) {
                buffer = AL10.alGenBuffers();
                if (buffer == 0) return;
                // 只提交所选区间，游戏线程卡住也不会播出闪回之外的内容。首尾各淡化 5ms。
                short[] segment = java.util.Arrays.copyOfRange(pcm, from, until);
                int ramp = Math.min(segment.length / 2, SAMPLE_RATE / 200);
                for (int i = 0; i < ramp; i++) {
                    segment[i] = (short) (segment[i] * i / ramp);
                    int tail = segment.length - i - 1;
                    segment[tail] = (short) (segment[tail] * i / ramp);
                }
                AL10.alBufferData(buffer, AL10.AL_FORMAT_MONO16, segment, SAMPLE_RATE);
                source = AL10.alGenSources();
                if (source == 0) {
                    deleteBuffer(buffer);
                    return;
                }
                AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
                AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, self ? AL10.AL_TRUE : AL10.AL_FALSE);
                AL10.alSourcef(source, AL10.AL_REFERENCE_DISTANCE, 2.4F);
                AL10.alSourcef(source, AL10.AL_MAX_DISTANCE, 16F);
                voices.put(speaker, new Voice(source, buffer));
            } else {
                source = voice.source();
                buffer = voice.buffer();
            }
            AL10.alSource3f(source, AL10.AL_POSITION, (float) pos.x, (float) pos.y, (float) pos.z);
            AL10.alSourcef(source, AL10.AL_GAIN, gain);
            // 同一 tick 时间轴，正常播放时不逐帧跳转；卡顿或人物重新出现时才校正。
            // 自然播完时不要因客户端晚到一帧而再次播放尾音。
            if (voice != null && AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_STOPPED
                    && until - from - offset <= SAMPLE_RATE / 10) return;
            boolean playing = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING;
            if (!playing || Math.abs(AL10.alGetSourcei(source, AL11.AL_SAMPLE_OFFSET) - offset) > SAMPLE_RATE / 10) {
                AL10.alSourcei(source, AL11.AL_SAMPLE_OFFSET, offset);
            }
            if (!playing) AL10.alSourcePlay(source);
        } catch (RuntimeException | LinkageError ignored) {
            voices.remove(speaker);
            deleteSource(source);
            deleteBuffer(buffer);
        }
    }

    public static void stopMemoryVoices() {
        voices.values().forEach(Voice::close);
        voices.clear();
    }

    public static void playSpatialHallucinationPcm(short[] pcm, Vec3 pos, float gain, float maxDistance) {
        if (pcm == null || pcm.length == 0 || pos == null || unavailable) {
            return;
        }
        ensureInit();
        if (unavailable) {
            return;
        }
        stopSpatialHallucination();
        try {
            ByteBuffer buf = BufferUtils.createByteBuffer(pcm.length * 2).order(ByteOrder.nativeOrder());
            for (short s : pcm) {
                buf.putShort(s);
            }
            buf.flip();

            spatialBuffer = AL10.alGenBuffers();
            AL10.alBufferData(spatialBuffer, AL10.AL_FORMAT_MONO16, buf, DreamHallucinationAudio.SAMPLE_RATE);
            spatialSource = AL10.alGenSources();
            AL10.alSourcei(spatialSource, AL10.AL_BUFFER, spatialBuffer);
            AL10.alSourcei(spatialSource, AL10.AL_LOOPING, AL10.AL_FALSE);
            AL10.alSourcei(spatialSource, AL10.AL_SOURCE_RELATIVE, AL10.AL_FALSE);
            AL10.alSource3f(spatialSource, AL10.AL_POSITION, (float) pos.x, (float) pos.y, (float) pos.z);
            AL10.alSourcef(spatialSource, AL10.AL_REFERENCE_DISTANCE, 2.4F);
            AL10.alSourcef(spatialSource, AL10.AL_MAX_DISTANCE, Math.max(4.0F, maxDistance));
            AL10.alSourcef(spatialSource, AL10.AL_ROLLOFF_FACTOR, 1.25F);
            spatialBaseGain = Math.max(0.05F, Math.min(1.0F, gain));
            AL10.alSourcef(spatialSource, AL10.AL_GAIN, spatialBaseGain);
            AL10.alSourcePlay(spatialSource);
        } catch (Throwable ignored) {
            stopSpatialHallucination();
        }
    }

    public static void updateSpatialHallucination(Vec3 pos, float gainScale) {
        if (spatialSource == 0) {
            return;
        }
        try {
            if (AL10.alGetSourcei(spatialSource, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) {
                stopSpatialHallucination();
                return;
            }
            if (pos != null) {
                AL10.alSource3f(spatialSource, AL10.AL_POSITION, (float) pos.x, (float) pos.y, (float) pos.z);
            }
            AL10.alSourcef(spatialSource, AL10.AL_GAIN, Math.max(0.0F, spatialBaseGain * gainScale));
        } catch (Throwable ignored) {
            stopSpatialHallucination();
        }
    }

    public static void stopSpatialHallucination() {
        deleteSource(spatialSource);
        deleteBuffer(spatialBuffer);
        spatialSource = 0;
        spatialBuffer = 0;
    }

    public static void release() {
        deleteSource(tinnitusSource);
        deleteSource(gaspSource);
        deleteBuffer(tinnitusBuffer);
        deleteBuffer(gaspBuffer);
        stopSpatialHallucination();
        stopMemoryVoices();
        tinnitusSource = 0;
        gaspSource = 0;
        tinnitusBuffer = 0;
        gaspBuffer = 0;
        initialized = false;
    }

    private static void deleteSource(int src) {
        if (src != 0) {
            try {
                AL10.alSourceStop(src);
                AL10.alDeleteSources(src);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void deleteBuffer(int buf) {
        if (buf != 0) {
            try {
                AL10.alDeleteBuffers(buf);
            } catch (Throwable ignored) {
            }
        }
    }

    private static ByteBuffer buildTinnitusPcm() {
        int samples = SAMPLE_RATE * 2;
        ByteBuffer buf = BufferUtils.createByteBuffer(samples * 2).order(ByteOrder.nativeOrder());
        for (int i = 0; i < samples; i++) {
            double t = (double) i / SAMPLE_RATE;
            // 整数频率 3920Hz 与 3931Hz 在 2 秒窗内正好整数周期对齐，无缝循环无咔嗒声。
            double wave = Math.sin(2.0D * Math.PI * 3920.0D * t) * 0.55D
                    + Math.sin(2.0D * Math.PI * 3931.0D * t) * 0.35D;
            short s = (short) Math.round(wave * 11500.0D);
            buf.putShort(s);
        }
        buf.flip();
        return buf;
    }

    private static ByteBuffer buildWakeGaspPcm() {
        int samples = (int) (SAMPLE_RATE * 0.72D);
        ByteBuffer buf = BufferUtils.createByteBuffer(samples * 2).order(ByteOrder.nativeOrder());
        long rng = 0x5DEECE66DL;
        double bp1 = 0.0D;
        double bp2 = 0.0D;
        for (int i = 0; i < samples; i++) {
            double t = (double) i / SAMPLE_RATE;
            rng = (rng * 0x5DEECE66DL + 0xBL) & ((1L << 48) - 1);
            double white = ((rng >>> 17) / (double) (1L << 31)) * 2.0D - 1.0D;
            double env;
            double centerFreq;
            if (t < 0.34D) {
                // 猛然倒吸气：先急促吸气气流，伴随声带摩擦共振。
                double p = t / 0.34D;
                env = Math.sin(p * Math.PI) * 1.15D;
                centerFreq = 720.0D + p * 540.0D;
            } else if (t < 0.43D) {
                env = 0.06D;
                centerFreq = 500.0D;
            } else {
                // 短促喘息呼气。
                double p = (t - 0.43D) / 0.29D;
                env = Math.sin(p * Math.PI) * 0.65D * (1.0D - p * 0.4D);
                centerFreq = 520.0D - p * 180.0D;
            }
            double w = 2.0D * Math.PI * centerFreq / SAMPLE_RATE;
            bp1 += w * (white - bp1 * 0.32D - bp2);
            bp2 += w * bp1;
            double breath = bp1 * 0.7D + Math.sin(2.0D * Math.PI * 195.0D * t) * 0.14D;
            short s = (short) Math.max(-32767, Math.min(32767, Math.round(breath * env * 14500.0D)));
            buf.putShort(s);
        }
        buf.flip();
        return buf;
    }
}
