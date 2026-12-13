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
import io.wifi.utils.SreI18n;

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

/** 世界内地图冲突范围与实际地形尺寸的持久化登记器。 */
public final class MapPlacementRegistry {
    private static final String REGISTRY_REL_PATH = "sre_map_editor/placements.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Type MAP_LIST_TYPE = new TypeToken<List<PlacedMapRecord>>() {}.getType();
    private static final Map<String, PlacedMapRecord> RECORDS = new ConcurrentHashMap<>();

    public static final class PlacedMapRecord {
        public String mapId = "";
        public String dimension = "minecraft:overworld";
        public int originX, originY, originZ;
        public double minX, minY, minZ, maxX, maxY, maxZ;
        public long placedAtEpochMs;
        public boolean dirty;
        public boolean fromPackage;
        /** 实际方块体尺寸；旧 placements.json 缺省为 0，代表范围未核实。 */
        public int blockSizeX, blockSizeY, blockSizeZ;

        public PlacedMapRecord() {}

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

        public BlockPos originPos() { return new BlockPos(originX, originY, originZ); }
        public AABB bounds() { return new AABB(minX, minY, minZ, maxX, maxY, maxZ); }

        /** 仅返回确切方块尺寸；旧记录的冲突外框不能作为清理/保存范围。 */
        public BoundingBox exactBox() {
            if (blockSizeX <= 0 || blockSizeY <= 0 || blockSizeZ <= 0) return null;
            try {
                return MapTerrain.bounds(originPos(), blockSizeX, blockSizeY, blockSizeZ);
            } catch (RuntimeException ex) {
                return null;
            }
        }

        /** 兼容旧版冲突检测调用。破坏性操作必须使用 exactBox()。 */
        public BoundingBox blockBox() {
            return new BoundingBox((int)Math.floor(minX), (int)Math.floor(minY), (int)Math.floor(minZ),
                    (int)Math.floor(maxX), (int)Math.floor(maxY), (int)Math.floor(maxZ));
        }

        public PlacedMapRecord copy() {
            PlacedMapRecord copy = new PlacedMapRecord(mapId, dimension, originPos(), bounds(), dirty, fromPackage);
            copy.placedAtEpochMs = placedAtEpochMs;
            copy.blockSizeX = blockSizeX;
            copy.blockSizeY = blockSizeY;
            copy.blockSizeZ = blockSizeZ;
            return copy;
        }
    }

    private MapPlacementRegistry() {}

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
        try { saveTo(registryPath(server)); }
        catch (Exception e) { SRE.LOGGER.warn("[MapSystem] Failed to save placements.json on stop", e); }
        RECORDS.clear();
    }

    public static void clearInMemory() { RECORDS.clear(); }

    public static void register(MinecraftServer server, String dimension, String mapId,
                                BlockPos origin, AABB bounds, boolean dirty, boolean fromPackage) {
        if (mapId == null || mapId.isBlank() || bounds == null) return;
        RECORDS.put(key(dimension, mapId), new PlacedMapRecord(mapId, dimension, origin, bounds, dirty, fromPackage));
        if (server != null) persistAsync(server);
    }

    public static void registerExact(MinecraftServer server, String dimension, String mapId, BlockPos origin,
                                     AABB conflictBounds, BoundingBox terrainBounds, boolean dirty, boolean fromPackage) {
        if (terrainBounds == null || terrainBounds.minX() != origin.getX()
                || terrainBounds.minY() != origin.getY() || terrainBounds.minZ() != origin.getZ())
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.b9f436c1d47f"));
        var record = new PlacedMapRecord(mapId, dimension, origin, conflictBounds, dirty, fromPackage);
        record.blockSizeX = terrainBounds.getXSpan();
        record.blockSizeY = terrainBounds.getYSpan();
        record.blockSizeZ = terrainBounds.getZSpan();
        RECORDS.put(key(dimension, mapId), record);
        if (server != null) persistAsync(server);
    }

    public static void markDirty(MinecraftServer server, String dimension, String mapId, boolean dirty) {
        PlacedMapRecord record = RECORDS.get(key(dimension, mapId));
        if (record != null && record.dirty != dirty) {
            record.dirty = dirty;
            if (server != null) persistAsync(server);
        }
    }

    public static PlacedMapRecord unregister(MinecraftServer server, String dimension, String mapId) {
        PlacedMapRecord removed = RECORDS.remove(key(dimension, mapId));
        if (removed != null && server != null) persistAsync(server);
        return removed;
    }

    public static PlacedMapRecord get(String dimension, String mapId) {
        PlacedMapRecord record = RECORDS.get(key(dimension, mapId));
        return record == null ? null : record.copy();
    }

    public static List<PlacedMapRecord> listAll(String dimension) {
        List<PlacedMapRecord> out = new ArrayList<>();
        for (PlacedMapRecord record : RECORDS.values()) {
            if (dimension == null || dimension.equals(record.dimension)) out.add(record.copy());
        }
        out.sort(Comparator.comparing(r -> r.mapId));
        return out;
    }

    public static List<PlacedMapRecord> findOverlaps(String dimension, String excludeMapId, AABB candidateBounds) {
        if (candidateBounds == null || MapPackageManifest.isDegenerate(candidateBounds)) return List.of();
        List<PlacedMapRecord> conflicts = new ArrayList<>();
        for (PlacedMapRecord record : RECORDS.values()) {
            if (!Objects.equals(dimension, record.dimension)) continue;
            if (excludeMapId != null && excludeMapId.equals(record.mapId)) continue;
            if (boxesOverlapInclusive(candidateBounds, record.bounds())) conflicts.add(record.copy());
        }
        conflicts.sort(Comparator.comparing(r -> r.mapId));
        return conflicts;
    }

    public static BlockPos suggestSafeOrigin(String dimension, String excludeMapId, BlockPos desiredOrigin,
                                             int sizeX, int sizeY, int sizeZ, int gapBlocks) {
        int sx = Math.max(16, sizeX), sy = Math.max(8, sizeY), sz = Math.max(16, sizeZ);
        int gap = Math.max(8, gapBlocks);
        BlockPos candidate = desiredOrigin == null ? new BlockPos(0, 64, 0) : desiredOrigin.immutable();
        for (int attempt = 0; attempt < 128; attempt++) {
            AABB box = new AABB(candidate.getX(), candidate.getY(), candidate.getZ(),
                    candidate.getX() + sx - 1, candidate.getY() + sy - 1, candidate.getZ() + sz - 1);
            List<PlacedMapRecord> overlaps = findOverlaps(dimension, excludeMapId, box);
            if (overlaps.isEmpty()) return candidate;
            double maxConflictX = candidate.getX();
            for (PlacedMapRecord record : overlaps) maxConflictX = Math.max(maxConflictX, record.maxX);
            candidate = new BlockPos((int)Math.ceil(maxConflictX) + gap, candidate.getY(), candidate.getZ());
        }
        return candidate;
    }

    public static boolean boxesOverlapInclusive(AABB a, AABB b) {
        return a.minX <= b.maxX && a.maxX >= b.minX && a.minY <= b.maxY && a.maxY >= b.minY
                && a.minZ <= b.maxZ && a.maxZ >= b.minZ;
    }

    public static AABB computeWorldBounds(MapPackageManifest manifest, BlockPos targetOrigin) {
        MapPackageManifest world = manifest.resolveToWorld(targetOrigin);
        AABB paste = world.resetPasteArea.toAABB();
        AABB play = world.playArea.toAABB();
        AABB blockBox = manifest.blockSize != null && manifest.blockSize.x > 0
                && manifest.blockSize.y > 0 && manifest.blockSize.z > 0
                ? new AABB(targetOrigin.getX(), targetOrigin.getY(), targetOrigin.getZ(),
                targetOrigin.getX() + manifest.blockSize.x - 1,
                targetOrigin.getY() + manifest.blockSize.y - 1,
                targetOrigin.getZ() + manifest.blockSize.z - 1) : null;
        AABB union = null;
        for (AABB box : new AABB[]{paste, play, blockBox}) {
            if (box != null && !MapPackageManifest.isDegenerate(box)) union = union == null ? box : union.minmax(box);
        }
        return union == null ? new AABB(targetOrigin.getX(), targetOrigin.getY(), targetOrigin.getZ(),
                targetOrigin.getX() + 31, targetOrigin.getY() + 15, targetOrigin.getZ() + 31) : union;
    }

    public static void saveTo(Path file) throws IOException {
        List<PlacedMapRecord> snapshot = new ArrayList<>();
        for (PlacedMapRecord record : RECORDS.values()) snapshot.add(record.copy());
        MapPackageRepository.writeAtomic(file, GSON.toJson(snapshot, MAP_LIST_TYPE).getBytes(StandardCharsets.UTF_8));
    }

    public static void loadFrom(Path file) throws IOException {
        RECORDS.clear();
        if (!Files.isRegularFile(file)) return;
        List<PlacedMapRecord> list = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), MAP_LIST_TYPE);
        if (list != null) for (PlacedMapRecord record : list) {
            if (record != null && record.mapId != null && !record.mapId.isBlank())
                RECORDS.put(key(record.dimension, record.mapId), record);
        }
    }

    private static void persistAsync(MinecraftServer server) {
        Path file = registryPath(server);
        List<PlacedMapRecord> snapshot = new ArrayList<>();
        for (PlacedMapRecord record : RECORDS.values()) snapshot.add(record.copy());
        MapAsyncExecutor.runAsync(() -> {
            try { MapPackageRepository.writeAtomic(file, GSON.toJson(snapshot, MAP_LIST_TYPE).getBytes(StandardCharsets.UTF_8)); }
            catch (Exception e) { SRE.LOGGER.warn("[MapSystem] Failed async persist of placements.json", e); }
        });
    }

    private static Path registryPath(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(REGISTRY_REL_PATH).toAbsolutePath().normalize();
    }

    private static String key(String dimension, String mapId) {
        return (dimension == null ? "minecraft:overworld" : dimension) + "|" + mapId;
    }
}
