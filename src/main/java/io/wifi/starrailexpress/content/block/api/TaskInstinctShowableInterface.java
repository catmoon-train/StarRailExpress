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

package io.wifi.starrailexpress.content.block.api;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public interface TaskInstinctShowableInterface {
    /** 仅客户端：是否渲染任务点透视。 */
    @Environment(EnvType.CLIENT)
    boolean shouldRenderTaskInstinct(Level level, BlockState state, BlockPos pos, Player player);

    /** 仅客户端：透视颜色。 */
    @Environment(EnvType.CLIENT)
    java.awt.Color taskInstinctRenderColor(BlockState state, BlockPos pos, Player player);

    /**
     * 任务点透视类型编号，<b>必须全局唯一</b>（自定义类型请使用 12 以上、且未被占用的编号）。
     *
     * <p>
     * 现有编号分配表（新增方块前先在这里挑一个空号，并同步更新本表）：
     * <ul>
     * <li>-1 房间门（手持钥匙）；1 食物；2 饮料；3 洗澡；4 床；5 锻炼点；6 读书点；7 上锁的门；
     * 8 马桶；9 座椅；10 音符盒；11 售货机；12 物资箱；13 任务路标（实体交互方块与镶板共用同一语义）；
     * 14 小游戏任务点；15 小游戏任务面板；16 炉灶；17 灰尘；18 运输起点；19 运输终点；20 雕像；
     * 21 灌木；22 草垫；23 抽奖机；24 铜锣（摇铃会议）；25 井盖；26 回声机器；27 圣诞树；
     * 28 监控台；29 摄像头；31 茶灶；32 晾布架；33 画案；34 井辘轳；35 铜锣架；
     * 36 反应堆；37 水阀；38 碎屑堆；100 实体交互方块自定义编号（BlockEntity 内可改）；
     * 1146 激光轰击装置。</li>
     * </ul>
     *
     * <p>
     * {@code 1145} 是「忘记覆写」的哨兵值：它没有在 {@code TaskInstinctManager} 里登记，
     * 因此不会出现在「任务点透视选项」里，也无法单独开关。新方块一律显式覆写本方法，
     * 不要依赖这个默认值。
     */
    default int taskInstinctId() { return 1145; }

    /** 多格任务方块只扫描主部件；普通方块保持逐格收录。 */
    default boolean isTaskInstinctAnchor(BlockState state) { return true; }

    /** 自定义透视边界，相对于 pos；null 使用原有碰撞/视觉合并箱。 */
    @Environment(EnvType.CLIENT)
    default AABB taskInstinctBounds(Level level, BlockState state, BlockPos pos) { return null; }
}
