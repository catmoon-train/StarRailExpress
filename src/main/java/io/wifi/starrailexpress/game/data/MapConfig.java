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

package io.wifi.starrailexpress.game.data;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

public class MapConfig {
    public static final Gson gson = new Gson();
    public static MapConfig instance;

    @SerializedName("maps")
    public List<MapEntry> maps;

    public static class MapEntry {
        @SerializedName("id")
        public String id;

        @SerializedName("displayName")
        public String displayName;

        /**
         * 最小容纳人数要求。-1忽略
         */
        @SerializedName("mincount")
        public int minCount = -1;

        /**
         * 最大可容纳人数。-1忽略
         */
        @SerializedName("maxcount")
        public int maxCount = -1;

        @SerializedName("canSelect")
        public boolean canSelect = true;

        /** 仅覆盖围猎年兽的模式名单；缺省沿用投票配置和地图自身的 gameModes，地图包同步不覆盖。 */
        @SerializedName("nianSelectable")
        public Boolean nianSelectable;

        /**
         * 地图被抽入投票图池的权重（支持一位小数）。不填时默认为 100，
         * 数值越低越不容易出现在投票候选中。仅在随机抽取候选（mapRandomCount >= 0）时生效。
         */
        @SerializedName("probability")
        public double probability = 100.0D;

        @SerializedName("description")
        public String description;

        @SerializedName("color")
        public String color;

        /**
         * 支持的游戏模式列表，空列表表示支持所有模式。
         *
         * <p>每一项既可以写带命名空间的完整模式 ID（如 {@code "sre:murder"}、{@code "wathe:loose_ends"}），
         * 也可以沿用旧写法只写 path（如 {@code "murder"}）。可以写多项，任意一项匹配即算支持；
         * 具体匹配规则见 {@link io.wifi.starrailexpress.api.GameModeIds}。
         */
        @SerializedName("gameModes")
        public List<String> gameModes = new ArrayList<>();

        @SerializedName("repair")
        public RepairConfig repair;

        // 用于运行时转换颜色值
        public transient int parsedColor;

        public MapEntry(String id, String displayName, String description, String color, int maxCount) {
            this.id = id;
            this.displayName = displayName;
            this.description = description;
            this.color = color;
            this.parsedColor = parseColor(color);
            this.maxCount = maxCount;
        }

        // 为Gson反序列化添加无参构造函数
        public MapEntry() {
        }

        public String getId() {
            return id;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getDescription() {
            return description;
        }

        public int getColor() {
            if (parsedColor == 0) {
                parsedColor = parseColor(color);
            }
            return parsedColor;
        }

        public int parseColor(String colorStr) {
            if (colorStr != null && colorStr.startsWith("0x")) {
                try {
                    return (int) Long.parseLong(colorStr.substring(2), 16);
                } catch (NumberFormatException e) {
                    return 0xFFFFFFFF; // 默认白色
                }
            }
            return 0xFFFFFFFF; // 默认白色
        }

        /** 返回按一位小数归一化后的抽取权重；非法或负数视为 0（永不抽中）。 */
        public double getProbability() {
            if (!Double.isFinite(probability) || probability < 0.0D) {
                return 0.0D;
            }
            return Math.round(probability * 10.0D) / 10.0D;
        }

        /**
         * 把另一份条目中「确实给出了有效值」的字段合并进当前条目。
         *
         * <p>用于地图包同步投票配置：地图包只携带展示元数据，不应该把管理员在
         * {@code train_vote_maps.json} 里手写的名称 / 描述 / 颜色 / 抽取权重 / 可选状态清空。
         * 其中抽取概率与是否可选只由本文件维护，任何同步都不会覆盖。
         */
        public void mergeFrom(MapEntry incoming) {
            if (incoming == null) {
                return;
            }
            if (incoming.displayName != null && !incoming.displayName.isBlank()
                    && !incoming.displayName.equals(this.id)) {
                this.displayName = incoming.displayName;
            }
            if (incoming.description != null && !incoming.description.isBlank()) {
                this.description = incoming.description;
            }
            if (incoming.color != null && !incoming.color.isBlank()
                    && !"0xFFFFFFFF".equalsIgnoreCase(incoming.color)) {
                this.color = incoming.color;
                // parsedColor 是运行时缓存，换色后必须失效，否则界面仍显示旧颜色。
                this.parsedColor = 0;
            }
            if (incoming.minCount >= 0) {
                this.minCount = incoming.minCount;
            }
            if (incoming.maxCount >= 0) {
                this.maxCount = incoming.maxCount;
            }
            if (incoming.gameModes != null && !incoming.gameModes.isEmpty()) {
                this.gameModes = incoming.gameModes;
            }
            if (incoming.repair != null) {
                this.repair = incoming.repair;
            }
            // probability 与 canSelect 只由 train_vote_maps.json 维护，同步不覆盖管理员的设置。
        }

        /**
         * 该地图是否支持给定的游戏模式。
         *
         * @param gameMode 游戏模式的完整 ID 或 path（运行时通常传 path）
         * @return 除显式设置的围猎开关外，空名单支持全部模式，否则任意一项匹配即支持
         */
        public boolean isSupportedGameMode(String gameMode) {
            if (gameMode == null) {
                return true;
            }
            if (nianSelectable != null && io.wifi.starrailexpress.game.modes.funny.nianshou.NianMaps.isMode(gameMode)) {
                return nianSelectable;
            }
            return io.wifi.starrailexpress.api.GameModeIds.matchesAny(gameModes, gameMode);
        }

        public boolean isSelectable(int playerCount) {
            return canSelect && (playerCount < 0 || ((minCount < 0 || playerCount >= minCount)
                    && (maxCount < 0 || playerCount <= maxCount)));
        }

        // Getter方法用于序列化
        public String getColorStr() {
            return color;
        }
    }

    public static class RepairConfig {
        @SerializedName("cloneEntries")
        public List<CloneEntry> cloneEntries = new ArrayList<>();
        @SerializedName("repairStations")
        public List<Pos> repairStations = new ArrayList<>();
        @SerializedName("lockedDoors")
        public List<LockedDoorEntry> lockedDoors = new ArrayList<>();
        @SerializedName("lootPoints")
        public List<LootPointEntry> lootPoints = new ArrayList<>();
        @SerializedName("escapeRoutes")
        public List<EscapeRouteEntry> escapeRoutes = new ArrayList<>();
        @SerializedName("trialStands")
        public List<Pos> trialStands = new ArrayList<>();
        @SerializedName("hunterSpawns")
        public List<Pos> hunterSpawns = new ArrayList<>();
        @SerializedName("survivorSpawns")
        public List<Pos> survivorSpawns = new ArrayList<>();
    }

    public static class CloneEntry {
        @SerializedName("source")
        public Pos source = new Pos();
        @SerializedName("target")
        public Pos target = new Pos();
        @SerializedName("size")
        public Pos size = new Pos(1, 1, 1);
    }

    public static class LockedDoorEntry {
        @SerializedName("pos")
        public Pos pos = new Pos();
        @SerializedName("lockId")
        public String lockId = "";
        @SerializedName("requiredItem")
        public String requiredItem = "";
        @SerializedName("consume")
        public boolean consume = true;
    }

    public static class LootPointEntry {
        @SerializedName("pos")
        public Pos pos = new Pos();
        @SerializedName("category")
        public String category = "tool";
        @SerializedName("guaranteed")
        public boolean guaranteed = false;
        @SerializedName("chance")
        public double chance = 1.0D;
        @SerializedName("pool")
        public List<String> pool = new ArrayList<>();
    }

    public static class EscapeRouteEntry {
        @SerializedName("id")
        public String id = "";
        @SerializedName("displayKey")
        public String displayKey = "";
        @SerializedName("pos")
        public Pos pos = new Pos();
        @SerializedName("capacity")
        public int capacity = 1;
        @SerializedName("requiredItems")
        public List<String> requiredItems = new ArrayList<>();
    }

    public static class Pos {
        @SerializedName("x")
        public int x;
        @SerializedName("y")
        public int y;
        @SerializedName("z")
        public int z;

        public Pos() {
        }

        public Pos(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public BlockPos toBlockPos() {
            return new BlockPos(x, y, z);
        }

        public static Pos from(BlockPos pos) {
            return new Pos(pos.getX(), pos.getY(), pos.getZ());
        }
    }

    public List<MapEntry> getMaps() {
        return maps;
    }

    public static synchronized MapConfig getInstance() {
        if (instance == null) {
            instance = loadConfig();
        }
        return instance;
    }

    public static synchronized void reload() {
        instance = loadConfig();
    }

    public static MapConfig loadConfig() {
        // 直接显示默认配置
        return createDefaultConfig();
    }

    public static MapConfig createDefaultConfig() {
        MapConfig config = new MapConfig();
        config.maps = java.util.Arrays.asList(
                new MapEntry("random",
                        "gui.sre.map_selector.random",
                        "gui.sre.map_selector.random.desc",
                        "0xFF4CC9F0", 100));
        return config;
    }

    public MapEntry getMapById(String id) {
        if (maps != null) {
            for (MapEntry entry : maps) {
                if (entry.getId().equals(id)) {
                    return entry;
                }
            }
        }
        return null;
    }
}
