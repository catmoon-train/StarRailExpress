package io.wifi.starrailexpress.client.gui;

/** HUD、工作台预览与手绘导入共用同一套整数像素坐标，矩形右、下边界不含。 */
public final class CrosshairGeometry {
    private static final int RADIUS = 3;

    @FunctionalInterface
    public interface Fill {
        void rect(int x0, int y0, int x1, int y1, int color);
    }

    private CrosshairGeometry() {
    }

    public static void solidCross(Fill fill, int x, int y, int color) {
        // 三段互不重叠，冲刺淡出或自定义半透明颜色时中心也不会更亮。
        fill.rect(x - RADIUS, y, x + RADIUS + 1, y + 1, color);
        fill.rect(x, y - RADIUS, x + 1, y, color);
        fill.rect(x, y + 1, x + 1, y + RADIUS + 1, color);
    }

    static void focus(Fill fill, int x, int y, int color, float expand, float weight) {
        // 活体只显示四个对角定位点；可交互目标进一步收拢，逐渐补齐四个折角。
        int alpha = Math.round((color >>> 24) * weight * 0.8f);
        if (alpha < 3) {
            return;
        }
        int r = 6 - Math.round(3 * Math.min(1.0f, expand));
        float combat = DynamicCrosshairState.COMBAT_EXPAND;
        float fold = Math.clamp((expand - combat) / (1 - combat), 0.0f, 1.0f);
        int corner = (alpha << 24) | (color & 0xFFFFFF);
        int edge = (Math.round(alpha * fold) << 24) | (color & 0xFFFFFF);
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dy = -1; dy <= 1; dy += 2) {
                int px = x + dx * r;
                int py = y + dy * r;
                fill.rect(px, py, px + 1, py + 1, corner);
                if ((edge >>> 24) > 0) {
                    fill.rect(px - dx, py, px - dx + 1, py + 1, edge);
                    fill.rect(px, py - dy, px + 1, py - dy + 1, edge);
                }
            }
        }
    }

    static void cooldown(Fill fill, int cx, int cy, float charge, float alpha) {
        // 只渲染攻击恢复进度；蓄满后不因瞄准活体而额外画短线。
        if (charge >= 1.0f || !Float.isFinite(charge)) {
            return;
        }
        int barWidth = 14;
        int left = cx - barWidth / 2;
        int top = cy + 8;
        int width = Math.round(charge * barWidth);
        fill.rect(left - 1, top - 1, left + barWidth + 1, top + 2, (Math.round(0x78 * alpha) << 24) | 0x080A10);
        fill.rect(left, top, left + barWidth, top + 1, (Math.round(0x88 * alpha) << 24) | 0x3A342C);
        if (width > 0) {
            fill.rect(left, top, left + width, top + 1, (Math.round(0xE8 * alpha) << 24) | 0xFFFFFF);
        }
    }
}
