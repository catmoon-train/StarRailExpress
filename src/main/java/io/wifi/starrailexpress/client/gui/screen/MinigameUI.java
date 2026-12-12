/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * 任务点小游戏共用的绘制工具（黄铜 HUD 风格）：面板、次级卡片、按钮、进度条、圆形、缓动等。
 */
public final class MinigameUI {

    private MinigameUI() {
    }

    // 统一配色（对齐 SRETheme 黄铜 HUD 色板，保留旧常量名以兼容既有调用）
    public static final int GOLD = SRETheme.GOLD;
    public static final int TITLE = SRETheme.TITLE;
    public static final int BODY = SRETheme.BODY;
    public static final int BORDER = SRETheme.BORDER;
    public static final int CARD_BORDER = SRETheme.CARD_BORDER;
    public static final int CARD = SRETheme.CARD_BG;
    public static final int SUB_CARD = SRETheme.SURFACE_BOTTOM_ALT;
    public static final int AMBER = SRETheme.AMBER;

    public static final int WHITE = SRETheme.BODY;
    public static final int MUTED = SRETheme.MUTED;
    public static final int GREEN = SRETheme.GREEN;
    public static final int RED = SRETheme.RED;
    public static final int YELLOW = SRETheme.AMBER;
    public static final int BLUE = SRETheme.BLUE;
    public static final int PANEL = SRETheme.SURFACE_TOP;
    public static final int PANEL_DARK = SRETheme.SURFACE_BOTTOM_ALT;
    public static final int HEADER = SRETheme.SURFACE_BOTTOM_ALT;
    public static final int HEADER_LO = SRETheme.SURFACE_BOTTOM_ALT;

    /** 深暖黑全屏压暗遮罩。 */
    public static void dim(GuiGraphics g, int width, int height) {
        g.fillGradient(0, 0, width, height, 0xCC120E0B, 0xD80A0806);
    }

    /** 圆角实心矩形。唯一实现在 {@link UiSurface#roundRect}。 */
    public static void roundRect(GuiGraphics g, int x1, int y1, int x2, int y2, int r, int color) {
        UiSurface.roundRect(g, x1, y1, x2, y2, r, color);
    }

    /** 圆角描边（仅绘制周边一圈，不覆盖内部）。唯一实现在 {@link UiSurface#roundBorder}。 */
    public static void roundBorder(GuiGraphics g, int x1, int y1, int x2, int y2, int r, int thickness, int color) {
        UiSurface.roundBorder(g, x1, y1, x2, y2, r, thickness, color);
    }

    /** 保留签名以兼容旧调用；扁平黄铜 HUD 风格不再绘制外阴影。 */
    public static void shadow(GuiGraphics g, int x1, int y1, int x2, int y2, int r) {
    }

    /** 绘制带简洁顶栏的扁平圆角面板，返回标题栏高度。 */
    public static int panel(GuiGraphics g, int x1, int y1, int x2, int y2, int header) {
        int w = x2 - x1;
        int h = y2 - y1;
        if (w <= 0 || h <= 0) {
            return header;
        }
        UiSurface.panel(g, x1, y1, w, h);
        if (header > 0 && w > 2 && h > 2) {
            int hEnd = Math.min(y2 - 1, y1 + header);
            int hH = hEnd - (y1 + 1);
            if (hH > 0) {
                int r = Math.max(0, UiSurface.RADIUS_CARD - 1);
                if (hH >= r * 2 && r > 0) {
                    UiSurface.roundRect(g, x1 + 1, y1 + 1, x2 - 1, hEnd, r, HEADER);
                    g.fill(x1 + 1, Math.max(y1 + 1, hEnd - r), x2 - 1, hEnd, HEADER);
                } else {
                    g.fill(x1 + UiSurface.RADIUS_CARD, y1 + 1, x2 - UiSurface.RADIUS_CARD, hEnd, HEADER);
                }
                if (hEnd < y2 - 1) {
                    UiSurface.divider(g, x1 + 1, hEnd, w - 2);
                }
                UiSurface.roundBorder(g, x1, y1, x2, y2, UiSurface.RADIUS_CARD, 1, BORDER);
            }
        }
        return header;
    }

    /** 次级暗底卡片（SURFACE_BOTTOM_ALT + 1px 暗铜描边）。 */
    public static void subCard(GuiGraphics g, int x1, int y1, int x2, int y2) {
        UiSurface.card(g, x1, y1, x2 - x1, y2 - y1, SUB_CARD, CARD_BORDER);
    }

    /** 黄铜 HUD 风格按钮卡片（委托给 {@link UiSurface#buttonCard}）。 */
    public static void button(GuiGraphics g, int x1, int y1, int x2, int y2, boolean hovered, boolean active) {
        int fill = !active ? SUB_CARD : (hovered ? SRETheme.CARD_BG_HOVER : CARD);
        int border = !active ? CARD_BORDER : (hovered ? GOLD : BORDER);
        UiSurface.buttonCard(g, x1, y1, x2 - x1, y2 - y1, fill, border, active && hovered ? 1.0F : 0.0F, active);
    }

    /** 1px 行分隔线（委托给 {@link UiSurface#divider}）。 */
    public static void divider(GuiGraphics g, int x, int y, int w) {
        UiSurface.divider(g, x, y, w);
    }

    /** 小型微圆角徽标/标签框。 */
    public static void badge(GuiGraphics g, int x1, int y1, int x2, int y2, int fill, int border) {
        UiSurface.card(g, x1, y1, x2 - x1, y2 - y1, fill, border, UiSurface.RADIUS_CHIP);
    }

    public static void filledCircle(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int y = -r; y <= r; y++) {
            int half = (int) Math.sqrt((double) r * r - (double) y * y);
            g.fill(cx - half, cy + y, cx + half + 1, cy + y + 1, color);
        }
    }

    public static void ring(GuiGraphics g, int cx, int cy, int r, int thickness, int color) {
        for (int y = -r; y <= r; y++) {
            int outer = (int) Math.sqrt((double) r * r - (double) y * y);
            int innerR = Math.max(0, r - thickness);
            int inner = Math.abs(y) <= innerR ? (int) Math.sqrt((double) innerR * innerR - (double) y * y) : -1;
            if (inner < 0) {
                g.fill(cx - outer, cy + y, cx + outer + 1, cy + y + 1, color);
            } else {
                g.fill(cx - outer, cy + y, cx - inner, cy + y + 1, color);
                g.fill(cx + inner + 1, cy + y, cx + outer + 1, cy + y + 1, color);
            }
        }
    }

    /** 扁平暗槽进度条（1px 暗铜边框 + 填充条）。 */
    public static void progressBar(GuiGraphics g, int x, int y, int w, int h, float value, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int r = Math.min(UiSurface.RADIUS_ROW, h / 2);
        UiSurface.card(g, x, y, w, h, SUB_CARD, CARD_BORDER, r);
        int innerW = w - 2;
        int innerH = h - 2;
        int fill = Math.round(innerW * Mth.clamp(value, 0f, 1f));
        if (fill > 0 && innerH > 0) {
            int fillR = Math.min(Math.max(0, r - 1), Math.min(fill / 2, innerH / 2));
            UiSurface.roundRect(g, x + 1, y + 1, x + 1 + fill, y + 1 + innerH, fillR, color);
        }
    }

    public static float easeOut(float t) {
        t = Mth.clamp(t, 0f, 1f);
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    /** 0~1 之间的呼吸脉冲，speed 越大越快。 */
    public static float pulse(float time, float speed) {
        return 0.5f + 0.5f * (float) Math.sin(time * speed);
    }

    public static int withAlpha(int color, float alpha) {
        int a = Mth.clamp((int) (alpha * 255), 0, 255);
        return (a << 24) | (color & 0xFFFFFF);
    }

    public static int lerpColor(int a, int b, float t) {
        t = Mth.clamp(t, 0f, 1f);
        int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int ra = (int) (aa + (ba - aa) * t);
        int rr = (int) (ar + (br - ar) * t);
        int rg = (int) (ag + (bg - ag) * t);
        int rb = (int) (ab + (bb - ab) * t);
        return (ra << 24) | (rr << 16) | (rg << 8) | rb;
    }
}
