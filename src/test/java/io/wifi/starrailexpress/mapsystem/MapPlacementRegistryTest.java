package io.wifi.starrailexpress.mapsystem;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MapPlacementRegistryTest {
    @TempDir
    Path tempDir;

    @BeforeEach
    void reset() {
        MapPlacementRegistry.clearInMemory();
    }

    @Test
    void detectsOverlapsSuggestsSafeOriginAndPersistsAcrossRestart() throws Exception {
        String dim = "minecraft:overworld";
        // 投放旧地图 map_a 于 (100, 64, 100) .. (199, 95, 199)
        MapPlacementRegistry.register(null, dim, "map_a",
                new BlockPos(100, 64, 100),
                new AABB(100, 64, 100, 199, 95, 199),
                true, true);

        // 同一张地图自身不视为冲突
        assertTrue(MapPlacementRegistry.findOverlaps(dim, "map_a", new AABB(100, 64, 100, 199, 95, 199)).isEmpty());

        // 新地图 map_b 在 (150, 64, 150) 与 map_a 重叠，必须被拦截并报告 map_a
        List<MapPlacementRegistry.PlacedMapRecord> overlaps = MapPlacementRegistry.findOverlaps(
                dim, "map_b", new AABB(150, 64, 150, 220, 90, 220));
        assertEquals(1, overlaps.size());
        assertEquals("map_a", overlaps.getFirst().mapId);
        assertTrue(overlaps.getFirst().dirty);

        // 自动推荐安全不重叠坐标（至少留出 32 格间隔）
        BlockPos safe = MapPlacementRegistry.suggestSafeOrigin(dim, "map_b",
                new BlockPos(150, 64, 150), 70, 26, 70, 32);
        assertTrue(safe.getX() >= 231, "Expected safe X >= 231, got " + safe.getX());
        AABB safeBox = new AABB(safe.getX(), safe.getY(), safe.getZ(),
                safe.getX() + 69, safe.getY() + 25, safe.getZ() + 69);
        assertTrue(MapPlacementRegistry.findOverlaps(dim, "map_b", safeBox).isEmpty());

        // 模拟重启落盘与恢复
        Path file = tempDir.resolve("placements.json");
        MapPlacementRegistry.saveTo(file);
        MapPlacementRegistry.clearInMemory();
        assertTrue(MapPlacementRegistry.listAll(dim).isEmpty());

        MapPlacementRegistry.loadFrom(file);
        List<MapPlacementRegistry.PlacedMapRecord> restored = MapPlacementRegistry.listAll(dim);
        assertEquals(1, restored.size());
        assertEquals("map_a", restored.getFirst().mapId);
        assertEquals(new BlockPos(100, 64, 100), restored.getFirst().originPos());

        // 清除旧地图后不再冲突
        MapPlacementRegistry.unregister(null, dim, "map_a");
        assertTrue(MapPlacementRegistry.findOverlaps(dim, "map_b", new AABB(150, 64, 150, 220, 90, 220)).isEmpty());
    }
}
