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
import net.exmo.sre.loading.TitleGeometryPrimitives.LitQuadSink;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static net.exmo.sre.loading.TitleGeometryPrimitives.*;

@Environment(EnvType.CLIENT)
final class TitleEnvironmentBuilder {

    static final float GATE_X = 1.6F;
    static final float GATE_Y = 3.8F;
    static final float GATE_Z = -48.0F;

    private static final int BAY_MIN = -6;
    private static final int BAY_MAX = 4;
    private static final float BAY_LEN = 11.0F;
    private static final float[] BAY_THRESHOLDS = new float[BAY_MAX - BAY_MIN + 1];

    private static final int DEBRIS_COUNT = 96;
    private static final float[] DEBRIS_S1 = new float[DEBRIS_COUNT];
    private static final float[] DEBRIS_S2 = new float[DEBRIS_COUNT];
    private static final float[] DEBRIS_S3 = new float[DEBRIS_COUNT];

    private static final int SPARK_COUNT = 44;
    private static final float[] SPARK_S1 = new float[SPARK_COUNT];
    private static final float[] SPARK_S2 = new float[SPARK_COUNT];
    private static final float[] SPARK_S3 = new float[SPARK_COUNT];

    private static final int WARP_STREAK_COUNT = 40;
    private static final float[] STREAK_S1 = new float[WARP_STREAK_COUNT];
    private static final float[] STREAK_S2 = new float[WARP_STREAK_COUNT];

    private static final int FIREFLY_COUNT = 36;
    private static final float[] FLY_S1 = new float[FIREFLY_COUNT];
    private static final float[] FLY_S2 = new float[FIREFLY_COUNT];
    private static final float[] FLY_S3 = new float[FIREFLY_COUNT];

    private static final Matrix4f S_MAT = new Matrix4f();

    static {
        for (int i = BAY_MIN; i <= BAY_MAX; i++) {
            BAY_THRESHOLDS[i - BAY_MIN] = 0.06F + frac((float) Math.sin((i + 17) * 41.7F) * 19384.2F) * 0.44F;
        }
        for (int i = 0; i < DEBRIS_COUNT; i++) {
            DEBRIS_S1[i] = frac((float) Math.sin(i * 19.31F) * 43758.5453F);
            DEBRIS_S2[i] = frac((float) Math.sin(i * 73.17F) * 29183.2143F);
            DEBRIS_S3[i] = frac((float) Math.sin(i * 41.89F) * 19283.7192F);
        }
        for (int i = 0; i < SPARK_COUNT; i++) {
            SPARK_S1[i] = frac((float) Math.sin((i + 5) * 37.91F) * 28491.317F);
            SPARK_S2[i] = frac((float) Math.sin((i + 5) * 83.47F) * 19473.829F);
            SPARK_S3[i] = frac((float) Math.sin((i + 5) * 53.19F) * 41928.513F);
        }
        for (int i = 0; i < WARP_STREAK_COUNT; i++) {
            STREAK_S1[i] = frac((float) Math.sin(i * 33.71F) * 18392.1F);
            STREAK_S2[i] = frac((float) Math.sin(i * 91.13F) * 29481.7F);
        }
        for (int i = 0; i < FIREFLY_COUNT; i++) {
            FLY_S1[i] = frac((float) Math.sin(i * 12.9898F) * 43758.5453F);
            FLY_S2[i] = frac((float) Math.sin(i * 78.233F) * 29183.2143F);
            FLY_S3[i] = frac((float) Math.sin(i * 45.164F) * 19283.7192F);
        }
    }

    private TitleEnvironmentBuilder() {
    }

    static void buildEnvironment(LitQuadSink s, float time, float shatter, float cosmic,
            float railGrow, float wormhole) {
        if (shatter < 0.90F) {
            buildDissolvingSea(s, time, shatter);
        }
        if (shatter < 0.65F) {
            buildCoastalSilhouettes(s, time, shatter);
        }
        if (shatter < 0.56F) {
            buildViaduct(s, time, shatter);
        }
        if (shatter > 0.03F && shatter < 0.99F) {
            buildShatteredDebris(s, time, shatter);
        }
        if (railGrow > 0.01F) {
            buildAstralRails(s, time, cosmic, railGrow);
        }
        if (wormhole > 0.02F) {
            buildCelestialAstrolabeGate(s, time, wormhole);
        }
        if (cosmic > 0.55F) {
            buildPassingAstralBuoys(s, time, smoothstep(0.55F, 0.85F, cosmic));
        }
    }

    static void buildDissolvingSea(LitQuadSink s, float time, float shatter) {
        final int cols = 6;
        final int rows = 8;
        final float tileW = 58.0F;
        final float tileL = 32.0F;
        final float startX = -174.0F;
        final float startZ = -180.0F;

        for (int ix = 0; ix < cols; ix++) {
            float x0 = startX + ix * tileW;
            float x1 = x0 + tileW;
            float normX = Math.abs((ix - 2.5F) / 2.5F);
            for (int iz = 0; iz < rows; iz++) {
                float z0 = startZ + iz * tileL;
                float z1 = z0 + tileL;
                float normZ = iz / (float) (rows - 1);
                float tileThresh = 0.36F + (1.0F - normX) * 0.24F + normZ * 0.28F;
                if (shatter >= tileThresh) {
                    continue;
                }
                float fadeStart = Math.max(0.0F, tileThresh - 0.32F);
                float alpha = 1.0F - smoothstep(fadeStart, tileThresh, shatter);
                if (alpha <= 0.015F) {
                    continue;
                }
                float sinkStart = Math.max(0.0F, tileThresh - 0.26F);
                float sinkP = smoothstep(sinkStart, tileThresh, shatter);
                float yBase = -8.5F - sinkP * sinkP * 6.5F + Mth.sin(time * 1.3F + ix * 0.9F + iz * 1.1F) * 0.04F;
                float tilt = sinkP * 0.55F * ((ix & 1) == 0 ? 1.0F : -1.0F);
                s.quad(
                        x0, yBase - tilt, z0, 0.85F,
                        x1, yBase + tilt, z0, 0.85F,
                        x1, yBase + tilt, z1, 0.85F,
                        x0, yBase - tilt, z1, 0.85F,
                        0.035F, 0.055F, 0.115F, alpha, 0.0F, MAT_WATER);
            }
        }
    }

    static void buildCoastalSilhouettes(LitQuadSink s, float time, float shatter) {
        // 16 座左右双层海岸连绵山脊（多面体斜坡棱柱叠合，彻底替换方块山）
        float[][] ridges = {
                // { cx, cz, halfW, halfLen, height, r, g, b }
                { -72.0F, -118.0F, 26.0F, 32.0F, 25.0F, 0.055F, 0.072F, 0.138F },
                { -52.0F, -78.0F, 18.0F, 24.0F, 16.5F, 0.072F, 0.088F, 0.156F },
                { -78.0F, -48.0F, 24.0F, 28.0F, 21.0F, 0.060F, 0.076F, 0.142F },
                { -54.0F, -18.0F, 16.0F, 20.0F, 13.5F, 0.078F, 0.092F, 0.158F },
                { -84.0F, 14.0F, 25.0F, 28.0F, 20.0F, 0.058F, 0.074F, 0.138F },
                { -48.0F, 34.0F, 16.0F, 18.0F, 12.0F, 0.076F, 0.090F, 0.152F },
                { -96.0F, -90.0F, 30.0F, 36.0F, 29.0F, 0.046F, 0.062F, 0.122F },
                { -44.0F, -104.0F, 15.0F, 18.0F, 12.5F, 0.074F, 0.088F, 0.150F },

                { 74.0F, -124.0F, 28.0F, 34.0F, 27.0F, 0.052F, 0.068F, 0.132F },
                { 54.0F, -86.0F, 19.0F, 24.0F, 17.5F, 0.068F, 0.084F, 0.148F },
                { 82.0F, -52.0F, 24.0F, 28.0F, 22.0F, 0.058F, 0.074F, 0.138F },
                { 42.0F, -62.0F, 11.0F, 13.0F, 6.2F, 0.082F, 0.095F, 0.156F },
                { 56.0F, -22.0F, 17.0F, 22.0F, 14.5F, 0.074F, 0.088F, 0.152F },
                { 88.0F, 12.0F, 26.0F, 30.0F, 21.5F, 0.056F, 0.072F, 0.136F },
                { 52.0F, 30.0F, 16.0F, 20.0F, 13.0F, 0.072F, 0.086F, 0.148F },
                { 98.0F, -96.0F, 32.0F, 38.0F, 30.0F, 0.044F, 0.060F, 0.118F }
        };

        for (int i = 0; i < ridges.length; i++) {
            float[] rg = ridges[i];
            float thresh = 0.22F + (i % 8) * 0.052F;
            if (shatter >= thresh) {
                continue;
            }
            float lift = shatter > thresh - 0.14F ? (shatter - (thresh - 0.14F)) / 0.14F : 0.0F;
            float jx = Mth.sin(time * 42.0F + i * 2.1F) * 0.09F * lift;
            float jy = lift * lift * 0.45F;
            float yBase = -8.6F + jy;
            float cx = rg[0] + jx;
            float cz = rg[1];
            float hw = rg[2];
            float hl = rg[3];
            float h = rg[4];

            // 下半坡面棱柱 + 上半偏置峰脊棱柱
            addTaperedPrismZ(s, cx, yBase + h * 0.26F, hw, h * 0.26F, cz - hl,
                    cx, yBase + h * 0.26F, hw * 0.88F, h * 0.24F, cz + hl,
                    rg[5], rg[6], rg[7], 0.0F, MAT_STONE, 0.36F, 0.78F);
            addTaperedPrismZ(s, cx + (i % 2 == 0 ? -hw * 0.12F : hw * 0.12F), yBase + h * 0.68F, hw * 0.48F, h * 0.28F, cz - hl * 0.58F,
                    cx, yBase + h * 0.64F, hw * 0.36F, h * 0.24F, cz + hl * 0.62F,
                    rg[5] * 1.15F, rg[6] * 1.15F, rg[7] * 1.12F, 0.0F, MAT_STONE, 0.62F, 0.90F);
        }

        // 右前方海岬八角锥台灯塔 (x = 34.0F, z = -62.0F) + 港湾岸灯
        float lhThresh = 0.48F;
        if (shatter < lhThresh) {
            float lift = shatter > lhThresh - 0.14F ? (shatter - (lhThresh - 0.14F)) / 0.14F : 0.0F;
            float lx = 34.0F + Mth.sin(time * 46.0F) * 0.08F * lift;
            float ly = -8.4F + lift * lift * 0.4F;
            float lz = -62.0F;

            // 礁石台座 -> 八角锥白石塔身 -> 黄铜回廊 -> 发光灯笼室 -> 黄铜尖顶
            addVerticalCylinderY(s, lx, ly, ly + 2.2F, lz, 3.6F, 2.5F, 8, true,
                    0.16F, 0.17F, 0.22F, 0.0F, MAT_STONE);
            addVerticalCylinderY(s, lx, ly + 2.2F, ly + 11.4F, lz, 1.55F, 0.92F, 8, true,
                    0.76F, 0.74F, 0.70F, 0.0F, MAT_STONE);
            addVerticalCylinderY(s, lx, ly + 11.4F, ly + 11.9F, lz, 1.38F, 1.38F, 8, true,
                    0.82F, 0.62F, 0.24F, 0.0F, MAT_BRASS);
            addVerticalCylinderY(s, lx, ly + 11.9F, ly + 13.4F, lz, 0.78F, 0.78F, 8, false,
                    1.00F, 0.90F, 0.56F, 1.65F, MAT_ASTRAL);
            addVerticalCylinderY(s, lx, ly + 13.4F, ly + 14.8F, lz, 1.02F, 0.12F, 8, true,
                    0.84F, 0.64F, 0.26F, 0.0F, MAT_BRASS);

            float[][] shoreLights = {
                    { -32.0F, -7.8F, -52.0F },
                    { -35.0F, -7.2F, -47.0F },
                    { -38.5F, -7.5F, -24.0F },
                    { 31.5F, -7.6F, -56.0F },
                    { 30.5F, -7.4F, -28.0F }
            };
            float lightFade = 1.0F - shatter / lhThresh;
            for (int i = 0; i < shoreLights.length; i++) {
                float tw = (0.72F + 0.28F * Mth.sin(time * 2.1F + i * 1.9F)) * lightFade;
                float px = shoreLights[i][0], py = shoreLights[i][1], pz = shoreLights[i][2];
                addBox(s, px - 0.20F, py, pz - 0.20F, px + 0.20F, py + 0.42F, pz + 0.20F,
                        1.00F * tw, 0.80F * tw, 0.40F * tw, 1.10F * tw, MAT_ASTRAL, 0.80F, 0.92F);
            }
        }
    }

    static void buildViaduct(LitQuadSink s, float time, float shatter) {
        float scrollZ = (time * 5.8F) % BAY_LEN;
        for (int i = BAY_MIN; i <= BAY_MAX; i++) {
            float zCenter = i * BAY_LEN + scrollZ;
            float bayThresh = BAY_THRESHOLDS[i - BAY_MIN];
            if (shatter < bayThresh) {
                float preJitter = 0.0F;
                float preY = 0.0F;
                if (shatter > bayThresh - 0.14F) {
                    float lift = (shatter - (bayThresh - 0.14F)) / 0.14F;
                    preY = lift * lift * 0.38F;
                    preJitter = Mth.sin(time * 54.0F + i * 3.1F) * 0.08F * lift;
                }
                buildViaductBay(s, time, zCenter + preJitter, preY, (i & 1) == 0);
            }
        }
    }

    private static void buildViaductBay(LitQuadSink s, float time, float zCenter, float yOffset,
            boolean hasCatenaryPortal) {
        float z0 = zCenter - BAY_LEN * 0.5F;
        float z1 = zCenter + BAY_LEN * 0.5F;

        // 1. 桥面石板 + 深色道砟床 + 双侧雕花黄铜护栏与镂空立柱 (Balusters)
        addBox(s, -2.92F, -0.56F + yOffset, z0, 2.92F, yOffset, z1,
                0.19F, 0.18F, 0.23F, 0.0F, MAT_STONE, 0.52F, 0.84F);
        addBox(s, -1.72F, yOffset, z0, 1.72F, 0.13F + yOffset, z1,
                0.11F, 0.10F, 0.13F, 0.0F, MAT_STONE, 0.44F, 0.72F);

        // 两侧黄铜护栏顶梁、底梁与镂空立柱
        for (int side = -1; side <= 1; side += 2) {
            float rx = side * 2.78F;
            addBox(s, rx - 0.10F, -0.14F + yOffset, z0, rx + 0.10F, 0.12F + yOffset, z1,
                    0.72F, 0.54F, 0.24F, 0.0F, MAT_BRASS, 0.58F, 0.84F);
            addBox(s, rx - 0.06F, 0.56F + yOffset, z0, rx + 0.06F, 0.65F + yOffset, z1,
                    0.82F, 0.64F, 0.28F, 0.0F, MAT_BRASS, 0.72F, 0.90F);
            int balusters = 8;
            for (int b = 0; b < balusters; b++) {
                float bz = z0 + (b + 0.5F) * (BAY_LEN / balusters);
                addBox(s, rx - 0.035F, 0.12F + yOffset, bz - 0.035F,
                        rx + 0.035F, 0.56F + yOffset, bz + 0.035F,
                        0.68F, 0.50F, 0.22F, 0.0F, MAT_BRASS, 0.56F, 0.82F);
            }
        }

        // 双钢轨与高密度枕木
        addBox(s, -0.92F, 0.14F + yOffset, z0, -0.78F, 0.26F + yOffset, z1,
                0.76F, 0.68F, 0.56F, 0.0F, MAT_BRASS, 0.68F, 0.90F);
        addBox(s, 0.78F, 0.14F + yOffset, z0, 0.92F, 0.26F + yOffset, z1,
                0.76F, 0.68F, 0.56F, 0.0F, MAT_BRASS, 0.68F, 0.90F);
        int ties = 10;
        float step = BAY_LEN / ties;
        for (int t = 0; t < ties; t++) {
            float tz = z0 + t * step + step * 0.25F;
            addBox(s, -1.28F, 0.10F + yOffset, tz, 1.28F, 0.18F + yOffset, tz + 0.34F,
                    0.22F, 0.16F, 0.11F, 0.0F, MAT_STONE, 0.42F, 0.68F);
        }

        // 2. 带前后六棱分水尖的古典石墩 (y = -8.55 .. -0.56)
        addBox(s, -1.68F, -8.55F + yOffset, zCenter - 0.95F, 1.68F, -1.15F + yOffset, zCenter + 0.95F,
                0.17F, 0.16F, 0.20F, 0.0F, MAT_STONE, 0.28F, 0.66F);
        // 六棱分水尖 (左右侧突出尖劈)
        addTaperedPrismZ(s, -1.98F, -4.85F + yOffset, 0.42F, 3.70F, zCenter,
                -1.68F, -4.85F + yOffset, 0.06F, 3.70F, zCenter - 0.90F,
                0.15F, 0.15F, 0.19F, 0.0F, MAT_STONE, 0.25F, 0.62F);
        addTaperedPrismZ(s, 1.98F, -4.85F + yOffset, 0.42F, 3.70F, zCenter,
                1.68F, -4.85F + yOffset, 0.06F, 3.70F, zCenter + 0.90F,
                0.15F, 0.15F, 0.19F, 0.0F, MAT_STONE, 0.25F, 0.62F);
        // 柱头双层挑檐 + 黄铜束带
        addBox(s, -1.86F, -1.38F + yOffset, zCenter - 1.05F, 1.86F, -1.14F + yOffset, zCenter + 1.05F,
                0.70F, 0.52F, 0.23F, 0.0F, MAT_BRASS, 0.56F, 0.84F);
        addBox(s, -2.42F, -1.14F + yOffset, zCenter - 1.24F, 2.42F, -0.56F + yOffset, zCenter + 1.24F,
                0.23F, 0.22F, 0.26F, 0.0F, MAT_STONE, 0.46F, 0.78F);
        // 入水处微弱海水白沫环
        float foamPulse = 0.65F + 0.35F * Mth.sin(time * 2.4F + zCenter * 0.4F);
        addBoxAlpha(s, -2.48F, -8.52F + yOffset, zCenter - 1.28F, 2.48F, -8.40F + yOffset, zCenter + 1.28F,
                0.56F * foamPulse, 0.70F * foamPulse, 0.88F * foamPulse, 0.55F, 0.20F, MAT_ASTRAL, 0.75F, 0.90F);

        // 3. 真圆弧 9 段楔石半圆拱券 + 黄铜包边拱顶石 (连接本跨桥墩与下一跨桥墩)
        float archZMid = zCenter + BAY_LEN * 0.5F;
        float archCy = -3.95F + yOffset;
        float archR = 3.65F;
        int archSegs = 9;
        for (int a = 0; a < archSegs; a++) {
            float tAng = (a + 0.5F) / archSegs;
            float ang = (float) (Math.PI * (1.0F - tAng));
            float az = archZMid + Mth.cos(ang) * archR;
            float ay = archCy + Mth.sin(ang) * 3.10F;
            boolean keystone = (a == 4);
            float stoneTop = -0.56F + yOffset;
            float stoneBot = Math.min(stoneTop - 0.12F, ay - (keystone ? 0.18F : 0.06F));
            float segAo = 0.35F + 0.45F * Mth.sin(ang);

            // 左右拱圈肋 + 拱腹石柱
            addBox(s, -2.38F, stoneBot, az - 0.48F, -1.72F, stoneTop, az + 0.48F,
                    keystone ? 0.76F : 0.19F, keystone ? 0.56F : 0.18F, keystone ? 0.24F : 0.23F,
                    0.0F, keystone ? MAT_BRASS : MAT_STONE, segAo, 0.82F);
            addBox(s, 1.72F, stoneBot, az - 0.48F, 2.38F, stoneTop, az + 0.48F,
                    keystone ? 0.76F : 0.19F, keystone ? 0.56F : 0.18F, keystone ? 0.24F : 0.23F,
                    0.0F, keystone ? MAT_BRASS : MAT_STONE, segAo, 0.82F);
        }

        // 4. 欧式涡卷弯臂六角琉璃路灯（每跨两侧各一盏）
        buildViaductLantern(s, -2.62F, yOffset, zCenter, 1.0F);
        buildViaductLantern(s, 2.62F, yOffset, zCenter, -1.0F);

        // 5. 古典黄铜接触网门架 + 抛物线弧垂铜导线
        if (hasCatenaryPortal) {
            float pz0 = zCenter - 0.09F;
            float pz1 = zCenter + 0.09F;
            addBox(s, -2.84F, yOffset, pz0, -2.66F, 5.56F + yOffset, pz1,
                    0.46F, 0.35F, 0.18F, 0.0F, MAT_BRASS, 0.52F, 0.86F);
            addBox(s, 2.66F, yOffset, pz0, 2.84F, 5.56F + yOffset, pz1,
                    0.46F, 0.35F, 0.18F, 0.0F, MAT_BRASS, 0.52F, 0.86F);
            addBox(s, -2.88F, 5.42F + yOffset, pz0 - 0.02F, 2.88F, 5.62F + yOffset, pz1 + 0.02F,
                    0.62F, 0.46F, 0.22F, 0.0F, MAT_BRASS, 0.68F, 0.90F);
            // 斜撑与瓷绝缘子
            for (int side = -1; side <= 1; side += 2) {
                S_MAT.identity().translate(side * 2.32F, 5.10F + yOffset, zCenter).rotateZ(side * 0.78F);
                addRotatedBox(s, S_MAT, 0.05F, 0.58F, 0.05F, 0.72F, 0.54F, 0.24F, 0.0F, MAT_BRASS, 0.82F);
                addVerticalCylinderY(s, side * 1.08F, 5.14F + yOffset, 5.42F + yOffset, zCenter,
                        0.09F, 0.07F, 6, true, 0.82F, 0.86F, 0.92F, 0.0F, MAT_STONE);
            }

            // 6 段折线拟合自然弧垂悬链线接触网铜导线（跨距 2 * BAY_LEN = 22.0F）
            float spanLen = BAY_LEN * 2.0F;
            int catSegs = 6;
            for (int c = 0; c < catSegs; c++) {
                float u0 = c / (float) catSegs;
                float u1 = (c + 1) / (float) catSegs;
                float cz0 = zCenter + u0 * spanLen;
                float cz1 = zCenter + u1 * spanLen;
                float sag0 = -0.38F * (4.0F * u0 * (1.0F - u0));
                float sag1 = -0.38F * (4.0F * u1 * (1.0F - u1));
                float yAvg = 5.16F + yOffset + (sag0 + sag1) * 0.5F;
                float pitch = (float) Math.atan2(-(sag1 - sag0), cz1 - cz0);
                float segHalf = Mth.sqrt((cz1 - cz0) * (cz1 - cz0) + (sag1 - sag0) * (sag1 - sag0)) * 0.51F;
                for (int side = -1; side <= 1; side += 2) {
                    S_MAT.identity().translate(side * 1.08F, yAvg, (cz0 + cz1) * 0.5F).rotateX(pitch);
                    addRotatedBox(s, S_MAT, 0.024F, 0.024F, segHalf, 0.58F, 0.44F, 0.24F, 0.0F, MAT_BRASS, 0.82F);
                }
            }
        }
    }

    private static void buildViaductLantern(LitQuadSink s, float x, float yOffset, float z, float inwardSign) {
        addVerticalCylinderY(s, x, yOffset, 0.54F + yOffset, z, 0.16F, 0.11F, 6, true,
                0.42F, 0.32F, 0.17F, 0.0F, MAT_BRASS);
        addVerticalCylinderY(s, x, 0.54F + yOffset, 3.38F + yOffset, z, 0.055F, 0.045F, 6, false,
                0.56F, 0.42F, 0.21F, 0.0F, MAT_BRASS);
        // 涡卷弯臂
        float armMid = x + inwardSign * 0.24F;
        S_MAT.identity().translate(armMid, 3.36F + yOffset, z).rotateZ(inwardSign * -0.25F);
        addRotatedBox(s, S_MAT, 0.28F, 0.045F, 0.045F, 0.76F, 0.58F, 0.25F, 0.0F, MAT_BRASS, 0.84F);

        float lx = x + inwardSign * 0.44F;
        addVerticalCylinderY(s, lx, 2.90F + yOffset, 3.24F + yOffset, z, 0.13F, 0.16F, 6, false,
                1.00F, 0.86F, 0.50F, 1.35F, MAT_ASTRAL);
        addVerticalCylinderY(s, lx, 3.24F + yOffset, 3.44F + yOffset, z, 0.22F, 0.03F, 6, true,
                0.52F, 0.39F, 0.20F, 0.0F, MAT_BRASS);
    }

    static void buildShatteredDebris(LitQuadSink s, float time, float shatter) {
        final float lifeSpan = 0.48F;
        for (int i = 0; i < DEBRIS_COUNT; i++) {
            float s1 = DEBRIS_S1[i];
            float s2 = DEBRIS_S2[i];
            float s3 = DEBRIS_S3[i];

            float spawnAt = s1 * 0.50F;
            float age = (shatter - spawnAt) / lifeSpan;
            if (age <= 0.0F || age >= 1.0F) {
                continue;
            }

            boolean fromViaduct = (i % 3) != 0;
            float ox = fromViaduct
                    ? (s2 - 0.5F) * 6.0F
                    : ((i % 2 == 0 ? 1.0F : -1.0F) * (24.0F + s2 * 36.0F));
            float oy = fromViaduct ? (-3.5F + s3 * 4.5F) : (-6.0F + s3 * 13.0F);
            float oz = -68.0F + s1 * 96.0F;

            float burst = Mth.sin(Math.min(1.0F, age * 1.45F) * (float) Math.PI);
            float pull = age * age;
            float spiralAng = age * 4.5F + i * 0.9F;
            float swirlR = (1.0F - pull) * (1.8F + s2 * 3.6F) * burst;

            float cx = Mth.lerp(pull, ox, GATE_X) + Mth.cos(spiralAng) * swirlR;
            float cy = Mth.lerp(pull, oy, GATE_Y) + burst * (1.6F + s3 * 3.5F) + Mth.sin(spiralAng) * swirlR * 0.65F;
            float cz = Mth.lerp(pull, oz, GATE_Z);

            float scale = (1.0F - pull * 0.78F);
            float hx = (0.20F + s3 * 0.34F) * scale;
            float hy = ((i % 4 == 0) ? hx * 0.45F : hx) * scale;
            float hz = ((i % 5 == 0) ? hx * 2.1F : hx) * scale;
            if (hx <= 0.03F) {
                continue;
            }

            int kind = i % 7;
            int mat = (kind == 0) ? MAT_BRASS : (kind == 1 ? MAT_ASTRAL : MAT_STONE);
            float r = (mat == MAT_BRASS) ? 0.82F : (mat == MAT_ASTRAL ? 0.52F : (0.16F + s2 * 0.08F));
            float g = (mat == MAT_BRASS) ? 0.62F : (mat == MAT_ASTRAL ? 0.88F : (0.16F + s2 * 0.07F));
            float bl = (mat == MAT_BRASS) ? 0.26F : (mat == MAT_ASTRAL ? 1.00F : (0.22F + s2 * 0.08F));
            float em = (mat == MAT_ASTRAL) ? 1.10F : 0.0F;

            float spin = (time * 1.5F + age * 6.5F) * (0.6F + s1);
            S_MAT.identity()
                    .translate(cx, cy, cz)
                    .rotateY(spin * (i % 2 == 0 ? 1.0F : -1.0F) + s1 * 6.28F)
                    .rotateX(spin * 0.75F + s2 * 6.28F);
            addRotatedBox(s, S_MAT, hx, hy, hz, r, g, bl, em, mat, 0.82F);
        }
    }

    static void buildAstralRails(LitQuadSink s, float time, float cosmic, float railGrow) {
        float glow = Mth.clamp(Math.max(cosmic, railGrow * 0.92F), 0.0F, 1.0F);
        float zFront = Mth.lerp(easeOutCubic(railGrow), 16.0F, GATE_Z + 1.8F);
        float zBack = 46.0F;

        // 分段铺设星轨，z < -16.5 后平滑横向弯曲并微扬汇入天体仪星门中心 (GATE_X, GATE_Y - 2.6)
        int segs = 28;
        float span = zBack - zFront;
        if (span <= 0.5F) {
            return;
        }
        for (int i = 0; i < segs; i++) {
            float za = zBack - (i / (float) segs) * span;
            float zb = zBack - ((i + 1) / (float) segs) * span;
            float cxA = railCenterX(za), cyA = railCenterY(za);
            float cxB = railCenterX(zb), cyB = railCenterY(zb);

            // 左右星银冰青高光主轨
            emitRailStrip(s, cxA - 0.88F, cyA + 0.16F, za, cxB - 0.88F, cyB + 0.16F, zb,
                    0.09F, 0.06F, 0.55F * glow, 0.90F * glow, 1.00F * glow, 1.35F * glow);
            emitRailStrip(s, cxA + 0.88F, cyA + 0.16F, za, cxB + 0.88F, cyB + 0.16F, zb,
                    0.09F, 0.06F, 0.55F * glow, 0.90F * glow, 1.00F * glow, 1.35F * glow);
            // 中央香槟金能量导轨
            emitRailStrip(s, cxA, cyA + 0.12F, za, cxB, cyB + 0.12F, zb,
                    0.11F, 0.04F, 1.00F * glow, 0.84F * glow, 0.44F * glow, 1.45F * glow);
        }

        // 流动的翼状星芒符文枕木
        float step = 2.5F;
        float scrollZ = (time * 10.5F) % step;
        for (int i = -20; i <= 18; i++) {
            float sz = i * step + scrollZ;
            if (sz < zFront || sz > zBack) {
                continue;
            }
            float cx = railCenterX(sz);
            float cy = railCenterY(sz) + 0.11F;
            float pulse = 0.72F + 0.28F * Mth.sin(time * 4.4F - sz * 0.35F);
            float rg = 0.98F * glow * pulse;
            float gg = 0.82F * glow * pulse;
            float bg = 0.44F * glow * pulse;
            float em = 1.20F * glow * pulse;
            s.quad(cx - 1.45F, cy, sz + 0.40F, 0.90F,
                    cx - 0.08F, cy, sz, 0.90F,
                    cx - 0.08F, cy, sz + 0.20F, 0.90F,
                    cx - 1.45F, cy, sz + 0.60F, 0.90F,
                    rg, gg, bg, 1.0F, em, MAT_ASTRAL);
            s.quad(cx + 0.08F, cy, sz, 0.90F,
                    cx + 1.45F, cy, sz + 0.40F, 0.90F,
                    cx + 1.45F, cy, sz + 0.60F, 0.90F,
                    cx + 0.08F, cy, sz + 0.20F, 0.90F,
                    rg, gg, bg, 1.0F, em, MAT_ASTRAL);
        }
    }

    private static float railCenterX(float z) {
        if (z >= -16.5F) {
            return 0.0F;
        }
        float t = smoothstep(-16.5F, GATE_Z, z);
        return Mth.lerp(t, 0.0F, GATE_X);
    }

    private static float railCenterY(float z) {
        if (z >= -16.5F) {
            return 0.0F;
        }
        float t = smoothstep(-16.5F, GATE_Z, z);
        return Mth.lerp(t * t, 0.0F, GATE_Y - 2.4F);
    }

    private static void emitRailStrip(LitQuadSink s,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float hw, float hh,
            float r, float g, float b, float emissive) {
        // 顶面 + 左右侧面，足够构成亮晶立体星轨
        s.quad(x0 - hw, y0 + hh, z0, 0.92F, x1 - hw, y1 + hh, z1, 0.92F,
                x1 + hw, y1 + hh, z1, 0.92F, x0 + hw, y0 + hh, z0, 0.92F,
                r, g, b, 1.0F, emissive, MAT_ASTRAL);
        s.quad(x0 - hw, y0 - hh, z0, 0.80F, x1 - hw, y1 - hh, z1, 0.80F,
                x1 - hw, y1 + hh, z1, 0.90F, x0 - hw, y0 + hh, z0, 0.90F,
                r * 0.88F, g * 0.88F, b * 0.88F, 1.0F, emissive * 0.85F, MAT_ASTRAL);
        s.quad(x1 + hw, y1 - hh, z1, 0.80F, x0 + hw, y0 - hh, z0, 0.80F,
                x0 + hw, y0 + hh, z0, 0.90F, x1 + hw, y1 + hh, z1, 0.90F,
                r * 0.88F, g * 0.88F, b * 0.88F, 1.0F, emissive * 0.85F, MAT_ASTRAL);
    }

    static void buildCelestialAstrolabeGate(LitQuadSink s, float time, float wormhole) {
        float open = easeOutCubic(wormhole);
        float scale = 0.22F + 0.78F * open;

        // 1. 外层主星盘黄铜巨环 (R = 10.8F) + 12 枚星象指针尖齿 + 内缘星青导光细环
        S_MAT.identity()
                .translate(GATE_X, GATE_Y, GATE_Z)
                .rotateY(-0.14F)
                .rotateX(0.08F)
                .rotateZ(time * 0.14F);
        addTorusRing3D(s, S_MAT, 10.8F * scale, 0.42F * scale, 0.28F, 24,
                0.86F, 0.66F, 0.28F, 0.0F, MAT_BRASS);
        addTorusRing3D(s, S_MAT, 10.1F * scale, 0.11F * scale, 0.16F, 24,
                0.48F, 0.90F, 1.00F, 1.25F * open, MAT_ASTRAL);

        for (int i = 0; i < 12; i++) {
            float ang = time * 0.14F + (float) (i * (Math.PI * 2.0) / 12.0);
            float rad = 11.45F * scale;
            S_MAT.identity()
                    .translate(GATE_X, GATE_Y, GATE_Z)
                    .rotateY(-0.14F)
                    .rotateX(0.08F)
                    .rotateZ(ang)
                    .translate(rad, 0.0F, 0.0F);
            boolean major = (i % 3 == 0);
            addRotatedBox(s, S_MAT, (major ? 0.95F : 0.55F) * scale, 0.14F * scale, 0.16F,
                    major ? 1.00F : 0.88F, major ? 0.88F : 0.68F, major ? 0.54F : 0.29F,
                    major ? 1.15F * open : 0.0F, major ? MAT_ASTRAL : MAT_BRASS, 0.90F);
        }

        // 2. 中层陀螺万向环 (R = 8.0F, 倾斜 26 度绕复合轴三维进动)
        S_MAT.identity()
                .translate(GATE_X, GATE_Y, GATE_Z)
                .rotateY(Mth.sin(time * 0.24F) * 0.36F + time * 0.18F)
                .rotateX(0.45F + Mth.cos(time * 0.19F) * 0.18F)
                .rotateZ(-time * 0.26F);
        addTorusRing3D(s, S_MAT, 8.0F * scale, 0.30F * scale, 0.22F, 20,
                0.92F, 0.74F, 0.34F, 0.15F * open, MAT_BRASS);
        addTorusRing3D(s, S_MAT, 7.45F * scale, 0.09F * scale, 0.14F, 20,
                0.98F, 0.86F, 0.56F, 1.35F * open, MAT_ASTRAL);

        // 3. 内层高速符文聚焦环 (R = 5.4F, 高发光金青星晶环)
        S_MAT.identity()
                .translate(GATE_X, GATE_Y, GATE_Z + 0.45F)
                .rotateY(0.18F)
                .rotateX(-0.22F + Mth.sin(time * 0.33F) * 0.14F)
                .rotateZ(-time * 0.52F);
        addTorusRing3D(s, S_MAT, 5.4F * scale, 0.18F * scale, 0.16F, 16,
                0.52F, 0.92F, 1.00F, 1.65F * open, MAT_ASTRAL);

        // 4. 四座悬浮守门方尖星碑 (Obelisk Pylons)
        float[][] pylonOffsets = {
                { -13.4F, 9.6F, 2.2F },
                { 13.4F, 9.6F, 2.2F },
                { -12.6F, -5.8F, 3.0F },
                { 12.6F, -5.8F, 3.0F }
        };
        for (int p = 0; p < pylonOffsets.length; p++) {
            float[] off = pylonOffsets[p];
            float hover = Mth.sin(time * 1.15F + p * 1.57F) * 0.45F;
            float px = GATE_X + off[0] * scale;
            float py = GATE_Y + off[1] * scale + hover;
            float pz = GATE_Z + off[2];
            float tiltZ = (off[0] > 0 ? -0.14F : 0.14F);

            S_MAT.identity().translate(px, py, pz).rotateZ(tiltZ).rotateY(time * 0.25F + p);
            addRotatedBox(s, S_MAT, 0.52F * scale, 2.25F * scale, 0.52F * scale,
                    0.10F, 0.12F, 0.21F, 0.0F, MAT_PAINT, 0.78F);
            // 方尖碑顶部发光金青星晶冠
            S_MAT.identity().translate(px - Mth.sin(tiltZ) * 2.5F * scale, py + 2.5F * scale, pz)
                    .rotateZ(tiltZ).rotateY(time * 0.25F + p);
            addRotatedBox(s, S_MAT, 0.36F * scale, 0.55F * scale, 0.36F * scale,
                    0.96F, 0.84F, 0.46F, 1.40F * open, MAT_ASTRAL, 0.92F);
        }
    }

    static void buildPassingAstralBuoys(LitQuadSink s, float time, float visibility) {
        final int count = 6;
        final float loopDist = 96.0F;
        for (int i = 0; i < count; i++) {
            float phase = frac(time * 0.18F + i / (float) count);
            float bz = Mth.lerp(phase, GATE_Z + 4.0F, 38.0F);
            boolean rightSide = (i & 1) == 0;
            float bx = (rightSide ? 1.0F : -1.0F) * (7.2F + (i % 3) * 2.1F);
            float by = 1.6F + Mth.sin(time * 1.4F + i * 2.0F) * 0.65F + ((i % 2 == 0) ? 1.1F : -0.4F);

            float fade = Mth.sin(phase * (float) Math.PI) * visibility;
            if (fade <= 0.04F) {
                continue;
            }
            float spin = time * 1.8F + i;
            S_MAT.identity().translate(bx, by, bz).rotateY(spin).rotateZ(0.28F);
            // 菱形黄铜外框 + 中心星晶灯核
            addRotatedBox(s, S_MAT, 0.28F, 0.65F, 0.28F,
                    0.88F * fade, 0.68F * fade, 0.28F * fade, 0.0F, MAT_BRASS, 0.86F);
            addRotatedBox(s, S_MAT, 0.16F, 0.38F, 0.16F,
                    0.50F * fade, 0.92F * fade, 1.00F * fade, 1.45F * fade, MAT_ASTRAL, 0.92F);
        }
    }

    static void buildEffects(BufferBuilder b, float time, Vector3f right, Vector3f up,
            float eyeZ, boolean waitingForContinue, float celebrationTime,
            float riftCrack, float shatter, float cosmic, float trainTransform, float wormhole) {
        float bob = TitleTrainModelBuilder.railPulseBob(time, 0.0F);

        // 1. 双层交叉体积感车头探照灯光束锥
        float hz0 = -15.95F;
        float hy = 1.98F + bob;
        float hz1 = hz0 - (18.0F + cosmic * 14.0F);
        float beamR = 1.00F;
        float beamG = Mth.lerp(cosmic, 0.88F, 0.95F);
        float beamB = Mth.lerp(cosmic, 0.56F, 0.84F);
        float beamAlpha = 0.14F + cosmic * 0.07F;
        // 水平交叉片
        addAdditiveQuad(b,
                -0.22F, hy, hz0, beamAlpha, 0.22F, hy, hz0, beamAlpha,
                2.85F, hy - 0.35F, hz1, 0.0F, -2.85F, hy - 0.35F, hz1, 0.0F, beamR, beamG, beamB);
        // 垂直交叉片
        addAdditiveQuad(b,
                0.0F, hy - 0.22F, hz0, beamAlpha * 0.85F, 0.0F, hy + 0.22F, hz0, beamAlpha * 0.85F,
                0.0F, hy + 1.85F, hz1, 0.0F, 0.0F, hy - 2.15F, hz1, 0.0F, beamR, beamG, beamB);

        // 2. 海岸灯塔水平旋转扫光束（序幕与前期转场期间可见）
        if (shatter < 0.48F) {
            float lhFade = (1.0F - shatter / 0.48F) * 0.14F;
            float sweepAng = time * 0.55F - 2.1F;
            float sx0 = 34.0F, sy0 = 4.2F, sz0 = -62.0F;
            float dx = Mth.cos(sweepAng) * 32.0F;
            float dz = Mth.sin(sweepAng) * 32.0F;
            addAdditiveQuad(b,
                    sx0 - 0.2F, sy0 - 0.2F, sz0, lhFade,
                    sx0 + 0.2F, sy0 + 0.2F, sz0, lhFade,
                    sx0 + dx + 1.8F, sy0 - 1.2F, sz0 + dz + 1.8F, 0.0F,
                    sx0 + dx - 1.8F, sy0 - 2.4F, sz0 + dz - 1.8F, 0.0F,
                    1.00F, 0.88F, 0.56F);
        }

        // 3. 车侧导流翼与尾车星际流光尾迹
        if (trainTransform > 0.05F) {
            float slip = trainTransform * 0.42F;
            float wx = 1.44F + 0.96F * trainTransform;
            float wy = 1.32F + bob;
            addAdditiveQuad(b,
                    -wx - 0.05F, wy - 0.04F, -7.2F, slip,
                    -wx + 0.05F, wy + 0.04F, -7.2F, slip,
                    -wx + 0.05F, wy + 0.04F, 34.5F, 0.0F,
                    -wx - 0.05F, wy - 0.04F, 34.5F, 0.0F,
                    0.48F, 0.90F, 1.00F);
            addAdditiveQuad(b,
                    wx - 0.05F, wy - 0.04F, -7.2F, slip,
                    wx + 0.05F, wy + 0.04F, -7.2F, slip,
                    wx + 0.05F, wy + 0.04F, 34.5F, 0.0F,
                    wx - 0.05F, wy - 0.04F, 34.5F, 0.0F,
                    0.48F, 0.90F, 1.00F);
            addAdditiveQuad(b,
                    -0.44F, 0.96F + bob, 32.6F, slip * 0.80F,
                    0.44F, 0.96F + bob, 32.6F, slip * 0.80F,
                    0.74F, 1.15F + bob, 46.5F, 0.0F,
                    -0.74F, 1.15F + bob, 46.5F, 0.0F,
                    1.00F, 0.84F, 0.46F);
        }

        // 4. 桥面欧式路灯暖金柔光晕
        if (shatter < 0.55F) {
            float scrollZ = (time * 5.8F) % BAY_LEN;
            float lFade = 1.0F - shatter / 0.55F;
            for (int i = BAY_MIN; i <= BAY_MAX; i++) {
                float lz = i * BAY_LEN + scrollZ;
                float distFade = Mth.clamp(1.0F - (Math.abs(lz - eyeZ) / 90.0F), 0.15F, 1.0F) * lFade;
                addSoftSprite(b, -2.18F, 3.06F, lz, 0.48F, right, up, 1.00F, 0.86F, 0.48F, 0.24F * distFade);
                addSoftSprite(b, 2.18F, 3.06F, lz, 0.48F, right, up, 1.00F, 0.86F, 0.48F, 0.24F * distFade);
            }
        }

        // 5. 桥梁解构时的金青火花
        if (shatter > 0.04F && shatter < 0.85F) {
            float sEnv = Mth.sin(((shatter - 0.04F) / 0.81F) * (float) Math.PI);
            for (int i = 0; i < SPARK_COUNT; i++) {
                float s1 = SPARK_S1[i];
                float s2 = SPARK_S2[i];
                float s3 = SPARK_S3[i];
                float age = frac(time * 0.95F + s1);
                float ox = ((i % 3) != 0) ? (s2 - 0.5F) * 6.8F : ((i % 2 == 0 ? 1.0F : -1.0F) * (16.0F + s2 * 24.0F));
                float oy = -3.0F + s3 * 6.5F + age * 4.5F;
                float oz = -62.0F + s1 * 86.0F;
                float a = (float) Math.sin(age * Math.PI) * sEnv * 0.72F;
                boolean cyan = (i % 3) == 0;
                addSoftSprite(b, ox, oy, oz, 0.09F + s3 * 0.06F, right, up,
                        cyan ? 0.48F : 1.00F, cyan ? 0.90F : 0.84F, cyan ? 1.00F : 0.44F, a);
            }
        }

        // 6. 天体仪星门螺旋吸积流光 & 高速星际跃迁流星线
        if (wormhole > 0.02F) {
            float whAlpha = easeOutCubic(wormhole);
            for (int i = 0; i < 42; i++) {
                float phase = frac(time * 0.36F + i / 42.0F);
                float driftR = Mth.lerp(phase, 10.2F, 1.2F) * whAlpha;
                float ang = i * 1.41F + phase * 4.2F + time * 0.72F;
                float sx = GATE_X + Mth.cos(ang) * driftR;
                float sy = GATE_Y + Mth.sin(ang) * driftR;
                float sz = GATE_Z + Mth.lerp(phase, 14.0F, 0.4F);
                float alpha = (float) Math.sin(phase * Math.PI) * 0.52F * whAlpha;
                boolean gold = (i % 3 == 0);
                addSoftSprite(b, sx, sy, sz, gold ? 0.12F : 0.095F, right, up,
                        gold ? 1.00F : 0.50F, gold ? 0.85F : 0.90F, gold ? 0.48F : 1.00F, alpha);
            }

            for (int i = 0; i < WARP_STREAK_COUNT; i++) {
                float s1 = STREAK_S1[i];
                float s2 = STREAK_S2[i];
                float age = frac(time * 0.85F + s1);
                float mx = (s1 - 0.5F) * 26.0F * (1.0F - age * 0.45F) + GATE_X * age;
                float my = -1.8F + s2 * 11.2F;
                float mz = Mth.lerp(age, 36.0F, GATE_Z + 1.0F);
                float a = (float) Math.sin(age * Math.PI) * 0.46F * cosmic;
                boolean gold = (i % 4 == 0);
                addAdditiveQuad(b,
                        mx - 0.035F, my - 0.035F, mz + 2.1F, 0.0F,
                        mx + 0.035F, my + 0.035F, mz + 2.1F, 0.0F,
                        mx + 0.035F, my + 0.035F, mz, a,
                        mx - 0.035F, my - 0.035F, mz, a,
                        gold ? 1.00F : 0.56F, gold ? 0.86F : 0.90F, gold ? 0.48F : 1.00F);
            }
        }

        // 7. 柔和漂浮的星光金青流萤
        for (int i = 0; i < FIREFLY_COUNT; i++) {
            float s1 = FLY_S1[i];
            float s2 = FLY_S2[i];
            float s3 = FLY_S3[i];

            float speed = 0.55F + s1 * 0.95F;
            float px = (s1 - 0.5F) * 30.0F + Mth.sin(time * 0.45F + i) * 0.65F;
            float py = -3.8F + ((s2 * 14.0F + time * 0.28F * speed) % 14.0F);
            float pz = -48.0F + ((s3 * 64.0F + time * 1.4F * speed) % 64.0F);

            float twinkle = 0.40F + 0.60F * Mth.sin(time * (1.6F + s2 * 1.8F) + i * 1.9F);
            float size = 0.055F + s3 * 0.065F;
            boolean cyan = (i % 5 == 0);
            addSoftSprite(b, px, py, pz, size, right, up,
                    cyan ? 0.56F : 1.00F, cyan ? 0.92F : 0.86F, cyan ? 1.00F : 0.50F, 0.46F * twinkle);
        }

        // 8. 一周年星冠礼花（双层拖尾星爆）
        if (!waitingForContinue && celebrationTime >= 0.0F) {
            emitStarCrownFirework(b, celebrationTime, 2.90F, 12.2F, -35.0F, 10.8F, 1, right, up, 1.00F, 0.88F, 0.54F);
            emitStarCrownFirework(b, celebrationTime, 3.55F, 16.0F, -41.0F, 11.8F, 2, right, up, 0.54F, 0.90F, 1.00F);
            emitStarCrownFirework(b, celebrationTime, 4.20F, 9.8F, -38.0F, 10.4F, 3, right, up, 1.00F, 0.94F, 0.76F);

            if (celebrationTime > 6.5F) {
                float cycle = (celebrationTime - 6.5F) % 9.5F;
                int cycleIdx = (int) ((celebrationTime - 6.5F) / 9.5F);
                float fx = 10.2F + ((cycleIdx * 5) % 7);
                float fz = -34.0F - ((cycleIdx * 4) % 9);
                emitStarCrownFirework(b, cycle, 0.5F, fx, fz, 10.8F, 10 + cycleIdx, right, up,
                        cycleIdx % 2 == 0 ? 1.00F : 0.56F, 0.90F, cycleIdx % 2 == 0 ? 0.54F : 1.00F);
            }
        }
    }

    private static void emitStarCrownFirework(BufferBuilder b, float clock, float launchAt,
            float x, float z, float peakY, int seed, Vector3f right, Vector3f up,
            float cr, float cg, float cb) {
        float burstAt = launchAt + 0.55F;
        if (clock < launchAt || clock > burstAt + 1.55F) {
            return;
        }
        float startY = -5.5F;
        if (clock < burstAt) {
            float p = (clock - launchAt) / 0.55F;
            float eased = 1.0F - (1.0F - p) * (1.0F - p);
            float y = Mth.lerp(eased, startY, peakY);
            addSoftSprite(b, x, y, z, 0.15F, right, up, 1.00F, 0.92F, 0.65F, 0.92F);
            for (int t = 1; t <= 4; t++) {
                float ty = Mth.lerp(Math.max(0.0F, eased - t * 0.045F), startY, peakY);
                addSoftSprite(b, x, ty, z, 0.095F, right, up, cr, cg, cb, 0.68F * (1.0F - t * 0.20F));
            }
            return;
        }

        float age = clock - burstAt;
        float life = 1.0F - (age / 1.55F);
        float alpha = Mth.clamp(life * 0.92F, 0.0F, 0.92F);
        float speedScale = (float) Math.sqrt(age) * 4.3F;
        float drop = age * age * 1.40F;

        for (int i = 0; i < 24; i++) {
            float s1 = frac((float) Math.sin((i + seed * 31) * 12.9898F) * 43758.5453F);
            float s2 = frac((float) Math.sin((i + seed * 17) * 78.233F) * 29183.2143F);
            float theta = s1 * (float) (Math.PI * 2.0);
            float phi = (s2 - 0.5F) * (float) Math.PI;
            float cosPhi = Mth.cos(phi);
            float rScale = 0.72F + 0.38F * frac(s1 + s2);

            float sx = x + Mth.cos(theta) * cosPhi * speedScale * rScale;
            float sy = peakY + Mth.sin(phi) * speedScale * rScale - drop;
            float sz = z + Mth.sin(theta) * cosPhi * speedScale * rScale;
            float twinkle = 0.65F + 0.35F * Mth.sin(age * 16.0F + i * 2.3F);
            float size = (i % 3 == 0 ? 0.15F : 0.10F) * (0.45F + 0.55F * life);
            addSoftSprite(b, sx, sy, sz, size, right, up, cr, cg, cb, alpha * twinkle);
            if (age > 0.06F) {
                float trailScale = (float) Math.sqrt(Math.max(0.0F, age - 0.06F)) * 4.1F;
                float tx = x + Mth.cos(theta) * cosPhi * trailScale * rScale;
                float ty = peakY + Mth.sin(phi) * trailScale * rScale - drop * 0.85F;
                float tz = z + Mth.sin(theta) * cosPhi * trailScale * rScale;
                addSoftSprite(b, tx, ty, tz, size * 0.65F, right, up, 1.00F, 0.90F, 0.66F, alpha * 0.45F);
            }
        }
    }

    private static void addAdditiveQuad(BufferBuilder b,
            float x0, float y0, float z0, float a0,
            float x1, float y1, float z1, float a1,
            float x2, float y2, float z2, float a2,
            float x3, float y3, float z3, float a3,
            float r, float g, float bl) {
        b.addVertex(x0, y0, z0).setColor(r, g, bl, a0);
        b.addVertex(x1, y1, z1).setColor(r, g, bl, a1);
        b.addVertex(x2, y2, z2).setColor(r, g, bl, a2);
        b.addVertex(x3, y3, z3).setColor(r, g, bl, a3);
    }

    private static void addSoftSprite(BufferBuilder b, float cx, float cy, float cz, float halfSize,
            Vector3f right, Vector3f up, float r, float g, float bl, float alpha) {
        float rx = right.x * halfSize, ry = right.y * halfSize, rz = right.z * halfSize;
        float ux = up.x * halfSize, uy = up.y * halfSize, uz = up.z * halfSize;
        b.addVertex(cx - rx - ux, cy - ry - uy, cz - rz - uz).setColor(r, g, bl, alpha);
        b.addVertex(cx + rx - ux, cy + ry - uy, cz + rz - uz).setColor(r, g, bl, alpha);
        b.addVertex(cx + rx + ux, cy + ry + uy, cz + rz + uz).setColor(r, g, bl, alpha);
        b.addVertex(cx - rx + ux, cy - ry + uy, cz - rz + uz).setColor(r, g, bl, alpha);
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / Math.max(0.0001F, edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static float easeOutCubic(float t) {
        float f = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - f * f * f;
    }

    private static float frac(float v) {
        return v - (float) Math.floor(v);
    }
}
