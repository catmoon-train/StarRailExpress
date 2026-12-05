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

package org.agmas.noellesroles.content.block.scene;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;

/**
 * 乌木风格列车时刻表：3 格长 × 2 格高，排版、多方块结构、班次显示与
 * {@link TrainTimetableBlock} 完全一致，仅方块模型引用的材质不同（乌木 + 黄铜）。
 *
 * <p>复用同一个方块实体类型与渲染器：方块实体里保存的班次是派生数据，
 * 与外观无关；BER 绘制的深棕文字落在浅色书写区上，无需额外渲染分支。
 *
 * <p>必须覆盖 {@link #codec()}：父类 codec 的反序列化工厂会造出原版方块，
 * 若不覆盖，方块状态复制 / 读取时乌木时刻表会变回原版。
 */
public class EbonyTrainTimetableBlock extends TrainTimetableBlock {
    public static final MapCodec<EbonyTrainTimetableBlock> CODEC =
            simpleCodec(EbonyTrainTimetableBlock::new);

    public EbonyTrainTimetableBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }
}
