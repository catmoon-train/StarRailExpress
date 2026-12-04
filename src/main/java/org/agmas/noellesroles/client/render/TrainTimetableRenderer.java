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
import com.mojang.math.Axis;
import io.wifi.starrailexpress.station.client.StationRenderHelper;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.content.block.scene.TrainTimetableBlock;
import org.agmas.noellesroles.content.block_entity.scene.TrainTimetableBlockEntity;
import org.agmas.noellesroles.game.train.TrainRuntime;

/**
 * 时刻表渲染器：板面由方块模型绘制（与举重器材 / 跑步机同一套路子，不依赖方块实体），
 * 这里只在板面正向叠最多 3 行动态班次文字。
 *
 * <p>文字位置对齐纹理：板局部 X ∈ [-1.5, 1.5]、Y ∈ [0, 2]，纹理顶部是标题栏、
 * 下方是三行表格。文字放在每行偏右的空白区，避开左侧的「站台 / 时间」图案。
 */
public class TrainTimetableRenderer implements BlockEntityRenderer<TrainTimetableBlockEntity> {
    /** 与方块模型正面一致：局部 Z = 8/16。文字稍微外移避免深度冲突。 */
    private static final float Z_FRONT = 0.5F + 0.006F;
    /** 最多 3 行班次。 */
    private static final int MAX_ROWS = 3;
    /** 文字水平位置：对齐纹理右侧留白区（u≈29..92）的中心。 */
    private static final double TEXT_X = 0.40D;
    /** 第一行文字高度与行距（格）。纹理三行中心在 v≈21/37/53，换算板局部 Y≈1.34/0.84/0.34。 */
    private static final float FIRST_LINE_Y = 1.34F;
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
        poseStack.translate(TEXT_X, 0.0D, Z_FRONT);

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
    }
}
