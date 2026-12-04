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

package org.agmas.noellesroles.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.station.client.StationRenderHelper;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.block.scene.TrainTimetableBlock;
import org.agmas.noellesroles.content.block_entity.scene.TrainTimetableBlockEntity;
import org.agmas.noellesroles.game.train.TrainRuntime;
import org.joml.Matrix4f;

/**
 * 时刻表渲染器：6 格中只有锚点格带方块实体，且其方块模型是空模型以避免重复。
 * 这里负责画锚点格那 1/6 的板面（对应纹理中间上方的 1/3×1/2 区域）+ 动态班次文字。
 * 其余 5 格由各自的方块模型渲染，不依赖方块实体，地图复制 / 重进世界后仍稳定显示。
 */
public class TrainTimetableRenderer implements BlockEntityRenderer<TrainTimetableBlockEntity> {
    private static final RenderType PANEL_FRONT = RenderType.entityCutoutNoCull(
            Noellesroles.id("textures/block/train_timetable.png"));
    private static final RenderType PANEL_BACK = RenderType.entityCutoutNoCull(
            Noellesroles.id("textures/block/train_timetable_back.png"));

    // 板面局部 Z：与方块模型 from[0,0,5] to[16,16,8] 一致（原点在格中心，即 ±0.5 换算）
    private static final float Z_BACK = -0.1875F; // 5/16 - 0.5
    private static final float Z_FRONT = -0.0F;   // 8/16 - 0.5
    // 锚点格是上排中间：局部 X ∈ [-0.5,0.5]，Y ∈ [0,1]（BE 原点在该格底部）
    private static final float X0 = -0.5F;
    private static final float X1 = 0.5F;
    private static final float Y0 = 0.0F;
    private static final float Y1 = 1.0F;
    // 纹理中格上半的 UV：u 5.333~10.667 / 16，v 0~8 / 16
    private static final float U0 = 5.333334F / 16.0F;
    private static final float U1 = 10.666666F / 16.0F;
    private static final float V0 = 0.0F;
    private static final float V1 = 8.0F / 16.0F;

    private static final int MAX_ROWS = 3;
    private static final double TEXT_X = 0.0D;
    private static final float FIRST_LINE_Y = 0.84F;
    private static final float LINE_SPACING = 0.5F;
    private static final float TEXT_SCALE = 0.022F;
    private static final int TEXT_COLOR = 0xFF3E2A14;

    public TrainTimetableRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(TrainTimetableBlockEntity be, float partialTick, PoseStack poseStack,
            MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Direction facing = be.getBlockState().hasProperty(TrainTimetableBlock.FACING)
                ? be.getBlockState().getValue(TrainTimetableBlock.FACING)
                : Direction.SOUTH;

        poseStack.pushPose();
        poseStack.translate(0.5D, 0.0D, 0.5D);
        poseStack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));

        Matrix4f matrix = poseStack.last().pose();
        PoseStack.Pose pose = poseStack.last();

        // 正面：纹理中间 1/3 的上半段
        VertexConsumer front = bufferSource.getBuffer(PANEL_FRONT);
        quad(front, matrix, pose, X0, Y0, Z_FRONT, X1, Y0, Z_FRONT, X1, Y1, Z_FRONT, X0, Y1, Z_FRONT,
                U0, V0, U1, V1, packedLight, packedOverlay, 0.0F, 0.0F, 1.0F);

        // 背面 + 四条边
        VertexConsumer back = bufferSource.getBuffer(PANEL_BACK);
        quad(back, matrix, pose, X1, Y0, Z_BACK, X0, Y0, Z_BACK, X0, Y1, Z_BACK, X1, Y1, Z_BACK,
                U0, V0, U1, V1, packedLight, packedOverlay, 0.0F, 0.0F, -1.0F);
        quad(back, matrix, pose, X0, Y1, Z_BACK, X1, Y1, Z_BACK, X1, Y1, Z_FRONT, X0, Y1, Z_FRONT,
                0.0F, 0.0F, 1.0F, 0.125F, packedLight, packedOverlay, 0.0F, 1.0F, 0.0F);
        quad(back, matrix, pose, X0, Y0, Z_FRONT, X1, Y0, Z_FRONT, X1, Y0, Z_BACK, X0, Y0, Z_BACK,
                0.0F, 0.875F, 1.0F, 1.0F, packedLight, packedOverlay, 0.0F, -1.0F, 0.0F);
        quad(back, matrix, pose, X0, Y0, Z_BACK, X0, Y0, Z_FRONT, X0, Y1, Z_FRONT, X0, Y1, Z_BACK,
                0.0F, 0.0F, 0.125F, 1.0F, packedLight, packedOverlay, -1.0F, 0.0F, 0.0F);
        quad(back, matrix, pose, X1, Y0, Z_FRONT, X1, Y0, Z_BACK, X1, Y1, Z_BACK, X1, Y1, Z_FRONT,
                0.875F, 0.0F, 1.0F, 1.0F, packedLight, packedOverlay, 1.0F, 0.0F, 0.0F);

        // 动态班次文字
        poseStack.pushPose();
        poseStack.translate(TEXT_X, 0.0D, Z_FRONT + 0.006F);
        TrainRuntime.DepartureInfo[] schedule = be.getSchedule();
        if (schedule.length == 0) {
            StationRenderHelper.drawCenteredText(poseStack, bufferSource,
                    Component.translatable("block.noellesroles.train_timetable.no_train").getString(),
                    FIRST_LINE_Y, TEXT_SCALE, TEXT_COLOR);
        } else {
            int rows = Math.min(schedule.length, MAX_ROWS);
            for (int i = 0; i < rows; i++) {
                TrainRuntime.DepartureInfo info = schedule[i];
                String text = Component.translatable("block.noellesroles.train_timetable.countdown",
                        String.valueOf(info.label()), info.seconds()).getString();
                StationRenderHelper.drawCenteredText(poseStack, bufferSource, text,
                        FIRST_LINE_Y - i * LINE_SPACING, TEXT_SCALE, TEXT_COLOR);
            }
        }
        poseStack.popPose();
        poseStack.popPose();
    }

    private static void quad(VertexConsumer vc, Matrix4f matrix, PoseStack.Pose pose,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float x2, float y2, float z2, float x3, float y3, float z3,
            float u0, float v0, float u1, float v1, int light, int overlay,
            float nx, float ny, float nz) {
        vc.addVertex(matrix, x0, y0, z0).setUv(u0, v1).setColor(255, 255, 255, 255)
                .setLight(light).setOverlay(overlay).setNormal(pose, nx, ny, nz);
        vc.addVertex(matrix, x1, y1, z1).setUv(u1, v1).setColor(255, 255, 255, 255)
                .setLight(light).setOverlay(overlay).setNormal(pose, nx, ny, nz);
        vc.addVertex(matrix, x2, y2, z2).setUv(u1, v0).setColor(255, 255, 255, 255)
                .setLight(light).setOverlay(overlay).setNormal(pose, nx, ny, nz);
        vc.addVertex(matrix, x3, y3, z3).setUv(u0, v0).setColor(255, 255, 255, 255)
                .setLight(light).setOverlay(overlay).setNormal(pose, nx, ny, nz);
    }
}
