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
 * 时刻表渲染器：一个锚点 BE 画出整块 3×2 薄板（正反 + 四条边），正面再叠动态倒计时。
 *
 * <p>板厚与 {@link TrainTimetableBlock} 的碰撞形状一致：局部 Z 从 0.3125 到 0.5，
 * 正反两面在同一块板上，不会再出现两块分离的面片。
 */
public class TrainTimetableRenderer implements BlockEntityRenderer<TrainTimetableBlockEntity> {
    private static final RenderType BOARD = RenderType.entityCutoutNoCull(
            Noellesroles.id("textures/block/train_timetable.png"));
    private static final RenderType BOARD_BACK = RenderType.entityCutoutNoCull(
            Noellesroles.id("textures/block/train_timetable_back.png"));

    private static final float X0 = -1.5F;
    private static final float X1 = 1.5F;
    private static final float Y0 = 0.0F;
    private static final float Y1 = 2.0F;
    private static final float Z_BACK = 0.3125F;
    private static final float Z_FRONT = 0.5F;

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
        // 与 blockstate 的 y 旋转同向：JOML 的 +Y 旋转与 Direction.toYRot() 方向相反。
        poseStack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));

        Matrix4f matrix = poseStack.last().pose();
        PoseStack.Pose pose = poseStack.last();
        // 注意：BufferSource 对非固定 RenderType 只用一个共享 BufferBuilder，
        // 再取一次 getBuffer 会把上一个 builder endBatch 掉，所以必须取完一种就画完一种。
        VertexConsumer front = bufferSource.getBuffer(BOARD);
        // 正面：时刻表图案
        quad(front, matrix, pose, X0, Y0, Z_FRONT, X1, Y0, Z_FRONT, X1, Y1, Z_FRONT, X0, Y1, Z_FRONT,
                0.0F, 0.0F, 1.0F, 1.0F, packedLight, packedOverlay, 0.0F, 0.0F, 1.0F);

        VertexConsumer back = bufferSource.getBuffer(BOARD_BACK);
        // 背面：金属背板，顶点顺序反过来，从背后看图案不镜像
        quad(back, matrix, pose, X1, Y0, Z_BACK, X0, Y0, Z_BACK, X0, Y1, Z_BACK, X1, Y1, Z_BACK,
                0.0F, 0.0F, 1.0F, 1.0F, packedLight, packedOverlay, 0.0F, 0.0F, -1.0F);
        // 四条边，让板有真正的厚度
        quad(back, matrix, pose, X0, Y1, Z_BACK, X1, Y1, Z_BACK, X1, Y1, Z_FRONT, X0, Y1, Z_FRONT,
                0.0F, 0.0F, 1.0F, 0.125F, packedLight, packedOverlay, 0.0F, 1.0F, 0.0F);
        quad(back, matrix, pose, X0, Y0, Z_FRONT, X1, Y0, Z_FRONT, X1, Y0, Z_BACK, X0, Y0, Z_BACK,
                0.0F, 0.875F, 1.0F, 1.0F, packedLight, packedOverlay, 0.0F, -1.0F, 0.0F);
        quad(back, matrix, pose, X0, Y0, Z_BACK, X0, Y0, Z_FRONT, X0, Y1, Z_FRONT, X0, Y1, Z_BACK,
                0.0F, 0.0F, 0.125F, 1.0F, packedLight, packedOverlay, -1.0F, 0.0F, 0.0F);
        quad(back, matrix, pose, X1, Y0, Z_FRONT, X1, Y0, Z_BACK, X1, Y1, Z_BACK, X1, Y1, Z_FRONT,
                0.875F, 0.0F, 1.0F, 1.0F, packedLight, packedOverlay, 1.0F, 0.0F, 0.0F);

        TrainRuntime.DepartureInfo[] schedule = be.getSchedule();
        // 文字贴在正面板外侧，避免被板面深度剔除。
        poseStack.pushPose();
        poseStack.translate(0.0D, 0.0D, Z_FRONT + 0.005D);
        if (schedule.length == 0) {
            StationRenderHelper.drawCenteredText(poseStack, bufferSource,
                    Component.translatable("block.noellesroles.train_timetable.no_train").getString(),
                    0.30F, 0.02F, 0xFF3E2A14);
        } else {
            // 每条线路一行，最近一班在最上；行距 0.14 格，最多 6 行也不会溢出板面。
            float y = 0.30F;
            for (TrainRuntime.DepartureInfo info : schedule) {
                String text = Component.translatable("block.noellesroles.train_timetable.countdown",
                        String.valueOf(info.label()), info.seconds()).getString();
                StationRenderHelper.drawCenteredText(poseStack, bufferSource, text, y, 0.02F, 0xFF3E2A14);
                y += 0.14F;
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

    @Override
    public boolean shouldRenderOffScreen(TrainTimetableBlockEntity blockEntity) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
