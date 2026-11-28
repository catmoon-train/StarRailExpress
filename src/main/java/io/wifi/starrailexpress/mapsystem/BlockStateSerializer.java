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

import io.wifi.starrailexpress.SRE;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 跨世界、跨模组版本安全的 {@link BlockState} 规范字符串序列化器（带热缓存）。
 *
 * <p>
 * 格式示例：{@code minecraft:oak_planks} 或 {@code starrailexpress:small_glass_door[facing=north,half=lower,open=false]}。
 * 不依赖运行时数字 ID，避免跨存档或更新模组后方块错位；未知方块优雅降级为空气并记录警告。
 */
public final class BlockStateSerializer {
    private static final ConcurrentHashMap<BlockState, String> ENCODE_CACHE = new ConcurrentHashMap<>(512);
    private static final ConcurrentHashMap<String, BlockState> DECODE_CACHE = new ConcurrentHashMap<>(512);

    private BlockStateSerializer() {
    }

    public static String encode(BlockState state) {
        if (state == null) {
            return "minecraft:air";
        }
        String cached = ENCODE_CACHE.get(state);
        if (cached != null) {
            return cached;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        Collection<Property<?>> props = state.getProperties();
        String encoded;
        if (props.isEmpty()) {
            encoded = id.toString();
        } else {
            List<Property<?>> sorted = new ArrayList<>(props);
            sorted.sort(Comparator.comparing(Property::getName));
            StringBuilder sb = new StringBuilder(id.toString()).append('[');
            boolean first = true;
            for (Property<?> prop : sorted) {
                if (!first) sb.append(',');
                first = false;
                sb.append(prop.getName()).append('=').append(getValueName(state, prop));
            }
            sb.append(']');
            encoded = sb.toString();
        }
        ENCODE_CACHE.putIfAbsent(state, encoded);
        DECODE_CACHE.putIfAbsent(encoded, state);
        return encoded;
    }

    public static BlockState decode(String spec) {
        if (spec == null || spec.isBlank() || "minecraft:air".equals(spec)) {
            return Blocks.AIR.defaultBlockState();
        }
        BlockState cached = DECODE_CACHE.get(spec);
        if (cached != null) {
            return cached;
        }
        int bracket = spec.indexOf('[');
        String idPart = bracket >= 0 ? spec.substring(0, bracket) : spec;
        ResourceLocation id = ResourceLocation.tryParse(idPart);
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) {
            SRE.LOGGER.warn("[MapSystem] Unknown block in .sremap palette: '{}', fallback to air", spec);
            return Blocks.AIR.defaultBlockState();
        }
        Block block = BuiltInRegistries.BLOCK.get(id);
        BlockState state = block.defaultBlockState();
        if (bracket >= 0 && spec.endsWith("]")) {
            String propBody = spec.substring(bracket + 1, spec.length() - 1);
            if (!propBody.isEmpty()) {
                StateDefinition<Block, BlockState> definition = block.getStateDefinition();
                int start = 0;
                while (start < propBody.length()) {
                    int comma = propBody.indexOf(',', start);
                    String pair = comma >= 0 ? propBody.substring(start, comma) : propBody.substring(start);
                    int eq = pair.indexOf('=');
                    if (eq > 0 && eq < pair.length() - 1) {
                        String key = pair.substring(0, eq);
                        String val = pair.substring(eq + 1);
                        Property<?> prop = definition.getProperty(key);
                        if (prop != null) {
                            state = applyProperty(state, prop, val);
                        }
                    }
                    if (comma < 0) break;
                    start = comma + 1;
                }
            }
        }
        DECODE_CACHE.putIfAbsent(spec, state);
        return state;
    }

    public static void clearCache() {
        ENCODE_CACHE.clear();
        DECODE_CACHE.clear();
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> String getValueName(BlockState state, Property<T> prop) {
        return prop.getName(state.getValue(prop));
    }

    private static <T extends Comparable<T>> BlockState applyProperty(BlockState state, Property<T> prop, String value) {
        Optional<T> parsed = prop.getValue(value);
        return parsed.map(t -> state.setValue(prop, t)).orElse(state);
    }
}
