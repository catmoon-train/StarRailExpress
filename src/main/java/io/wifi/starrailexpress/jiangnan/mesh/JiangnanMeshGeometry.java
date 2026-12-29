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

    /** 乌篷船船体、舷板、竹编拱篷与船头灯笼挑杆。 */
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
