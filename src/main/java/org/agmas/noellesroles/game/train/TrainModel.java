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

package org.agmas.noellesroles.game.train;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * 列车模型的内存表示：只保存非空方块及其相对坐标，用于投影渲染与碾压判定。
 *
 * <p>方块实体数据不进入模型——投影是纯视觉的，运行时不需要还原箱子/告示牌等逻辑。
 */
public record TrainModel(int width, int height, int depth, List<BlockEntry> blocks) {
    private static final String FORMAT = "sre_train_model";
    private static final int VERSION = 1;

    /** 模型里的单个方块：坐标相对于保存时的最小角。 */
    public record BlockEntry(int x, int y, int z, BlockState state) {
    }

    /** 序列化为 NBT（不含 gzip 压缩，压缩由存储层负责）。 */
    public CompoundTag toTag(HolderLookup.Provider registries) {
        CompoundTag root = new CompoundTag();
        root.putString("Format", FORMAT);
        root.putInt("Version", VERSION);
        root.putIntArray("Size", new int[]{width, height, depth});
        ListTag list = new ListTag();
        for (BlockEntry entry : blocks) {
            CompoundTag tag = new CompoundTag();
            tag.putIntArray("Pos", new int[]{entry.x, entry.y, entry.z});
            tag.put("State", NbtUtils.writeBlockState(entry.state));
            list.add(tag);
        }
        root.put("Blocks", list);
        return root;
    }

    /** 从 NBT 还原；格式不匹配或版本过新时返回 {@code null}。 */
    public static TrainModel fromTag(CompoundTag tag, HolderLookup.Provider registries) {
        if (!FORMAT.equals(tag.getString("Format")) || tag.getInt("Version") != VERSION) {
            return null;
        }
        int[] size = tag.getIntArray("Size");
        if (size.length != 3 || size[0] <= 0 || size[1] <= 0 || size[2] <= 0) {
            return null;
        }
        HolderLookup.RegistryLookup<Block> lookup = registries.lookupOrThrow(Registries.BLOCK);
        List<BlockEntry> blocks = new ArrayList<>();
        for (Tag element : tag.getList("Blocks", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            int[] pos = entry.getIntArray("Pos");
            if (pos.length != 3 || !entry.contains("State", Tag.TAG_COMPOUND)) {
                continue;
            }
            blocks.add(new BlockEntry(pos[0], pos[1], pos[2],
                    NbtUtils.readBlockState(lookup, entry.getCompound("State"))));
        }
        return new TrainModel(size[0], size[1], size[2], List.copyOf(blocks));
    }
}
