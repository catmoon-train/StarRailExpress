package io.wifi.starrailexpress.settlement.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;

/** 午夜星穹列车暗场聚光灯剧场；全部为客户端合批几何，严格守住舞台黑箱物理尺寸。 */
final class SettlementBackdropRenderer {
    private SettlementBackdropRenderer() { }

    static final float FLOOR_Y = .025f, FRONT_Z = 3.25f, BACK_Z = 3.65f;
    // 舞台以方块中心为原点，±14 立柱内沿是 ±13.5；覆面必须在内沿前方而非埋进方块。
    static final float INNER_X = 13.25f, NEAR_Z = -14.25f, FAR_Z = 13.8f, CEILING_Y = 12.85f;
    static final float SCREEN_HALF_WIDTH = INNER_X - .18f, SCREEN_HEIGHT = 3.6f;

    private static final int WALL_TOP = 0xFF06080D, WALL_BOT = 0xFF0B0F17, CEILING_COL = 0xFF07090F;
    private static final int FLOOR_DARK = 0xFF0B0E15, FLOOR_MID = 0xFF141925;
    private static final int BRASS_DARK = 0xFF3E3122, BRASS_LINE = 0xFF8F6F3A, CRIMSON_TRIM = 0xFF8E2438;
    private static final int SKY_TOP = 0xFF081220, SKY_BOT = 0xFF172B44;

    static void render(PoseStack pose, MultiBufferSource buffers, SettlementPresentation.Frame frame) {
        VertexConsumer v = buffers.getBuffer(SettlementPaperRenderType.PAPER);
        double t = frame.time();

        // 1. 午夜黑蓝暗场外壳（四壁纵向渐变 + 深空顶棚与钢梁）
        wallGrad(pose, v, -INNER_X, -.02f, INNER_X, CEILING_Y, FAR_Z, WALL_BOT, WALL_TOP);
        quadGrad(pose, v, -INNER_X, 0, NEAR_Z, -INNER_X, CEILING_Y, NEAR_Z,
                -INNER_X, CEILING_Y, FAR_Z, -INNER_X, 0, FAR_Z, WALL_BOT, WALL_TOP, WALL_TOP, WALL_BOT);
        quadGrad(pose, v, INNER_X, 0, FAR_Z, INNER_X, CEILING_Y, FAR_Z,
                INNER_X, CEILING_Y, NEAR_Z, INNER_X, 0, NEAR_Z, WALL_BOT, WALL_TOP, WALL_TOP, WALL_BOT);
        wallGrad(pose, v, -INNER_X, 0, INNER_X, CEILING_Y, NEAR_Z, WALL_BOT, WALL_TOP);
        quad(pose, v, -INNER_X, CEILING_Y, NEAR_Z, INNER_X, CEILING_Y, NEAR_Z,
                INNER_X, CEILING_Y, FAR_Z, -INNER_X, CEILING_Y, FAR_Z, CEILING_COL);
        for (int z = -10; z <= 10; z += 4) {
            quad(pose, v, -INNER_X, CEILING_Y - .03f, z - .18f, INNER_X, CEILING_Y - .03f, z - .18f,
                    INNER_X, CEILING_Y - .03f, z + .18f, -INNER_X, CEILING_Y - .03f, z + .18f, 0xFF101520);
        }

        // 2. 抛光黑曜石车厢地板：边缘深沉、中道略带反光，镶暗金铜条
        quadGrad(pose, v, -INNER_X, FLOOR_Y, NEAR_Z, -INNER_X, FLOOR_Y, FAR_Z,
                0f, FLOOR_Y, FAR_Z, 0f, FLOOR_Y, NEAR_Z, FLOOR_DARK, FLOOR_DARK, FLOOR_MID, FLOOR_MID);
        quadGrad(pose, v, 0f, FLOOR_Y, NEAR_Z, 0f, FLOOR_Y, FAR_Z,
                INNER_X, FLOOR_Y, FAR_Z, INNER_X, FLOOR_Y, NEAR_Z, FLOOR_MID, FLOOR_MID, FLOOR_DARK, FLOOR_DARK);
        for (int i = -5; i <= 5; i++) {
            float x = i * 2.3f;
            int seamCol = (i == -2 || i == 2) ? 0xFF473720 : 0xFF1A202D;
            quad(pose, v, x, FLOOR_Y + .012f, NEAR_Z, x, FLOOR_Y + .012f, FAR_Z,
                    x + .016f, FLOOR_Y + .012f, FAR_Z, x + .016f, FLOOR_Y + .012f, NEAR_Z, seamCol);
        }
        // 红毯暗绯中轴导引线（极低反差，托起中央主角站位）
        quad(pose, v, -1.65f, FLOOR_Y + .015f, -3.5f, -1.65f, FLOOR_Y + .015f, 3.1f,
                1.65f, FLOOR_Y + .015f, 3.1f, 1.65f, FLOOR_Y + .015f, -3.5f, 0xFF1F0C13);
        quad(pose, v, -1.69f, FLOOR_Y + .017f, -3.5f, -1.69f, FLOOR_Y + .017f, 3.1f,
                -1.65f, FLOOR_Y + .017f, 3.1f, -1.65f, FLOOR_Y + .017f, -3.5f, 0xFF6B532C);
        quad(pose, v, 1.65f, FLOOR_Y + .017f, -3.5f, 1.65f, FLOOR_Y + .017f, 3.1f,
                1.69f, FLOOR_Y + .017f, 3.1f, 1.69f, FLOOR_Y + .017f, -3.5f, 0xFF6B532C);

        // 3. 车厢胡桃木护墙与黄铜腰线
        wall(pose, v, -INNER_X, .06f, INNER_X, 1.16f, 11.9f, 0xFF151010);
        wall(pose, v, -INNER_X, 1.16f, INNER_X, 1.22f, 11.75f, BRASS_LINE);
        wall(pose, v, -12.8f, 4.98f, 12.8f, 5.04f, 11.46f, BRASS_DARK);
        wall(pose, v, -11.4f, 5.01f, -8.4f, 5.07f, 11.40f, CRIMSON_TRIM);
        wall(pose, v, 8.4f, 5.01f, 11.4f, 5.07f, 11.40f, CRIMSON_TRIM);

        // 4. 远景夜行列车全景窗 + 飞驰城市流光带
        for (int i = -3; i <= 3; i++) {
            float x = i * 3.35f;
            wall(pose, v, x - 1.26f, 1.68f, x + 1.26f, 4.52f, 11.62f, BRASS_DARK);
            wall(pose, v, x - 1.20f, 1.74f, x + 1.20f, 4.46f, 11.58f, 0xFF151C28);
            wallGrad(pose, v, x - 1.16f, 1.78f, x + 1.16f, 4.42f, 11.54f, SKY_BOT, SKY_TOP);
            renderCityStreak(pose, v, x - 1.15f, x + 1.15f, 1.82f, 4.38f, 11.50f, t, i);
            wall(pose, v, x - .022f, 1.78f, x + .022f, 4.42f, 11.47f, 0xFF28221D);
        }

        // 5. 近景升降黑金列车隔断屏风
        float rise = (float) SettlementPresentation.backdropRise(frame.detail());
        if (rise + SCREEN_HEIGHT > -.05f) {
            wall(pose, v, -SCREEN_HALF_WIDTH - .05f, rise - .02f, SCREEN_HALF_WIDTH + .05f, rise + SCREEN_HEIGHT + .05f,
                    BACK_Z, 0xFF0C1018);
            wallGrad(pose, v, -SCREEN_HALF_WIDTH, rise, SCREEN_HALF_WIDTH, rise + SCREEN_HEIGHT,
                    FRONT_Z, 0xFF141115, 0xFF1C171B);
            wall(pose, v, -SCREEN_HALF_WIDTH, rise + .26f, SCREEN_HALF_WIDTH, rise + .31f, FRONT_Z - .04f, BRASS_LINE);
            wall(pose, v, -SCREEN_HALF_WIDTH, rise + 3.29f, SCREEN_HALF_WIDTH, rise + 3.35f, FRONT_Z - .04f, BRASS_LINE);
            for (int i = -5; i <= 5; i++) {
                float x = i * 2.34f;
                wall(pose, v, x - 1.07f, rise + 1.37f, x + 1.07f, rise + 3.05f, FRONT_Z - .07f, BRASS_DARK);
                wallGrad(pose, v, x - 1.01f, rise + 1.43f, x + 1.01f, rise + 2.99f, FRONT_Z - .12f, 0xFF152740, 0xFF09111E);
                renderCityStreak(pose, v, x - 1.00f, x + 1.00f, rise + 1.45f, rise + 2.97f, FRONT_Z - .15f, t, i + 10);
                wall(pose, v, x - .015f, rise + 1.43f, x + .015f, rise + 2.99f, FRONT_Z - .18f, 0xFF27221E);
            }
            wall(pose, v, -3.2f, rise + 3.29f, 3.2f, rise + 3.36f, FRONT_Z - .09f, CRIMSON_TRIM);
        }
    }

    /** 半透明剧场氛围层：地面追光池、顶光体积光束与飘浮金烬（写入 GLOW 层，不写深度）。 */
    static void renderAtmosphere(PoseStack pose, MultiBufferSource buffers, SettlementPresentation.Frame frame,
                                 double focusX, double focusZ) {
        VertexConsumer glow = buffers.getBuffer(SettlementPaperRenderType.GLOW);
        double t = frame.time();

        // 1. 中央主舞台暖香槟金地面光池（多层渐隐椭圆）
        float floorY = FLOOR_Y + .022f;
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

        // 2. 当前焦点人物脚下追光环
        float fx = (float) focusX;
        float fz = (float) focusZ;
        float fy = FLOOR_Y + .026f;
        for (int i = 0; i < 20; i++) {
            double a = i * Math.PI / 10.0;
            double b = (i + 1) * Math.PI / 10.0;
            float rIn = .52f, rOut = 1.05f;
            quadColors(pose, glow,
                    fx + (float) Math.cos(a) * rIn, fy, fz + (float) Math.sin(a) * rIn, 0x2AE8C27A,
                    fx + (float) Math.cos(a) * rOut, fy, fz + (float) Math.sin(a) * rOut, 0x00E8C27A,
                    fx + (float) Math.cos(b) * rOut, fy, fz + (float) Math.sin(b) * rOut, 0x00E8C27A,
                    fx + (float) Math.cos(b) * rIn, fy, fz + (float) Math.sin(b) * rIn, 0x2AE8C27A);
        }

        // 3. 戏剧顶光体积追光束（中心主光柱 + 两侧斜射副光束）
        drawLightBeam(pose, glow, 0f, 11.8f, .1f, fx * .45f, .08f, fz * .45f, .42f, 2.55f, 22, 0xF6E3BA);
        drawLightBeam(pose, glow, -4.6f, 11.8f, .6f, -2.6f, .08f, .4f, .28f, 1.85f, 11, 0xC8D8F2);
        drawLightBeam(pose, glow, 4.6f, 11.8f, .6f, 2.6f, .08f, .4f, .28f, 1.85f, 11, 0xC8D8F2);

        // 4. 飘浮金烬/红烬微粒（确定性轨道，零随机数分配）
        for (int i = 0; i < 40; i++) {
            double seed = i * 1.6180339;
            float px = (float) (Math.sin(seed * 3.7 + t * 0.012) * 7.2);
            float py = (float) ((0.35 + ((i * 0.43 + t * 0.025) % 5.8)));
            float pz = (float) (-1.2 + (i % 7) * 0.85 + Math.cos(seed * 2.1 + t * 0.01) * 0.5);
            float pulse = 0.45f + 0.55f * (float) Math.sin(t * 0.11 + i);
            int alpha = Mth.clamp(Math.round(pulse * 115.0f), 16, 130);
            int rgb = (i % 5 == 0) ? 0xD9384E : 0xF5CF7E;
            int col = (alpha << 24) | rgb;
            float s = 0.022f + (i % 3) * 0.008f;
            quad(pose, glow, px - s, py, pz, px, py + s, pz, px + s, py, pz, px, py - s, pz, col);
        }
    }

    private static void drawLightBeam(PoseStack pose, VertexConsumer glow,
                                      float topX, float topY, float topZ,
                                      float botX, float botY, float botZ,
                                      float topW, float botW, int topAlpha, int rgb) {
        int topCol = (topAlpha << 24) | (rgb & 0xFFFFFF);
        int botCol = rgb & 0xFFFFFF;
        // 正面主光面 + 交叉侧光面，无论机位微偏都能保持柔光体积感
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

    /** 在夜色车窗玻璃范围内部绘制高速飞驰的城市流光与微弱雨线。 */
    private static void renderCityStreak(PoseStack pose, VertexConsumer v,
                                         float minX, float maxX, float minY, float maxY, float z,
                                         double time, int seed) {
        float winW = maxX - minX;
        if (winW <= .1f) return;
        for (int s = 0; s < 3; s++) {
            float speed = 0.36f + (s % 2) * 0.22f;
            float phase = (float) ((time * speed + seed * 0.37 + s * 0.43) % 1.0);
            if (phase < 0f) phase += 1.0f;
            float lx0 = minX + phase * winW;
            float len = Math.min(0.68f, maxX - lx0);
            if (len < 0.08f) continue;
            float ly = minY + 0.32f + ((seed * 3 + s * 5) % 7) * ((maxY - minY - 0.6f) / 6.0f);
            float h = s == 0 ? 0.055f : 0.032f;
            int streakCol = (s == 1) ? 0xFF93B8E6 : 0xFFE5BE7D;
            wall(pose, v, lx0, ly, lx0 + len, ly + h, z, streakCol);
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

    private static void wall(PoseStack p, VertexConsumer v, float x0, float y0, float x1, float y1, float z, int color) {
        quad(p, v, x0, y0, z, x0, y1, z, x1, y1, z, x1, y0, z, color);
    }

    private static void wallGrad(PoseStack p, VertexConsumer v, float x0, float y0, float x1, float y1, float z,
                                 int botCol, int topCol) {
        quadGrad(p, v, x0, y0, z, x0, y1, z, x1, y1, z, x1, y0, z, botCol, topCol, topCol, botCol);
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
