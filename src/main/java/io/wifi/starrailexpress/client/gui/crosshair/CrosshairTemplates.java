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

    private static final int PURE_WHITE = 0xFFFFFFFF;

    private CrosshairTemplates() {
    }

    public static int[] generate(Template template, int requestedSize) {
        int size = CrosshairPixelCanvas.normalizeSize(requestedSize);
        CrosshairPixelCanvas canvas = new CrosshairPixelCanvas(size);
        int c = size / 2;
        int outer = size >= 31 ? 4 : 3;

        switch (template) {
            case STAR_RAIL -> {
                canvas.setPixelRaw(c, c, PURE_WHITE);
                canvas.setPixelRaw(c - 2, c, PURE_WHITE);
                canvas.setPixelRaw(c + 2, c, PURE_WHITE);
                canvas.setPixelRaw(c, c - 2, PURE_WHITE);
                canvas.setPixelRaw(c, c + 2, PURE_WHITE);
            }
            case TACTICAL_CROSS -> {
                for (int d = 2; d <= outer; d++) {
                    canvas.setPixelRaw(c - d, c, PURE_WHITE);
                    canvas.setPixelRaw(c + d, c, PURE_WHITE);
                    canvas.setPixelRaw(c, c - d, PURE_WHITE);
                    canvas.setPixelRaw(c, c + d, PURE_WHITE);
                }
            }
            case CIRCLE_DOT -> {
                canvas.setPixelRaw(c, c, PURE_WHITE);
                int r = size >= 31 ? 4 : 3;
                canvas.drawCircleOutline(c, c, c + r, c, PURE_WHITE, CrosshairPixelCanvas.Symmetry.NONE);
            }
            case SNIPER_RETICLE -> {
                for (int d = 2; d <= outer; d++) {
                    canvas.setPixelRaw(c - d, c, PURE_WHITE);
                    canvas.setPixelRaw(c + d, c, PURE_WHITE);
                    canvas.setPixelRaw(c, c + d, PURE_WHITE);
                }
            }
            case DIAMOND -> {
                int r = size >= 31 ? 3 : 2;
                for (int i = 0; i <= r; i++) {
                    canvas.setPixelRaw(c + i, c - (r - i), PURE_WHITE);
                    canvas.setPixelRaw(c + i, c + (r - i), PURE_WHITE);
                    canvas.setPixelRaw(c - i, c - (r - i), PURE_WHITE);
                    canvas.setPixelRaw(c - i, c + (r - i), PURE_WHITE);
                }
            }
            case CAT_PAW -> {
                canvas.setPixelRaw(c, c, PURE_WHITE);
                for (int dy = -1; dy <= 1; dy++) {
                    canvas.setPixelRaw(c - 3, c + dy, PURE_WHITE);
                    canvas.setPixelRaw(c + 3, c + dy, PURE_WHITE);
                }
                canvas.setPixelRaw(c - 2, c - 1, PURE_WHITE);
                canvas.setPixelRaw(c - 2, c + 1, PURE_WHITE);
                canvas.setPixelRaw(c + 2, c - 1, PURE_WHITE);
                canvas.setPixelRaw(c + 2, c + 1, PURE_WHITE);
            }
        }
        return canvas.copyPixels();
    }
}
