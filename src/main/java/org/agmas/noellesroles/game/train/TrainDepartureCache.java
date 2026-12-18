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

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.MapResetManager;
import io.wifi.starrailexpress.game.MapResetManager.CachedBlockPos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.agmas.noellesroles.content.block_entity.scene.TrainDepartureBlockEntity;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.agmas.noellesroles.utils.MapScannerManager;

import java.util.ArrayList;
import java.util.List;

/**
 * 列车出发点的「地图制作 / 重置阶段」扫描结果。
 *
 * <p>
 * 出发点配置本来存在 {@link TrainDepartureBlockEntity} 里，而开局 {@code TrainRuntime} 以前是
 * 自己按游玩区逐区块去读方块实体来登记的：缺区块时还要同步加载 / 生成区块，几百个区块就能把
 * 主线程卡住十几秒，而且只认「已经登记过的方块实体」，范围稍微对不上就一个都登记不到。
 * </p>
 *
 * <p>
 * 现在改成与乌篷船航线一致的做法：所有会走一遍地图方块的流程（{@code /tmm:game scan} 的区域扫描、
 * {@code /tmm:game reset blocks copy} 的逐格复制、压缩地图包 {@code .sremap} 的加载与开局极速粘贴）
 * 都顺带把出发点收进结果，交给地图扫描缓存一起落盘；开局阶段只读这份结果登记倒计时，绝不再扫区块。
 * </p>
 *
 * <p>
 * 结果不单独开缓存目录，而是作为可选字段 {@code trainDepartures} 存进
 * {@code map_scanner_caches/<mapName>.cache.json}，且只有真的扫到出发点时才写入 ——
 * 绝大多数地图用不到列车出发点，缓存文件里就不会出现这一项。坐标是「地图当前所在位置
 * （粘贴区 / 游玩区）」的世界坐标，终点同样存世界坐标（方块实体里存的是相对本方块的偏移）。
 * </p>
 */
public final class TrainDepartureCache {
    /** 出发点方块实体的注册 id（从地图包 NBT 里认出出发点方块实体用）。 */
    private static final String DEPARTURE_TAG_ID = resolveTagId();

    private static String resolveTagId() {
        var key = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(ModSceneBlocks.TRAIN_DEPARTURE_ENTITY);
        return key == null ? "" : key.toString();
    }

    /** 一条出发点配置：所在方块世界坐标 + 模型 / 间隔 / 方向 / 速度 / 终点世界坐标。 */
    public static final class Entry {
        public CachedBlockPos pos;
        public String model = "";
        public int intervalSeconds = TrainDepartureBlockEntity.DEFAULT_INTERVAL_SECONDS;
        public boolean reversed;
        public float speed = TrainDepartureBlockEntity.DEFAULT_SPEED;
        /** 终点世界坐标；未绑定时为 {@code null}。 */
        public CachedBlockPos destination;

        public Entry() {
        }

        public Entry(BlockPos pos, String model, int intervalSeconds, boolean reversed, float speed,
                BlockPos destination) {
            this.pos = pos == null ? null : new CachedBlockPos(pos);
            this.model = model == null ? "" : model;
            this.intervalSeconds = Mth.clamp(intervalSeconds, TrainDepartureBlockEntity.MIN_INTERVAL_SECONDS,
                    TrainDepartureBlockEntity.MAX_INTERVAL_SECONDS);
            this.reversed = reversed;
            this.speed = Mth.clamp(speed, TrainDepartureBlockEntity.MIN_SPEED, TrainDepartureBlockEntity.MAX_SPEED);
            this.destination = destination == null ? null : new CachedBlockPos(destination);
        }

        /** 所在方块坐标（缓存损坏时返回 {@code null}）。 */
        public BlockPos pos() {
            return pos == null ? null : pos.getBlockPos();
        }

        /** 终点世界坐标（未绑定或缓存损坏时返回 {@code null}）。 */
        public BlockPos destination() {
            return destination == null ? null : destination.getBlockPos();
        }

        /** 发车间隔（刻）。 */
        public int intervalTicks() {
            return Mth.clamp(intervalSeconds, TrainDepartureBlockEntity.MIN_INTERVAL_SECONDS,
                    TrainDepartureBlockEntity.MAX_INTERVAL_SECONDS) * 20;
        }

        /** 行驶速度（格 / 刻）。 */
        public float speedPerTick() {
            return Mth.clamp(speed, TrainDepartureBlockEntity.MIN_SPEED, TrainDepartureBlockEntity.MAX_SPEED);
        }
    }

    /** 本轮收集到的出发点。 */
    private static final List<Entry> collected = new ArrayList<>();

    private TrainDepartureCache() {
    }

    /** 开始一轮新的收集。 */
    public static void beginCollection() {
        collected.clear();
    }

    /** 方块实体 NBT 是否属于列车出发点（用于从地图包载荷里认出出发点）。 */
    public static boolean matchesTag(CompoundTag tag) {
        return tag != null && !DEPARTURE_TAG_ID.isEmpty() && DEPARTURE_TAG_ID.equals(tag.getString("id"));
    }

    /**
     * 重置复制（模板区 → 粘贴区）逐格推进时顺带收集出发点。
     *
     * <p>
     * 只有出发点方块才会读源方块实体，其它方块的开销就是一次方块状态判断。终点在方块实体里存的是
     * 相对偏移，因此复制后终点跟着一起平移到粘贴区。
     * </p>
     */
    public static void collectCopiedBlock(ServerLevel level, BlockPos fromPos, BlockPos targetPos,
            BlockState state) {
        if (!state.is(ModSceneBlocks.TRAIN_DEPARTURE)) {
            return;
        }
        if (!(level.getBlockEntity(fromPos) instanceof TrainDepartureBlockEntity departure)) {
            return;
        }
        BlockPos destination = departure.getDestination();
        if (destination != null) {
            destination = targetPos.offset(destination.subtract(fromPos));
        }
        addCollected(targetPos.immutable(), departure.getModelFile(), departure.getIntervalSeconds(),
                departure.isReversed(), departure.getSpeed(), destination);
    }

    /**
     * 从方块实体 NBT（压缩地图包载荷等）直接收集出发点，不需要读取世界里的方块。
     *
     * @param worldPos 出发点方块在目标世界的坐标
     */
    public static void collectFromTag(BlockPos worldPos, CompoundTag tag) {
        if (worldPos == null || tag == null) {
            return;
        }
        String model = tag.getString("ModelFile");
        int interval = tag.contains("IntervalSeconds")
                ? tag.getInt("IntervalSeconds")
                : TrainDepartureBlockEntity.DEFAULT_INTERVAL_SECONDS;
        boolean reversed = tag.getBoolean("Reversed");
        float speed = tag.contains("Speed") ? tag.getFloat("Speed") : TrainDepartureBlockEntity.DEFAULT_SPEED;
        BlockPos destination = null;
        if (tag.contains("DestOffX")) {
            destination = worldPos.offset(tag.getInt("DestOffX"), tag.getInt("DestOffY"), tag.getInt("DestOffZ"));
        } else if (tag.contains("DestX")) {
            // 旧存档存的是绝对坐标，原样作为终点（方块实体自己也会在加载时换算成相对偏移）
            destination = new BlockPos(tag.getInt("DestX"), tag.getInt("DestY"), tag.getInt("DestZ"));
        }
        addCollected(worldPos.immutable(), model, interval, reversed, speed, destination);
    }

    /** 重置复制结束时调用：把本轮收集到的出发点交给地图扫描缓存一起落盘（没有就什么都不写）。 */
    public static void finishCopyCollection(AreasWorldComponent areas) {
        if (areas == null || areas.areasSettings.noReset) {
            // 无重置地图不做模板区 → 粘贴区复制，已有缓存保持原样
            collected.clear();
            return;
        }
        finishCollection(areas);
    }

    /** 把本轮收集结果交给地图扫描缓存一起落盘（没有内容时什么都不写）。 */
    public static void finishCollection(AreasWorldComponent areas) {
        if (areas != null && !collected.isEmpty()) {
            MapScannerManager.stashTrainDepartures(areas, new ArrayList<>(collected));
            SRE.LOGGER.info("[TrainDeparture] 地图 {} 收集到 {} 个列车出发点", areas.mapName, collected.size());
        }
        collected.clear();
    }

    /**
     * 注册到地图扫描流程：重置点扫描的那一趟方块遍历顺带收集出发点，扫描结束时暂存。
     *
     * <p>模块初始化时调用一次即可（同一个监听器实例重复注册会被忽略）。</p>
     */
    public static void registerScanListener() {
        MapResetManager.registerAreaScanListener(SCAN_LISTENER);
    }

    private static final MapResetManager.AreaScanListener SCAN_LISTENER = new MapResetManager.AreaScanListener() {
        @Override
        public void onScanBegin(ServerLevel level, AreasWorldComponent areas) {
            collected.clear();
            MapScannerManager.beginExtraCollection(areas);
        }

        @Override
        public void onBlockScanned(ServerLevel level, BlockPos pos, BlockState state) {
            if (!state.is(ModSceneBlocks.TRAIN_DEPARTURE)) {
                return;
            }
            if (!(level.getBlockEntity(pos) instanceof TrainDepartureBlockEntity departure)) {
                return;
            }
            addCollected(pos.immutable(), departure.getModelFile(), departure.getIntervalSeconds(),
                    departure.isReversed(), departure.getSpeed(), departure.getDestination());
        }

        @Override
        public void onScanEnd(ServerLevel level, AreasWorldComponent areas) {
            if (collected.isEmpty()) {
                // 扫描范围里没有出发点：退化为只读「已经加载」的区块（绝不加载 / 生成新区块）
                scanLoadedArea(level, areas);
            }
            // 依然没有出发点就什么都不暂存，缓存文件里不会出现 trainDepartures 字段
            finishCollection(areas);
        }
    };

    /**
     * 读取当前地图已收集好的列车出发点。
     *
     * <p>
     * 数据来自 {@code map_scanner_caches/<mapName>.cache.json} 的可选字段 {@code trainDepartures}，
     * 绝不在开局阶段回头扫区块（否则又会退化成开局卡顿）。绝大多数地图没有出发点，
     * 该字段不存在，此时直接返回空表，不打任何警告。
     * </p>
     *
     * @return 已登记的出发点列表（没扫过 / 本图没有出发点 / 读取失败时为空）
     */
    public static List<Entry> loadArea(ServerLevel level, String mapName) {
        if (level == null || mapName == null || mapName.isBlank()) {
            return new ArrayList<>();
        }
        MapScannerManager.MapScannerInfos infos = MapScannerManager.readInfos(level, mapName);
        if (infos == null) {
            SRE.LOGGER.warn(
                    "[TrainDeparture] 地图 {} 还没有地图扫描缓存（map_scanner_caches），远离玩家时不会按点发车；请在地图制作阶段执行 /tmm:game scan",
                    mapName);
            return new ArrayList<>();
        }
        return infos.getTrainDepartures();
    }

    /** 兜底：只扫已经加载的区块里现成的方块实体，不触发任何区块加载 / 生成。 */
    private static void scanLoadedArea(ServerLevel level, AreasWorldComponent areas) {
        if (level == null || areas == null) {
            return;
        }
        BoundingBox box = MapResetManager.resolveScanBox(areas);
        int minChunkX = box.minX() >> 4;
        int maxChunkX = box.maxX() >> 4;
        int minChunkZ = box.minZ() >> 4;
        int maxChunkZ = box.maxZ() >> 4;
        for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
            for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof TrainDepartureBlockEntity departure) {
                        BlockPos pos = be.getBlockPos();
                        addCollected(pos, departure.getModelFile(), departure.getIntervalSeconds(),
                                departure.isReversed(), departure.getSpeed(), departure.getDestination());
                    }
                }
            }
        }
    }

    private static void addCollected(BlockPos pos, String model, int intervalSeconds, boolean reversed,
            float speed, BlockPos destination) {
        if (pos == null) {
            return;
        }
        BlockPos immutable = pos.immutable();
        for (Entry exists : collected) {
            BlockPos existsPos = exists.pos();
            if (existsPos != null && existsPos.equals(immutable)) {
                return;
            }
        }
        collected.add(new Entry(immutable, model, intervalSeconds, reversed, speed, destination));
    }
}
