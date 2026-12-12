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

    private static void assertCameraCoverage(BlockPos origin, int expectedCount) {
        var chunks = RivalBladesArenaViewer.cameraChunks(origin);
        Set<ChunkPos> unique = Set.copyOf(chunks);
        assertEquals(expectedCount, chunks.size());
        assertEquals(expectedCount, unique.size());

        int edge = RivalBladesArenaLayout.SIZE - 1;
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
