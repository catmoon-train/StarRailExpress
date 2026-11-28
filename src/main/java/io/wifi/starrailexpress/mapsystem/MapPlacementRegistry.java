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

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import io.wifi.starrailexpress.SRE;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 世界内已投放地图的占用范围注册表与重叠防护器（支持跨重启持久化）。
 *
 * <p>
 * 每次将地图放入世界进行编辑或加载还原时，都会登记其世界包围盒 {@link PlacedMapRecord}；
 * 在投放另一张地图前先调用 {@link #findOverlaps} 检测重叠，防止两张地图在世界内相互覆盖破坏。
 */
public final class MapPlacementRegistry {
    private static final String REGISTRY_REL_PATH = "sre_map_editor/placements.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Type MAP_LIST_TYPE = new TypeToken<List<PlacedMapRecord>>() {}.getType();

    /** key = dimension + "|" + mapId */
    private static final Map<String, PlacedMapRecord> RECORDS = new ConcurrentHashMap<>();

    public static final class PlacedMapRecord {
        public String mapId = "";
        public String dimension = "minecraft:overworld";
        public int originX;
        public int originY;
        public int originZ;
        public double minX;
        public double minY;
        public double minZ;
        public double maxX;
        public double maxY;
        public double maxZ;
        public long placedAtEpochMs;
        public boolean dirty;
        public boolean fromPackage;

        public PlacedMapRecord() {
        }

        public PlacedMapRecord(String mapId, String dimension, BlockPos origin, AABB bounds, boolean dirty, boolean fromPackage) {
            this.mapId = mapId;
            this.dimension = dimension;
            this.originX = origin.getX();
            this.originY = origin.getY();
            this.originZ = origin.getZ();
            this.minX = bounds.minX;
            this.minY = bounds.minY;
            this.minZ = bounds.minZ;
            this.maxX = bounds.maxX;
            this.maxY = bounds.maxY;
            this.maxZ = bounds.maxZ;
            this.placedAtEpochMs = System.currentTimeMillis();
            this.dirty = dirty;
            this.fromPackage = fromPackage;
        }

        public BlockPos originPos() {
            return new BlockPos(originX, originY, originZ);
        }

        public AABB bounds() {
            return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
        }

        public BoundingBox blockBox() {
            return new BoundingBox(
                    (int) Math.floor(minX), (int) Math.floor(minY), (int) Math.floor(minZ),
                    (int) Math.floor(maxX), (int) Math.floor(maxY), (int) Math.floor(maxZ));
        }

        public PlacedMapRecord copy() {
            PlacedMapRecord c = new PlacedMapRecord(mapId, dimension, originPos(), bounds(), dirty, fromPackage);
            c.placedAtEpochMs = this.placedAtEpochMs;
            return c;
        }
    }

    private MapPlacementRegistry() {
    }

    public static void onServerStarted(MinecraftServer server) {
        RECORDS.clear();
        Path file = registryPath(server);
        if (Files.isRegularFile(file)) {
            try {
                loadFrom(file);
                SRE.LOGGER.info("[MapSystem] Loaded {} placed map records from placements.json", RECORDS.size());
            } catch (Exception e) {
                SRE.LOGGER.warn("[MapSystem] Failed to load placements.json", e);
            }
        }
    }

    public static void onServerStopping(MinecraftServer server) {
        try {
            saveTo(registryPath(server));
        } catch (Exception e) {
            SRE.LOGGER.warn("[MapSystem] Failed to save placements.json on stop", e);
        }
        RECORDS.clear();
    }

    public static void clearInMemory() {
        RECORDS.clear();
    }

    public static void register(MinecraftServer server, String dimension, String mapId,
                                BlockPos origin, AABB bounds, boolean dirty, boolean fromPackage) {
        if (mapId == null || mapId.isBlank() || bounds == null) return;
        PlacedMapRecord rec = new PlacedMapRecord(mapId, dimension, origin, bounds, dirty, fromPackage);
        RECORDS.put(key(dimension, mapId), rec);
        if (server != null) {
            persistAsync(server);
        }
    }

    public static void markDirty(MinecraftServer server, String dimension, String mapId, boolean dirty) {
        PlacedMapRecord rec = RECORDS.get(key(dimension, mapId));
        if (rec != null && rec.dirty != dirty) {
            rec.dirty = dirty;
            if (server != null) persistAsync(server);
        }
    }

    public static PlacedMapRecord unregister(MinecraftServer server, String dimension, String mapId) {
        PlacedMapRecord removed = RECORDS.remove(key(dimension, mapId));
        if (removed != null && server != null) {
            persistAsync(server);
        }
        return removed;
    }

    public static PlacedMapRecord get(String dimension, String mapId) {
        PlacedMapRecord rec = RECORDS.get(key(dimension, mapId));
        return rec == null ? null : rec.copy();
    }

    public static List<PlacedMapRecord> listAll(String dimension) {
        List<PlacedMapRecord> out = new ArrayList<>();
        for (PlacedMapRecord rec : RECORDS.values()) {
            if (dimension == null || dimension.equals(rec.dimension)) {
                out.add(rec.copy());
            }
        }
        out.sort(Comparator.comparing(r -> r.mapId));
        return out;
    }

    /**
     * 检测候选包围盒是否与同维度内其他已投放地图重叠（排除 {@code excludeMapId} 自身）。
     */
    public static List<PlacedMapRecord> findOverlaps(String dimension, String excludeMapId, AABB candidateBounds) {
        if (candidateBounds == null || MapPackageManifest.isDegenerate(candidateBounds)) {
            return List.of();
        }
        List<PlacedMapRecord> conflicts = new ArrayList<>();
        for (PlacedMapRecord rec : RECORDS.values()) {
            if (!Objects.equals(dimension, rec.dimension)) continue;
            if (excludeMapId != null && excludeMapId.equals(rec.mapId)) continue;
            if (boxesOverlapInclusive(candidateBounds, rec.bounds())) {
                conflicts.add(rec.copy());
            }
        }
        conflicts.sort(Comparator.comparing(r -> r.mapId));
        return conflicts;
    }

    /**
     * 在发生重叠时，自动沿 +X 轴（带安全间距）推算一个不与任何已投放地图重叠的安全坐标。
     */
    public static BlockPos suggestSafeOrigin(String dimension, String excludeMapId, BlockPos desiredOrigin,
                                             int sizeX, int sizeY, int sizeZ, int gapBlocks) {
        int sx = Math.max(16, sizeX);
        int sy = Math.max(8, sizeY);
        int sz = Math.max(16, sizeZ);
        int gap = Math.max(8, gapBlocks);

        BlockPos candidate = desiredOrigin == null ? new BlockPos(0, 64, 0) : desiredOrigin.immutable();
        for (int attempt = 0; attempt < 128; attempt++) {
            AABB box = new AABB(candidate.getX(), candidate.getY(), candidate.getZ(),
                    candidate.getX() + sx - 1, candidate.getY() + sy - 1, candidate.getZ() + sz - 1);
            List<PlacedMapRecord> overlaps = findOverlaps(dimension, excludeMapId, box);
            if (overlaps.isEmpty()) {
                return candidate;
            }
            double maxConflictX = candidate.getX();
            for (PlacedMapRecord rec : overlaps) {
                maxConflictX = Math.max(maxConflictX, rec.maxX);
            }
            int nextX = (int) Math.ceil(maxConflictX) + gap;
            candidate = new BlockPos(nextX, candidate.getY(), candidate.getZ());
        }
        return candidate;
    }

    /** 包围盒闭区间相交检测（含边界贴合 1 格内即视为冲突）。 */
    public static boolean boxesOverlapInclusive(AABB a, AABB b) {
        return a.minX <= b.maxX && a.maxX >= b.minX
                && a.minY <= b.maxY && a.maxY >= b.minY
                && a.minZ <= b.maxZ && a.maxZ >= b.minZ;
    }

    /** 根据清单和方块尺寸推算某地图在指定原点放置后实际占用的世界包围盒。 */
    public static AABB computeWorldBounds(MapPackageManifest manifest, BlockPos targetOrigin) {
        MapPackageManifest world = manifest.resolveToWorld(targetOrigin);
        AABB paste = world.resetPasteArea.toAABB();
        AABB play = world.playArea.toAABB();
        AABB blockBox = (manifest.blockSize != null && manifest.blockSize.x > 0 && manifest.blockSize.y > 0 && manifest.blockSize.z > 0)
                ? new AABB(targetOrigin.getX(), targetOrigin.getY(), targetOrigin.getZ(),
                targetOrigin.getX() + manifest.blockSize.x - 1,
                targetOrigin.getY() + manifest.blockSize.y - 1,
                targetOrigin.getZ() + manifest.blockSize.z - 1)
                : null;

        AABB union = null;
        for (AABB box : new AABB[]{paste, play, blockBox}) {
            if (box != null && !MapPackageManifest.isDegenerate(box)) {
                union = union == null ? box : union.minmax(box);
            }
        }
        if (union == null) {
            return new AABB(targetOrigin.getX(), targetOrigin.getY(), targetOrigin.getZ(),
                    targetOrigin.getX() + 31, targetOrigin.getY() + 15, targetOrigin.getZ() + 31);
        }
        return union;
    }

    public static void saveTo(Path file) throws IOException {
        List<PlacedMapRecord> snapshot = new ArrayList<>();
        for (PlacedMapRecord r : RECORDS.values()) {
            snapshot.add(r.copy());
        }
        String json = GSON.toJson(snapshot, MAP_LIST_TYPE);
        MapPackageRepository.writeAtomic(file, json.getBytes(StandardCharsets.UTF_8));
    }

    public static void loadFrom(Path file) throws IOException {
        RECORDS.clear();
        if (!Files.isRegularFile(file)) return;
        String json = Files.readString(file, StandardCharsets.UTF_8);
        List<PlacedMapRecord> list = GSON.fromJson(json, MAP_LIST_TYPE);
        if (list != null) {
            for (PlacedMapRecord rec : list) {
                if (rec != null && rec.mapId != null && !rec.mapId.isBlank()) {
                    RECORDS.put(key(rec.dimension, rec.mapId), rec);
                }
            }
        }
    }

    private static void persistAsync(MinecraftServer server) {
        Path file = registryPath(server);
        List<PlacedMapRecord> snapshot = new ArrayList<>();
        for (PlacedMapRecord r : RECORDS.values()) {
            snapshot.add(r.copy());
        }
        MapAsyncExecutor.runAsync(() -> {
            try {
                MapPackageRepository.writeAtomic(file, GSON.toJson(snapshot, MAP_LIST_TYPE).getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                SRE.LOGGER.warn("[MapSystem] Failed async persist of placements.json", e);
            }
        });
    }

    private static Path registryPath(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(REGISTRY_REL_PATH).toAbsolutePath().normalize();
    }

    private static String key(String dimension, String mapId) {
        return (dimension == null ? "minecraft:overworld" : dimension) + "|" + mapId;
    }
}
