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
import io.wifi.utils.SreI18n;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 列车模型的内存表示：只保存非空方块及其相对坐标，用于投影渲染与碾压判定。
 *
 * <p>方块实体数据不进入模型——投影是纯视觉的，运行时不需要还原箱子/告示牌等逻辑。
 *
 * <p><b>跨服务器</b>：方块以 {@code namespace:path} 字符串保存（{@link NbtUtils#writeBlockState}），
 * 与注册顺序无关，所以只要两台服务器的方块集合一致就一定能还原。真正会出问题的是
 * 「目标服务器上没有这个方块」或「同名方块在这台服务器上换了实现」——这两种情况原版行为
 * 是静默变空气 / 静默丢属性，以前完全查不到，只能靠对比两台服务器的模组列表猜。
 * 这里用 {@link DecodeReport} 把它们显式记录下来，并在 {@code Namespaces} 里存一份
 * 「这个模型用到哪些命名空间」，载入时就能直接指出缺的是哪个模组。
 */
public record TrainModel(int width, int height, int depth, List<BlockEntry> blocks) {
    private static final String FORMAT = "sre_train_model";
    /**
     * 格式版本：新增的 {@code Namespaces} 只是附加字段，旧版解析时会忽略，因此不升版本号。
     *
     * <p>升版本会让旧版（{@code Version != 1} 直接返回 null）读不了新模型，列车会静默不发车。
     */
    public static final int VERSION = 1;
    /** 仍可读取的最旧版本。 */
    public static final int MIN_VERSION = 1;

    /** 模型里的单个方块：坐标相对于保存时的最小角。 */
    public record BlockEntry(int x, int y, int z, BlockState state) {
    }

    /**
     * 解码过程中发现的跨服务器还原问题；两个集合都按首次出现顺序去重。
     *
     * <p>以前这些情况全是静默的：{@code NbtUtils.readBlockState} 查不到方块就返回空气，
     * 属性不存在就悄悄用默认值，日志里一行都没有。
     */
    public record DecodeReport(Set<String> missingBlocks, Set<String> droppedProperties,
                               Set<String> missingNamespaces) {
        public static DecodeReport empty() {
            return new DecodeReport(new LinkedHashSet<>(), new LinkedHashSet<>(), new LinkedHashSet<>());
        }

        public boolean isClean() {
            return missingBlocks.isEmpty() && droppedProperties.isEmpty() && missingNamespaces.isEmpty();
        }

        /** 聚合成人读的一行，供日志输出。 */
        public String describe() {
            List<String> parts = new ArrayList<>();
            if (!missingBlocks.isEmpty()) {
                parts.add(SreI18n.tr("sre.auto.9cbfcdb13667") + missingBlocks.size() + SreI18n.tr("sre.auto.2b36c126b5c8") + preview(missingBlocks));
            }
            if (!droppedProperties.isEmpty()) {
                parts.add(SreI18n.tr("sre.auto.44d1164857c7") + droppedProperties.size() + SreI18n.tr("sre.auto.bb7a532a73a8")
                        + preview(droppedProperties));
            }
            if (!missingNamespaces.isEmpty()) {
                parts.add(SreI18n.tr("sre.auto.d2c0a649180a") + missingNamespaces);
            }
            return String.join("；", parts);
        }

        private static String preview(Set<String> values) {
            List<String> all = new ArrayList<>(values);
            if (all.size() <= 8) {
                return String.join(", ", all);
            }
            return String.join(", ", all.subList(0, 8)) + " …";
        }
    }

    /** 序列化为 NBT（不含 gzip 压缩，压缩由存储层负责）。 */
    public CompoundTag toTag(HolderLookup.Provider registries) {
        CompoundTag root = new CompoundTag();
        root.putString("Format", FORMAT);
        root.putInt("Version", VERSION);
        root.putIntArray("Size", new int[]{width, height, depth});
        ListTag list = new ListTag();
        Set<String> namespaces = new LinkedHashSet<>();
        for (BlockEntry entry : blocks) {
            CompoundTag tag = new CompoundTag();
            tag.putIntArray("Pos", new int[]{entry.x(), entry.y(), entry.z()});
            tag.put("State", NbtUtils.writeBlockState(entry.state()));
            list.add(tag);
            namespaces.add(BuiltInRegistries.BLOCK.getKey(entry.state().getBlock()).getNamespace());
        }
        root.put("Blocks", list);
        ListTag namespaceTags = new ListTag();
        for (String namespace : namespaces) {
            namespaceTags.add(net.minecraft.nbt.StringTag.valueOf(namespace));
        }
        root.put("Namespaces", namespaceTags);
        return root;
    }

    /** 从 NBT 还原；格式不匹配或版本过新时返回 {@code null}。 */
    public static TrainModel fromTag(CompoundTag tag, HolderLookup.Provider registries) {
        return fromTag(tag, registries, null);
    }

    /**
     * 从 NBT 还原，并把「本地缺什么」写进 {@code report}。
     *
     * <p>缺方块直接跳过而不是塞空气：空气会让模型多出一堆看不见的洞，
     * 而跳过至少让剩下的部分还能正常显示，并且能在报告里点名。
     */
    public static TrainModel fromTag(CompoundTag tag, HolderLookup.Provider registries, DecodeReport report) {
        if (!FORMAT.equals(tag.getString("Format"))) {
            return null;
        }
        int version = tag.getInt("Version");
        if (version < MIN_VERSION || version > VERSION) {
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
            BlockState state = parseState(entry.getCompound("State"), lookup, report);
            if (state == null) {
                continue;
            }
            blocks.add(new BlockEntry(pos[0], pos[1], pos[2], state));
        }
        if (report != null) {
            collectMissingNamespaces(tag, lookup, report);
        }
        return new TrainModel(size[0], size[1], size[2], List.copyOf(blocks));
    }

    /**
     * 解析单个方块状态，同时记录「本地没有这个方块」与「本地缺这个属性」。
     *
     * @return 解析出的状态；方块在本地不存在时返回 {@code null}（调用方跳过这个格子）。
     */
    private static BlockState parseState(CompoundTag stateTag, HolderLookup.RegistryLookup<Block> lookup,
                                        DecodeReport report) {
        String name = stateTag.getString("Name");
        ResourceLocation id = ResourceLocation.tryParse(name);
        Block block = id == null ? null
                : lookup.get(ResourceKey.create(Registries.BLOCK, id))
                        .map(Holder.Reference::value)
                        .orElse(null);
        if (block == null || block == Blocks.AIR) {
            if (report != null && !name.isBlank()) {
                report.missingBlocks().add(name);
            }
            return null;
        }
        BlockState parsed = NbtUtils.readBlockState(lookup, stateTag);
        if (report == null) {
            return parsed;
        }
        // NbtUtils 对目标版本不存在的属性是静默忽略的：门/活板门的 facing/open、楼梯的 shape
        // 一旦被丢弃就会退回默认值，画面上的表现正是「方块错位」。
        CompoundTag properties = stateTag.getCompound("Properties");
        for (String propertyName : properties.getAllKeys()) {
            boolean present = false;
            for (Property<?> property : parsed.getProperties()) {
                if (property.getName().equals(propertyName)) {
                    present = true;
                    break;
                }
            }
            if (!present) {
                report.droppedProperties().add(name + "[" + propertyName + "]");
            }
        }
        return parsed;
    }

    /** 比对模型声明的命名空间与本地注册表，找出「目标服务器没装的那个模组」。 */
    private static void collectMissingNamespaces(CompoundTag tag, HolderLookup.RegistryLookup<Block> lookup,
                                                 DecodeReport report) {
        ListTag declared = tag.getList("Namespaces", Tag.TAG_STRING);
        if (declared.isEmpty()) {
            return;
        }
        Set<String> local = new LinkedHashSet<>();
        lookup.listElements().forEach(holder -> holder.unwrapKey()
                .ifPresent(key -> local.add(key.location().getNamespace())));
        for (Tag element : declared) {
            String namespace = element.getAsString();
            if (!namespace.isBlank() && !local.contains(namespace)) {
                report.missingNamespaces().add(namespace);
            }
        }
    }
}
