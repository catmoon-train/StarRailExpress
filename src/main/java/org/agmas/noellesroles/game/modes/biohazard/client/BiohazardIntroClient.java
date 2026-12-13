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
                float pulse = 0.5F + 0.5F * Mth.sin(now * 0.012F);
                int alpha = (int) (35 + pulse * 55);
                int col = (alpha << 24) | 0x991119;
                int border = 14;
                g.fill(0, 0, width, border, col);
                g.fill(0, height - border, width, height, col);
                g.fill(0, border, border, height - border, col);
                g.fill(width - border, border, width, height - border, col);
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
        }
    }
}
