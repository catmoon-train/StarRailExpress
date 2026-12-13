package io.wifi.starrailexpress.client.gui.crosshair;

/**
 * 自由手绘准星内置精选预设模板（支持 15/21/31 奇数网格自动比例适配）。
 */
public final class CrosshairTemplates {
    public enum Template {
        STAR_RAIL("gui.crosshair.template.star_rail"),
        TACTICAL_CROSS("gui.crosshair.template.tactical_cross"),
        CIRCLE_DOT("gui.crosshair.template.circle_dot"),
        SNIPER_RETICLE("gui.crosshair.template.sniper"),
        DIAMOND("gui.crosshair.template.diamond"),
        CAT_PAW("gui.crosshair.template.cat_paw");

        private final String translationKey;

        Template(String translationKey) {
            this.translationKey = translationKey;
        }

        public String displayName() {
            return CrosshairI18n.get(this.translationKey);
        }
    }

    private static final int WARM_WHITE = 0xFFF4EDE0;
    private static final int BRASS = 0xFFD9A441;
    private static final int BRASS_BRIGHT = 0xFFF0C878;
    private static final int PAW_PINK = 0xFFFFB2C4;

    private CrosshairTemplates() {
    }

    public static int[] generate(Template template, int requestedSize) {
        int size = CrosshairPixelCanvas.normalizeSize(requestedSize);
        CrosshairPixelCanvas canvas = new CrosshairPixelCanvas(size);
        int c = size / 2;
        int span = size >= 31 ? 7 : (size >= 21 ? 5 : 4);

        switch (template) {
            case STAR_RAIL -> {
                canvas.setPixelRaw(c, c, WARM_WHITE);
                int inner = 2;
                int outer = span;
                for (int d = inner; d <= outer; d++) {
                    int col = d == outer ? BRASS_BRIGHT : BRASS;
                    canvas.setPixelRaw(c - d, c, col);
                    canvas.setPixelRaw(c + d, c, col);
                    canvas.setPixelRaw(c, c - d, col);
                    canvas.setPixelRaw(c, c + d, col);
                }
                int diag = outer - 1;
                canvas.setPixelRaw(c - diag, c - diag, 0xD8F0C878);
                canvas.setPixelRaw(c + diag, c - diag, 0xD8F0C878);
                canvas.setPixelRaw(c - diag, c + diag, 0xD8F0C878);
                canvas.setPixelRaw(c + diag, c + diag, 0xD8F0C878);
            }
            case TACTICAL_CROSS -> {
                canvas.setPixelRaw(c, c, WARM_WHITE);
                for (int d = 2; d <= span; d++) {
                    int col = d == span ? BRASS_BRIGHT : WARM_WHITE;
                    canvas.setPixelRaw(c - d, c, col);
                    canvas.setPixelRaw(c + d, c, col);
                    canvas.setPixelRaw(c, c - d, col);
                    canvas.setPixelRaw(c, c + d, col);
                }
            }
            case CIRCLE_DOT -> {
                canvas.setPixelRaw(c, c, WARM_WHITE);
                int r = size >= 31 ? 6 : (size >= 21 ? 4 : 3);
                canvas.drawCircleOutline(c, c, c + r, c, BRASS_BRIGHT, CrosshairPixelCanvas.Symmetry.NONE);
            }
            case SNIPER_RETICLE -> {
                canvas.setPixelRaw(c, c, 0xFFE86A6A);
                int maxArm = size / 2 - 1;
                for (int d = 2; d <= maxArm; d++) {
                    int col = (d % 2 == 0) ? WARM_WHITE : 0xB0F4EDE0;
                    canvas.setPixelRaw(c - d, c, col);
                    canvas.setPixelRaw(c + d, c, col);
                    canvas.setPixelRaw(c, c + d, col);
                    if (d >= 3 && d % 2 == 1 && d < maxArm) {
                        canvas.setPixelRaw(c, c + d - 1, BRASS);
                    }
                }
                canvas.setPixelRaw(c - 1, c + 3, BRASS_BRIGHT);
                canvas.setPixelRaw(c + 1, c + 3, BRASS_BRIGHT);
            }
            case DIAMOND -> {
                canvas.setPixelRaw(c, c, WARM_WHITE);
                int r = size >= 31 ? 6 : (size >= 21 ? 4 : 3);
                for (int i = 0; i <= r; i++) {
                    int col = (i == 0 || i == r) ? BRASS_BRIGHT : WARM_WHITE;
                    canvas.setPixelRaw(c + i, c - (r - i), col);
                    canvas.setPixelRaw(c + i, c + (r - i), col);
                    canvas.setPixelRaw(c - i, c - (r - i), col);
                    canvas.setPixelRaw(c - i, c + (r - i), col);
                }
            }
            case CAT_PAW -> {
                // 中心准点保留在肉垫中心便于实战瞄准
                for (int dy = 1; dy <= 2; dy++) {
                    for (int dx = -2; dx <= 2; dx++) {
                        if (Math.abs(dx) == 2 && dy == 1) continue;
                        canvas.setPixelRaw(c + dx, c + dy, PAW_PINK);
                    }
                }
                canvas.setPixelRaw(c, c, WARM_WHITE);
                // 四个小猫爪趾头
                canvas.setPixelRaw(c - 3, c - 1, PAW_PINK);
                canvas.setPixelRaw(c - 3, c - 2, PAW_PINK);
                canvas.setPixelRaw(c - 1, c - 3, PAW_PINK);
                canvas.setPixelRaw(c - 1, c - 4, PAW_PINK);
                canvas.setPixelRaw(c + 1, c - 3, PAW_PINK);
                canvas.setPixelRaw(c + 1, c - 4, PAW_PINK);
                canvas.setPixelRaw(c + 3, c - 1, PAW_PINK);
                canvas.setPixelRaw(c + 3, c - 2, PAW_PINK);
            }
        }
        return canvas.copyPixels();
    }
}
