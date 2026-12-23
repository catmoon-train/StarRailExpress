package org.agmas.noellesroles.game.roles.shinjuku;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

import static org.agmas.noellesroles.game.roles.shinjuku.ShinjukuLayout.*;
import static org.junit.jupiter.api.Assertions.*;

class ShinjukuLayoutTest {
    @Test
    void streetAndDomainHaveFullClearanceIncludingBlockCorners() {
        assertEquals(-12, spawnX(true));
        assertEquals(12, spawnX(false));
        for (int x = -34; x <= 34; x++) for (int z = -34; z <= 34; z++) {
            if (x * x + z * z > 34 * 34) continue;
            assertTrue(inside(x, 0, z));
            assertNotEquals(Tile.AIR, tile(x, 0, z).cut());
            double dx = Math.max(0, Math.abs(x) - 0.5), dz = Math.max(0, Math.abs(z) - 0.5);
            int clearance = dx * dx + dz * dz <= 225 ? 16 : Math.min(Math.abs(x), Math.abs(z)) <= 2 ? 3 : 0;
            for (int y = 1; y <= clearance; y++) assertEquals(Tile.AIR, tile(x, y, z));
        }
        assertTrue(inside(0, 16, 0));
        assertFalse(inside(34.01, 0, 0));
        assertFalse(inside(25, 1, 25));
        assertFalse(inside(0, -1, 0));
        assertFalse(inside(0, HEIGHT, 0));
        assertFalse(inside(Double.NaN, 0, 0));
    }

    @Test
    void placementLeavesTheMapAndItsBufferUntouchedAcrossZero() {
        assertEquals(-8, aligned(-0.1));
        assertEquals(8, aligned(0));
        assertTrue(nearMap(0, -38, -40, -40, 100, 100));
        assertTrue(nearMap(100 + EXTENT + 64, 0, -40, -40, 100, 100));
        assertFalse(nearMap(0, aligned(-40 - 128), -40, -40, 100, 100));
        assertFalse(nearMap(aligned(100 + 128), 12, -40, -40, 100, 100));
    }

    @Test
    void ticketFootprintCoversEveryFloorAndTower() {
        assertTrue(8 - EXTENT >= -16 * CHUNK_RADIUS && 8 + EXTENT < 16 * (CHUNK_RADIUS + 1));
        assertEquals(0, HEIGHT % 16);
        int windows = 0, towers = 0, lamps = 0, writes = 0;
        for (int x = -EXTENT; x <= EXTENT; x++) for (int z = -EXTENT; z <= EXTENT; z++) {
            for (int y = 0; y < HEIGHT; y++) {
                Tile material = tile(x, y, z);
                if (material == Tile.AIR) continue;
                writes++;
                if (y >= 20 && !inside(x, 0, z)) towers++;
                if (material == Tile.WARM || material == Tile.COLD) lamps++;
                if (material.cut() == Tile.AIR) {
                    assertTrue(material == Tile.WINDOW || material == Tile.TINT);
                    windows++;
                }
            }
        }
        assertTrue(windows > 100 && towers > 500 && lamps > 100);
        assertTrue(writes < 22_000, "建场只应写实体表面");
        assertEquals(Tile.SCAR, Tile.ROAD.cut());
        assertEquals(Tile.STEP_EAST, Tile.STEP_EAST.cut());
        assertEquals(Tile.AIR, tile(EXTENT + 1, 0, 0));
    }

    @Test
    void allRoofsAndBothBrokenBridgesAreWalkableWithoutJumpingEvenAfterScars() {
        for (boolean cut : new boolean[]{false, true}) {
            var reachable = walkFromCenter(cut);
            for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
                assertTrue(reachable.contains(new Foot(sx * 12, 0, 0)));
                assertTrue(reachable.contains(new Foot(sx * 17, sx == sz ? 15 : 10, sz * 17)));
                assertTrue(reachable.contains(new Foot(sx * 19, 5, sz)));
                assertTrue(reachable.contains(new Foot(sx * 2, 10, sz * 19)));
                assertEquals(Tile.AIR, tile(sx * 19, 5, 0));
                assertEquals(Tile.AIR, tile(0, 10, sz * 19));
            }
        }
    }

    private record Foot(int x, int floor, int z) {
        Tile surface(boolean cut) {
            Tile t = tile(x, floor, z);
            return cut ? t.cut() : t;
        }

        boolean walkable(boolean cut) {
            return inside(x, floor, z) && surface(cut) != Tile.AIR && surface(cut) != Tile.POST
                    && new Foot(x, floor + 1, z).surface(cut) == Tile.AIR
                    && new Foot(x, floor + 2, z).surface(cut) == Tile.AIR;
        }
    }

    private static Set<Foot> walkFromCenter(boolean cut) {
        var start = new Foot(0, 0, 0);
        var visited = new HashSet<Foot>();
        var queue = new ArrayDeque<Foot>();
        queue.add(start);
        visited.add(start);
        int[][] steps = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty()) {
            Foot here = queue.removeFirst();
            for (int[] step : steps) for (int rise = -1; rise <= 1; rise++) {
                Foot next = new Foot(here.x + step[0], here.floor + rise, here.z + step[1]);
                if (rise != 0) {
                    if (step[0] == 0) continue;
                    Tile stair = (rise == 1 ? next : here).surface(cut);
                    if (stair != (step[0] == rise ? Tile.STEP_EAST : Tile.STEP_WEST)) continue;
                }
                if (next.walkable(cut) && visited.add(next)) queue.addLast(next);
            }
        }
        return visited;
    }
}
