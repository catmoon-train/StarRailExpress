package org.agmas.noellesroles.game.roles.shinjuku;

import io.wifi.starrailexpress.game.modes.ProceduralMapPlacement;
import org.junit.jupiter.api.Test;

import static org.agmas.noellesroles.game.roles.shinjuku.ShinjukuLayout.*;
import static org.junit.jupiter.api.Assertions.*;

class ShinjukuLayoutTest {
    @Test void allOfTheExpandedStreetIsOpenEvenAfterCuts() {
        assertEquals(170, RADIUS * 2);
        assertEquals(-12, spawnX(true));
        assertEquals(12, spawnX(false));
        for (int x=-85; x<=85; x++) for (int z=-85; z<=85; z++) {
            if (x*x+z*z > 85*85) continue;
            assertTrue(inside(x,0,z));
            assertNotEquals(Tile.AIR, tile(x,0,z).cut());
            for (int y=1; y<HEIGHT; y++) assertEquals(Tile.AIR, tile(x,y,z));
        }
        assertFalse(inside(85.01,0,0));
        assertFalse(inside(61,0,61));
        assertFalse(inside(0,-1,0));
        assertFalse(inside(0,HEIGHT,0));
        assertFalse(inside(Double.NaN,0,0));
    }

    @Test void barrierSealsEveryExitIncludingDiagonalsAndCannotBeCut() {
        for (int x=-RADIUS; x<=RADIUS; x++) for (int z=-RADIUS; z<=RADIUS; z++) {
            if (!inside(x,0,z)) continue;
            for (int dx=-1; dx<=1; dx++) for (int dz=-1; dz<=1; dz++) {
                if (inside(x+dx,0,z+dz)) continue;
                for (int y=1; y<HEIGHT; y++) assertEquals(Tile.BARRIER, tile(x+dx,y,z+dz).cut());
            }
        }
    }

    @Test void placementLeavesTheMapAndItsBufferUntouchedAcrossZero() {
        assertEquals(-8, aligned(-.1));
        assertEquals(8, aligned(0));
        assertTrue(nearMap(100+EXTENT+64,0,-40,-40,100,100));
        assertFalse(nearMap(0,aligned(-40-EXTENT-80),-40,-40,100,100));
        assertFalse(nearMap(aligned(100+EXTENT+80),12,-40,-40,100,100));
    }

    @Test void ticketsAndColumnBoundsCoverTheSkylineAtBothLocations() {
        for (var corner : java.util.List.of(ProceduralMapPlacement.SHINJUKU_ARENA_ORIGIN,
                ProceduralMapPlacement.SHINJUKU_ARENA_SOUTH_ORIGIN)) {
            for (int start : new int[]{corner.getX(),corner.getZ()}) {
                int center = (start+EXTENT)>>4;
                assertEquals(center-CHUNK_RADIUS, start>>4);
                assertEquals(center+CHUNK_RADIUS, (start+2*EXTENT)>>4);
            }
        }
        assertEquals(0, HEIGHT%16);
        int windows=0, towers=0, lamps=0, writes=0;
        for (int x=-EXTENT; x<=EXTENT; x++) for (int z=-EXTENT; z<=EXTENT; z++) {
            int highest = -1;
            for (int y=0; y<HEIGHT; y++) {
                Tile material=tile(x,y,z);
                if (material==Tile.AIR) continue;
                highest=y;
                writes++;
                if (material==Tile.BARRIER) continue;
                if (y>=20) towers++;
                if (material==Tile.WARM || material==Tile.COLD) lamps++;
                if (material==Tile.WINDOW || material==Tile.TINT) windows++;
            }
            assertEquals(highest,top(x,z));
        }
        assertTrue(windows>1000 && towers>500 && lamps>100);
        assertTrue(writes<80000, "只建实际地面、屏障和外围立面");
        assertEquals(Tile.SCAR,Tile.ROAD.cut());
        assertEquals(Tile.AIR,tile(EXTENT+1,0,0));
    }
}
