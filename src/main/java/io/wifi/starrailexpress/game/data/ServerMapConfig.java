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
import com.google.gson.GsonBuilder;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.MapVotingComponent;
import io.wifi.starrailexpress.game.data.MapConfig.MapEntry;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianMaps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

public class ServerMapConfig {
    /**
     * 写回 {@code train_vote_maps.json} 时必须使用「格式化输出」，
     * 否则 Gson 会把整份配置压成一行，把管理员手写的换行/缩进全部破坏掉。
     */
    private static final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private static ServerMapConfig instance;

    private List<MapConfig.MapEntry> maps;
    // private final Path configPath = Paths.get("world", "tmm_maps.json");

    public static synchronized ServerMapConfig getInstance(ServerLevel sl) {
        return getInstance(sl.getServer());
    }

    public static synchronized ServerMapConfig getInstance(MinecraftServer sl) {
        if (instance == null) {
            instance = loadOrCreateConfig(sl);
        }
        return instance;
    }

    public static synchronized void reload(MinecraftServer sl) {
        instance = loadOrCreateConfig(sl);
        io.wifi.starrailexpress.network.MapIntroData.invalidate();
        io.wifi.starrailexpress.game.modes.funny.mob.MobRiotRules.clearMapEligibilityCache();
    }

    public static synchronized void reload(ServerLevel sl) {
        reload(sl.getServer());
    }

    public List<MapEntry> getRandomMaps() {
        return getRandomMaps(SREConfig.instance().mapRandomCount);
    }

    /**
     * 列出当前可用（可被投票/随机选中）的地图，按人数与游戏模式过滤，不随机抽取。
     *
     * @param gameMode 游戏模式 path，null 表示不按模式过滤
     */
    public List<MapEntry> getSelectableMaps(String gameMode) {
        return filterMaps(new ArrayList<>(this.maps), gameMode);
    }

    public static List<MapEntry> cache_maps = new ArrayList<>();

    public List<MapEntry> getRandomMaps(int count) {
        if (SRE.SERVER == null) {
            return getRandomMaps(count, null);
        }

        return getRandomMaps(count, MapVotingComponent.KEY.get(SRE.SERVER.overworld()).getPresetGameMode());
    }

    public List<MapEntry> getRandomMaps(int count, String gameMode) {
        final int countLimit = count;
        ArrayList<MapEntry> a = filterMaps(new ArrayList<>(this.maps), gameMode);
        if (a.isEmpty() && gameMode != null && !gameMode.isBlank()) {
            // 不是崩溃点，但基本一定是配置写错了：当前模式的 gameModes / 人数限制把整张图池清空了。
            SRE.LOGGER.warn("按游戏模式 {} 过滤后没有可投票地图，请检查各地图条目 gameModes 与人数限制的配置",
                    gameMode);
        }
        if (countLimit < 0) {
            cache_maps = a;
            return a;
        }
        List<MapEntry> mapEntries = selectWeightedMaps(a, countLimit, ThreadLocalRandom.current());
        cache_maps = mapEntries;
        return mapEntries;
    }

    /**
     * 按每张地图的 {@code probability} 权重不放回抽取投票候选，权重越高越容易被选入图池。
     * 所有权重均为 0（或非法）时退化为等概率抽取，避免候选为空。
     */
    static List<MapEntry> selectWeightedMaps(List<MapEntry> candidates, int count, Random random) {
        ArrayList<MapEntry> pool = new ArrayList<>(candidates);
        int take = Math.min(count, pool.size());
        if (take <= 0) {
            return new ArrayList<>();
        }

        // 概率最多保留一位小数，换算成整数后累加可避免浮点误差。
        ArrayList<Long> weights = new ArrayList<>(pool.size());
        long total = 0L;
        for (MapEntry entry : pool) {
            long weight = Math.round(Math.min(entry.getProbability(), 1_000_000.0D) * 10.0D);
            weights.add(weight);
            total += weight;
        }
        if (total <= 0L) {
            Collections.shuffle(pool, random);
            return new ArrayList<>(pool.subList(0, take));
        }

        ArrayList<MapEntry> picked = new ArrayList<>(take);
        for (int i = 0; i < take; i++) {
            long roll = (long) (random.nextDouble() * total);
            int index = weights.size() - 1;
            for (int j = 0; j < weights.size(); j++) {
                roll -= weights.get(j);
                if (roll < 0L) {
                    index = j;
                    break;
                }
            }
            picked.add(pool.remove(index));
            total -= weights.remove(index);
        }
        return picked;
    }

    /**
     * 按可选中状态、人数区间、游戏模式支持情况过滤地图列表。
     *
     * <p>{@code gameMode} 传空表示不按模式过滤；模式匹配走
     * {@link MapEntry#isSupportedGameMode(String)}，因此 {@code gameModes} 里带命名空间
     * （{@code "sre:murder"}）或只写 path（{@code "murder"}）都能识别。
     */
    private static ArrayList<MapEntry> filterMaps(ArrayList<MapEntry> a, String gameMode) {
        int playerCount = SRE.SERVER == null ? -1 : SRE.SERVER.getPlayerCount();
        a.removeIf(mapEntry -> !mapEntry.isSelectable(playerCount) || !mapEntry.isSupportedGameMode(gameMode));
        if (SRE.SERVER != null && NianMaps.isMode(gameMode) && !NianMaps.legacyRandom(SRE.SERVER)) {
            var allowed = NianMaps.rotation(SRE.SERVER);
            a.removeIf(entry -> !allowed.contains(entry.id));
        }
        if (io.wifi.starrailexpress.game.modes.funny.mob.MobRiotRules.MODE_PATH.equals(gameMode)
                && SRE.SERVER != null) {
            a.removeIf(mapEntry -> !io.wifi.starrailexpress.game.modes.funny.mob.MobRiotRules
                    .isVoteMapEligible(SRE.SERVER, mapEntry.id));
        }
        return a;
    }

    private static ServerMapConfig loadOrCreateConfig(MinecraftServer sl) {
        ServerMapConfig config = new ServerMapConfig();
        Path configPath = Paths.get(sl.getWorldPath(LevelResource.ROOT).toString(), "train_vote_maps.json");
        // 尝试从服务器配置目录加载配置
        if (Files.exists(configPath)) {
            try (BufferedReader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
                MapConfig loadedConfig = gson.fromJson(reader, MapConfig.class);
                if (loadedConfig != null && loadedConfig.getMaps() != null) {
                    config.maps = loadedConfig.getMaps();
                    warnUnknownGameModes(config.maps);
                    return config;
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        }

        // 如果配置文件不存在或加载失败，使用默认配置并保存
        MapConfig defaultConfig = MapConfig.createDefaultConfig();
        config.maps = defaultConfig.getMaps();
        config.saveConfig(sl);
        return config;
    }

    /**
     * 加载配置时提示写错的 {@code gameModes} 条目。
     *
     * <p>写错的模式名不会报错，只会让这张图在所有模式下都消失，很难排查；
     * 因此这里把注册表里查不到的条目按地图逐条打印出来。仅告警，不改动配置内容。
     */
    private static void warnUnknownGameModes(List<MapEntry> entries) {
        if (entries == null) {
            return;
        }
        for (MapEntry entry : entries) {
            if (entry == null || entry.gameModes == null || entry.gameModes.isEmpty()) {
                continue;
            }
            for (String mode : entry.gameModes) {
                if (mode == null || mode.isBlank()
                        || io.wifi.starrailexpress.api.GameModeIds.isKnown(mode)) {
                    continue;
                }
                SRE.LOGGER.warn("train_vote_maps.json：地图 {} 的 gameModes 条目 \"{}\" 不是已注册的游戏模式，"
                        + "这张图在该模式下不会进入投票池（模式 ID 可参考 /tmm:votemap setmode 的补全列表）",
                        entry.id, mode);
            }
        }
    }

    public void saveConfig(MinecraftServer sl) {
        trySaveConfig(sl);
    }

    public boolean trySaveConfig(MinecraftServer sl) {
        try {
            // 确保配置目录存在
            Path configPath = Paths.get(sl.getWorldPath(LevelResource.ROOT).toString(),
                    "train_vote_maps.json");

            Files.createDirectories(configPath.getParent());

            MapConfig tempConfig = new MapConfig();
            tempConfig.maps = this.maps;

            // 格式化输出（带换行与缩进），末尾补一个换行符，避免文件结尾突兀。
            String json = gson.toJson(tempConfig) + "\n";

            // 先写临时文件再原子替换：避免写入过程中崩溃/断电把整份配置写成半截。
            Path tmp = Files.createTempFile(configPath.getParent(), ".train_vote_maps-", ".tmp");
            try {
                Files.writeString(tmp, json, StandardCharsets.UTF_8);
                try {
                    Files.move(tmp, configPath, StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException | FileAlreadyExistsException e) {
                    // 部分平台不支持原子替换，或原子替换不允许覆盖已存在文件，退化为普通替换。
                    Files.move(tmp, configPath, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(tmp);
            }
            return true;
        } catch (IOException e) {
            SRE.LOGGER.error("保存地图投票配置失败", e);
            return false;
        }
    }

    public List<MapConfig.MapEntry> getMaps() {
        return maps;
    }

    public MapConfig.MapEntry getMapById(String id) {
        if (maps != null) {
            for (MapConfig.MapEntry entry : maps) {
                if (entry.getId().equals(id)) {
                    return entry;
                }
            }
        }
        return null;
    }
}