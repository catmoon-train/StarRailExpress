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

package net.exmo.sre.loading;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

@Environment(EnvType.CLIENT)
final class TitleGeometryPrimitives {

    static final int MAT_PAINT = 0;
    static final int MAT_STONE = 1;
    static final int MAT_WATER = 2;
    static final int MAT_BRASS = 3;
    static final int MAT_ASTRAL = 4;

    private static final int MAX_SEGMENTS = 32;
    private static final Vector3f S_P0 = new Vector3f();
    private static final Vector3f S_P1 = new Vector3f();
    private static final Vector3f S_P2 = new Vector3f();
    private static final Vector3f S_P3 = new Vector3f();
    private static final Vector3f[] RING_A = new Vector3f[MAX_SEGMENTS];
    private static final Vector3f[] RING_B = new Vector3f[MAX_SEGMENTS];
    private static final Vector3f[] TORUS_IN_A = new Vector3f[MAX_SEGMENTS];
    private static final Vector3f[] TORUS_OUT_A = new Vector3f[MAX_SEGMENTS];
    private static final Vector3f[] TORUS_IN_B = new Vector3f[MAX_SEGMENTS];
    private static final Vector3f[] TORUS_OUT_B = new Vector3f[MAX_SEGMENTS];
    private static final Matrix4f S_SPOKE_MAT = new Matrix4f();

    static {
        for (int i = 0; i < MAX_SEGMENTS; i++) {
            RING_A[i] = new Vector3f();
            RING_B[i] = new Vector3f();
            TORUS_IN_A[i] = new Vector3f();
            TORUS_OUT_A[i] = new Vector3f();
            TORUS_IN_B[i] = new Vector3f();
            TORUS_OUT_B[i] = new Vector3f();
        }
    }

    private TitleGeometryPrimitives() {
    }

    @FunctionalInterface
    interface LitQuadSink {
        void quad(
                float x0, float y0, float z0, float ao0,
                float x1, float y1, float z1, float ao1,
                float x2, float y2, float z2, float ao2,
                float x3, float y3, float z3, float ao3,
                float r, float g, float b, float a,
                float emissive, int matId);
    }

    // 小数部分压入 [0.072, 0.828]，防止插值误差跨入下一个 matId 整数槽
    static float packMatAo(int matId, float ao) {
        float clampedAo = Mth.clamp(ao, 0.08F, 0.92F);
        return (float) matId + clampedAo * 0.9F;
    }

    static LitQuadSink bufferSink(BufferBuilder buf) {
        return (x0, y0, z0, ao0, x1, y1, z1, ao1, x2, y2, z2, ao2, x3, y3, z3, ao3,
                r, g, b, a, emissive, matId) -> {
            float cr = Mth.clamp(r, 0.0F, 1.0F);
            float cg = Mth.clamp(g, 0.0F, 1.0F);
            float cb = Mth.clamp(b, 0.0F, 1.0F);
            float ca = Mth.clamp(a, 0.0F, 1.0F);
            float u = Math.max(0.0F, emissive);
            buf.addVertex(x0, y0, z0).setUv(u, packMatAo(matId, ao0)).setColor(cr, cg, cb, ca);
            buf.addVertex(x1, y1, z1).setUv(u, packMatAo(matId, ao1)).setColor(cr, cg, cb, ca);
            buf.addVertex(x2, y2, z2).setUv(u, packMatAo(matId, ao2)).setColor(cr, cg, cb, ca);
            buf.addVertex(x3, y3, z3).setUv(u, packMatAo(matId, ao3)).setColor(cr, cg, cb, ca);
        };
    }

    static LitQuadSink fallbackColorSink(BufferBuilder buf, float cosmic, float gateX, float gateY, float gateZ) {
        final float keyX = 0.50F, keyY = 0.72F, keyZ = -0.48F;
        return (x0, y0, z0, ao0, x1, y1, z1, ao1, x2, y2, z2, ao2, x3, y3, z3, ao3,
                r, g, b, a, emissive, matId) -> {
            float ux = x1 - x0, uy = y1 - y0, uz = z1 - z0;
            float vx = x2 - x0, vy = y2 - y0, vz = z2 - z0;
            float nx = uy * vz - uz * vy;
            float ny = uz * vx - ux * vz;
            float nz = ux * vy - uy * vx;
            float len = Mth.sqrt(nx * nx + ny * ny + nz * nz);
            if (len > 1e-5F) {
                nx /= len;
                ny /= len;
                nz /= len;
            } else {
                nx = 0.0F;
                ny = 1.0F;
                nz = 0.0F;
            }
            float avgAo = (ao0 + ao1 + ao2 + ao3) * 0.25F;
            float shade;
            if (emissive >= 0.45F) {
                shade = 1.0F;
            } else {
                float ndotl = Math.max(0.0F, nx * keyX + ny * keyY + nz * keyZ) * 0.5F + 0.5F;
                float rim = 0.0F;
                if (cosmic > 0.05F) {
                    float gx = gateX - (x0 + x2) * 0.5F;
                    float gy = gateY - (y0 + y2) * 0.5F;
                    float gz = gateZ - (z0 + z2) * 0.5F;
                    float gl = Math.max(0.001F, Mth.sqrt(gx * gx + gy * gy + gz * gz));
                    rim = Math.max(0.0F, (nx * gx + ny * gy + nz * gz) / gl) * cosmic * 0.45F;
                }
                shade = (0.34F + 0.66F * ndotl) * avgAo + rim;
            }
            float cr = Mth.clamp(r * shade, 0.0F, 1.0F);
            float cg = Mth.clamp(g * shade, 0.0F, 1.0F);
            float cb = Mth.clamp(b * shade, 0.0F, 1.0F);
            float ca = Mth.clamp(a, 0.0F, 1.0F);
            buf.addVertex(x0, y0, z0).setColor(cr, cg, cb, ca);
            buf.addVertex(x1, y1, z1).setColor(cr, cg, cb, ca);
            buf.addVertex(x2, y2, z2).setColor(cr, cg, cb, ca);
            buf.addVertex(x3, y3, z3).setColor(cr, cg, cb, ca);
        };
    }

    static void addBox(LitQuadSink s,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float r, float g, float b, float emissive, int matId,
            float aoBottom, float aoTop) {
        addBoxAlpha(s, x0, y0, z0, x1, y1, z1, r, g, b, 1.0F, emissive, matId, aoBottom, aoTop);
    }

    static void addBoxAlpha(LitQuadSink s,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float r, float g, float b, float a, float emissive, int matId,
            float aoBottom, float aoTop) {
        // +Y
        s.quad(x0, y1, z1, aoTop, x1, y1, z1, aoTop, x1, y1, z0, aoTop, x0, y1, z0, aoTop,
                r, g, b, a, emissive, matId);
        // -Y
        s.quad(x0, y0, z0, aoBottom, x1, y0, z0, aoBottom, x1, y0, z1, aoBottom, x0, y0, z1, aoBottom,
                r, g, b, a, emissive, matId);
        // -Z
        s.quad(x1, y0, z0, aoBottom, x0, y0, z0, aoBottom, x0, y1, z0, aoTop, x1, y1, z0, aoTop,
                r, g, b, a, emissive, matId);
        // +Z
        s.quad(x0, y0, z1, aoBottom, x1, y0, z1, aoBottom, x1, y1, z1, aoTop, x0, y1, z1, aoTop,
                r, g, b, a, emissive, matId);
        // -X
        s.quad(x0, y0, z0, aoBottom, x0, y0, z1, aoBottom, x0, y1, z1, aoTop, x0, y1, z0, aoTop,
                r, g, b, a, emissive, matId);
        // +X
        s.quad(x1, y0, z1, aoBottom, x1, y0, z0, aoBottom, x1, y1, z0, aoTop, x1, y1, z1, aoTop,
                r, g, b, a, emissive, matId);
    }

    static void addTaperedPrismZ(LitQuadSink s,
            float cx0, float cy0, float wx0, float hy0, float z0,
            float cx1, float cy1, float wx1, float hy1, float z1,
            float r, float g, float b, float emissive, int matId,
            float aoBot, float aoTop) {
        float x0L = cx0 - wx0, x0R = cx0 + wx0, y0B = cy0 - hy0, y0T = cy0 + hy0;
        float x1L = cx1 - wx1, x1R = cx1 + wx1, y1B = cy1 - hy1, y1T = cy1 + hy1;

        // Top
        s.quad(x0L, y0T, z0, aoTop, x1L, y1T, z1, aoTop, x1R, y1T, z1, aoTop, x0R, y0T, z0, aoTop,
                r, g, b, 1.0F, emissive, matId);
        // Bottom
        s.quad(x0R, y0B, z0, aoBot, x1R, y1B, z1, aoBot, x1L, y1B, z1, aoBot, x0L, y0B, z0, aoBot,
                r, g, b, 1.0F, emissive, matId);
        // Left (-X)
        s.quad(x0L, y0B, z0, aoBot, x1L, y1B, z1, aoBot, x1L, y1T, z1, aoTop, x0L, y0T, z0, aoTop,
                r, g, b, 1.0F, emissive, matId);
        // Right (+X)
        s.quad(x1R, y1B, z1, aoBot, x0R, y0B, z0, aoBot, x0R, y0T, z0, aoTop, x1R, y1T, z1, aoTop,
                r, g, b, 1.0F, emissive, matId);
        // Front cap (z0)
        if (wx0 > 0.002F && hy0 > 0.002F) {
            s.quad(x0R, y0B, z0, aoBot, x0L, y0B, z0, aoBot, x0L, y0T, z0, aoTop, x0R, y0T, z0, aoTop,
                    r, g, b, 1.0F, emissive, matId);
        }
        // Back cap (z1)
        if (wx1 > 0.002F && hy1 > 0.002F) {
            s.quad(x1L, y1B, z1, aoBot, x1R, y1B, z1, aoBot, x1R, y1T, z1, aoTop, x1L, y1T, z1, aoTop,
                    r, g, b, 1.0F, emissive, matId);
        }
    }

    static void addHorizontalCylinderZ(LitQuadSink s,
            float cx, float cy, float rx, float ry, float z0, float z1,
            int segments, boolean capFront, boolean capBack,
            float r, float g, float b, float emissive, int matId) {
        addCylinderZTapered(s, cx, cy, rx, ry, z0, rx, ry, z1, segments, capFront, capBack,
                r, g, b, emissive, matId);
    }

    static void addCylinderZTapered(LitQuadSink s,
            float cx, float cy, float rx0, float ry0, float z0,
            float rx1, float ry1, float z1,
            int segments, boolean capFront, boolean capBack,
            float r, float g, float b, float emissive, int matId) {
        int seg = Mth.clamp(segments, 4, MAX_SEGMENTS);
        float zMin = Math.min(z0, z1);
        float zMax = Math.max(z0, z1);
        float rFrontX = (z0 <= z1) ? rx0 : rx1;
        float rFrontY = (z0 <= z1) ? ry0 : ry1;
        float rBackX = (z0 <= z1) ? rx1 : rx0;
        float rBackY = (z0 <= z1) ? ry1 : ry0;

        for (int i = 0; i < seg; i++) {
            float ang = (float) (i * (Math.PI * 2.0) / seg);
            float cs = Mth.cos(ang);
            float sn = Mth.sin(ang);
            float ao = 0.48F + 0.44F * (0.5F + 0.5F * sn);
            RING_A[i].set(cx + cs * rFrontX, cy + sn * rFrontY, ao);
            RING_B[i].set(cx + cs * rBackX, cy + sn * rBackY, ao);
        }

        for (int i = 0; i < seg; i++) {
            int next = (i + 1) % seg;
            Vector3f a0 = RING_A[i];
            Vector3f a1 = RING_A[next];
            Vector3f b1 = RING_B[next];
            Vector3f b0 = RING_B[i];
            s.quad(a0.x, a0.y, zMin, a0.z,
                    b0.x, b0.y, zMax, b0.z,
                    b1.x, b1.y, zMax, b1.z,
                    a1.x, a1.y, zMin, a1.z,
                    r, g, b, 1.0F, emissive, matId);
        }

        if (capFront && rFrontX > 0.002F && rFrontY > 0.002F) {
            emitFanCapZ(s, cx, cy, zMin, RING_A, seg, true, r, g, b, emissive, matId);
        }
        if (capBack && rBackX > 0.002F && rBackY > 0.002F) {
            emitFanCapZ(s, cx, cy, zMax, RING_B, seg, false, r, g, b, emissive, matId);
        }
    }

    private static void emitFanCapZ(LitQuadSink s, float cx, float cy, float z,
            Vector3f[] ring, int seg, boolean frontFacingNegZ,
            float r, float g, float b, float emissive, int matId) {
        int pairs = (seg + 1) / 2;
        for (int p = 0; p < pairs; p++) {
            int i0 = p * 2;
            int i1 = (i0 + 1) % seg;
            int i2 = (i0 + 2) % seg;
            Vector3f v0 = ring[i0];
            Vector3f v1 = ring[i1];
            Vector3f v2 = ring[i2];
            if (frontFacingNegZ) {
                s.quad(cx, cy, z, 0.72F, v2.x, v2.y, z, v2.z, v1.x, v1.y, z, v1.z, v0.x, v0.y, z, v0.z,
                        r, g, b, 1.0F, emissive, matId);
            } else {
                s.quad(cx, cy, z, 0.72F, v0.x, v0.y, z, v0.z, v1.x, v1.y, z, v1.z, v2.x, v2.y, z, v2.z,
                        r, g, b, 1.0F, emissive, matId);
            }
        }
    }

    static void addVerticalCylinderY(LitQuadSink s,
            float cx, float y0, float y1, float cz,
            float rBot, float rTop, int segments, boolean capTop,
            float r, float g, float b, float emissive, int matId) {
        int seg = Mth.clamp(segments, 4, MAX_SEGMENTS);
        for (int i = 0; i < seg; i++) {
            float ang = (float) (i * (Math.PI * 2.0) / seg);
            float cs = Mth.cos(ang);
            float sn = Mth.sin(ang);
            RING_A[i].set(cx + cs * rBot, y0, cz + sn * rBot);
            RING_B[i].set(cx + cs * rTop, y1, cz + sn * rTop);
        }
        for (int i = 0; i < seg; i++) {
            int next = (i + 1) % seg;
            Vector3f a0 = RING_A[i];
            Vector3f a1 = RING_A[next];
            Vector3f b1 = RING_B[next];
            Vector3f b0 = RING_B[i];
            s.quad(a0.x, a0.y, a0.z, 0.56F,
                    a1.x, a1.y, a1.z, 0.56F,
                    b1.x, b1.y, b1.z, 0.90F,
                    b0.x, b0.y, b0.z, 0.90F,
                    r, g, b, 1.0F, emissive, matId);
        }
        if (capTop && rTop > 0.002F) {
            int pairs = (seg + 1) / 2;
            for (int p = 0; p < pairs; p++) {
                int i0 = p * 2;
                int i1 = (i0 + 1) % seg;
                int i2 = (i0 + 2) % seg;
                Vector3f v0 = RING_B[i0];
                Vector3f v1 = RING_B[i1];
                Vector3f v2 = RING_B[i2];
                s.quad(cx, y1, cz, 0.90F,
                        v2.x, v2.y, v2.z, 0.90F,
                        v1.x, v1.y, v1.z, 0.90F,
                        v0.x, v0.y, v0.z, 0.90F,
                        r, g, b, 1.0F, emissive, matId);
            }
        }
    }

    static void addWheelX(LitQuadSink s,
            float xInner, float xOuter, float cy, float cz,
            float radius, int segments, int spokeCount, float wheelAngle,
            float tireR, float tireG, float tireB,
            float centerR, float centerG, float centerB) {
        int seg = Mth.clamp(segments, 8, MAX_SEGMENTS);
        float xMid = (xInner + xOuter) * 0.5F;
        float rimInnerR = radius * 0.78F;
        float hubHalfW = Math.abs(xOuter - xInner) * 0.58F;

        for (int i = 0; i < seg; i++) {
            float ang = wheelAngle + (float) (i * (Math.PI * 2.0) / seg);
            float cs = Mth.cos(ang);
            float sn = Mth.sin(ang);
            float ao = 0.44F + 0.46F * (0.5F + 0.5F * sn);
            RING_A[i].set(cy + sn * radius, cz + cs * radius, ao);
            RING_B[i].set(cy + sn * rimInnerR, cz + cs * rimInnerR, ao);
        }

        // 外圈钢箍踏面与两侧环面
        for (int i = 0; i < seg; i++) {
            int next = (i + 1) % seg;
            Vector3f o0 = RING_A[i], o1 = RING_A[next];
            Vector3f in0 = RING_B[i], in1 = RING_B[next];
            s.quad(xInner, o0.x, o0.y, o0.z, xOuter, o0.x, o0.y, o0.z,
                    xOuter, o1.x, o1.y, o1.z, xInner, o1.x, o1.y, o1.z,
                    tireR, tireG, tireB, 1.0F, 0.0F, MAT_BRASS);
            s.quad(xOuter, in0.x, in0.y, in0.z, xOuter, o0.x, o0.y, o0.z,
                    xOuter, o1.x, o1.y, o1.z, xOuter, in1.x, in1.y, in1.z,
                    tireR * 0.96F, tireG * 0.96F, tireB * 0.96F, 1.0F, 0.0F, MAT_BRASS);
            s.quad(xInner, o0.x, o0.y, o0.z, xInner, in0.x, in0.y, in0.z,
                    xInner, in1.x, in1.y, in1.z, xInner, o1.x, o1.y, o1.z,
                    tireR * 0.88F, tireG * 0.88F, tireB * 0.88F, 1.0F, 0.0F, MAT_BRASS);
        }

        // 内凹轮盘
        float discInnerX = (xOuter > xInner) ? (xOuter - (xOuter - xInner) * 0.25F) : (xOuter + (xInner - xOuter) * 0.25F);
        int pairs = (seg + 1) / 2;
        for (int p = 0; p < pairs; p++) {
            int i0 = p * 2;
            int i1 = (i0 + 1) % seg;
            int i2 = (i0 + 2) % seg;
            Vector3f v0 = RING_B[i0], v1 = RING_B[i1], v2 = RING_B[i2];
            s.quad(discInnerX, cy, cz, 0.56F,
                    discInnerX, v0.x, v0.y, v0.z,
                    discInnerX, v1.x, v1.y, v1.z,
                    discInnerX, v2.x, v2.y, v2.z,
                    centerR, centerG, centerB, 1.0F, 0.0F, MAT_PAINT);
        }

        // 旋转黄铜辐条 + 半月配重块
        float spokeX = (xOuter > xInner) ? (xOuter + 0.015F) : (xOuter - 0.015F);
        float spokeLen = rimInnerR * 0.46F;
        for (int sp = 0; sp < spokeCount; sp++) {
            float ang = wheelAngle + (float) (sp * (Math.PI * 2.0) / spokeCount);
            float scy = cy + Mth.sin(ang) * spokeLen;
            float scz = cz + Mth.cos(ang) * spokeLen;
            S_SPOKE_MAT.identity().translate(spokeX, scy, scz).rotateX(-ang);
            addRotatedBox(s, S_SPOKE_MAT, 0.025F, 0.024F, spokeLen, 0.82F, 0.64F, 0.28F, 0.0F, MAT_BRASS, 0.78F);
        }

        // 半月配重块与中心轴帽
        if (radius >= 0.40F) {
            float cwAng = wheelAngle + (float) Math.PI;
            float cwY = cy + Mth.sin(cwAng) * (rimInnerR * 0.54F);
            float cwZ = cz + Mth.cos(cwAng) * (rimInnerR * 0.54F);
            S_SPOKE_MAT.identity().translate(spokeX, cwY, cwZ).rotateX(-cwAng);
            addRotatedBox(s, S_SPOKE_MAT, 0.032F, radius * 0.24F, radius * 0.16F,
                    0.86F, 0.68F, 0.30F, 0.0F, MAT_BRASS, 0.80F);
        }

        addBox(s, xMid - hubHalfW, cy - 0.09F, cz - 0.09F,
                xMid + hubHalfW, cy + 0.09F, cz + 0.09F,
                0.88F, 0.70F, 0.32F, 0.0F, MAT_BRASS, 0.72F, 0.88F);
    }

    static void addRotatedBox(LitQuadSink s, Matrix4f m,
            float hx, float hy, float hz,
            float r, float g, float b, float emissive, int matId, float ao) {
        addRotatedBoxAlpha(s, m, hx, hy, hz, r, g, b, 1.0F, emissive, matId, ao);
    }

    static void addRotatedBoxAlpha(LitQuadSink s, Matrix4f m,
            float hx, float hy, float hz,
            float r, float g, float b, float a, float emissive, int matId, float ao) {
        // +Y
        m.transformPosition(-hx, hy, hz, S_P0);
        m.transformPosition(hx, hy, hz, S_P1);
        m.transformPosition(hx, hy, -hz, S_P2);
        m.transformPosition(-hx, hy, -hz, S_P3);
        s.quad(S_P0.x, S_P0.y, S_P0.z, ao, S_P1.x, S_P1.y, S_P1.z, ao,
                S_P2.x, S_P2.y, S_P2.z, ao, S_P3.x, S_P3.y, S_P3.z, ao,
                r, g, b, a, emissive, matId);
        // -Y
        m.transformPosition(-hx, -hy, -hz, S_P0);
        m.transformPosition(hx, -hy, -hz, S_P1);
        m.transformPosition(hx, -hy, hz, S_P2);
        m.transformPosition(-hx, -hy, hz, S_P3);
        s.quad(S_P0.x, S_P0.y, S_P0.z, ao * 0.78F, S_P1.x, S_P1.y, S_P1.z, ao * 0.78F,
                S_P2.x, S_P2.y, S_P2.z, ao * 0.78F, S_P3.x, S_P3.y, S_P3.z, ao * 0.78F,
                r, g, b, a, emissive, matId);
        // -Z
        m.transformPosition(hx, -hy, -hz, S_P0);
        m.transformPosition(-hx, -hy, -hz, S_P1);
        m.transformPosition(-hx, hy, -hz, S_P2);
        m.transformPosition(hx, hy, -hz, S_P3);
        s.quad(S_P0.x, S_P0.y, S_P0.z, ao * 0.85F, S_P1.x, S_P1.y, S_P1.z, ao * 0.85F,
                S_P2.x, S_P2.y, S_P2.z, ao, S_P3.x, S_P3.y, S_P3.z, ao,
                r, g, b, a, emissive, matId);
        // +Z
        m.transformPosition(-hx, -hy, hz, S_P0);
        m.transformPosition(hx, -hy, hz, S_P1);
        m.transformPosition(hx, hy, hz, S_P2);
        m.transformPosition(-hx, hy, hz, S_P3);
        s.quad(S_P0.x, S_P0.y, S_P0.z, ao * 0.85F, S_P1.x, S_P1.y, S_P1.z, ao * 0.85F,
                S_P2.x, S_P2.y, S_P2.z, ao, S_P3.x, S_P3.y, S_P3.z, ao,
                r, g, b, a, emissive, matId);
        // -X
        m.transformPosition(-hx, -hy, -hz, S_P0);
        m.transformPosition(-hx, -hy, hz, S_P1);
        m.transformPosition(-hx, hy, hz, S_P2);
        m.transformPosition(-hx, hy, -hz, S_P3);
        s.quad(S_P0.x, S_P0.y, S_P0.z, ao * 0.85F, S_P1.x, S_P1.y, S_P1.z, ao * 0.85F,
                S_P2.x, S_P2.y, S_P2.z, ao, S_P3.x, S_P3.y, S_P3.z, ao,
                r, g, b, a, emissive, matId);
        // +X
        m.transformPosition(hx, -hy, hz, S_P0);
        m.transformPosition(hx, -hy, -hz, S_P1);
        m.transformPosition(hx, hy, -hz, S_P2);
        m.transformPosition(hx, hy, hz, S_P3);
        s.quad(S_P0.x, S_P0.y, S_P0.z, ao * 0.85F, S_P1.x, S_P1.y, S_P1.z, ao * 0.85F,
                S_P2.x, S_P2.y, S_P2.z, ao, S_P3.x, S_P3.y, S_P3.z, ao,
                r, g, b, a, emissive, matId);
    }

    static void addTorusRing3D(LitQuadSink s, Matrix4f ringTransform,
            float majorRadius, float tubeHalfRadial, float tubeHalfAxial,
            int segments, float r, float g, float b, float emissive, int matId) {
        int seg = Mth.clamp(segments, 8, MAX_SEGMENTS);
        float rIn = Math.max(0.05F, majorRadius - tubeHalfRadial);
        float rOut = majorRadius + tubeHalfRadial;

        for (int i = 0; i < seg; i++) {
            float ang = (float) (i * (Math.PI * 2.0) / seg);
            float cs = Mth.cos(ang);
            float sn = Mth.sin(ang);
            ringTransform.transformPosition(cs * rIn, sn * rIn, -tubeHalfAxial, TORUS_IN_A[i]);
            ringTransform.transformPosition(cs * rOut, sn * rOut, -tubeHalfAxial, TORUS_OUT_A[i]);
            ringTransform.transformPosition(cs * rIn, sn * rIn, tubeHalfAxial, TORUS_IN_B[i]);
            ringTransform.transformPosition(cs * rOut, sn * rOut, tubeHalfAxial, TORUS_OUT_B[i]);
        }

        for (int i = 0; i < seg; i++) {
            int next = (i + 1) % seg;
            Vector3f ia0 = TORUS_IN_A[i], ia1 = TORUS_IN_A[next];
            Vector3f oa0 = TORUS_OUT_A[i], oa1 = TORUS_OUT_A[next];
            Vector3f ib0 = TORUS_IN_B[i], ib1 = TORUS_IN_B[next];
            Vector3f ob0 = TORUS_OUT_B[i], ob1 = TORUS_OUT_B[next];

            // Outer rim
            s.quad(oa0.x, oa0.y, oa0.z, 0.86F, ob0.x, ob0.y, ob0.z, 0.86F,
                    ob1.x, ob1.y, ob1.z, 0.86F, oa1.x, oa1.y, oa1.z, 0.86F,
                    r, g, b, 1.0F, emissive, matId);
            // Inner rim
            s.quad(ia1.x, ia1.y, ia1.z, 0.62F, ib1.x, ib1.y, ib1.z, 0.62F,
                    ib0.x, ib0.y, ib0.z, 0.62F, ia0.x, ia0.y, ia0.z, 0.62F,
                    r, g, b, 1.0F, emissive, matId);
            // Front face (-Z local)
            s.quad(ia0.x, ia0.y, ia0.z, 0.80F, oa0.x, oa0.y, oa0.z, 0.88F,
                    oa1.x, oa1.y, oa1.z, 0.88F, ia1.x, ia1.y, ia1.z, 0.80F,
                    r, g, b, 1.0F, emissive, matId);
            // Back face (+Z local)
            s.quad(ib1.x, ib1.y, ib1.z, 0.80F, ob1.x, ob1.y, ob1.z, 0.88F,
                    ob0.x, ob0.y, ob0.z, 0.88F, ib0.x, ib0.y, ib0.z, 0.80F,
                    r, g, b, 1.0F, emissive, matId);
        }
    }
}
