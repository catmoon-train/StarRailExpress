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
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.content.block.scene.TrainTimetableBlock;
import org.agmas.noellesroles.content.block_entity.scene.TrainTimetableBlockEntity;
import org.agmas.noellesroles.game.train.TrainRuntime;

/**
 * 时刻表渲染器：板面由 6 格各自的方块模型渲染（与举重器材 / 跑步机同一套路子），
 * 这里只叠最多 3 行动态班次文字。
 *
 * <p>坐标换算（板面 3 格宽 × 2 格高，纹理 96×64，每格 32px）：
 * <ul>
 *   <li>锚点 = 上排中间格，dispatcher 原点即该格中心，板面局部 X ∈ [-1.5, 1.5]、Y ∈ [-1.5, 0.5]。</li>
 *   <li>纹理像素 x → 板局部 X = (x - 48) / 32；纹理像素 y → 板局部 Y = 0.5 - (y - 32) / 32。</li>
 *   <li>三行表格的行中心在纹理 y = 21 / 37 / 53，对应局部 Y = 0.156 / -0.156 / -0.656。</li>
 * </ul>
 *
 * <p>字号按实际字体宽度动态收敛，保证文字既不压到左侧火车图标，也不会超出右侧留白区。
 */
public class TrainTimetableRenderer implements BlockEntityRenderer<TrainTimetableBlockEntity> {
    /** 最多 3 行班次。 */
    private static final int MAX_ROWS = 3;
    /** 文字中心 X：纹理右侧留白区（像素 29~92）的中心，对应局部 X ≈ 0.39。 */
    private static final float TEXT_CENTER_X = 0.39F;
    /**
     * 三行文字的局部 Y（格），对应纹理里三条横线的位置。
     *
     * <p>板面 3 格宽 × 2 格高，纹理 96×64，dispatcher 原点即锚点（上排中间）格中心。
     * 纹理像素 y → 板局部 Y = 0.5 - (y - 32) / 32，行中心像素 21 / 37 / 53。
     */
    private static final float[] LINE_Y = {0.15625F, -0.15625F, -0.65625F};
    /** 文字最大允许宽度（格）：右侧留白区从 X = -0.59 到 1.375，留出余量。 */
    private static final float MAX_TEXT_WIDTH = 1.80F;
    /** 文字最大缩放；实际缩放还会按字体宽度进一步收敛。 */
    private static final float MAX_TEXT_SCALE = 0.021F;
    private static final int TEXT_COLOR = 0xFF3E2A14;
    /** 板正面在方块局部 Z = 16/16 = 1.0（原点已平移到格中心），文字稍微外移避免深度冲突。 */
    private static final float Z_FRONT = 1.0F;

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
        poseStack.translate(TEXT_CENTER_X, 0.0D, Z_FRONT + 0.006F);

        TrainRuntime.DepartureInfo[] schedule = be.getSchedule();
        if (schedule.length == 0) {
            drawLine(poseStack, bufferSource,
                    Component.translatable("block.noellesroles.train_timetable.no_train").getString(),
                    LINE_Y[0]);
        } else {
            int rows = Math.min(schedule.length, MAX_ROWS);
            for (int i = 0; i < rows; i++) {
                TrainRuntime.DepartureInfo info = schedule[i];
                String text = Component.translatable("block.noellesroles.train_timetable.countdown",
                        String.valueOf(info.label()), info.seconds()).getString();
                drawLine(poseStack, bufferSource, text, LINE_Y[i]);
            }
        }
        poseStack.popPose();
    }

    /**
     * 画一行文字：按实际字体宽度收敛缩放，保证不压到左侧火车图标、也不超出右侧留白区。
     */
    private static void drawLine(PoseStack poseStack, MultiBufferSource bufferSource,
            String text, float y) {
        if (text == null || text.isEmpty()) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        float scale = MAX_TEXT_SCALE;
        float rawWidth = font.width(text);
        if (rawWidth > 0.0F) {
            // 字体宽度单位是像素，/16 得到格；超宽时按比例收敛缩放。
            float widthInBlocks = rawWidth / 16.0F * scale;
            if (widthInBlocks > MAX_TEXT_WIDTH) {
                scale *= MAX_TEXT_WIDTH / widthInBlocks;
            }
        }
        StationRenderHelper.drawCenteredText(poseStack, bufferSource, text, y, scale, TEXT_COLOR);
    }

    // 与项目内其它 BER（WarpPad / HoloScreen / StartCrystal）保持一致：
    // 板面跨 3 格宽、锚点 BE 只占 1 格，必须允许离屏渲染，否则远处看不到文字。
    @Override
    public boolean shouldRenderOffScreen(TrainTimetableBlockEntity blockEntity) {
        return true;
    }
}
