package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.client.gui.anim.GuiAnim;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.settlement.client.SettlementClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/**
 * 玩家从旁观/死亡状态被复活时的轻量醒来演出：
 * 快速坠黑（遮蔽传送与状态切换）-> 短暂全黑 -> 柔和平滑睁眼并伴随轻微暖白醒来光晕。
 */
@Environment(EnvType.CLIENT)
public final class ReviveCinematicClient {

    private static final long FADE_IN_END_MS = 150L;
    private static final long HOLD_BLACK_END_MS = 400L;
    private static final long TOTAL_DURATION_MS = 1350L;

    private static boolean wasSpectatorInGame = false;
    private static boolean active = false;
    private static long startTimeMs = 0L;

    private ReviveCinematicClient() {
    }

    public static void start() {
        DeathCinematicClient.cancel();
        active = true;
        startTimeMs = System.currentTimeMillis();
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && client.level != null) {
            client.level.playLocalSound(
                    client.player.getX(), client.player.getY(), client.player.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.MASTER, 0.45f, 1.25f, false
            );
        }
    }

    public static void cancel() {
        active = false;
    }

    public static void resetState() {
        wasSpectatorInGame = false;
        active = false;
    }

    public static void tick(Minecraft client) {
        if (client.player == null || client.level == null
                || SREClient.gameComponent == null
                || !SREClient.gameComponent.isRunning()
                || SettlementClient.isActive()) {
            resetState();
            return;
        }

        boolean isSpec = GameUtils.isPlayerSpectator(client.player);
        boolean isAliveSurvival = GameUtils.isPlayerAliveAndSurvival(client.player);
        if (wasSpectatorInGame && isAliveSurvival) {
            start();
        }
        wasSpectatorInGame = isSpec;

        if (active && System.currentTimeMillis() - startTimeMs >= TOTAL_DURATION_MS) {
            active = false;
        }
    }

    public static double modifyFov(double currentFov) {
        if (!active) {
            return currentFov;
        }
        long elapsed = Math.max(0L, System.currentTimeMillis() - startTimeMs);
        if (elapsed >= HOLD_BLACK_END_MS && elapsed < TOTAL_DURATION_MS) {
            float t = (elapsed - HOLD_BLACK_END_MS) / (float) (TOTAL_DURATION_MS - HOLD_BLACK_END_MS);
            float ease = 1.0f - GuiAnim.easeOutCubic(t);
            return currentFov + 4.5 * ease;
        }
        return currentFov;
    }

    public static void renderOverlay(GuiGraphics graphics) {
        if (!active) {
            return;
        }
        long elapsed = Math.max(0L, System.currentTimeMillis() - startTimeMs);
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();

        float blackAlpha;
        if (elapsed < FADE_IN_END_MS) {
            float t = elapsed / (float) FADE_IN_END_MS;
            blackAlpha = t * t;
        } else if (elapsed < HOLD_BLACK_END_MS) {
            blackAlpha = 1.0f;
        } else {
            float t = Mth.clamp((elapsed - HOLD_BLACK_END_MS) / (float) (TOTAL_DURATION_MS - HOLD_BLACK_END_MS), 0f, 1f);
            blackAlpha = 1.0f - GuiAnim.easeOutCubic(t);
        }

        int alphaByte = Mth.clamp(Math.round(blackAlpha * 255.0f), 0, 255);
        if (alphaByte > 2) {
            graphics.fill(RenderType.guiOverlay(), 0, 0, w, h, alphaByte << 24);
        }

        // 睁眼初期的轻柔暖白边缘微光
        if (elapsed >= HOLD_BLACK_END_MS && elapsed < 920L) {
            float glowT = (elapsed - HOLD_BLACK_END_MS) / (float) (920L - HOLD_BLACK_END_MS);
            float glowAlpha = (1.0f - glowT) * 0.16f;
            int glowCol = (Mth.clamp(Math.round(glowAlpha * 255.0f), 0, 255) << 24) | 0xFFF2D6;
            int band = Math.max(18, Math.round(h * 0.16f));
            graphics.fillGradient(0, 0, w, band, glowCol, 0x00FFF2D6);
            graphics.fillGradient(0, h - band, w, h, 0x00FFF2D6, glowCol);
        }
    }
}
