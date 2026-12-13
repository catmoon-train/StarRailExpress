package org.agmas.noellesroles.content.effects;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

import java.util.Random;

/**
 * 真实梦境的纯计算策略与节奏曲线。
 */
public final class TrueDreamPolicy {
    public static final byte STAGE_AWAKE = 0;
    public static final byte STAGE_DROWSY = 1;
    public static final byte STAGE_IMMERSED = 2;
    public static final byte STAGE_SHATTERING = 3;
    public static final byte STAGE_LOOP = 4;
    public static final byte STAGE_HUNT = 5;
    public static final byte STAGE_ORB = 6;
    public static final byte STAGE_ORB_POSITION = 7;
    public static final byte STAGE_RELEASE = 8;
    public static final byte STAGE_ORB_END = 9;
    public static final int HUNT_TICKS = 100;
    public static final int ORB_TICKS = 30 * 20;
    public static final double ORB_STEP = 0.20D;

    public static boolean orbAfterDeath(int roll) {
        return roll == 0; // 服务端每次梦内死亡只掷一次 nextInt(100)。
    }

    public static final int DEFAULT_DROWSY_TICKS = 50;
    public static final int SHORT_EFFECT_THRESHOLD_TICKS = 240;
    public static final int MAX_DREAM_DURATION_TICKS = 90 * 20;
    public static final int SHATTER_PHASE_TICKS = 100;
    public static final int ABYSS_PHASE_TICKS = 85;
    public static final int REBROADCAST_INTERVAL_TICKS = 40;

    public static final int STIMULUS_MILD_REDUCTION_TICKS = 0;
    public static final int STIMULUS_SEVERE_REDUCTION_TICKS = 3 * 20;
    public static final int FLAW_FOUND_REDUCTION_TICKS = 12 * 20;

    public static final int DREAMER_MODIFIER_CHANCE = 1000;
    public static final float SLUMBER_CHANCE = 0.60F;
    public static final float WAKE_INTO_DREAM_CHANCE = 0.75F;

    private TrueDreamPolicy() {
    }

    public static int initialDelayTicks(int totalDurationTicks, int amplifier, int randomRoll) {
        if (totalDurationTicks > 0 && totalDurationTicks <= SHORT_EFFECT_THRESHOLD_TICKS) {
            return 15;
        }
        int amp = Math.max(0, amplifier);
        int baseMin = Math.max(20, 40 - amp * 6);
        int span = Math.max(10, 41 - amp * 6);
        return baseMin + Math.floorMod(randomRoll, span);
    }

    public static int drowsyDurationTicks(int remainingEffectTicks) {
        if (remainingEffectTicks <= 0) {
            return DEFAULT_DROWSY_TICKS;
        }
        if (remainingEffectTicks < 160) {
            return Math.max(15, remainingEffectTicks / 4);
        }
        return DEFAULT_DROWSY_TICKS;
    }

    public static int immersedDurationTicks(int remainingEffectTicks, int amplifier, int randomRoll) {
        int amp = Math.max(0, amplifier);
        int min = Math.min(MAX_DREAM_DURATION_TICKS, 900 + amp * 120);
        int max = Math.min(MAX_DREAM_DURATION_TICKS, 1360 + amp * 120);
        int span = Math.max(1, max - min + 1);
        int chosen = min + Math.floorMod(randomRoll, span);
        if (remainingEffectTicks > 0) {
            int cap = Math.max(80, Math.min(MAX_DREAM_DURATION_TICKS, remainingEffectTicks - 10));
            chosen = Math.min(chosen, cap);
        }
        return Mth.clamp(chosen, 40, MAX_DREAM_DURATION_TICKS);
    }

    public static int dreamerBedDurationTicks(int randomRoll) {
        return 1200 + Math.floorMod(randomRoll, MAX_DREAM_DURATION_TICKS - 1200 + 1);
    }

    public static boolean normalDreamCoolingDown(long lastWake, long now) {
        return lastWake != Long.MIN_VALUE && now - lastWake < 60L * 20;
    }

    /**
     * 受到梦中刺激或识破破绽时削减剩余时间；未到濒碎阶段时保留完整濒碎前奏体验。
     */
    public static int applyTimeReduction(int currentRemainingTicks, int reductionTicks) {
        if (currentRemainingTicks <= 0 || reductionTicks <= 0) {
            return Math.max(0, currentRemainingTicks);
        }
        if (currentRemainingTicks <= SHATTER_PHASE_TICKS) {
            return Math.max(12, currentRemainingTicks - Math.max(10, reductionTicks / 6));
        }
        return Math.max(SHATTER_PHASE_TICKS, currentRemainingTicks - reductionTicks);
    }

    public static float drowsyBlinkAlpha(float progress) {
        float p = Mth.clamp(progress, 0.0F, 1.0F);
        float firstBlink = 0.0F;
        if (p < 0.42F) {
            float t = p / 0.42F;
            firstBlink = (float) Math.sin(t * Math.PI) * 0.62F;
        }
        float secondBlink = 0.0F;
        if (p >= 0.46F) {
            float t = (p - 0.46F) / 0.54F;
            float smooth = t * t * (3.0F - 2.0F * t);
            secondBlink = smooth * 0.92F;
        }
        return Mth.clamp(Math.max(firstBlink, secondBlink), 0.0F, 0.96F);
    }

    public static float drowsyPitchDrop(float progress, float timeTicks) {
        float p = Mth.clamp(progress, 0.0F, 1.0F);
        float nod = (float) Math.sin(p * Math.PI * 1.4F) * 7.5F;
        float sink = p * p * 11.0F;
        float sway = (float) Math.sin(timeTicks * 0.16F) * (1.2F + 2.2F * p);
        return Mth.clamp(nod + sink + sway, -6.0F, 22.0F);
    }

    public static float dreamRollDegrees(float timeTicks, float tremorProgress, float abyssProgress) {
        float breath = (float) Math.sin(timeTicks * 0.055F) * 0.85F
                + (float) Math.sin(timeTicks * 0.125F) * 0.35F;
        float tremor = 0.0F;
        if (tremorProgress > 0.0F) {
            float env = (float) Math.sin(Mth.clamp(tremorProgress, 0.0F, 1.0F) * Math.PI);
            tremor = ((float) Math.sin(timeTicks * 0.72F) * 11.5F
                    + (float) Math.cos(timeTicks * 1.35F) * 4.5F) * env;
        }
        float abyss = 0.0F;
        if (abyssProgress > 0.0F) {
            float ap = Mth.clamp(abyssProgress, 0.0F, 1.0F);
            abyss = (float) Math.sin(timeTicks * 0.19F) * 12.0F * ap + ap * 18.0F;
        }
        return breath + tremor + abyss;
    }

    public static double abyssFallVelocity(int abyssTicks) {
        int t = Math.max(0, abyssTicks);
        return -Math.min(1.15D, 0.08D + t * 0.024D);
    }

    public static float shatterTinnitusGain(float shatterProgress) {
        float p = Mth.clamp(shatterProgress, 0.0F, 1.0F);
        return (float) Math.pow(p, 1.35D) * 0.16F;
    }

    public static float shatterMuffleStrength(float shatterProgress) {
        float p = Mth.clamp(shatterProgress, 0.0F, 1.0F);
        return Mth.clamp(p * 1.15F, 0.0F, 0.96F);
    }

    public static float shatterBlurStrength(float shatterProgress) {
        float p = Mth.clamp(shatterProgress, 0.0F, 1.0F);
        return p * p * (3.0F - 2.0F * p);
    }

    public static float shatterBlurFocusBlocks(float shatterProgress) {
        float p = Mth.clamp(shatterProgress, 0.0F, 1.0F);
        return Mth.lerp(p, 18.0F, 0.35F);
    }

    public static float wakeGaspEyelidDarkness(float wakeProgress) {
        float p = Mth.clamp(wakeProgress, 0.0F, 1.0F);
        if (p < 0.18F) {
            float t = p / 0.18F;
            return Mth.lerp(t * t, 1.0F, 0.12F);
        }
        if (p < 0.34F) {
            float t = (p - 0.18F) / 0.16F;
            return 0.12F + (float) Math.sin(t * Math.PI) * 0.22F;
        }
        if (p < 0.65F) {
            float t = (p - 0.34F) / 0.31F;
            return Mth.lerp(t, 0.12F, 0.0F);
        }
        return 0.0F;
    }

    public static float wakeBreathPitchOffset(float wakeProgress) {
        float p = Mth.clamp(wakeProgress, 0.0F, 1.0F);
        if (p < 0.24F) {
            float t = p / 0.24F;
            return -4.5F * (float) Math.sin(t * Math.PI * 0.5F);
        }
        float t = (p - 0.24F) / 0.76F;
        return -4.5F * (1.0F - t) * (1.0F - t);
    }

    public static float bedSleepYaw(Direction bedFacing) {
        if (bedFacing == null) {
            return 0.0F;
        }
        return switch (bedFacing) {
            case SOUTH -> 90.0F;
            case WEST -> 0.0F;
            case NORTH -> 270.0F;
            default -> 180.0F;
        };
    }

    public static int[] shuffledIdentityIndices(int count, long seed) {
        if (count <= 0) {
            return new int[0];
        }
        int[] indices = new int[count];
        for (int i = 0; i < count; i++) {
            indices[i] = i;
        }
        if (count == 1) {
            return indices;
        }
        Random rng = new Random(seed ^ 0x9E3779B97F4A7C15L);
        for (int i = count - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            int tmp = indices[i];
            indices[i] = indices[j];
            indices[j] = tmp;
        }
        for (int i = 0; i < count; i++) {
            if (indices[i] == i) {
                int swapWith = (i + 1) % count;
                int tmp = indices[i];
                indices[i] = indices[swapWith];
                indices[swapWith] = tmp;
            }
        }
        return indices;
    }
}
