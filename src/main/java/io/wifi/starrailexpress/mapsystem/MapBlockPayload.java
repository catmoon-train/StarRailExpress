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

package io.wifi.starrailexpress.mapsystem;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

/**
 * 紧凑稀疏 16×16×16 区块段（Section）方块数据载荷。
 *
 * <p>
 * 索引约定：局部坐标 {@code (lx, ly, lz)} 满足 {@code 0 <= lx < sizeX, 0 <= ly < sizeY, 0 <= lz < sizeZ}；
 * 段内索引 {@code idx = (ry << 8) | (rz << 4) | rx}（{@code 0..4095}），与 MC 区块段存储顺序一致以利于缓存局部性。
 * 调色板第 0 项恒为 {@code "minecraft:air"}；全空气段不写入磁盘，极大减小体积并加速还原。
 */
public final class MapBlockPayload {
    public static final String AIR_SPEC = "minecraft:air";
    public static final int SECTION_VOLUME = 4096;

    public final int sizeX;
    public final int sizeY;
    public final int sizeZ;
    /** 规范化方块状态字符串调色板（索引 0 恒为 minecraft:air）。 */
    public final List<String> palette;
    /** 非全空气的局部 16×16×16 段列表。 */
    public final List<Section> sections;
    /** 局部坐标下的方块实体 NBT（已剥离绝对坐标，粘贴时自动平移到目标坐标）。 */
    public final List<BlockEntityEntry> blockEntities;

    /** 运行时懒解析的 BlockState 数组缓存（在后台线程或首次使用时解析，不序列化）。 */
    private transient volatile BlockState[] resolvedPalette;

    public MapBlockPayload(int sizeX, int sizeY, int sizeZ,
                           List<String> palette,
                           List<Section> sections,
                           List<BlockEntityEntry> blockEntities) {
        this.sizeX = Math.max(0, sizeX);
        this.sizeY = Math.max(0, sizeY);
        this.sizeZ = Math.max(0, sizeZ);
        this.palette = palette == null ? List.of(AIR_SPEC) : List.copyOf(palette);
        this.sections = sections == null ? List.of() : List.copyOf(sections);
        this.blockEntities = blockEntities == null ? List.of() : List.copyOf(blockEntities);
    }

    public BlockState[] resolvePalette() {
        BlockState[] local = resolvedPalette;
        if (local != null) {
            return local;
        }
        BlockState[] decoded = new BlockState[palette.size()];
        for (int i = 0; i < palette.size(); i++) {
            decoded[i] = BlockStateSerializer.decode(palette.get(i));
        }
        resolvedPalette = decoded;
        return decoded;
    }

    public long volume() {
        return (long) sizeX * (long) sizeY * (long) sizeZ;
    }

    public boolean isEmpty() {
        return sizeX <= 0 || sizeY <= 0 || sizeZ <= 0 || (sections.isEmpty() && blockEntities.isEmpty());
    }

    public static int localIndex(int rx, int ry, int rz) {
        return (ry << 8) | (rz << 4) | rx;
    }

    public static final class Section {
        public final int sx;
        public final int sy;
        public final int sz;
        /** 长度 4096 的调色板索引数组；当 {@link #uniformPaletteIndex} >= 0 时可为 null。 */
        public final int[] indices;
        /** >= 0 表示整个 16×16×16 段全部为同一方块状态。 */
        public final int uniformPaletteIndex;

        public Section(int sx, int sy, int sz, int uniformPaletteIndex) {
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;
            this.uniformPaletteIndex = uniformPaletteIndex;
            this.indices = null;
        }

        public Section(int sx, int sy, int sz, int[] indices) {
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;
            if (indices == null || indices.length != SECTION_VOLUME) {
                throw new IllegalArgumentException("Section indices must have length 4096");
            }
            int first = indices[0];
            boolean uniform = true;
            for (int i = 1; i < SECTION_VOLUME; i++) {
                if (indices[i] != first) {
                    uniform = false;
                    break;
                }
            }
            if (uniform) {
                this.uniformPaletteIndex = first;
                this.indices = null;
            } else {
                this.uniformPaletteIndex = -1;
                this.indices = indices;
            }
        }

        public boolean isUniform() {
            return uniformPaletteIndex >= 0;
        }

        public int paletteIndexAt(int rx, int ry, int rz) {
            return uniformPaletteIndex >= 0 ? uniformPaletteIndex : indices[localIndex(rx, ry, rz)];
        }
    }

    public record BlockEntityEntry(int lx, int ly, int lz, CompoundTag nbt) {
    }

    /** 方便高效构建稀疏段载荷的构建器（可逐块或逐段写入）。 */
    public static final class Builder {
        private final int sizeX;
        private final int sizeY;
        private final int sizeZ;
        private final List<String> palette = new ArrayList<>();
        private final Map<String, Integer> paletteIndex = new HashMap<>();
        private final Map<Long, int[]> sectionMap = new LinkedHashMap<>();
        private final List<BlockEntityEntry> blockEntities = new ArrayList<>();

        public Builder(int sizeX, int sizeY, int sizeZ) {
            this.sizeX = Math.max(0, sizeX);
            this.sizeY = Math.max(0, sizeY);
            this.sizeZ = Math.max(0, sizeZ);
            this.palette.add(AIR_SPEC);
            this.paletteIndex.put(AIR_SPEC, 0);
        }

        public int intern(String stateSpec) {
            if (stateSpec == null || stateSpec.isEmpty() || AIR_SPEC.equals(stateSpec)) {
                return 0;
            }
            Integer existing = paletteIndex.get(stateSpec);
            if (existing != null) {
                return existing;
            }
            int idx = palette.size();
            palette.add(stateSpec);
            paletteIndex.put(stateSpec, idx);
            return idx;
        }

        public void setBlock(int lx, int ly, int lz, String stateSpec) {
            if (lx < 0 || ly < 0 || lz < 0 || lx >= sizeX || ly >= sizeY || lz >= sizeZ) {
                return;
            }
            int idx = intern(stateSpec);
            if (idx == 0) {
                return;
            }
            int sx = lx >> 4;
            int sy = ly >> 4;
            int sz = lz >> 4;
            long key = packSectionKey(sx, sy, sz);
            int[] arr = sectionMap.computeIfAbsent(key, ignored -> new int[SECTION_VOLUME]);
            arr[localIndex(lx & 15, ly & 15, lz & 15)] = idx;
        }

        public void addBlockEntity(int lx, int ly, int lz, CompoundTag tag) {
            if (tag == null) return;
            CompoundTag copy = tag.copy();
            copy.remove("x");
            copy.remove("y");
            copy.remove("z");
            blockEntities.add(new BlockEntityEntry(lx, ly, lz, copy));
        }

        public MapBlockPayload build() {
            List<Section> sections = new ArrayList<>(sectionMap.size());
            for (Map.Entry<Long, int[]> entry : sectionMap.entrySet()) {
                long key = entry.getKey();
                int sx = unpackSx(key);
                int sy = unpackSy(key);
                int sz = unpackSz(key);
                Section section = new Section(sx, sy, sz, entry.getValue());
                if (section.uniformPaletteIndex == 0) {
                    continue;
                }
                sections.add(section);
            }
            sections.sort(Comparator.comparingInt((Section s) -> s.sx)
                    .thenComparingInt(s -> s.sz)
                    .thenComparingInt(s -> s.sy));
            return new MapBlockPayload(sizeX, sizeY, sizeZ, palette, sections, blockEntities);
        }

        private static long packSectionKey(int sx, int sy, int sz) {
            return ((long) (sx & 0xFFFFF) << 40) | ((long) (sz & 0xFFFFF) << 20) | (sy & 0xFFFFFL);
        }

        private static int unpackSx(long key) {
            return (int) ((key >> 40) & 0xFFFFFL);
        }

        private static int unpackSz(long key) {
            return (int) ((key >> 20) & 0xFFFFFL);
        }

        private static int unpackSy(long key) {
            return (int) (key & 0xFFFFFL);
        }
    }
}
