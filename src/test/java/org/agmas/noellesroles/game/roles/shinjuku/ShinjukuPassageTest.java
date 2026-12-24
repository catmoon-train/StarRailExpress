package org.agmas.noellesroles.game.roles.shinjuku;

import org.junit.jupiter.api.Test;

import static org.agmas.noellesroles.game.roles.shinjuku.ShinjukuPassage.*;
import static org.junit.jupiter.api.Assertions.*;

class ShinjukuPassageTest {
    @Test
    void pairedDoorsAreMatchedByExactRoomEvenWhenReinforced() {
        assertTrue(matches("Room 1", 1));
        assertTrue(matches("locked:alarmed:reinforced:Room 11", 11));
        assertFalse(matches("Room 11", 1));
        assertFalse(matches("other:Room 1", 1));
        assertFalse(matches("Room 1", null));
        assertFalse(matches(null, 1));
    }

    @Test
    void doorHingeNeverSelectsTheBedroomInsteadOfTheCorridor() {
        for (int sign : new int[]{1, -1}) {
            Spot found = outside(3 * sign, (n, l) -> Math.abs(n) == 1 ? 64.0625 : Double.NaN);
            assertEquals(new Spot(-sign, 0, 64.0625), found);
            assertNull(outside(3 * sign, (n, l) -> n == sign ? 64 : Double.NaN));
        }
    }

    @Test
    void bendsAndHalfStepsAreAllowedButWallsDropsAndTinyPocketsAreNot() {
        assertNull(outside(-1, (n, l) -> n == 1 && Math.abs(l) <= 1 ? 64 : Double.NaN));
        assertNull(outside(-1, (n, l) -> Math.abs(l) >= 2 || n >= 2 ? 63 : 64));
        Spot found = outside(-1, (n, l) -> {
            if (n == 1 && l == 1) return 64;
            if (n == 2 && l >= 1) return 64.5;
            return Double.NaN;
        });
        assertEquals(new Spot(1, 1, 64), found);
    }

    @Test
    void onlyRoomOnSameSideOfDoorCanBePried() {
        Floor corridor = (x,z) -> x==1 ? Double.NaN : 67;
        assertFalse(sharesRoom(3, 0, corridor));
        assertTrue(sharesRoom(-3, 0, corridor));
        assertTrue(sharesRoom(3, 0, (x,z) -> x==1 && z!=2 ? Double.NaN : 67));
        assertFalse(sharesRoom(3, 0, (x,z) -> x>=1 ? 68 : 67));
        assertFalse(sharesRoom(13, 0, (x,z) -> 67));
        assertFalse(sharesRoom(0, 0, (x,z) -> Double.NaN));
    }
}
