package io.wifi.starrailexpress.jiangnan.mesh;

import java.util.ArrayList;
import java.util.List;

/** 纯几何曲面构建器（零客户端渲染依赖，供客户端网格烘焙与单元测试共用）。 */
public final class JiangnanMeshGeometry {

    public record Quad(
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz,
            float r, float g, float b, float a) {
    }

    private JiangnanMeshGeometry() {
    }

    public static void addBox(List<Quad> out,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float r, float g, float b, float a) {
        addQuad(out, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, a);
        addQuad(out, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r * 0.78f, g * 0.78f, b * 0.78f, a);
        addQuad(out, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r * 0.90f, g * 0.90f, b * 0.90f, a);
        addQuad(out, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r * 0.92f, g * 0.92f, b * 0.92f, a);
        addQuad(out, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r * 0.86f, g * 0.86f, b * 0.86f, a);
        addQuad(out, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r * 0.88f, g * 0.88f, b * 0.88f, a);
    }

    public static void addQuad(List<Quad> out,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float r, float g, float b, float a) {
        float ux = x1 - x0, uy = y1 - y0, uz = z1 - z0;
        float vx = x2 - x0, vy = y2 - y0, vz = z2 - z0;
        float nx = uy * vz - uz * vy;
        float ny = uz * vx - ux * vz;
        float nz = ux * vy - uy * vx;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len > 1e-6f) {
            nx /= len;
            ny /= len;
            nz /= len;
        } else {
            nx = 0.0f;
            ny = 1.0f;
            nz = 0.0f;
        }
        out.add(new Quad(x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, nx, ny, nz, r, g, b, a));
    }

    /** 旋转体曲面：profile 为 [radius, y] 截面点列。 */
    public static void addLatheSurface(List<Quad> out, float cx, float cz, float[][] profile, int segments,
            float r, float g, float b, float a) {
        for (int p = 0; p < profile.length - 1; p++) {
            float r0 = profile[p][0];
            float y0 = profile[p][1];
            float r1 = profile[p + 1][0];
            float y1 = profile[p + 1][1];
            for (int i = 0; i < segments; i++) {
                double a0 = (Math.PI * 2.0 * i) / segments;
                double a1 = (Math.PI * 2.0 * (i + 1)) / segments;
                float c0 = (float) Math.cos(a0);
                float s0 = (float) Math.sin(a0);
                float c1 = (float) Math.cos(a1);
                float s1 = (float) Math.sin(a1);
                float shade = 0.88f + 0.12f * c0;
                addQuad(out,
                        cx + c0 * r0, y0, cz + s0 * r0,
                        cx + c1 * r0, y0, cz + s1 * r0,
                        cx + c1 * r1, y1, cz + s1 * r1,
                        cx + c0 * r1, y1, cz + s0 * r1,
                        r * shade, g * shade, b * shade, a);
            }
        }
    }

    /** 江南黛瓦弧形飞檐（贝塞尔垂坠曲线 + 椽子 + 阳角翘檐）。 */
    public static List<Quad> buildCurvedEave(boolean outerCorner, boolean innerCorner, boolean ridgeEnd) {
        List<Quad> out = new ArrayList<>();
        int steps = 8;
        int cols = 6;
        float xStart = -0.15f;
        float xEnd = 1.15f;
        if (outerCorner) {
            for (int iz = 0; iz < steps; iz++) {
                float vz0 = (float) iz / steps;
                float vz1 = (float) (iz + 1) / steps;
                for (int ix = 0; ix < cols; ix++) {
                    float vx0 = (float) ix / cols;
                    float vx1 = (float) (ix + 1) / cols;
                    float p00 = cornerRoofY(vx0, vz0);
                    float p10 = cornerRoofY(vx1, vz0);
                    float p11 = cornerRoofY(vx1, vz1);
                    float p01 = cornerRoofY(vx0, vz1);
                    float px0 = -0.05f + vx0 * 1.25f;
                    float px1 = -0.05f + vx1 * 1.25f;
                    float pz0 = -0.25f + vz0 * 1.30f;
                    float pz1 = -0.25f + vz1 * 1.30f;
                    float shade = ((ix + iz) % 2 == 0) ? 1.0f : 0.90f;
                    addQuad(out, px0, p00, pz0, px1, p10, pz0, px1, p11, pz1, px0, p01, pz1,
                            0.19f * shade, 0.22f * shade, 0.25f * shade, 1.0f);
                }
            }
            // 翼角嫩戗飞檐脊线
            addBox(out, 0.88f, 0.45f, -0.20f, 1.08f, 0.62f, 0.05f, 0.14f, 0.16f, 0.18f, 1.0f);
            return out;
        }

        if (innerCorner) {
            for (int iz = 0; iz < steps; iz++) {
                float t0 = (float) iz / steps;
                float t1 = (float) (iz + 1) / steps;
                float y0 = straightRoofY(t0);
                float y1 = straightRoofY(t1);
                float z0 = -0.15f + t0 * 1.20f;
                float z1 = -0.15f + t1 * 1.20f;
                addQuad(out, xStart, y0, z0, xEnd, y0, z0, xEnd, y1, z1, xStart, y1, z1,
                        0.20f, 0.23f, 0.26f, 1.0f);
            }
            return out;
        }

        for (int iz = 0; iz < steps; iz++) {
            float t0 = (float) iz / steps;
            float t1 = (float) (iz + 1) / steps;
            float y0 = straightRoofY(t0);
            float y1 = straightRoofY(t1);
            float z0 = -0.20f + t0 * 1.22f;
            float z1 = -0.20f + t1 * 1.22f;
            for (int ix = 0; ix < cols; ix++) {
                float u0 = xStart + (xEnd - xStart) * ix / cols;
                float u1 = xStart + (xEnd - xStart) * (ix + 1) / cols;
                float tileLift = ((ix % 2 == 0) ? 0.03f : 0.0f);
                float shade = (ix % 2 == 0) ? 0.96f : 0.84f;
                addQuad(out, u0, y0 + tileLift, z0, u1, y0 + tileLift, z0,
                        u1, y1 + tileLift, z1, u0, y1 + tileLift, z1,
                        0.19f * shade, 0.22f * shade, 0.25f * shade, 1.0f);
            }
        }
        // 栗木椽条底托
        for (int ix = 0; ix < 4; ix++) {
            float rx = 0.08f + ix * 0.25f;
            addBox(out, rx, 0.04f, -0.10f, rx + 0.08f, 0.14f, 0.96f, 0.36f, 0.23f, 0.15f, 1.0f);
        }
        if (ridgeEnd) {
            addBox(out, 0.36f, 0.56f, 0.72f, 0.64f, 0.92f, 1.02f, 0.26f, 0.28f, 0.30f, 1.0f);
        }
        return out;
    }

    private static float straightRoofY(float t) {
        // 二次贝塞尔曲线：前端微翘、中段反曲、后端抬升
        float inv = 1.0f - t;
        return inv * inv * 0.28f + 2.0f * inv * t * 0.08f + t * t * 0.78f;
    }

    private static float cornerRoofY(float u, float v) {
        float edgeLift = u * (1.0f - v) * 0.36f;
        return straightRoofY(v) * (1.0f - 0.15f * u) + edgeLift;
    }

    /** 跨 5x5 辐射弧形六角攒尖亭顶。 */
    public static List<Quad> buildPavilionRoof() {
        List<Quad> out = new ArrayList<>();
        int sides = 6;
        int rings = 7;
        float maxR = 2.85f;
        float peakY = 2.65f;
        for (int s = 0; s < sides; s++) {
            double a0 = (Math.PI * 2.0 * s) / sides;
            double a1 = (Math.PI * 2.0 * (s + 1)) / sides;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            for (int r = 0; r < rings; r++) {
                float t0 = (float) r / rings;
                float t1 = (float) (r + 1) / rings;
                float rad0 = t0 * maxR;
                float rad1 = t1 * maxR;
                float y0 = peakY * (1.0f - t0) * (1.0f - 0.35f * t0);
                float y1 = peakY * (1.0f - t1) * (1.0f - 0.35f * t1);
                if (r == rings - 1) {
                    y1 += 0.16f;
                }
                float shade = 0.82f + 0.18f * (float) Math.cos(a0 + 0.4);
                addQuad(out,
                        0.5f + c0 * rad0, y0, 0.5f + s0 * rad0,
                        0.5f + c1 * rad0, y0, 0.5f + s1 * rad0,
                        0.5f + c1 * rad1, y1, 0.5f + s1 * rad1,
                        0.5f + c0 * rad1, y1, 0.5f + s0 * rad1,
                        0.19f * shade, 0.22f * shade, 0.26f * shade, 1.0f);
            }
            // 六角垂脊
            addBox(out, 0.45f + c0 * 2.55f, 0.15f, 0.45f + s0 * 2.55f,
                    0.55f + c0 * 2.85f, 0.36f, 0.55f + s0 * 2.85f, 0.32f, 0.34f, 0.36f, 1.0f);
        }
        // 铜葫芦宝顶
        float[][] finial = {{0.02f, peakY + 0.52f}, {0.14f, peakY + 0.35f}, {0.06f, peakY + 0.22f}, {0.20f, peakY + 0.08f}, {0.12f, peakY - 0.05f}};
        addLatheSurface(out, 0.5f, 0.5f, finial, 10, 0.72f, 0.56f, 0.28f, 1.0f);
        return out;
    }

    /** 石拱桥弧券与抱鼓石装饰件。 */
    public static List<Quad> buildBridgeTrim(int partIndex) {
        List<Quad> out = new ArrayList<>();
        if (partIndex == 3) {
            // 抱鼓石 + 望柱莲花头
            addBox(out, 0.26f, 0.0f, 0.26f, 0.74f, 1.02f, 0.74f, 0.58f, 0.60f, 0.59f, 1.0f);
            float[][] lotus = {{0.03f, 1.32f}, {0.16f, 1.18f}, {0.10f, 1.02f}};
            addLatheSurface(out, 0.5f, 0.5f, lotus, 10, 0.64f, 0.66f, 0.64f, 1.0f);
            return out;
        }
        float slope = partIndex == 0 ? 0.36f : (partIndex == 1 ? 0.22f : 0.0f);
        addBox(out, 0.08f, 0.0f, 0.0f, 0.26f, 0.76f + slope * 0.4f, 1.0f, 0.54f, 0.56f, 0.55f, 1.0f);
        addBox(out, 0.74f, 0.0f, 0.0f, 0.92f, 0.76f + slope * 0.4f, 1.0f, 0.54f, 0.56f, 0.55f, 1.0f);
        addQuad(out, 0.06f, 0.76f, 0.0f, 0.28f, 0.76f, 0.0f,
                0.28f, 0.76f + slope, 1.0f, 0.06f, 0.76f + slope, 1.0f, 0.62f, 0.64f, 0.62f, 1.0f);
        addQuad(out, 0.72f, 0.76f, 0.0f, 0.94f, 0.76f, 0.0f,
                0.94f, 0.76f + slope, 1.0f, 0.72f, 0.76f + slope, 1.0f, 0.62f, 0.64f, 0.62f, 1.0f);
        return out;
    }

    /** 冰裂纹花窗/格扇门静态框体。 */
    public static List<Quad> buildLatticePanel() {
        List<Quad> out = new ArrayList<>();
        // 外框栗木
        addBox(out, 0.02f, 0.0f, 0.42f, 0.12f, 1.0f, 0.58f, 0.34f, 0.21f, 0.13f, 1.0f);
        addBox(out, 0.88f, 0.0f, 0.42f, 0.98f, 1.0f, 0.58f, 0.34f, 0.21f, 0.13f, 1.0f);
        addBox(out, 0.12f, 0.90f, 0.42f, 0.88f, 1.0f, 0.58f, 0.34f, 0.21f, 0.13f, 1.0f);
        addBox(out, 0.12f, 0.0f, 0.42f, 0.88f, 0.10f, 0.58f, 0.34f, 0.21f, 0.13f, 1.0f);
        // 冰裂纹窗棂
        addBox(out, 0.12f, 0.46f, 0.46f, 0.88f, 0.52f, 0.54f, 0.38f, 0.25f, 0.16f, 1.0f);
        addBox(out, 0.47f, 0.10f, 0.46f, 0.53f, 0.90f, 0.54f, 0.38f, 0.25f, 0.16f, 1.0f);
        // 半透糊窗宣纸
        addQuad(out, 0.12f, 0.10f, 0.495f, 0.88f, 0.10f, 0.495f, 0.88f, 0.90f, 0.495f, 0.12f, 0.90f, 0.495f,
                0.94f, 0.91f, 0.83f, 0.62f);
        return out;
    }

    /** 瘦漏透皱多孔太湖石。 */
    public static List<Quad> buildTaihuRock(int variant) {
        List<Quad> out = new ArrayList<>();
        float s = 0.12f * (variant - 1);
        addBox(out, 0.28f, 0.0f, 0.28f, 0.72f, 0.38f, 0.72f, 0.50f, 0.53f, 0.52f, 1.0f);
        addBox(out, 0.18f + s * 0.4f, 0.35f, 0.24f, 0.52f, 0.92f, 0.64f, 0.56f, 0.59f, 0.58f, 1.0f);
        addBox(out, 0.48f, 0.48f, 0.36f - s * 0.4f, 0.84f, 1.12f, 0.74f, 0.54f, 0.57f, 0.56f, 1.0f);
        addBox(out, 0.24f, 0.88f, 0.22f, 0.78f + s * 0.3f, 1.38f, 0.68f, 0.61f, 0.64f, 0.62f, 1.0f);
        return out;
    }

    /** 云纹古铜大钟悬架。 */
    public static List<Quad> buildBellStand() {
        List<Quad> out = new ArrayList<>();
        addBox(out, 0.08f, 0.0f, 0.42f, 0.22f, 1.55f, 0.58f, 0.32f, 0.18f, 0.12f, 1.0f);
        addBox(out, 0.78f, 0.0f, 0.42f, 0.92f, 1.55f, 0.58f, 0.32f, 0.18f, 0.12f, 1.0f);
        addBox(out, 0.02f, 1.48f, 0.38f, 0.98f, 1.66f, 0.62f, 0.38f, 0.22f, 0.14f, 1.0f);
        return out;
    }

    /** 旋转体古铜大钟钟身（以挂点为原点向下展开）。 */
    public static List<Quad> buildBronzeBellBody() {
        List<Quad> out = new ArrayList<>();
        float[][] profile = {
                {0.06f, 0.0f},
                {0.18f, -0.10f},
                {0.23f, -0.45f},
                {0.31f, -0.82f},
                {0.36f, -0.96f},
                {0.31f, -0.96f},
                {0.18f, -0.50f}
        };
        addLatheSurface(out, 0.0f, 0.0f, profile, 14, 0.52f, 0.44f, 0.27f, 1.0f);
        return out;
    }

    public static List<Quad> buildTaishiChair() {
        List<Quad> out = new ArrayList<>();
        // 四足与座面
        addBox(out, 0.18f, 0.0f, 0.18f, 0.26f, 0.48f, 0.26f, 0.34f, 0.20f, 0.12f, 1.0f);
        addBox(out, 0.74f, 0.0f, 0.18f, 0.82f, 0.48f, 0.26f, 0.34f, 0.20f, 0.12f, 1.0f);
        addBox(out, 0.18f, 0.0f, 0.74f, 0.26f, 0.48f, 0.82f, 0.34f, 0.20f, 0.12f, 1.0f);
        addBox(out, 0.74f, 0.0f, 0.74f, 0.82f, 0.48f, 0.82f, 0.34f, 0.20f, 0.12f, 1.0f);
        addBox(out, 0.16f, 0.45f, 0.16f, 0.84f, 0.53f, 0.84f, 0.45f, 0.26f, 0.15f, 1.0f);
        // 弧形靠背鹅脖与扶手
        addBox(out, 0.20f, 0.53f, 0.74f, 0.80f, 1.06f, 0.82f, 0.40f, 0.24f, 0.14f, 1.0f);
        addBox(out, 0.16f, 0.70f, 0.22f, 0.24f, 0.78f, 0.80f, 0.42f, 0.25f, 0.15f, 1.0f);
        addBox(out, 0.76f, 0.70f, 0.22f, 0.84f, 0.78f, 0.80f, 0.42f, 0.25f, 0.15f, 1.0f);
        return out;
    }

    public static List<Quad> buildDrumStool() {
        List<Quad> out = new ArrayList<>();
        float[][] profile = {
                {0.22f, 0.0f},
                {0.31f, 0.18f},
                {0.34f, 0.32f},
                {0.30f, 0.48f},
                {0.25f, 0.54f},
                {0.01f, 0.54f}
        };
        addLatheSurface(out, 0.5f, 0.5f, profile, 12, 0.86f, 0.89f, 0.90f, 1.0f);
        // 青花腰带装饰环
        float[][] band = {{0.348f, 0.28f}, {0.348f, 0.36f}};
        addLatheSurface(out, 0.5f, 0.5f, band, 12, 0.22f, 0.42f, 0.64f, 1.0f);
        return out;
    }

    public static List<Quad> buildPalaceLanternShell(boolean lit) {
        List<Quad> out = new ArrayList<>();
        // 挑杆与吊链
        addBox(out, 0.45f, 0.85f, 0.45f, 0.55f, 0.98f, 0.98f, 0.30f, 0.19f, 0.12f, 1.0f);
        addBox(out, 0.48f, 0.68f, 0.48f, 0.52f, 0.86f, 0.52f, 0.24f, 0.22f, 0.20f, 1.0f);
        float[][] dome = {{0.10f, 0.68f}, {0.26f, 0.56f}, {0.28f, 0.38f}, {0.22f, 0.22f}, {0.10f, 0.16f}};
        if (lit) {
            addLatheSurface(out, 0.5f, 0.5f, dome, 8, 0.94f, 0.31f, 0.21f, 1.0f);
        } else {
            addLatheSurface(out, 0.5f, 0.5f, dome, 8, 0.40f, 0.38f, 0.37f, 1.0f);
        }
        // 流苏吊穗
        addBox(out, 0.47f, 0.02f, 0.47f, 0.53f, 0.16f, 0.53f, lit ? 0.84f : 0.38f, lit ? 0.22f : 0.35f, 0.18f, 1.0f);
        return out;
    }

    public static List<Quad> buildStoneLanternShell(boolean lit) {
        List<Quad> out = new ArrayList<>();
        addBox(out, 0.30f, 0.0f, 0.30f, 0.70f, 0.44f, 0.70f, 0.52f, 0.54f, 0.53f, 1.0f);
        addBox(out, 0.34f, 0.44f, 0.34f, 0.66f, 0.76f, 0.66f,
                lit ? 0.95f : 0.35f, lit ? 0.42f : 0.36f, lit ? 0.24f : 0.36f, 1.0f);
        float[][] cap = {{0.04f, 1.02f}, {0.38f, 0.78f}, {0.26f, 0.74f}};
        addLatheSurface(out, 0.5f, 0.5f, cap, 6, 0.45f, 0.47f, 0.46f, 1.0f);
        return out;
    }

    public static List<Quad> buildWupengBoatHull() {
        List<Quad> out = new ArrayList<>();
        int segs = 10;
        for (int i = 0; i < segs; i++) {
            float t0 = (float) i / segs;
            float t1 = (float) (i + 1) / segs;
            float z0 = -1.65f + t0 * 3.30f;
            float z1 = -1.65f + t1 * 3.30f;
            float w0 = 0.28f + 0.66f * (float) Math.sin(t0 * Math.PI);
            float w1 = 0.28f + 0.66f * (float) Math.sin(t1 * Math.PI);
            float sheer0 = 0.24f + 0.22f * (float) Math.pow(Math.abs(t0 - 0.5f) * 2.0f, 2.0);
            float sheer1 = 0.24f + 0.22f * (float) Math.pow(Math.abs(t1 - 0.5f) * 2.0f, 2.0);

            // 船底甲板
            addQuad(out, -w0 * 0.85f, 0.14f, z0, w0 * 0.85f, 0.14f, z0,
                    w1 * 0.85f, 0.14f, z1, -w1 * 0.85f, 0.14f, z1, 0.26f, 0.18f, 0.13f, 1.0f);
            // 左/右弧形舷板
            addQuad(out, -w0, sheer0, z0, -w0 * 0.85f, 0.14f, z0,
                    -w1 * 0.85f, 0.14f, z1, -w1, sheer1, z1, 0.16f, 0.12f, 0.10f, 1.0f);
            addQuad(out, w0 * 0.85f, 0.14f, z0, w0, sheer0, z0,
                    w1, sheer1, z1, w1 * 0.85f, 0.14f, z1, 0.16f, 0.12f, 0.10f, 1.0f);
        }
        // 乌黑半圆拱形竹编篷（中段 z = -0.85 .. 0.75）
        int archSegs = 8;
        float canopyR = 0.84f;
        for (int i = 0; i < archSegs; i++) {
            double a0 = Math.PI * i / archSegs;
            double a1 = Math.PI * (i + 1) / archSegs;
            float x0 = (float) Math.cos(a0) * canopyR;
            float y0 = 0.36f + (float) Math.sin(a0) * 0.86f;
            float x1 = (float) Math.cos(a1) * canopyR;
            float y1 = 0.36f + (float) Math.sin(a1) * 0.86f;
            float shade = 0.82f + 0.18f * (float) Math.sin(a0);
            addQuad(out, x0, y0, -0.82f, x1, y1, -0.82f, x1, y1, 0.72f, x0, y0, 0.72f,
                    0.12f * shade, 0.12f * shade, 0.13f * shade, 1.0f);
        }
        // 船头灯笼挑杆
        addBox(out, -0.04f, 0.40f, 1.35f, 0.04f, 1.06f, 1.43f, 0.32f, 0.20f, 0.12f, 1.0f);
        return out;
    }
}
