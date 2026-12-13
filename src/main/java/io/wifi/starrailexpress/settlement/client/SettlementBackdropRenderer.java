package io.wifi.starrailexpress.settlement.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;

/** 极简横向人体比例（3.7格高）星穹观景车厢；上方完全隐入暗场黑箱，窗外星光平顺疾驰。 */
final class SettlementBackdropRenderer {
    private SettlementBackdropRenderer() { }

    static final float FLOOR_Y = .025f, FRONT_Z = 3.25f, BACK_Z = 3.65f;
    // 舞台以方块中心为原点，±14 立柱内沿是 ±13.5；覆面必须在内沿前方而非埋进方块。
    static final float INNER_X = 13.25f, NEAR_Z = -14.25f, FAR_Z = 13.8f, CEILING_Y = 12.85f;
    static final float SCREEN_HALF_WIDTH = INNER_X - .18f, SCREEN_HEIGHT = 3.6f;

    private static final int VOID_DARK = 0xFF05070C;
    private static final int FLOOR_DARK = 0xFF070A11, FLOOR_MID = 0xFF0F1520;
    private static final int PANEL_DARK = 0xFF0D1017, PANEL_TOP = 0xFF111620;
    private static final int BRASS_DARK = 0xFF3E3120, BRASS_LINE = 0xFF94743E;
    private static final int SKY_TOP = 0xFF040710, SKY_MID = 0xFF081325, SKY_BOT = 0xFF0E1E38;

    static void render(PoseStack pose, MultiBufferSource buffers, SettlementPresentation.Frame frame) {
        render(pose, buffers, frame, 0f);
    }

    static void render(PoseStack pose, MultiBufferSource buffers, SettlementPresentation.Frame frame, float climaxBoost) {
        VertexConsumer v = buffers.getBuffer(SettlementPaperRenderType.PAPER);
        double t = frame.time();

        // 1. 纯净暗场外壳（车厢檐口 3.72 格以上彻底隐入深黑，消除挑高空旷感）
        wall(pose, v, -INNER_X, -.02f, INNER_X, CEILING_Y, FAR_Z, VOID_DARK);
        sideWall(pose, v, -INNER_X, 0, CEILING_Y, NEAR_Z, FAR_Z, VOID_DARK, true);
        sideWall(pose, v, INNER_X, 0, CEILING_Y, NEAR_Z, FAR_Z, VOID_DARK, false);
        wall(pose, v, -INNER_X, 0, INNER_X, CEILING_Y, NEAR_Z, VOID_DARK);
        quad(pose, v, -INNER_X, CEILING_Y, NEAR_Z, INNER_X, CEILING_Y, NEAR_Z,
                INNER_X, CEILING_Y, FAR_Z, -INNER_X, CEILING_Y, FAR_Z, VOID_DARK);

        // 2. 极简黑曜石镜面地板（仅保留台口单根纤细暗金前沿线，去除地毯与繁复地花）
        quadGrad(pose, v, -INNER_X, FLOOR_Y, NEAR_Z, -INNER_X, FLOOR_Y, FAR_Z,
                0f, FLOOR_Y, FAR_Z, 0f, FLOOR_Y, NEAR_Z, FLOOR_DARK, FLOOR_DARK, FLOOR_MID, FLOOR_MID);
        quadGrad(pose, v, 0f, FLOOR_Y, NEAR_Z, 0f, FLOOR_Y, FAR_Z,
                INNER_X, FLOOR_Y, FAR_Z, INNER_X, FLOOR_Y, NEAR_Z, FLOOR_MID, FLOOR_MID, FLOOR_DARK, FLOOR_DARK);
        for (int side = -1; side <= 1; side += 2) {
            float sx = side * 3.8f;
            quad(pose, v, sx, FLOOR_Y + .010f, NEAR_Z, sx, FLOOR_Y + .010f, 9.8f,
                    sx + .015f, FLOOR_Y + .010f, 9.8f, sx + .015f, FLOOR_Y + .010f, NEAR_Z, 0xFF141B27);
        }
        quad(pose, v, -9.6f, FLOOR_Y + .014f, -2.36f, -9.6f, FLOOR_Y + .014f, -2.33f,
                9.6f, FLOOR_Y + .014f, -2.33f, 9.6f, FLOOR_Y + .014f, -2.36f, BRASS_LINE);

        // 3. 后景人体比例（总高 3.68 格）三联超宽横向观景车窗（z = 9.8，位于尸堆后方）
        wall(pose, v, -INNER_X, .03f, INNER_X, .92f, 9.88f, PANEL_DARK);
        wall(pose, v, -INNER_X, .92f, INNER_X, .955f, 9.82f, BRASS_LINE);
        wall(pose, v, -INNER_X, 3.16f, INNER_X, 3.68f, 9.88f, PANEL_TOP);
        wall(pose, v, -INNER_X, 3.14f, INNER_X, 3.175f, 9.82f, BRASS_LINE);
        wall(pose, v, -INNER_X, 3.66f, INNER_X, 3.69f, 9.82f, BRASS_DARK);

        for (int i = -1; i <= 1; i++) {
            float cx = i * 7.65f;
            float halfW = 3.52f;
            wall(pose, v, cx - halfW - .05f, .955f, cx + halfW + .05f, 3.14f, 9.86f, BRASS_DARK);
            renderStarryCosmos(pose, v, cx - halfW, cx + halfW, .99f, 3.10f, 9.80f, t, i * 19 + 11, climaxBoost);
        }

        // 4. 左右侧壁同高度低矮横向宽窗（y = 0.96 .. 3.14，保持水平延伸感）
        for (int side = -1; side <= 1; side += 2) {
            float sx = side * (INNER_X - .12f);
            float inset = side > 0 ? -.04f : .04f;
            boolean flip = side < 0;
            sideWall(pose, v, sx, .03f, .92f, -9.5f, 9.8f, PANEL_DARK, flip);
            sideWall(pose, v, sx + inset, .92f, .955f, -9.5f, 9.8f, BRASS_LINE, flip);
            sideWall(pose, v, sx, 3.16f, 3.68f, -9.5f, 9.8f, PANEL_TOP, flip);
            sideWall(pose, v, sx + inset, 3.14f, 3.175f, -9.5f, 9.8f, BRASS_LINE, flip);
            for (int k = 0; k < 2; k++) {
                float z0 = k == 0 ? -4.8f : 1.4f;
                float z1 = k == 0 ? .6f : 6.8f;
                sideWall(pose, v, sx + inset, .955f, 3.14f, z0 - .05f, z1 + .05f, BRASS_DARK, flip);
                renderSideStarryCosmos(pose, v, sx + inset * 2f, .99f, 3.10f, z0, z1,
                        t, side * 53 + k * 29, climaxBoost, flip);
            }
        }

        // 5. 近景升降隔断屏风（3 扇宽幅横向车窗，与后景比例一致，彻底去除 11 格碎窗）
        float rise = (float) SettlementPresentation.backdropRise(frame.detail());
        if (rise + SCREEN_HEIGHT > -.05f) {
            wall(pose, v, -SCREEN_HALF_WIDTH - .05f, rise - .02f, SCREEN_HALF_WIDTH + .05f, rise + SCREEN_HEIGHT + .05f,
                    BACK_Z, 0xFF080B11);
            wallGrad(pose, v, -SCREEN_HALF_WIDTH, rise, SCREEN_HALF_WIDTH, rise + SCREEN_HEIGHT,
                    FRONT_Z, PANEL_DARK, PANEL_TOP);
            wall(pose, v, -SCREEN_HALF_WIDTH, rise + .88f, SCREEN_HALF_WIDTH, rise + .915f, FRONT_Z - .03f, BRASS_LINE);
            wall(pose, v, -SCREEN_HALF_WIDTH, rise + 3.12f, SCREEN_HALF_WIDTH, rise + 3.155f, FRONT_Z - .03f, BRASS_LINE);
            for (int i = -1; i <= 1; i++) {
                float cx = i * 7.55f;
                float halfW = 3.45f;
                wall(pose, v, cx - halfW - .05f, rise + .915f, cx + halfW + .05f, rise + 3.12f, FRONT_Z - .06f, BRASS_DARK);
                renderStarryCosmos(pose, v, cx - halfW, cx + halfW, rise + .95f, rise + 3.08f, FRONT_Z - .11f,
                        t, i * 23 + 67, climaxBoost);
            }
        }
    }

    static void renderAtmosphere(PoseStack pose, MultiBufferSource buffers, SettlementPresentation.Frame frame,
                                 double focusX, double focusZ) {
        renderAtmosphere(pose, buffers, frame, focusX, focusZ, 0xF5D99A, 0f);
    }

    /** 克制纯净的地面柔光与低空星尘（去除高空交叉光锥与漫天噪点）。 */
    static void renderAtmosphere(PoseStack pose, MultiBufferSource buffers, SettlementPresentation.Frame frame,
                                 double focusX, double focusZ, int accentRgb, float climaxBoost) {
        VertexConsumer glow = buffers.getBuffer(SettlementPaperRenderType.GLOW);
        double t = frame.time();
        int accent = accentRgb & 0xFFFFFF;

        float floorY = FLOOR_Y + .020f;
        for (int layer = 0; layer < 5; layer++) {
            float frac = 1.0f - layer / 5.0f;
            float rx = 4.2f * frac + 0.6f;
            float rz = 2.3f * frac + 0.4f;
            int alpha = Math.round(5 + layer * 3.5f);
            int innerCol = (alpha << 24) | 0xF0D59C;
            int outerCol = 0x00F0D59C;
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI / 12.0, b = (i + 1) * Math.PI / 12.0;
                quadColors(pose, glow,
                        0f, floorY, .1f, innerCol,
                        (float) (Math.cos(a) * rx), floorY, .1f + (float) (Math.sin(a) * rz), outerCol,
                        (float) (Math.cos(b) * rx), floorY, .1f + (float) (Math.sin(b) * rz), outerCol,
                        0f, floorY, .1f, innerCol);
            }
        }

        float fx = (float) focusX, fz = (float) focusZ, fy = FLOOR_Y + .024f;
        int ringRgb = climaxBoost > 0.15f ? accent : 0xE2BE78;
        for (int i = 0; i < 20; i++) {
            double a = i * Math.PI / 10.0, b = (i + 1) * Math.PI / 10.0;
            float rIn = .48f, rOut = .96f;
            quadColors(pose, glow,
                    fx + (float) Math.cos(a) * rIn, fy, fz + (float) Math.sin(a) * rIn, (0x24 << 24) | ringRgb,
                    fx + (float) Math.cos(a) * rOut, fy, fz + (float) Math.sin(a) * rOut, ringRgb,
                    fx + (float) Math.cos(b) * rOut, fy, fz + (float) Math.sin(b) * rOut, ringRgb,
                    fx + (float) Math.cos(b) * rIn, fy, fz + (float) Math.sin(b) * rIn, (0x24 << 24) | ringRgb);
        }

        // 仅保留 14 颗低空（0.3..2.7格）缓慢漂浮微粒，保持画面静谧干净
        for (int i = 0; i < 14; i++) {
            double seed = i * 1.6180339;
            float px = (float) (Math.sin(seed * 3.1 + t * 0.010) * 6.4);
            float py = (float) (0.30 + ((i * 0.37 + t * 0.016) % 2.45));
            float pz = (float) (-1.1 + (i % 6) * 0.72);
            float pulse = 0.4f + 0.6f * (float) Math.sin(t * 0.09 + i);
            int alpha = Mth.clamp(Math.round(pulse * 85.0f), 12, 95);
            int col = (alpha << 24) | 0xF2D594;
            float s = 0.018f;
            quad(pose, glow, px - s, py, pz, px, py + s, pz, px + s, py, pz, px, py - s, pz, col);
        }
    }

    /** 克制干净的夜空：少量精细微星闪烁 + 4 道纤细修长的水平疾驰星丝。 */
    private static void renderStarryCosmos(PoseStack pose, VertexConsumer v,
                                           float minX, float maxX, float minY, float maxY, float z,
                                           double time, int seed, float climaxBoost) {
        float winW = maxX - minX, winH = maxY - minY;
        if (winW <= .1f || winH <= .1f) return;
        float midY = minY + winH * .46f;
        wallGrad(pose, v, minX, midY, maxX, maxY, z, SKY_MID, SKY_TOP);
        wallGrad(pose, v, minX, minY, maxX, midY, z, SKY_BOT, SKY_MID);
        float zStar = z - .012f;
        float zStreak = z - .022f;

        for (int i = 0; i < 10; i++) {
            int h = Math.abs(seed * 37 + i * 101);
            float u = (float) (((h % 997) / 997.0 + time * 0.004 * (1 + (i % 2) * 0.5)) % 1.0);
            float vf = ((h * 19) % 883) / 883.0f;
            float sx = minX + 0.10f + u * (winW - 0.20f);
            float sy = minY + 0.10f + vf * (winH - 0.20f);
            float twinkle = 0.40f + 0.60f * (float) Math.sin(time * (0.10 + (i % 4) * 0.03) + h);
            int baseRgb = (i % 4 == 0) ? 0xFFF5E2B8 : 0xFFEEF4FF;
            int starCol = lerpColor(sy > midY ? SKY_TOP : SKY_MID, baseRgb, twinkle * .85f);
            float r = (i % 5 == 0) ? 0.030f : 0.018f;
            if (sx - r > minX && sx + r < maxX && sy - r > minY && sy + r < maxY) {
                wall(pose, v, sx - r, sy - r, sx + r, sy + r, zStar, starCol);
            }
        }

        float boost = 1.0f + climaxBoost * 0.45f;
        for (int s = 0; s < 4; s++) {
            float speed = (0.22f + s * 0.11f) * boost;
            float phase = (float) ((time * speed + seed * 0.23 + s * 0.31) % 1.0);
            if (phase < 0f) phase += 1.0f;
            float headX = minX + phase * winW;
            float len = Math.min(1.35f + (s % 2) * 0.65f, headX - minX);
            if (len < 0.10f) continue;
            float tailX = headX - len;
            float ly = minY + 0.22f + ((Math.abs(seed * 5 + s * 13)) % 9) * ((winH - 0.44f) / 8.0f);
            float h = s == 0 ? 0.026f : 0.018f;
            int headCol = (s == 2) ? 0xFFF5DEAA : 0xFFDCEEFF;
            int tailCol = ly > midY ? SKY_TOP : SKY_MID;
            quadColors(pose, v,
                    tailX, ly, zStreak, tailCol,
                    tailX, ly + h, zStreak, tailCol,
                    headX, ly + h, zStreak, headCol,
                    headX, ly, zStreak, headCol);
        }
    }

    private static void renderSideStarryCosmos(PoseStack pose, VertexConsumer v, float x,
                                               float minY, float maxY, float minZ, float maxZ,
                                               double time, int seed, float climaxBoost, boolean flip) {
        float winD = maxZ - minZ, winH = maxY - minY;
        if (winD <= .1f || winH <= .1f) return;
        float midY = minY + winH * .46f;
        sideWallGrad(pose, v, x, midY, maxY, minZ, maxZ, SKY_MID, SKY_TOP);
        sideWallGrad(pose, v, x, minY, midY, minZ, maxZ, SKY_BOT, SKY_MID);
        float xOff = flip ? x + .018f : x - .018f;
        for (int i = 0; i < 6; i++) {
            int h = Math.abs(seed * 23 + i * 71);
            float u = (float) (((h % 751) / 751.0 + time * 0.005) % 1.0);
            float vf = ((h * 13) % 613) / 613.0f;
            float sz = minZ + 0.10f + u * (winD - 0.20f);
            float sy = minY + 0.14f + vf * (winH - 0.28f);
            float r = 0.020f;
            sideWall(pose, v, xOff, sy - r, sy + r, sz - r, sz + r, 0xFFDCE8F8, flip);
        }
        float boost = 1.0f + climaxBoost * 0.45f;
        for (int s = 0; s < 3; s++) {
            float speed = (0.26f + s * 0.14f) * boost;
            float phase = (float) ((time * speed + seed * 0.19 + s * 0.37) % 1.0);
            if (phase < 0f) phase += 1.0f;
            float headZ = minZ + phase * winD;
            float len = Math.min(1.10f, headZ - minZ);
            if (len < 0.10f) continue;
            float tailZ = headZ - len;
            float ly = minY + 0.25f + ((Math.abs(seed * 7 + s * 11)) % 7) * ((winH - 0.50f) / 6.0f);
            float h = 0.020f;
            quadColors(pose, v,
                    xOff, ly, tailZ, SKY_MID,
                    xOff, ly + h, tailZ, SKY_MID,
                    xOff, ly + h, headZ, 0xFFD8ECFF,
                    xOff, ly, headZ, 0xFFD8ECFF);
        }
    }

    /** 深色车厢地板的椭圆接触软影。 */
    static void shadow(PoseStack pose, MultiBufferSource buffers, double x, double z, double height, boolean physical) {
        if (height > 2.5) return;
        VertexConsumer v = buffers.getBuffer(RenderType.debugQuads());
        float fade = (float) (1 - SettlementPresentation.clamp(height / 3, 0, 1));
        for (int layer = 0; layer < 5; layer++) {
            double rx = (physical ? .68 : .48) * (1 - layer * .13);
            double rz = (physical ? .34 : .26) * (1 - layer * .13);
            int color = ((int) (fade * (16 + layer * 6)) << 24) | 0x040509;
            float y = FLOOR_Y + .05f + layer * .006f;
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8, b = (i + 1) * Math.PI / 8;
                quad(pose, v, (float) x, y, (float) z,
                        (float) (x + Math.cos(a) * rx), y, (float) (z + Math.sin(a) * rz),
                        (float) (x + Math.cos(b) * rx), y, (float) (z + Math.sin(b) * rz),
                        (float) x, y, (float) z, color);
            }
        }
    }

    private static int lerpColor(int a, int b, float t) {
        int ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
        int br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        return 0xFF000000 | (Math.round(ar + (br - ar) * t) << 16)
                | (Math.round(ag + (bg - ag) * t) << 8)
                | Math.round(ab + (bb - ab) * t);
    }

    private static void wall(PoseStack p, VertexConsumer v, float x0, float y0, float x1, float y1, float z, int color) {
        quad(p, v, x0, y0, z, x0, y1, z, x1, y1, z, x1, y0, z, color);
    }

    private static void wallGrad(PoseStack p, VertexConsumer v, float x0, float y0, float x1, float y1, float z,
                                 int botCol, int topCol) {
        quadGrad(p, v, x0, y0, z, x0, y1, z, x1, y1, z, x1, y0, z, botCol, topCol, topCol, botCol);
    }

    private static void sideWall(PoseStack p, VertexConsumer v, float x, float y0, float y1, float z0, float z1,
                                 int color, boolean flip) {
        if (flip) quad(p, v, x, y0, z0, x, y1, z0, x, y1, z1, x, y0, z1, color);
        else quad(p, v, x, y0, z1, x, y1, z1, x, y1, z0, x, y0, z0, color);
    }

    private static void sideWallGrad(PoseStack p, VertexConsumer v, float x, float y0, float y1, float z0, float z1,
                                     int botCol, int topCol) {
        quadGrad(p, v, x, y0, z0, x, y1, z0, x, y1, z1, x, y0, z1, botCol, topCol, topCol, botCol);
    }

    private static void quad(PoseStack p, VertexConsumer v, float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3, int color) {
        quadColors(p, v, x0, y0, z0, color, x1, y1, z1, color, x2, y2, z2, color, x3, y3, z3, color);
    }

    private static void quadGrad(PoseStack p, VertexConsumer v, float x0, float y0, float z0, float x1, float y1, float z1,
                                 float x2, float y2, float z2, float x3, float y3, float z3,
                                 int c0, int c1, int c2, int c3) {
        quadColors(p, v, x0, y0, z0, c0, x1, y1, z1, c1, x2, y2, z2, c2, x3, y3, z3, c3);
    }

    private static void quadColors(PoseStack p, VertexConsumer v,
                                   float x0, float y0, float z0, int c0,
                                   float x1, float y1, float z1, int c1,
                                   float x2, float y2, float z2, int c2,
                                   float x3, float y3, float z3, int c3) {
        var mat = p.last().pose();
        v.addVertex(mat, x0, y0, z0).setColor(c0);
        v.addVertex(mat, x1, y1, z1).setColor(c1);
        v.addVertex(mat, x2, y2, z2).setColor(c2);
        v.addVertex(mat, x3, y3, z3).setColor(c3);
    }
}
