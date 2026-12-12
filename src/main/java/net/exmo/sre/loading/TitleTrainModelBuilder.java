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
final class TitleTrainModelBuilder {

    private static final Matrix4f S_MAT = new Matrix4f();
    private static final Vector3f S_SMOKE_P0 = new Vector3f();
    private static final Vector3f S_SMOKE_P1 = new Vector3f();
    private static final Vector3f S_SMOKE_P2 = new Vector3f();
    private static final Vector3f S_SMOKE_P3 = new Vector3f();

    private TitleTrainModelBuilder() {
    }

    static float railPulseBob(float time, float zOffset) {
        float phase = (time * 1.45F - zOffset * 0.04F);
        float p = phase - (float) Math.floor(phase);
        float pulse1 = (float) Math.exp(-Math.pow((p - 0.12F) * 18.0F, 2.0));
        float pulse2 = (float) Math.exp(-Math.pow((p - 0.24F) * 18.0F, 2.0)) * 0.65F;
        return Mth.sin(time * 2.2F + zOffset * 0.15F) * 0.015F + (pulse1 + pulse2) * 0.016F;
    }

    static float trainConduitWave(float zPos, float trainTransform) {
        if (trainTransform <= 0.01F) {
            return 0.0F;
        }
        float normZ = Mth.clamp((zPos + 16.4F) / 49.0F, 0.0F, 1.0F);
        return Mth.clamp((trainTransform * 1.42F - normZ) * 3.0F, 0.0F, 1.0F);
    }

    static void buildTrain(LitQuadSink s, float time, float trainTransform) {
        buildLocomotive(s, -15.8F, time, trainTransform);
        buildCarriage(s, -2.2F, 1, false, time, trainTransform);
        buildCarriage(s, 9.8F, 2, false, time, trainTransform);
        buildCarriage(s, 21.8F, 3, true, time, trainTransform);
    }

    static void buildLocomotive(LitQuadSink s, float zStart, float time, float trainTransform) {
        float bob = railPulseBob(time, 0.0F);
        float z0 = zStart;
        float z1 = zStart + 13.0F;
        float wheelAngle = time * (9.2F + trainTransform * 8.4F);

        // 1. 黑铁底架与底部暗区
        addBox(s, -1.24F, 0.34F + bob, z0 + 0.35F, 1.24F, 0.88F + bob, z1 - 0.10F,
                0.08F, 0.09F, 0.13F, 0.0F, MAT_PAINT, 0.18F, 0.45F);

        // 2. V 型流线斜掠排障器 + 7 根倾斜黄铜肋条 + 缓冲器 + 黄铜飞翼星徽
        buildCowcatcherAndNoseCrest(s, z0, bob);

        // 3. 12 边形流线子弹头鼻锥与主锅炉机身
        float boilerCy = 1.76F + bob;
        // 鼻锥段 1（最前端钝圆弧帽）
        addCylinderZTapered(s, 0.0F, boilerCy - 0.12F, 0.36F, 0.34F, z0 - 0.18F,
                0.86F, 0.78F, z0 + 0.42F, 12, true, false,
                0.10F, 0.12F, 0.21F, 0.0F, MAT_PAINT);
        // 鼻锥段 2（平滑扩展至锅炉全径）
        addCylinderZTapered(s, 0.0F, boilerCy - 0.04F, 0.86F, 0.78F, z0 + 0.42F,
                1.18F, 1.06F, z0 + 1.38F, 12, false, false,
                0.09F, 0.11F, 0.20F, 0.0F, MAT_PAINT);
        // 主锅炉 12 边形柱体
        addHorizontalCylinderZ(s, 0.0F, boilerCy, 1.18F, 1.06F, z0 + 1.38F, z0 + 6.50F,
                12, false, true, 0.09F, 0.11F, 0.20F, 0.0F, MAT_PAINT);

        // 锅炉外箍 4 道立体抛光黄铜箍带
        float[] bandZs = { z0 + 1.55F, z0 + 2.95F, z0 + 4.35F, z0 + 5.75F };
        for (float bz : bandZs) {
            addHorizontalCylinderZ(s, 0.0F, boilerCy, 1.22F, 1.10F, bz, bz + 0.12F,
                    12, false, false, 0.86F, 0.67F, 0.28F, 0.0F, MAT_BRASS);
        }

        // 锅炉顶部贯穿黄铜脊线、蒸汽穹顶与雕塑感烟囱
        addBox(s, -0.14F, 2.78F + bob, z0 + 1.20F, 0.14F, 2.94F + bob, z0 + 6.38F,
                0.84F, 0.64F, 0.26F, 0.0F, MAT_BRASS, 0.70F, 0.92F);
        addVerticalCylinderY(s, 0.0F, 2.80F + bob, 3.16F + bob, z0 + 4.75F,
                0.42F, 0.34F, 10, true, 0.84F, 0.64F, 0.26F, 0.0F, MAT_BRASS);
        addVerticalCylinderY(s, 0.0F, 3.16F + bob, 3.24F + bob, z0 + 4.75F,
                0.34F, 0.18F, 10, true, 0.90F, 0.72F, 0.32F, 0.0F, MAT_BRASS);
        // 前烟囱（锥台 + 外翻皇冠口缘）
        addVerticalCylinderY(s, 0.0F, 2.74F + bob, 3.38F + bob, z0 + 2.55F,
                0.31F, 0.25F, 10, false, 0.14F, 0.15F, 0.22F, 0.0F, MAT_BRASS);
        addVerticalCylinderY(s, 0.0F, 3.36F + bob, 3.52F + bob, z0 + 2.55F,
                0.26F, 0.38F, 10, true, 0.88F, 0.69F, 0.29F, 0.0F, MAT_BRASS);

        // 车鼻主探照大灯（圆筒黄铜罩 + 强发光暖白透镜）与左右琥珀副灯
        addHorizontalCylinderZ(s, 0.0F, 1.98F + bob, 0.26F, 0.26F, z0 - 0.12F, z0 + 0.22F,
                10, false, true, 0.86F, 0.66F, 0.27F, 0.0F, MAT_BRASS);
        addHorizontalCylinderZ(s, 0.0F, 1.98F + bob, 0.19F, 0.19F, z0 - 0.15F, z0 - 0.10F,
                10, true, false, 1.00F, 0.95F, 0.78F, 1.85F, MAT_ASTRAL);
        addHorizontalCylinderZ(s, -0.84F, 1.12F + bob, 0.11F, 0.11F, z0 + 0.04F, z0 + 0.22F,
                8, true, false, 1.00F, 0.82F, 0.40F, 1.15F, MAT_ASTRAL);
        addHorizontalCylinderZ(s, 0.84F, 1.12F + bob, 0.11F, 0.11F, z0 + 0.04F, z0 + 0.22F,
                8, true, false, 1.00F, 0.82F, 0.40F, 1.15F, MAT_ASTRAL);

        // 4. 两侧走板、勃艮第红裙板、黄铜饰条与 4 组能源散热格栅
        addBox(s, -1.38F, 1.14F + bob, z0 + 0.70F, 1.38F, 1.24F + bob, z0 + 6.45F,
                0.82F, 0.62F, 0.25F, 0.0F, MAT_BRASS, 0.64F, 0.88F);
        addBox(s, -1.36F, 0.88F + bob, z0 + 0.72F, 1.36F, 1.14F + bob, z0 + 6.45F,
                0.36F, 0.10F, 0.14F, 0.0F, MAT_PAINT, 0.45F, 0.75F);
        for (int i = 0; i < 4; i++) {
            float gz = z0 + 1.68F + i * 1.18F;
            float gw = trainConduitWave(gz, trainTransform);
            addBox(s, -1.24F, 1.46F + bob, gz, 1.24F, 1.98F + bob, gz + 0.78F,
                    0.56F, 0.42F, 0.20F, 0.0F, MAT_BRASS, 0.56F, 0.82F);
            addBox(s, -1.27F, 1.54F + bob, gz + 0.08F, 1.27F, 1.90F + bob, gz + 0.70F,
                    Mth.lerp(gw, 0.96F, 0.42F), Mth.lerp(gw, 0.66F, 0.88F), Mth.lerp(gw, 0.26F, 1.00F),
                    0.65F + gw * 0.70F, MAT_ASTRAL, 0.80F, 0.92F);
        }

        // 5. 精密动轮、气缸与往复曲柄连杆机构
        buildLocoRunningGear(s, z0, bob, wheelAngle);

        // 6. 后倾全景风挡驾驶室（z0+6.45 .. z1）
        buildLocoCab(s, z0, z1, bob, trainTransform);

        // 7. 星际形态：三对斜掠 Art-Deco 黄铜包边星晶导流翼 + 车裙星穹脉络
        if (trainTransform > 0.02F) {
            buildLocoAeroWings(s, z0, z1, bob, trainTransform);
        }

        // 8. 车尾风挡连接廊道
        buildBellowsConnector(s, z1, bob);
    }

    private static void buildCowcatcherAndNoseCrest(LitQuadSink s, float z0, float bob) {
        // V 型左右斜掠主梁
        addTaperedPrismZ(s, -0.34F, 0.38F + bob, 0.14F, 0.10F, z0 - 0.85F,
                -0.88F, 0.44F + bob, 0.34F, 0.16F, z0 + 0.45F,
                0.24F, 0.18F, 0.18F, 0.0F, MAT_BRASS, 0.28F, 0.72F);
        addTaperedPrismZ(s, 0.34F, 0.38F + bob, 0.14F, 0.10F, z0 - 0.85F,
                0.88F, 0.44F + bob, 0.34F, 0.16F, z0 + 0.45F,
                0.24F, 0.18F, 0.18F, 0.0F, MAT_BRASS, 0.28F, 0.72F);
        // 排障器中央锥头与上缘重型黄铜防撞横梁
        addTaperedPrismZ(s, 0.0F, 0.46F + bob, 0.12F, 0.16F, z0 - 0.90F,
                0.0F, 0.54F + bob, 1.24F, 0.16F, z0 + 0.38F,
                0.84F, 0.64F, 0.26F, 0.0F, MAT_BRASS, 0.45F, 0.86F);

        // 7 根精致的倾斜黄铜排障肋条
        for (int r = -3; r <= 3; r++) {
            float rx = r * 0.28F;
            float frontZ = z0 - 0.78F + Math.abs(r) * 0.18F;
            float backZ = frontZ + 0.45F;
            S_MAT.identity()
                    .translate(rx, 0.46F + bob, (frontZ + backZ) * 0.5F)
                    .rotateX(0.42F)
                    .rotateY(r * -0.18F);
            addRotatedBox(s, S_MAT, 0.035F, 0.22F, 0.045F,
                    0.88F, 0.68F, 0.29F, 0.0F, MAT_BRASS, 0.78F);
        }

        // 左右双圆筒液压缓冲器
        for (int side = -1; side <= 1; side += 2) {
            float bx = side * 0.82F;
            addHorizontalCylinderZ(s, bx, 0.72F + bob, 0.11F, 0.11F, z0 - 0.26F, z0 + 0.25F,
                    8, true, false, 0.44F, 0.34F, 0.19F, 0.0F, MAT_BRASS);
            addHorizontalCylinderZ(s, bx, 0.72F + bob, 0.15F, 0.15F, z0 - 0.30F, z0 - 0.25F,
                    8, true, true, 0.86F, 0.66F, 0.28F, 0.0F, MAT_BRASS);
        }

        // 车鼻正面 Art-Deco 黄铜飞翼星徽浮雕
        addBox(s, -0.18F, 1.18F + bob, z0 - 0.20F, 0.18F, 1.48F + bob, z0 - 0.10F,
                0.96F, 0.80F, 0.38F, 0.35F, MAT_BRASS, 0.75F, 0.92F);
        addTaperedPrismZ(s, -0.44F, 1.36F + bob, 0.28F, 0.06F, z0 - 0.14F,
                -0.18F, 1.34F + bob, 0.08F, 0.09F, z0 - 0.06F,
                0.88F, 0.68F, 0.29F, 0.0F, MAT_BRASS, 0.70F, 0.90F);
        addTaperedPrismZ(s, 0.44F, 1.36F + bob, 0.28F, 0.06F, z0 - 0.14F,
                0.18F, 1.34F + bob, 0.08F, 0.09F, z0 - 0.06F,
                0.88F, 0.68F, 0.29F, 0.0F, MAT_BRASS, 0.70F, 0.90F);
    }

    private static void buildLocoRunningGear(LitQuadSink s, float z0, float bob, float wheelAngle) {
        // 前导小轮对
        float leadZ = z0 + 1.05F;
        for (int side = -1; side <= 1; side += 2) {
            float xIn = side > 0 ? 1.08F : -1.24F;
            float xOut = side > 0 ? 1.24F : -1.08F;
            addWheelX(s, xIn, xOut, 0.38F + bob, leadZ, 0.30F, 10, 4, wheelAngle * 1.4F,
                    0.54F, 0.46F, 0.34F, 0.32F, 0.10F, 0.13F);
        }

        // 3 对大直径 12 边形辐条配重主驱动轮
        float[] driveZs = { z0 + 4.35F, z0 + 6.05F, z0 + 7.75F };
        for (float dz : driveZs) {
            for (int side = -1; side <= 1; side += 2) {
                float xIn = side > 0 ? 1.12F : -1.34F;
                float xOut = side > 0 ? 1.34F : -1.12F;
                addWheelX(s, xIn, xOut, 0.56F + bob, dz, 0.52F, 12, 6, wheelAngle,
                        0.66F, 0.58F, 0.44F, 0.36F, 0.10F, 0.14F);
            }
        }

        // 后从轮对（驾驶室下方）
        float trailZ = z0 + 10.65F;
        for (int side = -1; side <= 1; side += 2) {
            float xIn = side > 0 ? 1.10F : -1.28F;
            float xOut = side > 0 ? 1.28F : -1.10F;
            addWheelX(s, xIn, xOut, 0.42F + bob, trailZ, 0.34F, 10, 4, wheelAngle * 1.25F,
                    0.56F, 0.48F, 0.36F, 0.32F, 0.10F, 0.13F);
        }

        // 8 边形横向气缸室与往复连杆机构
        float crankY = Mth.sin(wheelAngle) * 0.23F;
        float crankZ = Mth.cos(wheelAngle) * 0.23F;
        float cylZ0 = z0 + 1.95F;
        float cylZ1 = z0 + 3.05F;
        float cylY = 0.58F + bob;
        float crossheadZ = z0 + 3.45F + crankZ;
        float pinY = 0.56F + bob + crankY;
        float pinZ = driveZs[1] + crankZ;

        for (int side = -1; side <= 1; side += 2) {
            float cx = side * 1.32F;
            addHorizontalCylinderZ(s, cx, cylY, 0.24F, 0.24F, cylZ0, cylZ1,
                    8, true, true, 0.12F, 0.14F, 0.22F, 0.0F, MAT_PAINT);
            addHorizontalCylinderZ(s, cx, cylY, 0.26F, 0.26F, cylZ0 - 0.04F, cylZ0 + 0.06F,
                    8, true, false, 0.86F, 0.66F, 0.28F, 0.0F, MAT_BRASS);
            addHorizontalCylinderZ(s, cx, cylY, 0.26F, 0.26F, cylZ1 - 0.06F, cylZ1 + 0.04F,
                    8, false, true, 0.86F, 0.66F, 0.28F, 0.0F, MAT_BRASS);

            float rodX = side * 1.40F;
            // 贯穿三对动轮曲柄销的水平联动杆
            addBox(s, rodX - 0.03F, pinY - 0.045F, driveZs[0] + crankZ - 0.08F,
                    rodX + 0.03F, pinY + 0.045F, driveZs[2] + crankZ + 0.08F,
                    0.88F, 0.70F, 0.30F, 0.0F, MAT_BRASS, 0.68F, 0.90F);

            // 活塞杆与十字头滑块
            addBox(s, rodX - 0.025F, cylY - 0.028F, cylZ1,
                    rodX + 0.025F, cylY + 0.028F, crossheadZ,
                    0.78F, 0.80F, 0.84F, 0.0F, MAT_BRASS, 0.72F, 0.90F);
            addBox(s, rodX - 0.055F, cylY - 0.085F, crossheadZ - 0.12F,
                    rodX + 0.055F, cylY + 0.085F, crossheadZ + 0.12F,
                    0.86F, 0.66F, 0.28F, 0.0F, MAT_BRASS, 0.66F, 0.88F);

            // 倾斜主连杆（连接十字头与第二动轮曲柄销）
            float dz = pinZ - crossheadZ;
            float dy = pinY - cylY;
            float halfLen = Mth.sqrt(dz * dz + dy * dy) * 0.5F;
            float pitch = (float) Math.atan2(-dy, dz);
            S_MAT.identity()
                    .translate(rodX + side * 0.04F, (cylY + pinY) * 0.5F, (crossheadZ + pinZ) * 0.5F)
                    .rotateX(pitch);
            addRotatedBox(s, S_MAT, 0.028F, 0.045F, halfLen,
                    0.92F, 0.76F, 0.36F, 0.0F, MAT_BRASS, 0.84F);
        }
    }

    private static void buildLocoCab(LitQuadSink s, float z0, float z1, float bob, float trainTransform) {
        // 下部黑曜石蓝与勃艮第红豪华裙腰
        addBox(s, -1.42F, 0.86F + bob, z0 + 6.45F, 1.42F, 2.26F + bob, z1,
                0.10F, 0.12F, 0.21F, 0.0F, MAT_PAINT, 0.48F, 0.82F);
        addBox(s, -1.44F, 0.94F + bob, z0 + 6.46F, 1.44F, 1.38F + bob, z1 + 0.01F,
                0.36F, 0.10F, 0.14F, 0.0F, MAT_PAINT, 0.48F, 0.78F);
        addBox(s, -1.45F, 1.38F + bob, z0 + 6.44F, 1.45F, 1.52F + bob, z1 + 0.02F,
                0.84F, 0.64F, 0.26F, 0.0F, MAT_BRASS, 0.68F, 0.90F);

        // 后倾 18 度全景风挡上层驾驶室（从 z0+6.45 倾斜后退至 z0+6.88）
        addTaperedPrismZ(s, 0.0F, 2.58F + bob, 1.40F, 0.38F, z0 + 6.66F,
                0.0F, 2.58F + bob, 1.40F, 0.38F, z1,
                0.10F, 0.12F, 0.21F, 0.0F, MAT_PAINT, 0.72F, 0.88F);
        // 驾驶室斜面前棱面
        addTaperedPrismZ(s, 0.0F, 2.26F + bob, 1.41F, 0.04F, z0 + 6.45F,
                0.0F, 2.94F + bob, 1.38F, 0.04F, z0 + 6.82F,
                0.84F, 0.64F, 0.26F, 0.0F, MAT_BRASS, 0.72F, 0.90F);

        // 前风挡左右双扇黄铜框暖光玻璃（略倾贴合前斜坡）
        for (int side = -1; side <= 1; side += 2) {
            float wx = side * 0.64F;
            S_MAT.identity().translate(wx, 2.58F + bob, z0 + 6.61F).rotateX(-0.34F);
            addRotatedBox(s, S_MAT, 0.46F, 0.26F, 0.06F, 0.84F, 0.64F, 0.26F, 0.0F, MAT_BRASS, 0.84F);
            S_MAT.identity().translate(wx, 2.58F + bob, z0 + 6.59F).rotateX(-0.34F);
            addRotatedBox(s, S_MAT, 0.39F, 0.20F, 0.06F, 1.00F, 0.86F, 0.54F, 1.35F, MAT_ASTRAL, 0.90F);
        }

        // 侧面双拱顶大窗（内嵌黄铜窗框与三层暖琥珀光）
        for (int i = 0; i < 2; i++) {
            float wz = z0 + 7.45F + i * 2.25F;
            addBox(s, -1.45F, 1.66F + bob, wz - 0.07F, 1.45F, 2.48F + bob, wz + 1.52F,
                    0.80F, 0.60F, 0.24F, 0.0F, MAT_BRASS, 0.68F, 0.88F);
            addBox(s, -1.47F, 1.74F + bob, wz, 1.47F, 2.40F + bob, wz + 1.45F,
                    1.00F, 0.82F, 0.46F, 1.25F, MAT_ASTRAL, 0.86F, 0.92F);
            addBox(s, -1.49F, 1.74F + bob, wz + 0.68F, 1.49F, 2.40F + bob, wz + 0.77F,
                    0.78F, 0.58F, 0.22F, 0.0F, MAT_BRASS, 0.72F, 0.88F);
        }

        // 弧形拱顶 + 车顶星能冷凝阵列
        addHorizontalCylinderZ(s, 0.0F, 2.74F + bob, 1.34F, 0.46F, z0 + 6.82F, z1 - 0.08F,
                10, true, true, 0.14F, 0.16F, 0.24F, 0.0F, MAT_PAINT);
        addBox(s, -1.43F, 2.86F + bob, z0 + 6.78F, 1.43F, 2.96F + bob, z1 + 0.02F,
                0.84F, 0.64F, 0.26F, 0.0F, MAT_BRASS, 0.72F, 0.90F);
        float cabWave = trainConduitWave(z0 + 9.6F, trainTransform);
        addBox(s, -0.44F, 3.16F + bob, z0 + 7.70F, 0.44F, 3.34F + bob, z0 + 11.40F,
                Mth.lerp(cabWave, 0.68F, 0.50F), Mth.lerp(cabWave, 0.52F, 0.90F), Mth.lerp(cabWave, 0.24F, 1.00F),
                cabWave * 1.15F, cabWave > 0.1F ? MAT_ASTRAL : MAT_BRASS, 0.76F, 0.92F);
    }

    private static void buildLocoAeroWings(LitQuadSink s, float z0, float z1, float bob, float trainTransform) {
        float[][] finTiers = {
                { z0 + 3.4F, z0 + 5.7F, 0.44F },
                { z0 + 5.8F, z0 + 8.6F, 0.74F },
                { z0 + 8.7F, z1 - 0.4F, 1.06F }
        };
        for (int i = 0; i < finTiers.length; i++) {
            float[] fin = finTiers[i];
            float w = trainConduitWave(fin[0], trainTransform);
            if (w <= 0.02F) {
                continue;
            }
            float span = fin[2] * w;
            float zMid = (fin[0] + fin[1]) * 0.5F;
            float halfLen = (fin[1] - fin[0]) * 0.5F;
            for (int side = -1; side <= 1; side += 2) {
                float wingCx = side * (1.38F + span * 0.5F);
                S_MAT.identity()
                        .translate(wingCx, 1.24F + bob + span * 0.14F, zMid)
                        .rotateZ(side * 0.22F)
                        .rotateY(side * -0.18F);
                // 星晶翼面
                addRotatedBox(s, S_MAT, span * 0.52F, 0.045F, halfLen,
                        0.45F, 0.90F, 1.00F, 1.25F * w, MAT_ASTRAL, 0.90F);
                // 前缘抛光黄铜翼梁
                S_MAT.identity()
                        .translate(wingCx, 1.28F + bob + span * 0.14F, fin[0] + 0.16F)
                        .rotateZ(side * 0.22F)
                        .rotateY(side * -0.24F);
                addRotatedBox(s, S_MAT, span * 0.55F, 0.055F, 0.14F,
                        0.92F, 0.74F, 0.34F, 0.25F * w, MAT_BRASS, 0.88F);
            }
        }
        float noseWave = trainConduitWave(z0 + 1.0F, trainTransform);
        if (noseWave > 0.02F) {
            float endZ = Mth.lerp(noseWave, z0 + 0.85F, z1 - 0.05F);
            addBox(s, -1.44F, 0.88F + bob, z0 + 0.85F, 1.44F, 0.96F + bob, endZ,
                    0.46F * noseWave, 0.90F * noseWave, 1.00F * noseWave, noseWave * 1.25F, MAT_ASTRAL, 0.85F, 0.92F);
        }
    }

    static void buildCarriage(LitQuadSink s, float zStart, int carIdx, boolean tailCar,
            float time, float trainTransform) {
        float bob = railPulseBob(time, zStart);
        float len = tailCar ? 10.6F : 11.0F;
        float z0 = zStart;
        float z1 = zStart + len;
        float wheelAngle = time * (9.2F + trainTransform * 8.4F);

        // 1. 双转向架底盘（前后各 1 组，每组 2 轴 10 边形立体车轮 + 侧梁 + 螺旋弹簧包）
        addBox(s, -1.20F, 0.56F + bob, z0 + 0.35F, 1.20F, 0.86F + bob, z1 - 0.35F,
                0.08F, 0.09F, 0.13F, 0.0F, MAT_PAINT, 0.18F, 0.45F);
        // 车底蓄能箱
        addBox(s, -0.82F, 0.34F + bob, z0 + 3.60F, 0.82F, 0.62F + bob, z1 - 3.60F,
                0.11F, 0.12F, 0.17F, 0.0F, MAT_PAINT, 0.14F, 0.38F);

        buildBogie(s, z0 + 1.85F, bob, wheelAngle);
        buildBogie(s, z1 - 1.85F, bob, wheelAngle);

        // 2. 分层流线车体（内收下裙 + 勃艮第酒红腰带 + 黄铜腰线 + 黑曜石蓝窗区 + 黄铜檐口）
        addBox(s, -1.34F, 0.84F + bob, z0 + 0.05F, 1.34F, 1.04F + bob, z1 - 0.05F,
                0.09F, 0.10F, 0.16F, 0.0F, MAT_PAINT, 0.36F, 0.60F);
        addBox(s, -1.40F, 1.02F + bob, z0, 1.40F, 1.42F + bob, z1,
                0.36F, 0.10F, 0.14F, 0.0F, MAT_PAINT, 0.50F, 0.78F);
        addBox(s, -1.42F, 1.40F + bob, z0 - 0.02F, 1.42F, 1.54F + bob, z1 + 0.02F,
                0.84F, 0.64F, 0.26F, 0.0F, MAT_BRASS, 0.70F, 0.90F);
        addBox(s, -1.39F, 1.54F + bob, z0, 1.39F, 2.58F + bob, z1,
                0.10F, 0.12F, 0.21F, 0.0F, MAT_PAINT, 0.64F, 0.86F);
        addBox(s, -1.42F, 2.58F + bob, z0 - 0.02F, 1.42F, 2.70F + bob, z1 + 0.02F,
                0.82F, 0.62F, 0.25F, 0.0F, MAT_BRASS, 0.72F, 0.90F);

        // 星际能量导轨槽
        float carWave = trainConduitWave(z0 + len * 0.5F, trainTransform);
        if (carWave > 0.03F) {
            addBox(s, -1.43F, 0.90F + bob, z0 + 0.10F, 1.43F, 0.98F + bob, z1 - 0.10F,
                    0.46F * carWave, 0.90F * carWave, 1.00F * carWave, carWave * 1.25F, MAT_ASTRAL, 0.85F, 0.92F);
        }

        // 3. 10 段圆弧车顶 + 中央采光天窗脊
        addHorizontalCylinderZ(s, 0.0F, 2.66F + bob, 1.36F, 0.44F, z0 + 0.06F, z1 - 0.06F,
                10, true, true, 0.14F, 0.16F, 0.24F, 0.0F, MAT_PAINT);
        addBox(s, -0.52F, 3.04F + bob, z0 + 0.45F, 0.52F, 3.20F + bob, z1 - 0.45F,
                0.16F, 0.18F, 0.26F, 0.0F, MAT_PAINT, 0.76F, 0.90F);
        addBox(s, -0.18F, 3.18F + bob, z0 + 0.65F, 0.18F, 3.27F + bob, z1 - 0.65F,
                Mth.lerp(carWave, 0.80F, 0.56F), Mth.lerp(carWave, 0.62F, 0.92F), Mth.lerp(carWave, 0.26F, 1.00F),
                carWave > 0.05F ? carWave * 1.15F : 0.0F, carWave > 0.05F ? MAT_ASTRAL : MAT_BRASS, 0.80F, 0.92F);

        // 4. 立体内凹古典车窗（外黄铜边框 + 顶部楣板 + 上下分层暖光 + 窗帘立柱 + 十字窗棂）
        int winCount = tailCar ? 4 : 5;
        for (int i = 0; i < winCount; i++) {
            float wz = z0 + 0.88F + i * 2.02F;
            // 外框与顶楣
            addBox(s, -1.42F, 1.66F + bob, wz - 0.08F, 1.42F, 2.46F + bob, wz + 1.34F,
                    0.82F, 0.62F, 0.24F, 0.0F, MAT_BRASS, 0.68F, 0.88F);
            addBox(s, -1.44F, 2.42F + bob, wz - 0.12F, 1.44F, 2.50F + bob, wz + 1.38F,
                    0.90F, 0.72F, 0.32F, 0.0F, MAT_BRASS, 0.76F, 0.92F);
            // 下半部柔和米金室内光
            addBox(s, -1.43F, 1.72F + bob, wz, 1.43F, 2.10F + bob, wz + 1.26F,
                    0.98F, 0.76F, 0.42F, 1.05F, MAT_ASTRAL, 0.84F, 0.90F);
            // 上半部高明度吊灯琥珀辉光
            addBox(s, -1.43F, 2.10F + bob, wz, 1.43F, 2.38F + bob, wz + 1.26F,
                    1.00F, 0.90F, 0.62F, 1.45F, MAT_ASTRAL, 0.88F, 0.92F);
            // 两侧暗酒红窗帘立柱 + 中央十字黄铜窗棂
            addBox(s, -1.44F, 1.72F + bob, wz, 1.44F, 2.38F + bob, wz + 0.16F,
                    0.34F, 0.09F, 0.13F, 0.0F, MAT_PAINT, 0.56F, 0.72F);
            addBox(s, -1.44F, 1.72F + bob, wz + 1.10F, 1.44F, 2.38F + bob, wz + 1.26F,
                    0.34F, 0.09F, 0.13F, 0.0F, MAT_PAINT, 0.56F, 0.72F);
            addBox(s, -1.45F, 1.72F + bob, wz + 0.59F, 1.45F, 2.38F + bob, wz + 0.67F,
                    0.82F, 0.62F, 0.24F, 0.0F, MAT_BRASS, 0.74F, 0.88F);
            addBox(s, -1.45F, 2.10F + bob, wz, 1.45F, 2.16F + bob, wz + 1.26F,
                    0.82F, 0.62F, 0.24F, 0.0F, MAT_BRASS, 0.74F, 0.88F);
        }

        // 5. 褶皱连接廊道 或 半八角雕花观景尾车平台
        if (!tailCar) {
            buildBellowsConnector(s, z1, bob);
        } else {
            buildTailObservationDeck(s, z1, bob, trainTransform);
        }
    }

    private static void buildBogie(LitQuadSink s, float cz, float bob, float wheelAngle) {
        // 转向架侧梁与螺旋弹簧包
        for (int side = -1; side <= 1; side += 2) {
            float sx = side * 1.32F;
            addBox(s, sx - 0.06F, 0.44F + bob, cz - 1.15F, sx + 0.06F, 0.62F + bob, cz + 1.15F,
                    0.16F, 0.17F, 0.22F, 0.0F, MAT_BRASS, 0.36F, 0.68F);
            addBox(s, sx - 0.08F, 0.48F + bob, cz - 0.24F, sx + 0.08F, 0.74F + bob, cz + 0.24F,
                    0.76F, 0.56F, 0.24F, 0.0F, MAT_BRASS, 0.54F, 0.82F);
        }
        // 双轴 10 边形车轮
        for (int axle = -1; axle <= 1; axle += 2) {
            float wz = cz + axle * 0.72F;
            for (int side = -1; side <= 1; side += 2) {
                float xIn = side > 0 ? 1.08F : -1.26F;
                float xOut = side > 0 ? 1.26F : -1.08F;
                addWheelX(s, xIn, xOut, 0.44F + bob, wz, 0.34F, 10, 4, wheelAngle * 1.2F,
                        0.58F, 0.50F, 0.38F, 0.32F, 0.10F, 0.14F);
            }
        }
    }

    private static void buildBellowsConnector(LitQuadSink s, float zGapStart, float bob) {
        for (int fold = 0; fold < 3; fold++) {
            float fz0 = zGapStart + fold * 0.34F;
            float fz1 = fz0 + 0.28F;
            float w = (fold == 1) ? 0.90F : 0.96F;
            addBox(s, -w, 0.88F + bob, fz0, w, 2.68F + bob, fz1,
                    0.07F, 0.08F, 0.11F, 0.0F, MAT_PAINT, 0.32F, 0.65F);
        }
    }

    private static void buildTailObservationDeck(LitQuadSink s, float zEnd, float bob, float trainTransform) {
        // 半八角观景平台底板
        addTaperedPrismZ(s, 0.0F, 0.96F + bob, 1.36F, 0.14F, zEnd,
                0.0F, 0.96F + bob, 0.86F, 0.14F, zEnd + 1.35F,
                0.80F, 0.60F, 0.24F, 0.0F, MAT_BRASS, 0.52F, 0.86F);

        // 7 根雕花黄铜立柱与半圆扶手栏杆
        for (int i = 0; i < 7; i++) {
            float ang = (float) (-Math.PI * 0.48 + i * (Math.PI * 0.96 / 6.0));
            float px = Mth.sin(ang) * 1.18F;
            float pz = zEnd + Mth.cos(ang) * 1.18F;
            addBox(s, px - 0.045F, 1.08F + bob, pz - 0.045F, px + 0.045F, 1.72F + bob, pz + 0.045F,
                    0.88F, 0.68F, 0.29F, 0.0F, MAT_BRASS, 0.68F, 0.90F);
        }
        // 上栏杆连接段
        for (int i = 0; i < 6; i++) {
            float a0 = (float) (-Math.PI * 0.48 + i * (Math.PI * 0.96 / 6.0));
            float a1 = (float) (-Math.PI * 0.48 + (i + 1) * (Math.PI * 0.96 / 6.0));
            float x0 = Mth.sin(a0) * 1.18F, zP0 = zEnd + Mth.cos(a0) * 1.18F;
            float x1 = Mth.sin(a1) * 1.18F, zP1 = zEnd + Mth.cos(a1) * 1.18F;
            float yaw = (float) Math.atan2(x1 - x0, zP1 - zP0);
            float segLen = Mth.sqrt((x1 - x0) * (x1 - x0) + (zP1 - zP0) * (zP1 - zP0)) * 0.52F;
            S_MAT.identity().translate((x0 + x1) * 0.5F, 1.72F + bob, (zP0 + zP1) * 0.5F).rotateY(yaw);
            addRotatedBox(s, S_MAT, 0.045F, 0.045F, segLen, 0.92F, 0.74F, 0.34F, 0.0F, MAT_BRASS, 0.90F);
        }

        // 车尾中央圆形发光星徽尾牌 (Drumhead) 与双红宝石尾灯
        addHorizontalCylinderZ(s, 0.0F, 1.88F + bob, 0.42F, 0.42F, zEnd - 0.02F, zEnd + 0.14F,
                10, false, true, 0.88F, 0.68F, 0.29F, 0.0F, MAT_BRASS);
        addHorizontalCylinderZ(s, 0.0F, 1.88F + bob, 0.32F, 0.32F, zEnd + 0.12F, zEnd + 0.18F,
                10, false, true, 1.00F, 0.88F, 0.58F, 1.45F, MAT_ASTRAL);
        for (int side = -1; side <= 1; side += 2) {
            addHorizontalCylinderZ(s, side * 0.92F, 1.92F + bob, 0.12F, 0.12F, zEnd - 0.02F, zEnd + 0.12F,
                    8, false, true, 1.00F, 0.26F, 0.22F, 1.35F, MAT_ASTRAL);
        }

        // 星际态尾车双联推进喷口
        if (trainTransform > 0.05F) {
            for (int side = -1; side <= 1; side += 2) {
                addCylinderZTapered(s, side * 0.62F, 0.84F + bob, 0.22F, 0.22F, zEnd + 0.85F,
                        0.32F, 0.32F, zEnd + 1.45F, 8, false, true,
                        0.45F, 0.88F, 1.00F, 1.50F * trainTransform, MAT_ASTRAL);
            }
        }
    }

    static void buildSteamPlume(BufferBuilder smokeBuf, float time, float cosmic) {
        float bob = railPulseBob(time, 0.0F);
        float chimneyY = 3.56F + bob;
        float chimneyZ = -13.25F;
        for (int i = 0; i < 20; i++) {
            float raw = time * 0.34F + i / 20.0F;
            float age = raw - (float) Math.floor(raw);
            float sx = Mth.sin(time * 1.1F + i * 1.17F) * 0.38F * age;
            float sy = chimneyY + age * (3.6F - cosmic * 1.8F) + Mth.sin(age * (float) Math.PI) * 0.45F;
            float sz = chimneyZ + age * (23.0F + cosmic * 14.0F);
            float half = (0.20F + 0.14F * Mth.sin(age * (float) Math.PI)) * (1.0F - age * 0.42F);
            float alpha = Mth.sin(age * (float) Math.PI) * Mth.lerp(cosmic, 0.22F, 0.16F);
            if (alpha <= 0.01F || half <= 0.02F) {
                continue;
            }

            float r = Mth.lerp(cosmic, 0.86F, 0.56F);
            float g = Mth.lerp(cosmic, 0.82F, 0.82F);
            float b = Mth.lerp(cosmic, 0.78F, 1.00F);

            // 底部受车灯/炉火微暖染色
            float warmTint = (1.0F - age) * 0.18F;
            r = Math.min(1.0F, r + warmTint);
            g = Math.min(1.0F, g + warmTint * 0.65F);

            S_MAT.identity()
                    .translate(sx, sy, sz)
                    .rotateY(time * 0.6F + i * 0.9F)
                    .rotateX(time * 0.4F + i * 0.5F);
            emitTranslucentRotatedCube(smokeBuf, S_MAT, half, r, g, b, alpha);
        }
    }

    private static void emitTranslucentRotatedCube(BufferBuilder b, Matrix4f m, float h,
            float r, float g, float bl, float a) {
        Vector3f p0 = S_SMOKE_P0;
        Vector3f p1 = S_SMOKE_P1;
        Vector3f p2 = S_SMOKE_P2;
        Vector3f p3 = S_SMOKE_P3;

        // +Y
        m.transformPosition(-h, h, h, p0); m.transformPosition(h, h, h, p1);
        m.transformPosition(h, h, -h, p2); m.transformPosition(-h, h, -h, p3);
        emitColorQuad(b, p0, p1, p2, p3, r, g, bl, a);
        // -Y (warm underside)
        m.transformPosition(-h, -h, -h, p0); m.transformPosition(h, -h, -h, p1);
        m.transformPosition(h, -h, h, p2); m.transformPosition(-h, -h, h, p3);
        emitColorQuad(b, p0, p1, p2, p3, r * 0.86F, g * 0.82F, bl * 0.78F, a);
        // -Z
        m.transformPosition(h, -h, -h, p0); m.transformPosition(-h, -h, -h, p1);
        m.transformPosition(-h, h, -h, p2); m.transformPosition(h, h, -h, p3);
        emitColorQuad(b, p0, p1, p2, p3, r * 0.92F, g * 0.92F, bl * 0.92F, a);
        // +Z
        m.transformPosition(-h, -h, h, p0); m.transformPosition(h, -h, h, p1);
        m.transformPosition(h, h, h, p2); m.transformPosition(-h, h, h, p3);
        emitColorQuad(b, p0, p1, p2, p3, r * 0.94F, g * 0.94F, bl * 0.94F, a);
        // -X
        m.transformPosition(-h, -h, -h, p0); m.transformPosition(-h, -h, h, p1);
        m.transformPosition(-h, h, h, p2); m.transformPosition(-h, h, -h, p3);
        emitColorQuad(b, p0, p1, p2, p3, r * 0.88F, g * 0.88F, bl * 0.88F, a);
        // +X
        m.transformPosition(h, -h, h, p0); m.transformPosition(h, -h, -h, p1);
        m.transformPosition(h, h, -h, p2); m.transformPosition(h, h, h, p3);
        emitColorQuad(b, p0, p1, p2, p3, r * 0.96F, g * 0.96F, bl * 0.96F, a);
    }

    private static void emitColorQuad(BufferBuilder b, Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3,
            float r, float g, float bl, float a) {
        b.addVertex(p0.x, p0.y, p0.z).setColor(r, g, bl, a);
        b.addVertex(p1.x, p1.y, p1.z).setColor(r, g, bl, a);
        b.addVertex(p2.x, p2.y, p2.z).setColor(r, g, bl, a);
        b.addVertex(p3.x, p3.y, p3.z).setColor(r, g, bl, a);
    }
}
