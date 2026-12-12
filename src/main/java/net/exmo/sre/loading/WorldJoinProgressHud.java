package net.exmo.sre.loading;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;

/**
 * 进服/切图实时世界渐显加载与顶部星轨悬浮进度条控制器。
 * <p>
 * 仅查询本地客户端区块就绪状态，不重入 LevelRenderer，不延长或阻断原版放行时序。
 */
public final class WorldJoinProgressHud {
    private static final int SAMPLE_RADIUS = 2;
    private static final int TOTAL_SAMPLE_CHUNKS = (SAMPLE_RADIUS * 2 + 1) * (SAMPLE_RADIUS * 2 + 1);
    private static final long ANTI_VOID_MAX_WAIT_MS = 3500L;
    private static final long HANDOFF_DURATION_MS = 850L;
    private static final long FOV_SETTLE_DURATION_MS = 520L;
    private static final long PREVIEW_DURATION_MS = 2200L;

    private static boolean screenOpen;
    private static long openAtMs;
    private static long closeAtMs;
    private static boolean hudHandoffActive;
    private static boolean previewActive;
    private static long previewStartMs;
    private static float displayProgress;
    private static float backdropAlpha = 1.0f;
    private static long lastFrameNanos;

    private WorldJoinProgressHud() {
    }

    public static float computeChunkReadiness(int loadedChunks, int totalChunks, boolean centerLoaded) {
        if (totalChunks <= 0) {
            return 0.0f;
        }
        float raw = clamp01(loadedChunks / (float) totalChunks);
        return centerLoaded ? raw : Math.min(0.18f, raw);
    }

    public static float computeBackdropAlpha(float readiness, long elapsedMs, boolean centerLoaded) {
        if (!centerLoaded && elapsedMs < ANTI_VOID_MAX_WAIT_MS) {
            return 1.0f;
        }
        float fadeT = clamp01((readiness - 0.20f) / (0.88f - 0.20f));
        if (!centerLoaded && elapsedMs >= ANTI_VOID_MAX_WAIT_MS) {
            float fallbackT = clamp01((elapsedMs - ANTI_VOID_MAX_WAIT_MS) / 900.0f);
            fadeT = Math.max(fadeT, fallbackT);
        }
        return 1.0f - smoothstep(fadeT);
    }

    public static float advanceProgress(float current, float target, float dtSeconds, boolean finishing) {
        float clampedTarget = finishing ? 1.0f : clamp01(target);
        float dest = Math.max(current, clampedTarget);
        if (dtSeconds <= 0.0f) {
            return Math.max(0.0f, Math.min(1.0f, current));
        }
        float speed = finishing ? 8.5f : 5.5f;
        float factor = 1.0f - (float) Math.exp(-speed * Math.min(0.05f, dtSeconds));
        float next = current + (dest - current) * factor;
        if (finishing && 1.0f - next < 0.005f) {
            return 1.0f;
        }
        return clamp01(Math.max(current, next));
    }

    public static void onScreenOpen() {
        screenOpen = true;
        hudHandoffActive = false;
        previewActive = false;
        openAtMs = Util.getMillis();
        closeAtMs = 0L;
        displayProgress = 0.05f;
        backdropAlpha = 1.0f;
        lastFrameNanos = 0L;
    }

    public static void onScreenClosed() {
        if (!screenOpen) {
            return;
        }
        screenOpen = false;
        hudHandoffActive = true;
        closeAtMs = Util.getMillis();
        lastFrameNanos = 0L;
    }

    public static void triggerPreview() {
        previewActive = true;
        previewStartMs = Util.getMillis();
        hudHandoffActive = false;
        screenOpen = false;
        displayProgress = 0.06f;
        backdropAlpha = 0.0f;
        lastFrameNanos = 0L;
    }

    public static void reset() {
        screenOpen = false;
        hudHandoffActive = false;
        previewActive = false;
        openAtMs = 0L;
        closeAtMs = 0L;
        previewStartMs = 0L;
        displayProgress = 0.0f;
        backdropAlpha = 1.0f;
        lastFrameNanos = 0L;
    }

    public static void sampleFromScreen(float delta) {
        float dt = computeFrameDelta();
        Minecraft mc = Minecraft.getInstance();
        int loaded = 0;
        boolean centerLoaded = false;

        if (mc.level != null && mc.player != null) {
            ChunkPos center = mc.player.chunkPosition();
            var chunkSource = mc.level.getChunkSource();
            centerLoaded = chunkSource.hasChunk(center.x, center.z);
            for (int dx = -SAMPLE_RADIUS; dx <= SAMPLE_RADIUS; dx++) {
                for (int dz = -SAMPLE_RADIUS; dz <= SAMPLE_RADIUS; dz++) {
                    if (chunkSource.hasChunk(center.x + dx, center.z + dz)) {
                        loaded++;
                    }
                }
            }
        }

        float readiness = computeChunkReadiness(loaded, TOTAL_SAMPLE_CHUNKS, centerLoaded);
        displayProgress = advanceProgress(displayProgress, readiness, dt, false);
        backdropAlpha = computeBackdropAlpha(readiness, Math.max(0L, Util.getMillis() - openAtMs), centerLoaded);
    }

    public static float getCurrentBackdropAlpha() {
        return backdropAlpha;
    }

    public static float getFovOffset() {
        if (!hudHandoffActive) {
            return 0.0f;
        }
        long elapsed = Util.getMillis() - closeAtMs;
        if (elapsed < 0L || elapsed >= FOV_SETTLE_DURATION_MS) {
            return 0.0f;
        }
        float t = elapsed / (float) FOV_SETTLE_DURATION_MS;
        return -1.6f * (1.0f - LoadingFx.easeOutCubic(t));
    }

    public static void renderScreenOverlay(GuiGraphics g, Font font, int w, int h, long nowMs, int ellipsis) {
        float barAlpha = smoothstep(Math.max(0L, nowMs - openAtMs) / 220.0f);
        String label = Component.translatable("loading.world.generating").getString() + ".".repeat(Math.max(0, ellipsis));
        renderTopBar(g, font, w, nowMs, displayProgress, barAlpha, label);
    }

    public static void renderHudOverlay(GuiGraphics g, DeltaTracker delta) {
        if (!hudHandoffActive && !previewActive) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.options.hideGui) {
            return;
        }
        long now = Util.getMillis();
        float dt = computeFrameDelta();
        int w = mc.getWindow().getGuiScaledWidth();
        String label = Component.translatable("loading.world.generating").getString();

        if (hudHandoffActive) {
            long elapsed = now - closeAtMs;
            if (elapsed >= HANDOFF_DURATION_MS) {
                hudHandoffActive = false;
                return;
            }
            displayProgress = advanceProgress(displayProgress, 1.0f, dt, true);
            float fadeOut = elapsed < 480L
                    ? 1.0f
                    : 1.0f - smoothstep((elapsed - 480L) / (float) (HANDOFF_DURATION_MS - 480L));
            renderTopBar(g, mc.font, w, now, displayProgress, fadeOut, label);
            return;
        }

        if (previewActive) {
            long elapsed = now - previewStartMs;
            if (elapsed >= PREVIEW_DURATION_MS) {
                previewActive = false;
                return;
            }
            float t = elapsed / (float) PREVIEW_DURATION_MS;
            float target = clamp01(t / 0.78f);
            displayProgress = advanceProgress(displayProgress, target, dt, t >= 0.78f);
            float alpha = t < 0.12f
                    ? smoothstep(t / 0.12f)
                    : (t > 0.78f ? 1.0f - smoothstep((t - 0.78f) / 0.22f) : 1.0f);
            renderTopBar(g, mc.font, w, now, displayProgress, alpha, label);
        }
    }

    public static void renderTopBar(GuiGraphics g, Font font, int screenWidth, long nowMs,
            float progress, float alpha, String label) {
        if (alpha <= 0.01f) {
            return;
        }
        int barWidth = Mth.clamp(screenWidth / 3, 180, 260);
        int x = (screenWidth - barWidth) / 2;
        int y = 16;
        int boxH = 26;

        // 顶部半透明黑金悬浮星轨胶囊
        g.fill(x - 1, y - 1, x + barWidth + 1, y + boxH + 1, LoadingFx.withAlpha(0xD4AF37, 0.42f * alpha));
        g.fill(x, y, x + barWidth, y + boxH, LoadingFx.withAlpha(0x120E09, 0.78f * alpha));

        int pct = Mth.clamp(Math.round(progress * 100.0f), 0, 100);
        String pctText = pct + "%";
        g.drawString(font, label, x + 8, y + 5, LoadingFx.withAlpha(0xEFE3C8, 0.92f * alpha), false);
        g.drawString(font, pctText, x + barWidth - 8 - font.width(pctText), y + 5,
                LoadingFx.withAlpha(0xD4AF37, 0.95f * alpha), false);

        LoadingFx.drawRail(g, x + 8, x + barWidth - 8, y + 18, progress, alpha);
    }

    private static float computeFrameDelta() {
        long nowNanos = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : Math.max(0.0f, Math.min(0.05f, (nowNanos - lastFrameNanos) / 1_000_000_000.0f));
        lastFrameNanos = nowNanos;
        return dt;
    }

    private static float clamp01(float v) {
        return Math.max(0.0f, Math.min(1.0f, v));
    }

    private static float smoothstep(float t) {
        float x = clamp01(t);
        return x * x * (3.0f - 2.0f * x);
    }
}
