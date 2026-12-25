package org.agmas.noellesroles.game.modes.biohazard.client;

import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;

@Environment(EnvType.CLIENT)
public final class BiohazardIntroClient {
    private static byte activeCue = -1;
    private static long cueStartMs = 0L;
    private static long cueDurationMs = 0L;

    private BiohazardIntroClient() {}

    public static void onIntroCue(BiohazardPayloads.BioIntroCueS2CPayload pkt) {
        activeCue = pkt.cueKind();
        cueStartMs = System.currentTimeMillis();
        cueDurationMs = Math.max(800L, pkt.durationTicks() * 50L);
    }

    public static void reset() {
        activeCue = -1;
        cueDurationMs = 0L;
    }

    // 用同一批顶点平滑插值暗角，边缘连续，四角加深；中心区域完全透明。
    private static void drawWarning(GuiGraphics g, int w, int h, int peak) {
        var vertices = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        var matrix = g.pose().last().pose();
        int steps = 20;
        for (int row = 0; row < steps; row++) {
            float y0 = (float) row / steps;
            float y1 = (float) (row + 1) / steps;
            for (int col = 0; col < steps; col++) {
                if (row >= 5 && row < 15 && col >= 5 && col < 15) continue;
                float x0 = (float) col / steps;
                float x1 = (float) (col + 1) / steps;
                vertices.addVertex(matrix, x0 * w, y0 * h, 0).setColor(edgeColor(x0, y0, peak));
                vertices.addVertex(matrix, x0 * w, y1 * h, 0).setColor(edgeColor(x0, y1, peak));
                vertices.addVertex(matrix, x1 * w, y1 * h, 0).setColor(edgeColor(x1, y1, peak));
                vertices.addVertex(matrix, x1 * w, y0 * h, 0).setColor(edgeColor(x1, y0, peak));
            }
        }
    }

    private static int edgeColor(float x, float y, int peak) {
        float u = Math.max(0, Math.abs(x * 2 - 1) * 2 - 1);
        float v = Math.max(0, Math.abs(y * 2 - 1) * 2 - 1);
        float intensity = (u * u * u + v * v * v) * 0.5F;
        return (Math.round(peak * intensity) << 24) | 0xB20F26;
    }

    public static void render(GuiGraphics g, int width, int height) {
        long now = System.currentTimeMillis();
        if (BiohazardClientState.isActive()) {
            // 潜伏倒计时最后 5s 或猩红停电脉冲：屏幕边缘暗红警示脉动
            boolean heartWarn = BiohazardClientState.phase() == 1
                    && BiohazardClientState.personalTimerSeconds() > 0
                    && BiohazardClientState.personalTimerSeconds() <= 5;
            Minecraft mc = Minecraft.getInstance();
            boolean lowHpDanger = mc.player != null && GameUtils.isPlayerAliveAndSurvival(mc.player)
                    && DreamHealthComponent.KEY.get(mc.player).currentHealth() <= 22
                    && SREArmorPlayerComponent.KEY.get(mc.player).getAllArmorCount() == 0;
            if (heartWarn || BiohazardClientState.isBlackoutPulse() || lowHpDanger) {
                float phase = (now % 900L) / 900.0F;
                float beat = 0.5F - 0.5F * Mth.cos(phase * Mth.TWO_PI);
                int alpha = Math.round((lowHpDanger ? 88 : 62) + beat * beat * 64);
                drawWarning(g, width, height, alpha);
            }
        }

        if (activeCue < 0 || cueDurationMs <= 0L) {
            return;
        }
        long age = now - cueStartMs;
        if (age >= cueDurationMs) {
            activeCue = -1;
            return;
        }
        float t = (float) age / (float) cueDurationMs;
        float fade = t < 0.15F ? (t / 0.15F) : (t > 0.80F ? (1.0F - t) / 0.20F : 1.0F);
        Font font = Minecraft.getInstance().font;

        if (activeCue == BiohazardPayloads.BioIntroCueS2CPayload.CUE_OPENING) {
            int barH = Math.round(height * 0.11F * Math.min(1.0F, fade * 1.2F));
            g.fill(0, 0, width, barH, 0xE8090B0E);
            g.fill(0, height - barH, width, height, 0xE8090B0E);
            int titleAlpha = (int) (255 * fade);
            if (titleAlpha > 8) {
                Component title = Component.translatable("biohazard.intro.opening.title");
                Component sub = Component.translatable("biohazard.intro.opening.sub");
                g.drawCenteredString(font, title, width / 2, (int) (height * 0.20F), (titleAlpha << 24) | 0x38E8C6);
                g.drawCenteredString(font, sub, width / 2, (int) (height * 0.20F) + 14, (titleAlpha << 24) | 0xD8DEE9);
            }
        } else if (activeCue == BiohazardPayloads.BioIntroCueS2CPayload.CUE_OUTBREAK) {
            int flashAlpha = (int) (75 * Math.max(0.0F, 1.0F - t * 2.2F));
            if (flashAlpha > 4) {
                g.fill(0, 0, width, height, (flashAlpha << 24) | 0xA81018);
            }
            int ta = (int) (255 * fade);
            if (ta > 8) {
                Component title = Component.translatable("biohazard.intro.outbreak.title");
                Component sub = Component.translatable("biohazard.intro.outbreak.sub");
                g.drawCenteredString(font, title, width / 2, height / 4, (ta << 24) | 0xFF4D4D);
                g.drawCenteredString(font, sub, width / 2, height / 4 + 14, (ta << 24) | 0xFFD6A5);
            }
        } else if (activeCue == BiohazardPayloads.BioIntroCueS2CPayload.CUE_HUNTER_AWAKEN) {
            int flashAlpha = (int) (55 * Math.max(0.0F, 1.0F - t * 2.0F));
            if (flashAlpha > 4) {
                g.fill(0, 0, width, height, (flashAlpha << 24) | 0x20C9B5);
            }
            int ta = (int) (255 * fade);
            if (ta > 8) {
                Component title = Component.translatable("biohazard.intro.hunter.title");
                Component sub = Component.translatable("biohazard.intro.hunter.sub");
                g.drawCenteredString(font, title, width / 2, height / 4, (ta << 24) | 0x38E8C6);
                g.drawCenteredString(font, sub, width / 2, height / 4 + 14, (ta << 24) | 0xD8DEE9);
            }
        } else if (activeCue == BiohazardPayloads.BioIntroCueS2CPayload.CUE_COMMANDO_AWAKEN) {
            int flashAlpha = (int) (60 * Math.max(0.0F, 1.0F - t * 2.0F));
            if (flashAlpha > 4) {
                g.fill(0, 0, width, height, (flashAlpha << 24) | 0xE5A93B);
            }
            int ta = (int) (255 * fade);
            if (ta > 8) {
                Component title = Component.translatable("biohazard.intro.commando.title");
                Component sub = Component.translatable("biohazard.intro.commando.sub");
                g.drawCenteredString(font, title, width / 2, height / 4, (ta << 24) | 0xFFD166);
                g.drawCenteredString(font, sub, width / 2, height / 4 + 14, (ta << 24) | 0xFFF1CC);
            }
        } else if (activeCue == BiohazardPayloads.BioIntroCueS2CPayload.CUE_ARMOR_HERO_AWAKEN) {
            int flashAlpha = (int) (65 * Math.max(0.0F, 1.0F - t * 2.0F));
            if (flashAlpha > 4) {
                g.fill(0, 0, width, height, (flashAlpha << 24) | 0xFF8C00);
            }
            int ta = (int) (255 * fade);
            if (ta > 8) {
                Component title = Component.translatable("biohazard.intro.armor_hero.title");
                Component sub = Component.translatable("biohazard.intro.armor_hero.sub");
                g.drawCenteredString(font, title, width / 2, height / 4, (ta << 24) | 0xFFBA42);
                g.drawCenteredString(font, sub, width / 2, height / 4 + 14, (ta << 24) | 0xFFF3CC);
            }
        }
    }
}
