package io.wifi.starrailexpress.client.cinematic;

/**
 * Phase 1 电影感物理弹簧与视觉脉冲纯数学曲线工具。
 * 所有脉冲函数均保证在 elapsedMs <= 0 或 elapsedMs >= durationMs 时严格归零。
 */
public final class CinematicSprings {
    public static final long LANDING_DURATION_MS = 280L;
    public static final long SLASH_FLASH_DURATION_MS = 80L;
    public static final long HAND_INTERACT_DURATION_MS = 190L;
    public static final long BLACKOUT_TRIP_DURATION_MS = 820L;

    private CinematicSprings() {
    }

    /** 落地膝盖缓冲下沉曲线：前 75ms 快速下沉至 -0.14*strength，随后阻尼回弹并带轻微过冲回正。 */
    public static float landingDip(long elapsedMs, float strength) {
        if (elapsedMs <= 0L || elapsedMs >= LANDING_DURATION_MS || strength <= 0f) {
            return 0f;
        }
        float s = clamp01(strength);
        if (elapsedMs < 75L) {
            float t = elapsedMs / 75.0f;
            float down = 1.0f - (1.0f - t) * (1.0f - t);
            return -0.14f * s * down;
        }
        float t = (elapsedMs - 75L) / (float) (LANDING_DURATION_MS - 75L);
        if (t < 0.72f) {
            float u = t / 0.72f;
            float ease = easeInOutCubic(u);
            return (-0.14f + 0.155f * ease) * s;
        }
        float u = (t - 0.72f) / 0.28f;
        float settle = 1.0f - easeInOutCubic(u);
        return 0.015f * s * settle;
    }

    /** FOV 瞬时脉冲曲线：前 22% 快速抵达 peakDeltaDeg，后 78% 平滑归零。 */
    public static float fovPunch(long elapsedMs, long durationMs, float peakDeltaDeg) {
        if (elapsedMs <= 0L || durationMs <= 0L || elapsedMs >= durationMs || peakDeltaDeg == 0f) {
            return 0f;
        }
        float p = elapsedMs / (float) durationMs;
        if (p < 0.22f) {
            float t = p / 0.22f;
            return peakDeltaDeg * (1.0f - (1.0f - t) * (1.0f - t));
        }
        float t = (p - 0.22f) / 0.78f;
        return peakDeltaDeg * (1.0f - easeInOutCubic(t));
    }

    /** 绕视线中心 Z 轴的阻尼微倾冲量（绝不改变 yaw/pitch，准星像素零偏移）。 */
    public static float rollImpulse(long elapsedMs, long durationMs, float signedPeakDeg) {
        if (elapsedMs <= 0L || durationMs <= 0L || elapsedMs >= durationMs || signedPeakDeg == 0f) {
            return 0f;
        }
        float p = elapsedMs / (float) durationMs;
        float envelope = (float) Math.sin(Math.PI * p) * (float) Math.pow(1.0 - p, 1.6);
        // 归一化，使峰值严格接近 signedPeakDeg（sin(pi*p)*(1-p)^1.6 峰值约在 p≈0.295，值≈0.453）
        return signedPeakDeg * (envelope / 0.453f);
    }

    /** 处决瞬间斜向刀光切痕高光 alpha（0..80ms）。 */
    public static float slashFlashAlpha(long elapsedMs) {
        if (elapsedMs <= 0L || elapsedMs >= SLASH_FLASH_DURATION_MS) {
            return 0f;
        }
        if (elapsedMs < 18L) {
            return clamp01(elapsedMs / 18.0f);
        }
        float t = (elapsedMs - 18L) / (float) (SLASH_FLASH_DURATION_MS - 18L);
        return (float) Math.exp(-3.4 * t) * (1.0f - t);
    }

    /** 处决电影深绯红四角压迫暗角强度（前 12% 冲顶，随后三次方缓褪）。 */
    public static float crimsonVignetteAlpha(long elapsedMs, long durationMs) {
        if (elapsedMs <= 0L || durationMs <= 0L || elapsedMs >= durationMs) {
            return 0f;
        }
        float p = elapsedMs / (float) durationMs;
        if (p < 0.12f) {
            float t = p / 0.12f;
            return 1.0f - (1.0f - t) * (1.0f - t);
        }
        float t = (p - 0.12f) / 0.88f;
        float inv = 1.0f - t;
        return inv * inv * inv;
    }

    /** 终局绝杀宽银幕上下黑边占屏比（180ms 切入至 0.078f，保持至 780ms，尾段平滑收起）。 */
    public static float finisherLetterboxRatio(long elapsedMs, long durationMs) {
        if (elapsedMs <= 0L || durationMs <= 0L || elapsedMs >= durationMs) {
            return 0f;
        }
        final float maxRatio = 0.078f;
        long enterEnd = Math.min(180L, durationMs / 4L);
        long holdEnd = Math.max(enterEnd, (durationMs * 78L) / 100L);
        if (elapsedMs < enterEnd) {
            float t = elapsedMs / (float) enterEnd;
            float inv = 1.0f - t;
            return maxRatio * (1.0f - inv * inv * inv * inv);
        }
        if (elapsedMs <= holdEnd) {
            return maxRatio;
        }
        float t = (elapsedMs - holdEnd) / (float) Math.max(1L, durationMs - holdEnd);
        return maxRatio * (1.0f - easeInOutCubic(t));
    }

    /** 推门/按开关的 190ms 第一人称手部轻推曲线。 */
    public static float handInteractPush(long elapsedMs) {
        if (elapsedMs <= 0L || elapsedMs >= HAND_INTERACT_DURATION_MS) {
            return 0f;
        }
        float t = elapsedMs / (float) HAND_INTERACT_DURATION_MS;
        return (float) Math.sin(Math.PI * t);
    }

    /**
     * 【停电】820ms 双段过载跳闸闪烁曲线：
     * 0..90ms 骤跌至 0.14 -> 90..185ms 电弧回闪至 1.08 -> 185..300ms 跌至 0.08
     * -> 300..385ms 垂死微闪至 0.62 -> 385..820ms 坠入稳态停电 0.0。
     */
    public static float blackoutTripFlicker(long elapsedMs) {
        if (elapsedMs < 0L) {
            return 1.0f;
        }
        if (elapsedMs >= BLACKOUT_TRIP_DURATION_MS) {
            return 0.0f;
        }
        if (elapsedMs < 90L) {
            float t = elapsedMs / 90.0f;
            return 1.0f - 0.86f * (t * t);
        }
        if (elapsedMs < 185L) {
            float t = (elapsedMs - 90L) / 95.0f;
            return 0.14f + 0.94f * (1.0f - (1.0f - t) * (1.0f - t));
        }
        if (elapsedMs < 300L) {
            float t = (elapsedMs - 185L) / 115.0f;
            return 1.08f - 1.00f * t;
        }
        if (elapsedMs < 385L) {
            float t = (elapsedMs - 300L) / 85.0f;
            return 0.08f + 0.54f * (float) Math.sin(t * Math.PI * 0.5);
        }
        float t = (elapsedMs - 385L) / (float) (BLACKOUT_TRIP_DURATION_MS - 385L);
        return 0.62f * (1.0f - easeInOutCubic(t));
    }

    /** 应急红灯双闪警戒呼吸曲线（周期 1800ms，前 420ms 脉冲至 1.0，其余时间缓降至 0.15 余温）。 */
    public static float emergencyBeaconPulse(long timeMs, int index) {
        long period = 1800L;
        long phase = Math.floorMod(timeMs + index * 310L, period);
        if (phase < 180L) {
            return 0.15f + 0.85f * (float) Math.sin((phase / 180.0) * Math.PI);
        }
        if (phase < 240L) {
            return 0.25f;
        }
        if (phase < 420L) {
            return 0.25f + 0.75f * (float) Math.sin(((phase - 240L) / 180.0) * Math.PI);
        }
        float t = (phase - 420L) / (float) (period - 420L);
        return 0.15f + 0.20f * (1.0f - t) * (1.0f - t);
    }

    public static final double LANDING_PARTICLE_MIN_FALL_BLOCKS = 6.0;

    public static boolean shouldSpawnLandingParticles(double fallBlocks) {
        return Double.isFinite(fallBlocks) && fallBlocks >= LANDING_PARTICLE_MIN_FALL_BLOCKS;
    }

    public static boolean shouldExemptBlackoutVisionDarkening(boolean actualKillerTeam, boolean canIgnoreBlackout,
            boolean creativeOrSpectator, int currentPreviewTicks) {
        if (currentPreviewTicks > 0) {
            // /sre_cinematic blackout 本地预览时保留完整跳闸光效
            return false;
        }
        return actualKillerTeam || canIgnoreBlackout || creativeOrSpectator;
    }

    private static float easeInOutCubic(float t) {
        float x = clamp01(t);
        return x < 0.5f ? 4.0f * x * x * x : 1.0f - (float) Math.pow(-2.0f * x + 2.0f, 3) / 2.0f;
    }

    private static float clamp01(float v) {
        return Math.max(0.0f, Math.min(1.0f, v));
    }
}
