package io.wifi.starrailexpress.settlement.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;

/** 午夜星穹列车暗场聚光灯剧场；立体车厢骨架与星海疾驰观景窗全为客户端合批几何。 */
final class SettlementBackdropRenderer {
    private SettlementBackdropRenderer() { }

    static final float FLOOR_Y = .025f, FRONT_Z = 3.25f, BACK_Z = 3.65f;
    // 舞台以方块中心为原点，±14 立柱内沿是 ±13.5；覆面必须在内沿前方而非埋进方块。
    static final float INNER_X = 13.25f, NEAR_Z = -14.25f, FAR_Z = 13.8f, CEILING_Y = 12.85f;
    static final float SCREEN_HALF_WIDTH = INNER_X - .18f, SCREEN_HEIGHT = 3.6f;

    private static final int WALL_TOP = 0xFF05070D, WALL_BOT = 0xFF0A0F19, CEILING_COL = 0xFF060911;
    private static final int FLOOR_DARK = 0xFF0A0E16, FLOOR_MID = 0xFF151C2A;
    private static final int WALNUT_DARK = 0xFF191213, WALNUT_MID = 0xFF261A19;
    private static final int BRASS_DARK = 0xFF473724, BRASS_LINE = 0xFFA47E43, CRIMSON_TRIM = 0xFF96253C;
    private static final int SKY_TOP = 0xFF050A18, SKY_MID = 0xFF0B1B38, SKY_BOT = 0xFF162E54;

    static void render(PoseStack pose, MultiBufferSource buffers, SettlementPresentation.Frame frame) {
        render(pose, buffers, frame, 0f);
    }

    static void render(PoseStack pose, MultiBufferSource buffers, SettlementPresentation.Frame frame, float climaxBoost) {
        VertexConsumer v = buffers.getBuffer(SettlementPaperRenderType.PAPER);
        double t = frame.time();

        // 1. 午夜黑蓝暗场外壳（四壁纵向渐变 + 深空顶棚与纵横钢梁）
        wallGrad(pose, v, -INNER_X, -.02f, INNER_X, CEILING_Y, FAR_Z, WALL_BOT, WALL_TOP);
        sideWallGrad(pose, v, -INNER_X, 0, CEILING_Y, NEAR_Z, FAR_Z, WALL_BOT, WALL_TOP);
        sideWallGrad(pose, v, INNER_X, 0, CEILING_Y, FAR_Z, NEAR_Z, WALL_BOT, WALL_TOP);
        wallGrad(pose, v, -INNER_X, 0, INNER_X, CEILING_Y, NEAR_Z, WALL_BOT, WALL_TOP);
        quad(pose, v, -INNER_X, CEILING_Y, NEAR_Z, INNER_X, CEILING_Y, NEAR_Z,
                INNER_X, CEILING_Y, FAR_Z, -INNER_X, CEILING_Y, FAR_Z, CEILING_COL);
        for (int z = -10; z <= 10; z += 4) {
            quad(pose, v, -INNER_X, CEILING_Y - .04f, z - .18f, INNER_X, CEILING_Y - .04f, z - .18f,
                    INNER_X, CEILING_Y - .04f, z + .18f, -INNER_X, CEILING_Y - .04f, z + .18f, 0xFF141B29);
        }

        // 2. 抛光黑曜石车厢地板 + 星穹双轨金线 + 黄铜星盘地花 + 暗绯红毯
        quadGrad(pose, v, -INNER_X, FLOOR_Y, NEAR_Z, -INNER_X, FLOOR_Y, FAR_Z,
                0f, FLOOR_Y, FAR_Z, 0f, FLOOR_Y, NEAR_Z, FLOOR_DARK, FLOOR_DARK, FLOOR_MID, FLOOR_MID);
        quadGrad(pose, v, 0f, FLOOR_Y, NEAR_Z, 0f, FLOOR_Y, FAR_Z,
                INNER_X, FLOOR_Y, FAR_Z, INNER_X, FLOOR_Y, NEAR_Z, FLOOR_MID, FLOOR_MID, FLOOR_DARK, FLOOR_DARK);
        for (int i = -5; i <= 5; i++) {
            float x = i * 2.3f;
            int seamCol = (i == -2 || i == 2) ? 0xFF4F3D23 : 0xFF1A2231;
            quad(pose, v, x, FLOOR_Y + .012f, NEAR_Z, x, FLOOR_Y + .012f, FAR_Z,
                    x + .018f, FLOOR_Y + .012f, FAR_Z, x + .018f, FLOOR_Y + .012f, NEAR_Z, seamCol);
        }
        // 纵向双星轨金线（引导纵深视线）
        for (int side = -1; side <= 1; side += 2) {
            float rx = side * 2.45f;
            quad(pose, v, rx - .04f, FLOOR_Y + .014f, NEAR_Z, rx - .04f, FLOOR_Y + .014f, 10.6f,
                    rx + .04f, FLOOR_Y + .014f, 10.6f, rx + .04f, FLOOR_Y + .014f, NEAR_Z, BRASS_DARK);
            quad(pose, v, rx - .015f, FLOOR_Y + .016f, NEAR_Z, rx - .015f, FLOOR_Y + .016f, 10.6f,
                    rx + .015f, FLOOR_Y + .016f, 10.6f, rx + .015f, FLOOR_Y + .016f, NEAR_Z, BRASS_LINE);
        }
        // 舞台中轴红毯 + 中央黄铜星盘罗盘地花
        quad(pose, v, -1.65f, FLOOR_Y + .015f, -3.5f, -1.65f, FLOOR_Y + .015f, 3.1f,
                1.65f, FLOOR_Y + .015f, 3.1f, 1.65f, FLOOR_Y + .015f, -3.5f, 0xFF210D14);
        quad(pose, v, -1.69f, FLOOR_Y + .017f, -3.5f, -1.69f, FLOOR_Y + .017f, 3.1f,
                -1.65f, FLOOR_Y + .017f, 3.1f, -1.65f, FLOOR_Y + .017f, -3.5f, 0xFF7B6032);
        quad(pose, v, 1.65f, FLOOR_Y + .017f, -3.5f, 1.65f, FLOOR_Y + .017f, 3.1f,
                1.69f, FLOOR_Y + .017f, 3.1f, 1.69f, FLOOR_Y + .017f, -3.5f, 0xFF7B6032);
        renderFloorAstrolabe(pose, v, 0f, .25f, FLOOR_Y + .020f);

        // 3. 三道立体胡桃木与黄铜车厢拱肋 + 侧翼低矮黄铜护栏（消除场景空旷感）
        for (float az : new float[]{-2.6f, 2.85f, 8.9f}) {
            renderCarriageArch(pose, v, az);
        }
        for (int side = -1; side <= 1; side += 2) {
            float x0 = side > 0 ? 7.8f : -12.4f;
            float x1 = side > 0 ? 12.4f : -7.8f;
            wall(pose, v, x0, FLOOR_Y, x1, .16f, 2.45f, WALNUT_DARK);
            wall(pose, v, x0, .74f, x1, .81f, 2.45f, BRASS_LINE);
            wall(pose, v, x0, .42f, x1, .46f, 2.45f, BRASS_DARK);
            for (float px = x0 + .25f; px <= x1 - .2f; px += 1.45f) {
                wall(pose, v, px - .05f, FLOOR_Y, px + .05f, .86f, 2.42f, BRASS_DARK);
                wall(pose, v, px - .07f, .84f, px + .07f, .94f, 2.40f, BRASS_LINE);
            }
        }

        // 4. 后方胡桃木护墙、五联拱顶全景星海车窗与高侧天窗（z = 9.4..11.5，位于尸堆后方）
        wall(pose, v, -INNER_X, .04f, INNER_X, 1.06f, 11.45f, WALNUT_DARK);
        wall(pose, v, -INNER_X, 1.06f, INNER_X, 1.14f, 11.35f, BRASS_LINE);
        wall(pose, v, -INNER_X, 6.38f, INNER_X, 6.74f, 11.35f, WALNUT_MID);
        wall(pose, v, -INNER_X, 6.36f, INNER_X, 6.44f, 11.30f, BRASS_LINE);
        wall(pose, v, -INNER_X, 8.86f, INNER_X, 9.02f, 11.30f, BRASS_DARK);
        wall(pose, v, -11.8f, 6.50f, -7.8f, 6.60f, 11.24f, CRIMSON_TRIM);
        wall(pose, v, 7.8f, 6.50f, 11.8f, 6.60f, 11.24f, CRIMSON_TRIM);

        for (int i = -2; i <= 2; i++) {
            float cx = i * 4.55f;
            // 主观景巨窗
            wall(pose, v, cx - 2.04f, 1.14f, cx + 2.04f, 6.36f, 11.38f, BRASS_DARK);
            wall(pose, v, cx - 1.96f, 1.22f, cx + 1.96f, 6.28f, 11.34f, 0xFF182234);
            renderStarryCosmos(pose, v, cx - 1.90f, cx + 1.90f, 1.26f, 6.24f, 11.30f, t, i * 17 + 3, climaxBoost);
            // 细窗棂与拱肩点缀
            wall(pose, v, cx - .025f, 1.26f, cx + .025f, 6.24f, 11.24f, 0xFF28201B);
            wall(pose, v, cx - 1.90f, 4.72f, cx + 1.90f, 4.77f, 11.24f, 0xFF2E261F);
            // 上层高侧星穹天窗带
            wall(pose, v, cx - 2.04f, 6.74f, cx + 2.04f, 8.86f, 11.38f, BRASS_DARK);
            renderStarryCosmos(pose, v, cx - 1.90f, cx + 1.90f, 6.84f, 8.76f, 11.30f, t, i * 29 + 71, climaxBoost);
        }

        // 5. 左右车厢侧壁观景窗（X 恒定平面，展示侧向疾驰星轨）
        for (int side = -1; side <= 1; side += 2) {
            float sx = side * (INNER_X - .14f);
            float inset = side > 0 ? -.05f : .05f;
            sideWall(pose, v, sx, .04f, 1.12f, -10.5f, 10.5f, WALNUT_DARK, side < 0);
            sideWall(pose, v, sx + inset, 1.12f, 1.20f, -10.5f, 10.5f, BRASS_LINE, side < 0);
            sideWall(pose, v, sx + inset, 5.46f, 5.56f, -10.5f, 10.5f, BRASS_LINE, side < 0);
            for (int k = -2; k <= 2; k++) {
                float cz = k * 3.1f;
                sideWall(pose, v, sx + inset, 1.20f, 5.46f, cz - 1.32f, cz + 1.32f, BRASS_DARK, side < 0);
                renderSideStarryCosmos(pose, v, sx + inset * 2f, 1.28f, 5.38f, cz - 1.24f, cz + 1.24f,
                        t, side * 100 + k * 19, climaxBoost, side < 0);
            }
        }

        // 6. 近景升降黑金列车隔断屏风（保留 BACK_Z 与 FRONT_Z 真实层距，窗内同步绘星海）
        float rise = (float) SettlementPresentation.backdropRise(frame.detail());
        if (rise + SCREEN_HEIGHT > -.05f) {
            wall(pose, v, -SCREEN_HALF_WIDTH - .05f, rise - .02f, SCREEN_HALF_WIDTH + .05f, rise + SCREEN_HEIGHT + .05f,
                    BACK_Z, 0xFF0C1018);
            wallGrad(pose, v, -SCREEN_HALF_WIDTH, rise, SCREEN_HALF_WIDTH, rise + SCREEN_HEIGHT,
                    FRONT_Z, 0xFF141116, 0xFF1D171D);
            wall(pose, v, -SCREEN_HALF_WIDTH, rise + .26f, SCREEN_HALF_WIDTH, rise + .31f, FRONT_Z - .04f, BRASS_LINE);
            wall(pose, v, -SCREEN_HALF_WIDTH, rise + 3.29f, SCREEN_HALF_WIDTH, rise + 3.35f, FRONT_Z - .04f, BRASS_LINE);
            for (int i = -5; i <= 5; i++) {
                float x = i * 2.34f;
                wall(pose, v, x - 1.07f, rise + 1.37f, x + 1.07f, rise + 3.05f, FRONT_Z - .07f, BRASS_DARK);
                renderStarryCosmos(pose, v, x - 1.01f, x + 1.01f, rise + 1.43f, rise + 2.99f, FRONT_Z - .13f,
                        t, i * 13 + 50, climaxBoost);
                wall(pose, v, x - .015f, rise + 1.43f, x + .015f, rise + 2.99f, FRONT_Z - .18f, 0xFF28211C);
            }
            wall(pose, v, -3.2f, rise + 3.29f, 3.2f, rise + 3.36f, FRONT_Z - .09f, CRIMSON_TRIM);
        }
    }

    static void renderAtmosphere(PoseStack pose, MultiBufferSource buffers, SettlementPresentation.Frame frame,
                                 double focusX, double focusZ) {
        renderAtmosphere(pose, buffers, frame, focusX, focusZ, 0xF5D99A, 0f);
    }

    /** 半透明剧场氛围层：地面追光池、星海极光、体积光束与主题星尘（写入 GLOW 层，不写深度）。 */
    static void renderAtmosphere(PoseStack pose, MultiBufferSource buffers, SettlementPresentation.Frame frame,
                                 double focusX, double focusZ, int accentRgb, float climaxBoost) {
        VertexConsumer glow = buffers.getBuffer(SettlementPaperRenderType.GLOW);
        double t = frame.time();
        int accent = accentRgb & 0xFFFFFF;

        // 1. 中央主舞台暖香槟金地面光池
        float floorY = FLOOR_Y + .024f;
        for (int layer = 0; layer < 6; layer++) {
            float frac = 1.0f - layer / 6.0f;
            float rx = 4.6f * frac + 0.65f;
            float rz = 2.65f * frac + 0.45f;
            int alpha = Math.round(7 + layer * 4.5f);
            int innerCol = (alpha << 24) | 0xF5D99A;
            int outerCol = 0x00F5D99A;
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI / 12.0;
                double b = (i + 1) * Math.PI / 12.0;
                quadColors(pose, glow,
                        0f, floorY, .2f, innerCol,
                        (float) (Math.cos(a) * rx), floorY, .2f + (float) (Math.sin(a) * rz), outerCol,
                        (float) (Math.cos(b) * rx), floorY, .2f + (float) (Math.sin(b) * rz), outerCol,
                        0f, floorY, .2f, innerCol);
            }
        }

        // 2. 当前焦点人物脚下双层追光环
        float fx = (float) focusX;
        float fz = (float) focusZ;
        float fy = FLOOR_Y + .028f;
        int ringRgb = climaxBoost > 0.1f ? accent : 0xE8C27A;
        for (int i = 0; i < 20; i++) {
            double a = i * Math.PI / 10.0;
            double b = (i + 1) * Math.PI / 10.0;
            float rIn = .52f, rOut = 1.15f;
            quadColors(pose, glow,
                    fx + (float) Math.cos(a) * rIn, fy, fz + (float) Math.sin(a) * rIn, (0x36 << 24) | ringRgb,
                    fx + (float) Math.cos(a) * rOut, fy, fz + (float) Math.sin(a) * rOut, ringRgb,
                    fx + (float) Math.cos(b) * rOut, fy, fz + (float) Math.sin(b) * rOut, ringRgb,
                    fx + (float) Math.cos(b) * rIn, fy, fz + (float) Math.sin(b) * rIn, (0x36 << 24) | ringRgb);
        }

        // 3. 戏剧顶光体积追光束（高潮时两侧光束染入模板主题色，与 2D 漫画无缝融合）
        drawLightBeam(pose, glow, 0f, 11.8f, .1f, fx * .45f, .08f, fz * .45f, .44f, 2.65f,
                Math.round(22 + climaxBoost * 10), 0xF6E3BA);
        int sideRgb = climaxBoost > 0.05f ? accent : 0xB8D4F8;
        int sideAlpha = Math.round(12 + climaxBoost * 16);
        drawLightBeam(pose, glow, -4.8f, 11.8f, .6f, -2.7f, .08f, .4f, .30f, 1.95f, sideAlpha, sideRgb);
        drawLightBeam(pose, glow, 4.8f, 11.8f, .6f, 2.7f, .08f, .4f, .30f, 1.95f, sideAlpha, sideRgb);

        // 4. 后方观景窗星海极光晕（柔和光幕增强立体景深）
        int auroraTop = (Math.round(14 + climaxBoost * 16) << 24) | (climaxBoost > .2f ? accent : 0x5E9AE6);
        int auroraBot = 0x00183058;
        quadColors(pose, glow, -11.5f, 1.6f, 11.12f, auroraBot, -11.5f, 6.1f, 11.12f, auroraTop,
                11.5f, 6.1f, 11.12f, auroraTop, 11.5f, 1.6f, 11.12f, auroraBot);

        // 5. 飘浮星尘与金烬微粒（确定性轨道）
        for (int i = 0; i < 55; i++) {
            double seed = i * 1.6180339;
            float px = (float) (Math.sin(seed * 3.7 + t * 0.015) * 8.4);
            float py = (float) (0.35 + ((i * 0.41 + t * 0.028) % 6.2));
            float pz = (float) (-1.5 + (i % 9) * 0.85 + Math.cos(seed * 2.1 + t * 0.012) * 0.55);
            float pulse = 0.45f + 0.55f * (float) Math.sin(t * 0.13 + i);
            int alpha = Mth.clamp(Math.round(pulse * (120.0f + climaxBoost * 45.0f)), 18, 170);
            int rgb = (i % 4 == 0 && climaxBoost > 0.05f) ? accent : (i % 5 == 0 ? 0x93C8FF : 0xF5CF7E);
            int col = (alpha << 24) | rgb;
            float s = 0.024f + (i % 3) * 0.009f;
            quad(pose, glow, px - s, py, pz, px, py + s, pz, px + s, py, pz, px, py - s, pz, col);
        }
    }

    private static void renderFloorAstrolabe(PoseStack pose, VertexConsumer v, float cx, float cz, float y) {
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12.0;
            double b = (i + 1) * Math.PI / 12.0;
            ringSeg(pose, v, cx, cz, y, 2.02f, 2.12f, a, b, BRASS_LINE);
            ringSeg(pose, v, cx, cz, y, 1.24f, 1.31f, a, b, BRASS_DARK);
        }
        // 十字四角星芒指针
        quad(pose, v, cx - 2.35f, y, cz - .03f, cx - 2.35f, y, cz + .03f, cx + 2.35f, y, cz + .03f, cx + 2.35f, y, cz - .03f, BRASS_DARK);
        quad(pose, v, cx - .03f, y, cz - 2.35f, cx - .03f, y, cz + 2.35f, cx + .03f, y, cz + 2.35f, cx + .03f, y, cz - 2.35f, BRASS_DARK);
        quad(pose, v, cx - .16f, y + .002f, cz, cx, y + .002f, cz + .16f, cx + .16f, y + .002f, cz, cx, y + .002f, cz - .16f, BRASS_LINE);
    }

    private static void ringSeg(PoseStack pose, VertexConsumer v, float cx, float cz, float y,
                                float r0, float r1, double a, double b, int col) {
        quad(pose, v,
                cx + (float) Math.cos(a) * r0, y, cz + (float) Math.sin(a) * r0,
                cx + (float) Math.cos(a) * r1, y, cz + (float) Math.sin(a) * r1,
                cx + (float) Math.cos(b) * r1, y, cz + (float) Math.sin(b) * r1,
                cx + (float) Math.cos(b) * r0, y, cz + (float) Math.sin(b) * r0, col);
    }

    private static void renderCarriageArch(PoseStack pose, VertexConsumer v, float z) {
        float xOuter = INNER_X - .06f;
        float xInner = INNER_X - .56f;
        for (int side = -1; side <= 1; side += 2) {
            float xa = side > 0 ? xInner : -xOuter;
            float xb = side > 0 ? xOuter : -xInner;
            wall(pose, v, xa, FLOOR_Y, xb, 8.6f, z, WALNUT_MID);
            wall(pose, v, xa, 1.14f, xb, 1.24f, z - (side > 0 ? .03f : .03f), BRASS_LINE);
            wall(pose, v, xa, 6.32f, xb, 6.42f, z - .03f, BRASS_LINE);
            float trimX0 = side > 0 ? xInner : -xInner - .06f;
            float trimX1 = side > 0 ? xInner + .06f : -xInner;
            wall(pose, v, trimX0, .2f, trimX1, 8.6f, z - .02f, BRASS_DARK);
            // 顶部折线拱肩连接顶棚横梁
            float kneeX = side > 0 ? 7.8f : -7.8f;
            quad(pose, v,
                    xa, 8.6f, z,
                    xb, 8.6f, z,
                    kneeX + (side > 0 ? .48f : -.48f), CEILING_Y - .08f, z,
                    kneeX, CEILING_Y - .58f, z, WALNUT_DARK);
        }
        wall(pose, v, -8.2f, CEILING_Y - .56f, 8.2f, CEILING_Y - .06f, z, WALNUT_DARK);
        wall(pose, v, -8.2f, CEILING_Y - .60f, 8.2f, CEILING_Y - .52f, z - .02f, BRASS_LINE);
    }

    private static void drawLightBeam(PoseStack pose, VertexConsumer glow,
                                      float topX, float topY, float topZ,
                                      float botX, float botY, float botZ,
                                      float topW, float botW, int topAlpha, int rgb) {
        int topCol = (topAlpha << 24) | (rgb & 0xFFFFFF);
        int botCol = rgb & 0xFFFFFF;
        quadColors(pose, glow,
                topX - topW, topY, topZ, topCol,
                topX + topW, topY, topZ, topCol,
                botX + botW, botY, botZ, botCol,
                botX - botW, botY, botZ, botCol);
        quadColors(pose, glow,
                topX, topY, topZ - topW, topCol,
                topX, topY, topZ + topW, topCol,
                botX, botY, botZ + botW, botCol,
                botX, botY, botZ - botW, botCol);
    }

    /** 后窗/屏风内的三层星空夜景：深空星云渐变 + 闪烁星光点缀 + 高速疾驰流光星轨。 */
    private static void renderStarryCosmos(PoseStack pose, VertexConsumer v,
                                         float minX, float maxX, float minY, float maxY, float z,
                                         double time, int seed, float climaxBoost) {
        float winW = maxX - minX, winH = maxY - minY;
        if (winW <= .1f || winH <= .1f) return;
        float midY = minY + winH * .48f;
        wallGrad(pose, v, minX, midY, maxX, maxY, z, SKY_MID, SKY_TOP);
        wallGrad(pose, v, minX, minY, maxX, midY, z, SKY_BOT, SKY_MID);
        float zStar = z - .012f;
        float zStreak = z - .024f;

        // 1. 闪烁星光点缀（冰白、星青、香槟金）
        for (int i = 0; i < 18; i++) {
            int h = Math.abs(seed * 31 + i * 97);
            float u = (float) (((h % 997) / 997.0 + time * 0.008 * (1 + (i % 3) * 0.4)) % 1.0);
            float vf = ((h * 17) % 883) / 883.0f;
            float sx = minX + 0.06f + u * (winW - 0.12f);
            float sy = minY + 0.08f + vf * (winH - 0.16f);
            float twinkle = 0.45f + 0.55f * (float) Math.sin(time * (0.14 + (i % 5) * 0.04) + h);
            int baseRgb = switch (i % 3) {
                case 0 -> 0xFFF4F8FF;
                case 1 -> 0xFF9AD8FF;
                default -> 0xFFFFE39E;
            };
            int starCol = lerpColor(SKY_MID, baseRgb, twinkle);
            float r = (i % 6 == 0) ? 0.048f : 0.025f;
            if (sx - r > minX && sx + r < maxX && sy - r > minY && sy + r < maxY) {
                if (i % 6 == 0) {
                    quad(pose, v, sx - r, sy, zStar, sx, sy + r * 1.35f, zStar, sx + r, sy, zStar, sx, sy - r * 1.35f, zStar, starCol);
                } else {
                    wall(pose, v, sx - r, sy - r, sx + r, sy + r, zStar, starCol);
                }
            }
        }

        // 2. 多速视差高速疾驰星轨（高亮星首 + 渐隐至天空色的长拖尾）
        float boost = 1.0f + climaxBoost * 0.55f;
        for (int s = 0; s < 9; s++) {
            float speed = (0.28f + (s % 3) * 0.24f) * boost;
            float phase = (float) ((time * speed + seed * 0.29 + s * 0.37) % 1.0);
            if (phase < 0f) phase += 1.0f;
            float headX = minX + phase * winW;
            float len = Math.min((0.45f + (s % 3) * 0.38f) * (1f + climaxBoost * .35f), headX - minX);
            if (len < 0.08f) continue;
            float tailX = headX - len;
            float ly = minY + 0.12f + ((Math.abs(seed * 7 + s * 11)) % 13) * ((winH - 0.24f) / 12.0f);
            float h = s % 3 == 0 ? 0.052f : 0.030f;
            int headCol = switch (s % 3) {
                case 0 -> 0xFFFFFFFF;
                case 1 -> 0xFF8BE2FF;
                default -> 0xFFFFD885;
            };
            int tailCol = ly > midY ? SKY_TOP : SKY_MID;
            quadColors(pose, v,
                    tailX, ly, zStreak, tailCol,
                    tailX, ly + h, zStreak, tailCol,
                    headX, ly + h, zStreak, headCol,
                    headX, ly, zStreak, headCol);
        }
    }

    /** 车厢左右侧壁观景窗内的星海疾驰流光（X 恒定，沿 Z 展开）。 */
    private static void renderSideStarryCosmos(PoseStack pose, VertexConsumer v, float x,
                                               float minY, float maxY, float minZ, float maxZ,
                                               double time, int seed, float climaxBoost, boolean flip) {
        float winD = maxZ - minZ, winH = maxY - minY;
        if (winD <= .1f || winH <= .1f) return;
        float midY = minY + winH * .48f;
        sideWallGrad(pose, v, x, midY, maxY, minZ, maxZ, SKY_MID, SKY_TOP);
        sideWallGrad(pose, v, x, minY, midY, minZ, maxZ, SKY_BOT, SKY_MID);
        float xOff = flip ? x + .018f : x - .018f;
        for (int i = 0; i < 10; i++) {
            int h = Math.abs(seed * 23 + i * 67);
            float u = (float) (((h % 751) / 751.0 + time * 0.01) % 1.0);
            float vf = ((h * 13) % 613) / 613.0f;
            float sz = minZ + 0.08f + u * (winD - 0.16f);
            float sy = minY + 0.12f + vf * (winH - 0.24f);
            float r = 0.028f;
            sideWall(pose, v, xOff, sy - r, sy + r, sz - r, sz + r, 0xFFEAF4FF, flip);
        }
        float boost = 1.0f + climaxBoost * 0.55f;
        for (int s = 0; s < 5; s++) {
            float speed = (0.35f + (s % 2) * 0.28f) * boost;
            float phase = (float) ((time * speed + seed * 0.19 + s * 0.41) % 1.0);
            if (phase < 0f) phase += 1.0f;
            float headZ = minZ + phase * winD;
            float len = Math.min(0.85f, headZ - minZ);
            if (len < 0.08f) continue;
            float tailZ = headZ - len;
            float ly = minY + 0.2f + ((Math.abs(seed * 5 + s * 9)) % 9) * ((winH - 0.4f) / 8.0f);
            float h = 0.036f;
            int headCol = s % 2 == 0 ? 0xFF9DE2FF : 0xFFFFDC8E;
            quadColors(pose, v,
                    xOff, ly, tailZ, SKY_MID,
                    xOff, ly + h, tailZ, SKY_MID,
                    xOff, ly + h, headZ, headCol,
                    xOff, ly, headZ, headCol);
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
