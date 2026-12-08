package org.agmas.noellesroles.game.roles.neutral.rival_blades;

import org.junit.jupiter.api.Test;

import static org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesArenaLayout.*;
import static org.junit.jupiter.api.Assertions.*;

class RivalBladesArenaLayoutTest {
    @Test
    void arenaHasTheRequestedDimensionsAndAClosedShell() {
        assertEquals(30, SIZE);
        assertEquals(10, HEIGHT);
        for (int x = 0; x < SIZE; x++) for (int z = 0; z < SIZE; z++) {
            assertNotEquals(Tile.AIR, tile(x, 0, z));
            assertNotEquals(Tile.AIR, tile(x, HEIGHT - 1, z));
            if (x != 0 && x != SIZE - 1 && z != 0 && z != SIZE - 1) continue;
            for (int y = 1; y < HEIGHT - 1; y++) assertNotEquals(Tile.AIR, tile(x, y, z));
        }
    }

    @Test
    void mirroredSpawnsAndCentralLaneAreClear() {
        assertEquals(SIZE - 1, spawnX(0) + spawnX(1));
        assertEquals(Tile.RED_TERRACOTTA, tile(spawnX(0), 0, SPAWN_Z));
        assertEquals(Tile.CYAN_TERRACOTTA, tile(spawnX(1), 0, SPAWN_Z));
        for (int x = spawnX(0); x <= spawnX(1); x++) {
            assertEquals(Tile.AIR, tile(x, SPAWN_Y, SPAWN_Z));
            assertEquals(Tile.AIR, tile(x, SPAWN_Y + 1, SPAWN_Z));
        }
        for (int x : new int[]{2, SIZE - 3}) for (int z : new int[]{2, SIZE - 3}) {
            assertEquals(Tile.AIR, tile(x, HEIGHT - 2, z));
        }
    }
}
