package io.wifi.starrailexpress.util.drawing;

/**
 * 画板 16 色调色板与 CIELAB/HSV 感知色差量化工具。
 * 背景白(16)表示未涂色透明底，调色盘白(1)为可识别白色颜料。
 */
public final class DrawingBoardPalette {

    public static final int CANVAS_SIZE = 16;
    public static final int BACKGROUND_WHITE = 16;
    public static final int BACKGROUND_WHITE_COLOR = 0xFFFFFFFF;
    public static final int PALETTE_WHITE = 1;

    public static final int[] PALETTE = {
            0xFF000000, // 0: 黑
            0xFFFFFFFF, // 1: 白
            0xFFFF0000, // 2: 红
            0xFF00FF00, // 3: 绿
            0xFF0000FF, // 4: 蓝
            0xFFFFFF00, // 5: 黄
            0xFFFF00FF, // 6: 品红
            0xFF00FFFF, // 7: 青
            0xFFFF8000, // 8: 橙
            0xFF8000FF, // 9: 紫
            0xFF808080, // 10: 灰
            0xFFC0C0C0, // 11: 浅灰
            0xFF800000, // 12: 深红
            0xFF008000, // 13: 深绿
            0xFF000080, // 14: 深蓝
            0xFF804000, // 15: 棕
    };

    private static final double[][] PALETTE_LAB = new double[PALETTE.length][3];
    private static final double[][] PALETTE_HSV = new double[PALETTE.length][3];
    private static final double[][] PAIR_SIMILARITY = new double[PALETTE.length][PALETTE.length];

    static {
        for (int i = 0; i < PALETTE.length; i++) {
            int argb = PALETTE[i];
            int r = (argb >>> 16) & 0xFF;
            int g = (argb >>> 8) & 0xFF;
            int b = argb & 0xFF;
            rgbToLab(r, g, b, PALETTE_LAB[i]);
            rgbToHsv(r, g, b, PALETTE_HSV[i]);
        }
        for (int i = 0; i < PALETTE.length; i++) {
            for (int j = 0; j < PALETTE.length; j++) {
                if (i == j) {
                    PAIR_SIMILARITY[i][j] = 1.0;
                } else {
                    double dE = labDistance(PALETTE_LAB[i], PALETTE_LAB[j]);
                    double sim = Math.exp(-(dE * dE) / (2.0 * 44.0 * 44.0));
                    if (isAchromatic(i) && isAchromatic(j)) {
                        double dL = Math.abs(PALETTE_LAB[i][0] - PALETTE_LAB[j][0]);
                        sim = Math.max(sim, Math.exp(-(dL * dL) / (2.0 * 52.0 * 52.0)));
                    } else if (isAchromatic(i) != isAchromatic(j)) {
                        sim *= 0.65;
                    }
                    PAIR_SIMILARITY[i][j] = Math.max(0.15, Math.min(1.0, sim));
                }
            }
        }
    }

    private DrawingBoardPalette() {
    }

    public static boolean isAchromatic(int index) {
        return index == 0 || index == 1 || index == 10 || index == 11;
    }

    public static byte[][] createEmptyCanvas() {
        byte[][] canvas = new byte[CANVAS_SIZE][CANVAS_SIZE];
        for (int y = 0; y < CANVAS_SIZE; y++) {
            for (int x = 0; x < CANVAS_SIZE; x++) {
                canvas[y][x] = (byte) BACKGROUND_WHITE;
            }
        }
        return canvas;
    }

    public static byte[][] copyCanvas(byte[][] src) {
        byte[][] copy = createEmptyCanvas();
        if (src == null) {
            return copy;
        }
        int rows = Math.min(CANVAS_SIZE, src.length);
        for (int y = 0; y < rows; y++) {
            if (src[y] != null) {
                int cols = Math.min(CANVAS_SIZE, src[y].length);
                System.arraycopy(src[y], 0, copy[y], 0, cols);
            }
        }
        return copy;
    }

    /**
     * 将 ARGB 像素量化到 0..15 调色板索引，alpha &lt; 48 返回背景白(16)。
     */
    public static int quantizeArgb(int argb) {
        int a = (argb >>> 24) & 0xFF;
        if (a < 48) {
            return BACKGROUND_WHITE;
        }
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        double[] hsv = new double[3];
        rgbToHsv(r, g, b, hsv);
        double h = hsv[0];
        double s = hsv[1];
        double v = hsv[2];

        if (v >= 0.86 && s <= 0.16) {
            return PALETTE_WHITE;
        }
        if (v <= 0.18) {
            return 0;
        }

        double[] lab = new double[3];
        rgbToLab(r, g, b, lab);

        if (s <= 0.15) {
            int[] grays = { 0, 10, 11, 1 };
            int best = 10;
            double bestDist = Double.MAX_VALUE;
            for (int idx : grays) {
                double d = Math.abs(lab[0] - PALETTE_LAB[idx][0]);
                if (d < bestDist) {
                    bestDist = d;
                    best = idx;
                }
            }
            return best;
        }

        int bestIdx = 0;
        double bestScore = Double.MAX_VALUE;
        for (int i = 0; i < PALETTE.length; i++) {
            double dE = labDistance(lab, PALETTE_LAB[i]);
            double candS = PALETTE_HSV[i][1];
            double candH = PALETTE_HSV[i][0];
            double huePenalty = 0.0;
            if (candS < 0.05) {
                huePenalty = 24.0 * s;
            } else {
                double dh = Math.abs(h - candH);
                if (dh > 180.0) {
                    dh = 360.0 - dh;
                }
                huePenalty = (dh / 180.0) * 32.0 * Math.min(1.0, s * 1.4);
            }
            double score = dE + huePenalty;
            if (score < bestScore) {
                bestScore = score;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    public static double colorSimilarityLab(int idxA, int idxB) {
        if (idxA == idxB) {
            return 1.0;
        }
        if (idxA < 0 || idxA >= PALETTE.length || idxB < 0 || idxB >= PALETTE.length) {
            return 0.25;
        }
        return PAIR_SIMILARITY[idxA][idxB];
    }

    public static int getColorArgb(int index) {
        if (index == BACKGROUND_WHITE) {
            return BACKGROUND_WHITE_COLOR;
        }
        if (index >= 0 && index < PALETTE.length) {
            return PALETTE[index];
        }
        return 0xFF000000;
    }

    private static double labDistance(double[] a, double[] b) {
        double dl = a[0] - b[0];
        double da = a[1] - b[1];
        double db = a[2] - b[2];
        return Math.sqrt(dl * dl + da * da + db * db);
    }

    private static void rgbToLab(int r8, int g8, int b8, double[] out) {
        double r = pivotRgb(r8 / 255.0);
        double g = pivotRgb(g8 / 255.0);
        double b = pivotRgb(b8 / 255.0);

        double x = (r * 0.4124564 + g * 0.3575761 + b * 0.1804375) / 0.95047;
        double y = (r * 0.2126729 + g * 0.7151522 + b * 0.0721750);
        double z = (r * 0.0193339 + g * 0.1191920 + b * 0.9503041) / 1.08883;

        double fx = pivotXyz(x);
        double fy = pivotXyz(y);
        double fz = pivotXyz(z);

        out[0] = Math.max(0.0, 116.0 * fy - 16.0);
        out[1] = 500.0 * (fx - fy);
        out[2] = 200.0 * (fy - fz);
    }

    private static double pivotRgb(double n) {
        return n > 0.04045 ? Math.pow((n + 0.055) / 1.055, 2.4) : n / 12.92;
    }

    private static double pivotXyz(double n) {
        return n > 0.008856 ? Math.cbrt(n) : (7.787 * n + 16.0 / 116.0);
    }

    private static void rgbToHsv(int r8, int g8, int b8, double[] out) {
        double r = r8 / 255.0;
        double g = g8 / 255.0;
        double b = b8 / 255.0;
        double max = Math.max(r, Math.max(g, b));
        double min = Math.min(r, Math.min(g, b));
        double delta = max - min;

        double h = 0.0;
        if (delta > 1e-6) {
            if (max == r) {
                h = 60.0 * (((g - b) / delta) % 6.0);
            } else if (max == g) {
                h = 60.0 * (((b - r) / delta) + 2.0);
            } else {
                h = 60.0 * (((r - g) / delta) + 4.0);
            }
            if (h < 0) {
                h += 360.0;
            }
        }
        double s = max <= 1e-6 ? 0.0 : delta / max;
        out[0] = h;
        out[1] = s;
        out[2] = max;
    }
}
