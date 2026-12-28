package io.wifi.starrailexpress.content.vote.client;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.content.vote.client.SpringVoteLayout.Box;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** 新春纳福：江景等比裁切，春联、横批和斗方独立排版。 */
public final class SpringFestival {
    static final int CREAM = 0xFFFFF1D9, GOLD = 0xFFFFD188, BRASS = 0xFFD0A36A, INK = 0xFF102434;
    static final int MIST = 0xFFD0E4E5, LACQUER = 0xFF9B3325;
    private static final ResourceLocation RIVER = art("river");
    static final ResourceLocation GLOW = art("glow");
    private static final ResourceLocation LEFT = art("couplet_left");
    private static final ResourceLocation RIGHT = art("couplet_right");
    private static final ResourceLocation FORTUNE = art("fortune");
    private static final ResourceLocation SKY_LAMP = art("sky_lamp");
    private static final ResourceLocation FIREWORKS = art("fireworks");
    private static final ResourceLocation TITLE = art("title");

    private SpringFestival() {}

    static ResourceLocation art(String name) {
        return ResourceLocation.fromNamespaceAndPath("starrailexpress", "textures/gui/vote/spring/" + name + ".png");
    }

    static void sprite(GuiGraphics g, ResourceLocation texture, int x, int y, int w, int h, int tw, int th) {
        RenderSystem.enableBlend();
        g.blit(texture, x, y, w, h, 0, 0, tw, th, tw, th);
        RenderSystem.disableBlend();
    }

    public static void backdrop(GuiGraphics g, int w, int h, float seconds, boolean finale) {
        backdrop(g, w, h, seconds, finale, 1);
    }

    static void backdrop(GuiGraphics g, int w, int h, float seconds, boolean finale, float opacity) {
        int sw = Math.min(2048, Math.round(864F * w / h));
        int sh = Math.min(864, Math.round(2048F * h / w));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1, 1, 1, opacity);
        g.blit(RIVER, 0, 0, w, h, (2048 - sw) / 2, (864 - sh) / 2, sw, sh, 2048, 864);
        int d = Math.min(w / 4, h * 2 / 5);
        burst(g, w * 23 / 100, h * 14 / 100, d * 3 / 4, seconds + .18F, 0);
        burst(g, w * 77 / 100, h * 13 / 100, d * 2 / 3, seconds + 3.38F, 1);
        if (finale) {
            burst(g, w / 4, h * 2 / 5, d, seconds + 1, 1);
            burst(g, w * 3 / 4, h / 3, d, seconds + 2.75F, 0);
        }
        int header = SpringVoteLayout.header(h);
        RenderSystem.enableBlend();
        try {
            for (int i = 0; i < 13; i++) {
                float t = (seconds * (.028F + i % 4 * .005F) + i * .618F) % 1;
                int x = Math.round((.03F + (i * 43 % 93) * .01F) * w + 9 * Mth.sin(seconds * .36F + i));
                int y = Math.round(h * (.63F - t * .7F));
                int size = Math.max(6, h * (3 + i % 4) / 100);
                float fade = Math.min(1, t * 10);
                if (Math.abs(x + size / 2 - w / 2) < titleWidth(w, header) / 2 + size) {
                    if (y <= header) continue;
                    fade *= Math.min(1F, (y - header) / (float) size);
                }
                RenderSystem.setShaderColor(1, 1, 1, fade * .78F * opacity);
                g.blit(SKY_LAMP, x, y, size, size * 21 / 16, 0, 0, 64, 84, 64, 84);
            }
        } finally {
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
        }
        g.fillGradient(0, h * 2 / 3, w, h, 0x000B101A, VoteFlowFrame.withAlpha(0xFF0B101A, Math.round(165 * opacity)));
    }

    private static void burst(GuiGraphics g, int x, int y, int size, float seconds, int kind) {
        int frame = (int) (seconds % 4.6F * 10);
        if (frame >= 16) return;
        RenderSystem.enableBlend();
        g.blit(FIREWORKS, x - size / 2, y - size / 2, size, size, frame % 8 * 192,
                (kind * 2 + frame / 8) * 192, 192, 192, 1536, 768);
        RenderSystem.disableBlend();
    }

    static int titleWidth(int width, int header) {
        return Math.min(width - 174, header * 7 / 2);
    }

    static void fortune(GuiGraphics g, int cx, int cy, int size) {
        sprite(g, FORTUNE, cx - size / 2, cy - size / 2, size, size, 224, 224);
    }

    private static void decoration(GuiGraphics g, Box b, ResourceLocation scroll, boolean full) {
        if (full) {
            sprite(g, scroll, b.x(), b.y(), b.w(), b.h(), 160, 1280);
        } else {
            fortune(g, b.cx(), b.cy(), b.w());
        }
    }

    public static void header(GuiGraphics g, Font font, int width, int height, String stage, int seconds) {
        var decor = SpringVoteLayout.decorations(width, height);
        decoration(g, decor.left(), LEFT, decor.couplets());
        decoration(g, decor.right(), RIGHT, decor.couplets());
        int h = SpringVoteLayout.header(height);
        int titleW = titleWidth(width, h), titleH = titleW * 13 / 72;
        int cx = width / 2, cy = h - Math.max(8, h / 7);
        sprite(g, TITLE, cx - titleW / 2, (cy - titleH) / 2, titleW, titleH, 1152, 208);
        Component label = Component.translatable("gui.sre.spring." + stage);
        float scale = Math.clamp(h / 82F, 1, 1.28F);
        int span = Math.min(width / 3, (int) (font.width(label) * scale / 2) + 10);
        int room = decor.couplets() ? width / 2 : decor.right().x() - cx - 4;
        flourish(g, cx, cy, span, Math.clamp(room - span, 0, 34));
        text(g, font, label, cx, cy, span * 2 - 8, scale, CREAM, true);
        if (seconds >= 0) {
            Component time = Component.translatable("gui.sre.vote_flow.time", seconds);
            int w = Math.min(76, font.width(time) + 18);
            g.fillGradient(7, 6, 7 + w, 25, 0xDE091A2A, 0xAC0A2134);
            g.fill(7, 7, 9, 24, seconds <= 10 ? 0xFFFF7252 : BRASS);
            text(g, font, time, 8 + w / 2, 15, w - 9, 1, seconds <= 10 ? 0xFFFF8870 : GOLD, false);
        }
    }

    static void text(GuiGraphics g, Font font, Component label, int cx, int cy, int maxWidth, float scale, int color, boolean shadow) {
        int length = font.width(label);
        scale = Math.min(scale, maxWidth / (float) Math.max(1, length));
        g.pose().pushPose();
        g.pose().translate(cx, cy - 4 * scale, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, label, -length / 2, 0, color, shadow);
        g.pose().popPose();
    }

    static void diamond(GuiGraphics g, int x, int y, int r, int color) {
        for (int i = -r; i <= r; i++) {
            int half = r - Math.abs(i);
            g.fill(x - half, y + i, x + half + 1, y + i + 1, color);
        }
    }

    static void flourish(GuiGraphics g, int cx, int cy, int span, int length) {
        for (int sign = -1; sign <= 1; sign += 2) {
            int x = cx + sign * span;
            g.fill(x, cy, x + sign * length, cy + 1, 0x99E9C990);
            diamond(g, x, cy, 2, GOLD);
        }
    }

    static void arrow(GuiGraphics g, Box b, int sign, int mouseX, int mouseY) {
        boolean hover = b.contains(mouseX, mouseY);
        int cx = b.cx(), cy = b.cy();
        diamond(g, cx, cy, Math.min(b.h() / 2, 11), hover ? 0xFFB33827 : 0xE108192A);
        for (int i = -4; i <= 4; i++) {
            int x = cx + sign * (2 - Math.abs(i));
            g.fill(x - 1, cy + i, x + 1, cy + i + 1, hover ? CREAM : GOLD);
        }
    }
}
