package org.agmas.noellesroles.game.modes.biohazard.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.EXTEfx;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

@Environment(EnvType.CLIENT)
public final class BioGunAudioClient {
    private static final int SAMPLE_RATE = 48000;
    private static final int SOURCE_POOL_SIZE = 10;
    private static final int AL_FILTER_TYPE = 0x8001;
    private static final int AL_FILTER_LOWPASS = 0x0001;
    private static final int AL_FILTER_LOWPASS_GAIN = 0x0001;
    private static final int AL_FILTER_LOWPASS_GAINHF = 0x0002;
    private static final int AL_DIRECT_FILTER = 0x20005;

    public enum SfxKind {
        PISTOL,
        AK47,
        SMG,
        SHOTGUN,
        HEAVY_RIFLE,
        MAGNUM,
        M4A1,
        LMG,
        PLASMA_RIFLE,
        MAG_OUT,
        MAG_IN,
        HIT_FLESH,
        HIT_SHIELD,
        HIT_HEADSHOT
    }

    private static boolean initialized = false;
    private static boolean alAvailable = false;
    private static final Map<SfxKind, Integer> BUFFERS = new EnumMap<>(SfxKind.class);
    private static final int[] SOURCES = new int[SOURCE_POOL_SIZE];
    private static int sourceCursor = 0;
    private static int lowPassClose = 0;
    private static int lowPassFar = 0;

    private BioGunAudioClient() {}

    public static void ensureInitialized() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            for (SfxKind kind : SfxKind.values()) {
                short[] pcm = synthesize(kind);
                int buf = AL10.alGenBuffers();
                if (AL10.alGetError() != AL10.AL_NO_ERROR || buf == 0) {
                    throw new IllegalStateException("OpenAL buffer alloc failed");
                }
                ByteBuffer bb = BufferUtils.createByteBuffer(pcm.length * 2).order(ByteOrder.nativeOrder());
                for (short s : pcm) {
                    bb.putShort(s);
                }
                bb.flip();
                AL10.alBufferData(buf, AL10.AL_FORMAT_MONO16, bb, SAMPLE_RATE);
                BUFFERS.put(kind, buf);
            }
            for (int i = 0; i < SOURCE_POOL_SIZE; i++) {
                SOURCES[i] = AL10.alGenSources();
            }
            try {
                lowPassClose = EXTEfx.alGenFilters();
                EXTEfx.alFilteri(lowPassClose, AL_FILTER_TYPE, AL_FILTER_LOWPASS);
                EXTEfx.alFilterf(lowPassClose, AL_FILTER_LOWPASS_GAIN, 1.0F);
                EXTEfx.alFilterf(lowPassClose, AL_FILTER_LOWPASS_GAINHF, 0.36F);

                lowPassFar = EXTEfx.alGenFilters();
                EXTEfx.alFilteri(lowPassFar, AL_FILTER_TYPE, AL_FILTER_LOWPASS);
                EXTEfx.alFilterf(lowPassFar, AL_FILTER_LOWPASS_GAIN, 0.92F);
                EXTEfx.alFilterf(lowPassFar, AL_FILTER_LOWPASS_GAINHF, 0.18F);
            } catch (Throwable ignored) {
                lowPassClose = 0;
                lowPassFar = 0;
            }
            alAvailable = true;
        } catch (Throwable t) {
            Noellesroles.LOGGER.warn("BioGunAudioClient OpenAL synth unavailable, falling back to vanilla audio: {}", t.getMessage());
            alAvailable = false;
        }
    }

    public static void playGunshot(BiohazardGunSpec spec, Vec3 pos, boolean isSelf) {
        SfxKind kind = switch (spec) {
            case PISTOL -> SfxKind.PISTOL;
            case AK47 -> SfxKind.AK47;
            case SMG -> SfxKind.SMG;
            case SHOTGUN -> SfxKind.SHOTGUN;
            case HEAVY_RIFLE -> SfxKind.HEAVY_RIFLE;
            case MAGNUM -> SfxKind.MAGNUM;
            case M4A1 -> SfxKind.M4A1;
            case LMG -> SfxKind.LMG;
            case PLASMA_RIFLE -> SfxKind.PLASMA_RIFLE;
        };
        float pitchJitter = 0.95F + (System.nanoTime() % 11L) * 0.009F;
        if (!playAl(kind, pos, isSelf, isSelf ? 0.88F : 0.72F, pitchJitter)) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                mc.level.playLocalSound(BlockPos.containing(pos), SoundEvents.GENERIC_EXPLODE.value(),
                        SoundSource.PLAYERS, isSelf ? 0.55F : 0.35F, spec == BiohazardGunSpec.HEAVY_RIFLE ? 0.52F : 0.66F, false);
            }
        }
    }

    public static void playReload(BiohazardGunSpec spec, Vec3 pos, boolean finish) {
        SfxKind kind = finish ? SfxKind.MAG_IN : SfxKind.MAG_OUT;
        if (!playAl(kind, pos, true, 0.75F, finish ? 1.0F : 0.94F)) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                mc.level.playLocalSound(BlockPos.containing(pos), SoundEvents.IRON_TRAPDOOR_CLOSE,
                        SoundSource.PLAYERS, 0.45F, finish ? 1.2F : 0.8F, false);
            }
        }
    }

    public static void playHit(boolean headshot, boolean shieldBreak) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 pos = mc.player != null ? mc.player.position() : Vec3.ZERO;
        SfxKind kind = headshot ? SfxKind.HIT_HEADSHOT : (shieldBreak ? SfxKind.HIT_SHIELD : SfxKind.HIT_FLESH);
        if (!playAl(kind, pos, true, headshot ? 0.92F : 0.72F, 1.0F)) {
            if (mc.player != null) {
                mc.player.playSound(headshot ? SoundEvents.ARROW_HIT_PLAYER : SoundEvents.PLAYER_HURT, 0.7F, headshot ? 1.4F : 0.9F);
            }
        }
    }

    private static boolean playAl(SfxKind kind, Vec3 worldPos, boolean close, float baseGain, float pitch) {
        ensureInitialized();
        if (!alAvailable) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return false;
        }
        Integer buf = BUFFERS.get(kind);
        if (buf == null || buf == 0) {
            return false;
        }
        float masterVol = mc.options.getSoundSourceVolume(SoundSource.MASTER);
        float playerVol = mc.options.getSoundSourceVolume(SoundSource.PLAYERS);
        float vol = baseGain * masterVol * playerVol;
        if (vol <= 0.005F) {
            return true;
        }
        double dist = mc.player.getEyePosition(1.0F).distanceTo(worldPos);
        if (!close && dist > 64.0D) {
            return true;
        }
        float atten = close ? 1.0F : (float) Math.max(0.08D, 1.0D / (1.0D + dist * 0.14D));

        int src = SOURCES[sourceCursor];
        sourceCursor = (sourceCursor + 1) % SOURCE_POOL_SIZE;
        AL10.alSourceStop(src);
        AL10.alSourcei(src, AL10.AL_BUFFER, buf);
        AL10.alSourcei(src, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
        AL10.alSource3f(src, AL10.AL_POSITION, 0.0F, 0.0F, 0.0F);
        AL10.alSourcef(src, AL10.AL_GAIN, Math.min(1.0F, vol * atten));
        AL10.alSourcef(src, AL10.AL_PITCH, pitch);
        if (lowPassClose != 0 && lowPassFar != 0) {
            AL10.alSourcei(src, AL_DIRECT_FILTER, (close || dist < 14.0D) ? lowPassClose : lowPassFar);
        }
        AL10.alSourcePlay(src);
        return AL10.alGetError() == AL10.AL_NO_ERROR;
    }

    private static short[] synthesize(SfxKind kind) {
        Random rnd = new Random(kind.ordinal() * 9973L + 1337L);
        float durSec = switch (kind) {
            case PISTOL -> 0.24F;
            case SMG -> 0.18F;
            case AK47 -> 0.34F;
            case SHOTGUN -> 0.42F;
            case HEAVY_RIFLE -> 0.62F;
            case MAGNUM -> 0.36F;
            case M4A1 -> 0.22F;
            case LMG -> 0.38F;
            case PLASMA_RIFLE -> 0.30F;
            case MAG_OUT, MAG_IN -> 0.14F;
            case HIT_FLESH -> 0.10F;
            case HIT_SHIELD, HIT_HEADSHOT -> 0.14F;
        };
        int n = Math.max(256, (int) (SAMPLE_RATE * durSec));
        double[] raw = new double[n];

        for (int i = 0; i < n; i++) {
            double t = (double) i / SAMPLE_RATE;
            double s = 0.0D;
            switch (kind) {
                case PISTOL -> {
                    double body = Math.sin(2.0D * Math.PI * (155.0D * Math.exp(-t * 18.0D) + 55.0D) * t) * Math.exp(-t * 24.0D);
                    double noise = (rnd.nextDouble() * 2.0D - 1.0D) * Math.exp(-t * 28.0D);
                    s = body * 0.68D + noise * 0.55D;
                }
                case SMG -> {
                    double body = Math.sin(2.0D * Math.PI * (190.0D * Math.exp(-t * 26.0D) + 75.0D) * t) * Math.exp(-t * 32.0D);
                    double snap = Math.sin(2.0D * Math.PI * 620.0D * t) * Math.exp(-t * 60.0D);
                    double noise = (rnd.nextDouble() * 2.0D - 1.0D) * Math.exp(-t * 34.0D);
                    s = body * 0.55D + snap * 0.22D + noise * 0.55D;
                }
                case AK47 -> {
                    double punch = Math.sin(2.0D * Math.PI * (145.0D * Math.exp(-t * 15.0D) + 48.0D) * t) * Math.exp(-t * 16.0D);
                    double bolt = Math.sin(2.0D * Math.PI * 520.0D * t) * Math.exp(-t * 48.0D);
                    double noise = (rnd.nextDouble() * 2.0D - 1.0D) * Math.exp(-t * 18.0D);
                    s = Math.tanh((punch * 0.85D + bolt * 0.25D + noise * 0.72D) * 1.4D);
                }
                case SHOTGUN -> {
                    double boom = Math.sin(2.0D * Math.PI * (120.0D * Math.exp(-t * 11.0D) + 38.0D) * t) * Math.exp(-t * 11.0D);
                    double noise = (rnd.nextDouble() * 2.0D - 1.0D) * Math.exp(-t * 12.0D);
                    s = Math.tanh((boom * 0.95D + noise * 0.95D) * 1.5D);
                }
                case HEAVY_RIFLE -> {
                    double sub = Math.sin(2.0D * Math.PI * (105.0D * Math.exp(-t * 7.5D) + 34.0D) * t) * Math.exp(-t * 7.0D);
                    double crack = Math.sin(2.0D * Math.PI * 390.0D * t) * Math.exp(-t * 26.0D);
                    double tail = (rnd.nextDouble() * 2.0D - 1.0D) * Math.exp(-t * 7.5D);
                    s = Math.tanh((sub * 1.05D + crack * 0.35D + tail * 0.85D) * 1.55D);
                }
                case MAGNUM -> {
                    double punch = Math.sin(2.0D * Math.PI * (115.0D * Math.exp(-t * 14.0D) + 46.0D) * t) * Math.exp(-t * 15.0D);
                    double cyl = Math.sin(2.0D * Math.PI * 460.0D * t) * Math.exp(-t * 46.0D);
                    double tail = (rnd.nextDouble() * 2.0D - 1.0D) * Math.exp(-t * 14.0D);
                    s = Math.tanh((punch * 0.98D + cyl * 0.32D + tail * 0.78D) * 1.48D);
                }
                case M4A1 -> {
                    double pulse = Math.sin(2.0D * Math.PI * (175.0D * Math.exp(-t * 24.0D) + 64.0D) * t) * Math.exp(-t * 26.0D);
                    double puff = (rnd.nextDouble() * 2.0D - 1.0D) * Math.exp(-t * 32.0D);
                    s = Math.tanh((pulse * 0.76D + puff * 0.44D) * 1.25D);
                }
                case LMG -> {
                    double thump = Math.sin(2.0D * Math.PI * (128.0D * Math.exp(-t * 13.0D) + 42.0D) * t) * Math.exp(-t * 15.0D);
                    double feed = Math.sin(2.0D * Math.PI * 430.0D * t) * Math.exp(-t * 52.0D);
                    double tail = (rnd.nextDouble() * 2.0D - 1.0D) * Math.exp(-t * 17.0D);
                    s = Math.tanh((thump * 0.90D + feed * 0.28D + tail * 0.72D) * 1.45D);
                }
                case PLASMA_RIFLE -> {
                    double freq = 55.0D + 260.0D * Math.exp(-t * 16.0D);
                    double coil = Math.sin(2.0D * Math.PI * freq * t) * Math.exp(-t * 18.0D);
                    double hum = Math.sin(2.0D * Math.PI * (780.0D * Math.exp(-t * 12.0D) + 210.0D) * t) * Math.exp(-t * 22.0D);
                    double noise = (rnd.nextDouble() * 2.0D - 1.0D) * Math.exp(-t * 26.0D);
                    s = Math.tanh((coil * 0.82D + hum * 0.42D + noise * 0.35D) * 1.35D);
                }
                case MAG_OUT -> {
                    double click = Math.sin(2.0D * Math.PI * 380.0D * t) * Math.exp(-t * 45.0D);
                    double slide = (rnd.nextDouble() * 2.0D - 1.0D) * Math.exp(-t * 35.0D) * 0.35D;
                    s = click * 0.65D + slide;
                }
                case MAG_IN -> {
                    double latch = Math.sin(2.0D * Math.PI * 540.0D * t) * Math.exp(-t * 48.0D);
                    double rack = t > 0.055D ? Math.sin(2.0D * Math.PI * 760.0D * (t - 0.055D)) * Math.exp(-(t - 0.055D) * 55.0D) : 0.0D;
                    s = (latch + rack) * 0.62D;
                }
                case HIT_FLESH -> {
                    s = (Math.sin(2.0D * Math.PI * 135.0D * t) * 0.65D + (rnd.nextDouble() * 2.0D - 1.0D) * 0.35D) * Math.exp(-t * 42.0D);
                }
                case HIT_SHIELD -> {
                    s = (Math.sin(2.0D * Math.PI * 460.0D * t) + 0.5D * Math.sin(2.0D * Math.PI * 730.0D * t)) * Math.exp(-t * 32.0D) * 0.55D;
                }
                case HIT_HEADSHOT -> {
                    s = (Math.sin(2.0D * Math.PI * 980.0D * t) * 0.6D + Math.sin(2.0D * Math.PI * 1420.0D * t) * 0.45D) * Math.exp(-t * 34.0D) * 0.65D;
                }
            }
            raw[i] = s;
        }

        // 二阶低通滤波压暗高频刺耳度，突出沉重火药与金属打击感
        double cutoffHz = switch (kind) {
            case PISTOL -> 1250.0D;
            case SMG -> 1600.0D;
            case AK47 -> 1150.0D;
            case SHOTGUN -> 980.0D;
            case HEAVY_RIFLE -> 920.0D;
            case MAGNUM -> 1100.0D;
            case M4A1 -> 880.0D;
            case LMG -> 1050.0D;
            case PLASMA_RIFLE -> 1450.0D;
            case MAG_OUT, MAG_IN -> 2400.0D;
            case HIT_FLESH -> 950.0D;
            case HIT_SHIELD, HIT_HEADSHOT -> 2600.0D;
        };
        double rc = 1.0D / (2.0D * Math.PI * cutoffHz);
        double dt = 1.0D / SAMPLE_RATE;
        double alpha = dt / (rc + dt);
        for (int pass = 0; pass < 2; pass++) {
            double y = 0.0D;
            for (int i = 0; i < n; i++) {
                y = y + alpha * (raw[i] - y);
                raw[i] = y;
            }
        }

        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            double fade = i > n - 128 ? (double) (n - i) / 128.0D : 1.0D;
            double v = Math.max(-0.98D, Math.min(0.98D, raw[i] * fade));
            out[i] = (short) (v * 32767.0D);
        }
        return out;
    }
}
