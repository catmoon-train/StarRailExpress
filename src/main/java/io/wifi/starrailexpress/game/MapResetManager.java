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

package io.wifi.starrailexpress.game;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.content.block.*;
import io.wifi.starrailexpress.content.block.api.AutoResetBlockInterface;
import io.wifi.starrailexpress.content.block.api.LightBlockInterface;
import io.wifi.starrailexpress.customblock.CustomBlock;
import io.wifi.starrailexpress.customblock.CustomBlockLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

public class MapResetManager {
    public static class CachedBlockPos {
        int x, y, z;

        public CachedBlockPos(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public CachedBlockPos(BlockPos blockPos) {
            this.x = blockPos.getX();
            this.y = blockPos.getY();
            this.z = blockPos.getZ();
        }

        public BlockPos getBlockPos() {
            return new BlockPos(this.x, this.y, this.z);
        }
    }

    public static class MapResetInfos {
        public ArrayList<CachedBlockPos> blocks;

        public ArrayList<BlockPos> getAllBlockPos() {
            if (this.blocks == null)
                return new ArrayList<>();
            ArrayList<BlockPos> arr = new ArrayList<>();
            for (CachedBlockPos block : this.blocks) {
                arr.add(block.getBlockPos());
            }
            return arr;
        }

        public MapResetInfos(ArrayList<BlockPos> inputBlocks) {
            blocks = new ArrayList<>();
            for (BlockPos block : inputBlocks) {
                blocks.add(new CachedBlockPos(block));
            }
        }
    }

    public static Gson gson = new Gson();

    /**
     * 解析本次区域扫描要遍历的方块范围。
     *
     * 正常情况与整区复制（模板区 → 粘贴区）保持同一套几何：以粘贴区最小角为起点、模板区尺寸为边长，
     * 这样「重置点 / 任务点 / 航线 / 列车出发点」扫到的位置就是地图复制到粘贴区后真正占用的位置，
     * 与「关灯」「单点重置」作用的位置一致。旧的实现只有这一条路径，模板区或粘贴区没配好时会算出一个
     * 退化的小盒子导致什么都扫不到；这里补上回退：粘贴区 → 模板区 → 游玩区。
     */
    public static BoundingBox resolveScanBox(AreasWorldComponent areas) {
        if (areas == null) {
            return new BoundingBox(0, 0, 0, 0, 0, 0);
        }
        BoundingBox templateBox = toBox(areas.getResetTemplateArea());
        BoundingBox pasteBox = toBox(areas.getResetPasteArea());
        boolean templateUsable = isUsableBox(templateBox);
        boolean pasteUsable = isUsableBox(pasteBox);
        if (templateUsable && pasteUsable) {
            BlockPos min = new BlockPos(pasteBox.minX(), pasteBox.minY(), pasteBox.minZ());
            BlockPos max = min.offset(templateBox.getLength());
            return BoundingBox.fromCorners(min, max);
        }
        if (pasteUsable) {
            return pasteBox;
        }
        if (templateUsable) {
            return templateBox;
        }
        return toBox(areas.getPlayArea());
    }

    /** 区域是否真的配置过（三维跨度都为 1 视作未配置或退化）。 */
    private static boolean isUsableBox(BoundingBox box) {
        return box != null && !(box.getXSpan() <= 1 && box.getYSpan() <= 1 && box.getZSpan() <= 1);
    }

    private static BoundingBox toBox(net.minecraft.world.phys.AABB area) {
        if (area == null) {
            return new BoundingBox(0, 0, 0, 0, 0, 0);
        }
        return BoundingBox.fromCorners(BlockPos.containing(area.getMinPosition()),
                BlockPos.containing(area.getMaxPosition()));
    }

    /**
     * 地图扫描（{@link #scanArea}）时的额外收集器。
     *
     * <p>
     * 重置点是引擎自己的数据；其它模块（例如江南乌篷船航线方块）需要在同一趟方块遍历里
     * 收集自己的点位时注册一个监听器即可，不必为各自的数据再把整张地图扫一遍 ——
     * 逐方块 {@code getBlockState} 会同步加载海量区块，多扫一趟就多卡一次主线程。
     * </p>
     */
    public interface AreaScanListener {
        /** 一次区域扫描开始（清空上一轮的收集结果）。 */
        default void onScanBegin(ServerLevel level, AreasWorldComponent areas) {
        }

        /** 遍历到某个方块（发生在重置点判定之前，与重置点共用同一次遍历）。 */
        default void onBlockScanned(ServerLevel level, BlockPos pos, BlockState state) {
        }

        /** 一次区域扫描结束（在这里把收集结果落盘）。 */
        default void onScanEnd(ServerLevel level, AreasWorldComponent areas) {
        }
    }

    private static final List<AreaScanListener> areaScanListeners = new ArrayList<>();

    /** 注册一个区域扫描监听器（重复注册同一个实例会被忽略）。 */
    public static void registerAreaScanListener(AreaScanListener listener) {
        if (listener != null && !areaScanListeners.contains(listener)) {
            areaScanListeners.add(listener);
        }
    }

    public static void scanArea(ServerLevel serverWorld, AreasWorldComponent areas) {
        GameUtils.resetPoints.clear();

        boolean collectResetPoints = !areas.areasSettings.noReset;
        if (!collectResetPoints) {
            SRE.LOGGER.info("No nedd to scan: no reset flag found. " + areas.toString());
            // 监听器（例如江南乌篷船航线缓存）有自己的点位要收集，仍需走完这一趟遍历
            if (areaScanListeners.isEmpty()) {
                return;
            }
        } else {
            SRE.LOGGER.info("Scanning train " + areas.mapName);
        }

        AreaScanListener[] listeners = areaScanListeners.toArray(new AreaScanListener[0]);
        for (AreaScanListener listener : listeners) {
            listener.onScanBegin(serverWorld, areas);
        }

        BoundingBox scanBox = resolveScanBox(areas);
        for (int k = scanBox.minZ(); k <= scanBox.maxZ(); k++) {
            for (int l = scanBox.minY(); l <= scanBox.maxY(); l++) {
                for (int m = scanBox.minX(); m <= scanBox.maxX(); m++) {
                    BlockPos blockPos6 = new BlockPos(m, l, k);
                    BlockState blockState = serverWorld.getBlockState(blockPos6);
                    for (AreaScanListener listener : listeners) {
                        listener.onBlockScanned(serverWorld, blockPos6, blockState);
                    }
                    if (!collectResetPoints) {
                        continue;
                    }
                    if (blockState.getBlock() instanceof LockableButtonBlock
                            || blockState.getBlock() instanceof ToiletBlock) {
                        GameUtils.resetPoints.add(blockPos6);
                    } else if (blockState.getBlock() instanceof SmallDoorBlock) {
                        GameUtils.resetPoints.add(blockPos6);
                    } else if (blockState.getBlock() instanceof TrimmedBedBlock) {
                        if (blockState.getValue(TrimmedBedBlock.PART).equals(BedPart.HEAD)) {
                            GameUtils.resetPoints.add(blockPos6);
                        }
                    } else if (blockState.getBlock() instanceof FoodPlatterBlock) {
                        GameUtils.resetPoints.add(blockPos6);

                    } else if (blockState.getBlock() instanceof LecternBlock) {
                        if (serverWorld.getBlockEntity(blockPos6) instanceof LecternBlockEntity) {
                            GameUtils.resetPoints.add(blockPos6);
                        }
                    } else if (blockState.getBlock() instanceof SprinklerBlock) {
                        GameUtils.resetPoints.add(blockPos6);
                    } else if (blockState.getBlock() instanceof NeonPillarBlock) {
                        GameUtils.resetPoints.add(blockPos6);
                    } else if (blockState.getBlock() instanceof NeonTubeBlock) {
                        GameUtils.resetPoints.add(blockPos6);
                    } else if (blockState.getBlock() instanceof LightBlockInterface) {
                        GameUtils.resetPoints.add(blockPos6);
                    } else if (blockState.getBlock() instanceof ToggleableFacingLightBlock) {
                        GameUtils.resetPoints.add(blockPos6);
                    } else if (blockState.getBlock() instanceof VentHatchBlock) {
                        GameUtils.resetPoints.add(blockPos6);
                    } else if (blockState.getBlock() instanceof AutoResetBlockInterface) {
                        GameUtils.resetPoints.add(blockPos6);
                    } else if (blockState.getBlock() instanceof CustomBlock
                            && CustomBlockLoader.isBlackoutAffected(serverWorld, blockPos6)) {
                        // 自定义方块勾了「受关灯影响」时才登记（关灯事件按这份点位表工作）
                        GameUtils.resetPoints.add(blockPos6);
                    }
                }
            }
        }
        for (AreaScanListener listener : listeners) {
            listener.onScanEnd(serverWorld, areas);
        }
    }

    public static void saveArea(ServerLevel world) {
        var areaC = AreasWorldComponent.KEY.get(world);
        Path mapsDirPath = Paths.get(world.getServer().getWorldPath(LevelResource.ROOT).toString(),
                "map_reset_point_caches");
        File mapsDir = mapsDirPath.toFile();
        if (!mapsDir.exists()) {
            mapsDir.mkdirs();
        }
        String mapName = areaC.mapName;
        if (mapName == null)
            return;
        Path mapConfigPath = Paths.get(world.getServer().getWorldPath(LevelResource.ROOT).toString(),
                "map_reset_point_caches", mapName + ".cache.json");
        File dir = mapConfigPath.getParent().toFile();
        if (!dir.exists()) {
            dir.mkdirs();
        }
        File mapConfigFile = mapConfigPath.toFile();
        try {
            FileWriter writer = new FileWriter(mapConfigFile);
            MapResetInfos infos = new MapResetInfos(GameUtils.resetPoints);
            gson.toJson(infos, writer);
            writer.close();
            SRE.LOGGER.info("Successfully cache reset points for map: " + mapName);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void loadArea(ServerLevel world) {
        GameUtils.resetPoints.clear();
        var areaC = AreasWorldComponent.KEY.get(world);
        String mapName = areaC.mapName;
        if (mapName == null)
            return;
        Path mapConfigPath = Paths.get(world.getServer().getWorldPath(LevelResource.ROOT).toString(),
                "map_reset_point_caches", mapName + ".cache.json");
        File mapConfigFile = mapConfigPath.toFile();

        // 检查地图配置文件是否存在
        if (!mapConfigFile.exists()) {
            SRE.LOGGER.warn("Map cache file does not exist: " + mapConfigFile.getAbsolutePath());
            return;
        }
        try {
            FileReader reader = new FileReader(mapConfigFile);
            JsonObject jsonObject = JsonParser.parseReader(reader).getAsJsonObject();
            MapResetInfos mapinfos = gson.fromJson(jsonObject, MapResetInfos.class);
            GameUtils.resetPoints = mapinfos.getAllBlockPos();
            reader.close();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

}
