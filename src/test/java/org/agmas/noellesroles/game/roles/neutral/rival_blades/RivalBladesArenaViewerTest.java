package org.agmas.noellesroles.game.roles.neutral.rival_blades;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RivalBladesArenaViewerTest {
    @Test
    void cameraStreamingIncludesAllEightNeighborsOfEachArenaChunk() {
        assertCameraCoverage(new BlockPos(-128, 280, -24064), 16);
        assertCameraCoverage(new BlockPos(15, 280, -17), 25);
    }

    @Test
    void shinjukuIncludesTheOuterRingAtNegativeAndPositiveCoordinates() {
        // 街区中心对齐到区块内第 8 格，向每侧延伸 38 格。
        assertCameraCoverage(new BlockPos(-104, 288, 40).offset(-38, 0, -38), 77, 49);
        assertCameraCoverage(new BlockPos(8, 288, -8).offset(-38, 0, -38), 77, 49);
    }

    private static void assertCameraCoverage(BlockPos origin, int expectedCount) {
        assertCameraCoverage(origin, RivalBladesArenaLayout.SIZE, expectedCount);
    }

    private static void assertCameraCoverage(BlockPos origin, int size, int expectedCount) {
        var chunks = size == RivalBladesArenaLayout.SIZE ? RivalBladesArenaViewer.cameraChunks(origin)
                : RivalBladesArenaViewer.cameraChunks(origin, size);
        Set<ChunkPos> unique = Set.copyOf(chunks);
        assertEquals(expectedCount, chunks.size());
        assertEquals(expectedCount, unique.size());

        int edge = size - 1;
        ChunkPos.rangeClosed(new ChunkPos(origin), new ChunkPos(origin.offset(edge, 0, edge)))
                .forEach(chunk -> {
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            ChunkPos neighbor = new ChunkPos(chunk.x + dx, chunk.z + dz);
                            assertTrue(unique.contains(neighbor), () -> "缺少渲染邻区 " + neighbor);
                        }
                    }
                });
    }
}
