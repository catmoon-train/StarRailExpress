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

package io.wifi.starrailexpress.api;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 游戏模式 ID 的匹配工具，供地图配置（{@code train_vote_maps.json} 的 {@code gameModes} 字段、
 * 地图实例配置的 {@code gameModes} 字段）判断「这张图是否支持该模式」。
 *
 * <p>一条配置项现在有两种写法，并且可以同时写多条（多条之间是「或」的关系）：
 * <ul>
 * <li>带命名空间：{@code "sre:murder"}、{@code "wathe:loose_ends"}、{@code "noellesroles:echo_freight"}，
 * 与模式注册 ID 完全一致；</li>
 * <li>旧写法只写 path：{@code "murder"}、{@code "loose_ends"}，对任何命名空间都算匹配，保持老配置继续有效。</li>
 * </ul>
 *
 * <p>运行时（{@code MapVotingComponent#getPresetGameMode} 等）保存的通常只是 path，
 * 因此带命名空间的配置项会用 {@link SREGameModes#GAME_MODES} 把 path 反查成完整 ID 后再比较；
 * 反查不到（例如模式由外部模组临时注册、尚未进入注册表）时退化为 path 比较，不会误杀配置。
 *
 * <p>命名空间 {@code sre} 与 {@code starrailexpress} 是同一个模组的短/长 ID，按等价处理。
 */
public final class GameModeIds {
    /** 主模组的短 ID 与长 ID 视为同一命名空间。 */
    private static final String SHORT_NS = "sre";
    private static final String FULL_NS = "starrailexpress";

    private GameModeIds() {
    }

    /** 取 ID 的 path 部分（没有命名空间时原样返回）；null 返回 null。 */
    public static @Nullable String pathOf(@Nullable String idOrPath) {
        if (idOrPath == null) {
            return null;
        }
        String value = idOrPath.trim();
        int index = value.indexOf(':');
        return index >= 0 ? value.substring(index + 1) : value;
    }

    /** 取 ID 的 namespace 部分；没写命名空间返回 null。 */
    public static @Nullable String namespaceOf(@Nullable String idOrPath) {
        if (idOrPath == null) {
            return null;
        }
        String value = idOrPath.trim();
        int index = value.indexOf(':');
        return index > 0 ? value.substring(0, index) : null;
    }

    /**
     * 把 path（或完整 ID）解析成注册表里的完整模式 ID。
     *
     * @return 完整 ID；未注册或为空时返回 null（训练模式不参与，它不该出现在任何地图配置里）
     */
    public static @Nullable ResourceLocation resolve(@Nullable String idOrPath) {
        String path = pathOf(idOrPath);
        if (path == null || path.isBlank()) {
            return null;
        }
        String namespace = namespaceOf(idOrPath);
        if (namespace != null) {
            ResourceLocation id = ResourceLocation.tryParse(namespace + ":" + path);
            if (id != null && SREGameModes.GAME_MODES.containsKey(id)) {
                return id;
            }
        }
        for (ResourceLocation key : SREGameModes.GAME_MODES.keySet()) {
            if (key.equals(io.wifi.starrailexpress.training.TrainingGameMode.ID)) {
                continue;
            }
            if (key.getPath().equals(path)) {
                return key;
            }
        }
        return null;
    }

    /**
     * 判断一条配置项是否匹配当前游戏模式。
     *
     * @param configured 配置里写的一项，可带或不带命名空间
     * @param current    当前模式（完整 ID 或 path 都行）
     */
    public static boolean matches(@Nullable String configured, @Nullable String current) {
        String cfgPath = pathOf(configured);
        String curPath = pathOf(current);
        if (cfgPath == null || curPath == null || cfgPath.isBlank() || curPath.isBlank()) {
            return false;
        }
        if (!cfgPath.equals(curPath)) {
            return false;
        }
        // 旧写法（只写 path）：任意命名空间都算匹配。
        String cfgNamespace = namespaceOf(configured);
        if (cfgNamespace == null) {
            return true;
        }
        String curNamespace = namespaceOf(current);
        if (curNamespace == null) {
            ResourceLocation resolved = resolve(curPath);
            curNamespace = resolved != null ? resolved.getNamespace() : null;
        }
        // 当前模式还没进注册表，拿不到命名空间：退化为 path 比较，宁可不拦。
        if (curNamespace == null) {
            return true;
        }
        return canonicalNamespace(cfgNamespace).equals(canonicalNamespace(curNamespace));
    }

    /**
     * 列表版匹配：{@code gameModes} 列表里任意一项匹配当前模式即算支持。
     *
     * <p>空列表（或只写了空白项）表示「不限制模式」，一律返回 true。
     */
    public static boolean matchesAny(@Nullable List<String> configured, @Nullable String current) {
        if (configured == null || configured.isEmpty()) {
            return true;
        }
        boolean hasRule = false;
        for (String entry : configured) {
            if (entry == null || entry.isBlank()) {
                continue;
            }
            hasRule = true;
            if (matches(entry, current)) {
                return true;
            }
        }
        return !hasRule;
    }

    /**
     * 判断一条配置项是否指向真实存在的游戏模式，用于加载配置时提示写错的条目。
     *
     * <p>空白项视为合法（表示不限制）。旧写法只写 path 时要求注册表里存在该 path；
     * 带命名空间时要求完整 ID 已注册，或 path 存在且命名空间一致（含 {@code sre}／{@code starrailexpress} 别名）。
     */
    public static boolean isKnown(@Nullable String configured) {
        String path = pathOf(configured);
        if (path == null || path.isBlank()) {
            return true;
        }
        String namespace = namespaceOf(configured);
        if (namespace != null) {
            ResourceLocation id = ResourceLocation.tryParse(namespace + ":" + path);
            if (id != null && SREGameModes.GAME_MODES.containsKey(id)) {
                return true;
            }
        }
        ResourceLocation byPath = resolve(path);
        if (byPath == null) {
            return false;
        }
        return namespace == null
                || canonicalNamespace(namespace).equals(canonicalNamespace(byPath.getNamespace()));
    }

    private static String canonicalNamespace(String namespace) {
        return FULL_NS.equals(namespace) ? SHORT_NS : namespace;
    }
}
