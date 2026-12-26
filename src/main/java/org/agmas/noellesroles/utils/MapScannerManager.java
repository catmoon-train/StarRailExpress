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

package org.agmas.noellesroles.utils;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.MapResetManager.CachedBlockPos;
import io.wifi.starrailexpress.jiangnan.block.BoatRouteCache;
import org.agmas.noellesroles.game.train.TrainDepartureCache;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.HashSet;

public class MapScannerManager {
    public static class MapScannerInfo {
        public CachedBlockPos pos;
        public int type;

        public MapScannerInfo(BlockPos pos, int type) {
            this.pos = new CachedBlockPos(pos);
            this.type = type;
        }
    }

    public static class MapScannerInfos {
        public ArrayList<MapScannerInfo> infos;
        public ArrayList<String> minigameIds;
        public ArrayList<String> sabotageMinigameIds;

        /**
         * 本图已收尾的乌篷船航线；本图没有航线时保持 {@code null}（Gson 会整段省略，
         * 不为每张地图都写一份空数据）。
         */
        public ArrayList<BoatRouteCache.Route> boatRoutes;
        /** 本图的列车出发点；本图没有出发点时保持 {@code null}。 */
        public ArrayList<TrainDepartureCache.Entry> trainDepartures;
        public MapScannerInfos(HashMap<BlockPos, Integer> blocks) {
            infos = new ArrayList<MapScannerInfo>();
            for (var entry : blocks.entrySet()) {
                infos.add(new MapScannerInfo(entry.getKey(), entry.getValue()));
            }
            this.minigameIds = new ArrayList<>();
            this.sabotageMinigameIds = new ArrayList<>();
        }

        public MapScannerInfos(HashMap<BlockPos, Integer> blocks, HashSet<String> minigameIds) {
            this(blocks, minigameIds, new HashSet<>());
        }

        public MapScannerInfos(HashMap<BlockPos, Integer> blocks, HashSet<String> minigameIds, HashSet<String> sabotageMinigameIds) {
            infos = new ArrayList<MapScannerInfo>();
            for (var entry : blocks.entrySet()) {
                infos.add(new MapScannerInfo(entry.getKey(), entry.getValue()));
            }
            this.minigameIds = new ArrayList<>(minigameIds);
            this.sabotageMinigameIds = new ArrayList<>(sabotageMinigameIds);
        }

        /**
         * 带「顺带收集数据」的构造器：航线 / 列车出发点为空时存成 {@code null}，
         * 这样没有用到它们的地图不会在缓存文件里多出任何字段。
         */
        public MapScannerInfos(HashMap<BlockPos, Integer> blocks, HashSet<String> minigameIds,
                HashSet<String> sabotageMinigameIds, ArrayList<BoatRouteCache.Route> boatRoutes,
                ArrayList<TrainDepartureCache.Entry> trainDepartures) {
            this(blocks, minigameIds, sabotageMinigameIds);
            this.boatRoutes = boatRoutes == null || boatRoutes.isEmpty() ? null : new ArrayList<>(boatRoutes);
            this.trainDepartures = trainDepartures == null || trainDepartures.isEmpty() ? null
                    : new ArrayList<>(trainDepartures);
        }

        public HashMap<BlockPos, Integer> getInfos() {
            var blocks = new HashMap<BlockPos, Integer>();
            for (var info : this.infos) {
                blocks.put(info.pos.getBlockPos(), info.type);
            }
            return blocks;
        }

        public HashSet<String> getMinigameIds() {
            return this.minigameIds != null ? new HashSet<>(this.minigameIds) : new HashSet<>();
        }

        public HashSet<String> getSabotageMinigameIds() {
            return this.sabotageMinigameIds != null ? new HashSet<>(this.sabotageMinigameIds) : new HashSet<>();
        }

        /** 本图已收尾的乌篷船航线（没有则为空表）。 */
        public ArrayList<BoatRouteCache.Route> getBoatRoutes() {
            return this.boatRoutes != null ? new ArrayList<>(this.boatRoutes) : new ArrayList<>();
        }

        /** 本图的列车出发点（没有则为空表）。 */
        public ArrayList<TrainDepartureCache.Entry> getTrainDepartures() {
            return this.trainDepartures != null ? new ArrayList<>(this.trainDepartures) : new ArrayList<>();
        }
    }

    public static Gson gson = new Gson();

    public static void loadOrScanAndSaveScannerArea(ServerLevel serverWorld, AreasWorldComponent areas) {
        if (areas.areasSettings.noReset) {
            SRE.LOGGER.info("No need to scan: no reset flag found. " + areas.toString());
            return;
        }
        if (loadArea(serverWorld)) {
            return;
        }
        MapScanner.scanAllTaskBlocks(serverWorld);
        saveArea(serverWorld);
    }

    public static void scanAndSaveScannerArea(ServerLevel serverWorld, AreasWorldComponent areas) {
        if (areas.areasSettings.noReset) {
            SRE.LOGGER.info("No need to scan: no reset flag found. " + areas.toString());
            // 无重置地图不用重扫任务点，但同一次扫描里顺带收集到的航线 / 列车出发点仍要落盘
            if (hasPendingExtras(areas)) {
                saveArea(serverWorld);
            }
            return;
        }
        MapScanner.scanAllTaskBlocks(serverWorld);
        saveArea(serverWorld);
    }

    // ───────────── 扫图时顺带收集的地图数据（乌篷船航线 / 列车出发点）─────────────

    /** 本轮顺带收集到的乌篷船航线。 */
    private static final ArrayList<BoatRouteCache.Route> pendingBoatRoutes = new ArrayList<>();
    /** 本轮顺带收集到的列车出发点。 */
    private static final ArrayList<TrainDepartureCache.Entry> pendingTrainDepartures = new ArrayList<>();
    /** 待写数据所属的地图名：只在同名地图落盘时写入，避免换图后把上一张图的数据写进新图。 */
    private static String pendingMapName;

    /**
     * 开始一轮新的「顺带收集」（区域扫描 / 整区复制前调用）：清空上一轮的待写数据。
     */
    public static void beginExtraCollection(AreasWorldComponent areas) {
        pendingBoatRoutes.clear();
        pendingTrainDepartures.clear();
        pendingMapName = areas == null ? null : areas.mapName;
    }

    /** 收下本轮扫描 / 复制得到的乌篷船航线（空表不收，落盘时就不会出现该字段）。 */
    public static void stashBoatRoutes(AreasWorldComponent areas, List<BoatRouteCache.Route> routes) {
        if (areas == null || routes == null || routes.isEmpty()) {
            return;
        }
        markPendingMap(areas);
        pendingBoatRoutes.clear();
        pendingBoatRoutes.addAll(routes);
    }

    /** 收下本轮扫描 / 复制得到的列车出发点（空表不收）。 */
    public static void stashTrainDepartures(AreasWorldComponent areas,
            List<TrainDepartureCache.Entry> departures) {
        if (areas == null || departures == null || departures.isEmpty()) {
            return;
        }
        markPendingMap(areas);
        pendingTrainDepartures.clear();
        pendingTrainDepartures.addAll(departures);
    }

    private static void markPendingMap(AreasWorldComponent areas) {
        if (pendingMapName == null) {
            pendingMapName = areas.mapName;
        }
    }

    /** 该地图是否还有未落盘的顺带收集数据。 */
    private static boolean hasPendingExtras(AreasWorldComponent areas) {
        if (areas == null || areas.mapName == null || !areas.mapName.equals(pendingMapName)) {
            return false;
        }
        return !pendingBoatRoutes.isEmpty() || !pendingTrainDepartures.isEmpty();
    }

    /**
     * 只读取某张地图的扫描缓存内容（不修改任何运行时状态）。
     *
     * @return 缓存内容；文件不存在或解析失败时返回 {@code null}
     */
    public static MapScannerInfos readInfos(ServerLevel world, String mapName) {
        if (world == null || mapName == null || mapName.isBlank()) {
            return null;
        }
        File file = cachePath(world, mapName).toFile();
        if (!file.isFile()) {
            return null;
        }
        try (FileReader reader = new FileReader(file)) {
            JsonObject jsonObject = JsonParser.parseReader(reader).getAsJsonObject();
            return gson.fromJson(jsonObject, MapScannerInfos.class);
        } catch (Exception e) {
            SRE.LOGGER.error("Failed to read map scanner cache: " + file.getAbsolutePath(), e);
            return null;
        }
    }

    /**
     * 发布「已经收集好」的任务点并落盘（不再重新扫描方块）。
     *
     * <p>
     * 地图重置复制（{@code FullTrainResetTask}）在逐格复制的那一趟读取里就已经把任务点收齐，
     * 这里只把结果同步回 {@link AreasWorldComponent} 并写缓存，避免复制完成后在开局那一 tick
     * 再把整张地图逐方块扫一遍（那会同步加载海量区块，直接把服务器卡住）。
     * </p>
     */
    public static void publishCollectedTaskPoints(ServerLevel world, AreasWorldComponent areas,
            HashSet<String> collectedMinigameIds, HashSet<String> sabotageMinigameIds) {
        if (areas.areasSettings.noReset) {
            SRE.LOGGER.info("No need to scan: no reset flag found. " + areas.toString());
            return;
        }
        collectedMinigameIds.removeAll(sabotageMinigameIds);
        areas.availableMinigameIds.clear();
        areas.availableMinigameIds.addAll(collectedMinigameIds);
        areas.sabotageMinigameIds.clear();
        areas.sabotageMinigameIds.addAll(sabotageMinigameIds);
        areas.sync();
        saveArea(world);
        SRE.LOGGER.info("Successed scanned task points! Total {}. Minigame types: {}. Sabotage minigame types: {}.",
                GameUtils.taskBlocks.size(), collectedMinigameIds.size(), sabotageMinigameIds.size());
    }

    public static void saveArea(ServerLevel world) {
        var areaC = AreasWorldComponent.KEY.get(world);
        String mapName = areaC.mapName;
        if (mapName == null)
            return;
        Path mapConfigPath = cachePath(world, mapName);
        File dir = mapConfigPath.getParent().toFile();
        if (!dir.exists()) {
            dir.mkdirs();
        }
        File mapConfigFile = mapConfigPath.toFile();
        try {
            FileWriter writer = new FileWriter(mapConfigFile);
            // 航线 / 列车出发点只有「本轮确实收集到了 + 属于当前这张图」时才写进缓存；
            // 其余地图保持 null，Gson 会把这两个字段整段省掉，不给每张图都加一份空数据。
            boolean sameMap = mapName.equals(pendingMapName);
            ArrayList<BoatRouteCache.Route> boatRoutes = sameMap && !pendingBoatRoutes.isEmpty()
                    ? new ArrayList<>(pendingBoatRoutes) : null;
            ArrayList<TrainDepartureCache.Entry> trainDepartures = sameMap && !pendingTrainDepartures.isEmpty()
                    ? new ArrayList<>(pendingTrainDepartures) : null;
            MapScannerInfos infos = new MapScannerInfos(GameUtils.taskBlocks, areaC.availableMinigameIds,
                    areaC.sabotageMinigameIds, boatRoutes, trainDepartures);
            gson.toJson(infos, writer);
            writer.close();
            if (sameMap) {
                pendingBoatRoutes.clear();
                pendingTrainDepartures.clear();
            }
            SRE.LOGGER.info("Successfully cache scanner points for map: " + mapName);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /** 某张地图扫描缓存文件的路径（顺带存的航线 / 列车出发点也在同一个文件里）。 */
    private static Path cachePath(ServerLevel world, String mapName) {
        return Paths.get(world.getServer().getWorldPath(LevelResource.ROOT).toString(),
                "map_scanner_caches", mapName + ".cache.json");
    }

    public static boolean loadArea(ServerLevel world) {
        GameUtils.taskBlocks.clear();
        var areaC = AreasWorldComponent.KEY.get(world);
        String mapName = areaC.mapName;
        if (mapName == null)
            return false;
        Path mapConfigPath = cachePath(world, mapName);
        File mapConfigFile = mapConfigPath.toFile();

        // 检查地图配置文件是否存在
        if (!mapConfigFile.exists()) {
            SRE.LOGGER.warn("Map scanner cache file does not exist: " + mapConfigFile.getAbsolutePath());
            return false;
        }
        try {
            FileReader reader = new FileReader(mapConfigFile);
            JsonObject jsonObject = JsonParser.parseReader(reader).getAsJsonObject();
            MapScannerInfos mapinfos = gson.fromJson(jsonObject, MapScannerInfos.class);
            if (mapinfos.sabotageMinigameIds == null) {
                reader.close();
                return false;
            }
            GameUtils.taskBlocks = mapinfos.getInfos();
            // 恢复可用小游戏种类 ID
            areaC.availableMinigameIds.clear();
            areaC.availableMinigameIds.addAll(mapinfos.getMinigameIds());
            areaC.sabotageMinigameIds.clear();
            areaC.sabotageMinigameIds.addAll(mapinfos.getSabotageMinigameIds());
            // 旧缓存可能把破坏任务专用的小游戏同时写进普通池，读档时统一剔除
            areaC.availableMinigameIds.removeAll(areaC.sabotageMinigameIds);
            reader.close();
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
        return true;
    }

}
