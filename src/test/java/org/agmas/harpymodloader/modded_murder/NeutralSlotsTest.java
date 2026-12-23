package org.agmas.harpymodloader.modded_murder;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NeutralSlotsTest {
    @Test
    void splitBalancesTheRoundAndGivesTheEvenShareToKillerAllies() {
        assertFalse(NeutralSlots.enabled(17));
        assertTrue(NeutralSlots.enabled(18));
        assertEquals(new NeutralSlots(1, 1, 1), NeutralSlots.split(3, false));
        assertEquals(new NeutralSlots(1, 2, 1), NeutralSlots.split(4, true));
        assertEquals(new NeutralSlots(2, 2, 1), NeutralSlots.split(5, true));
        assertEquals(new NeutralSlots(1, 2, 2), NeutralSlots.split(5, false));
        assertEquals(new NeutralSlots(2, 2, 2), NeutralSlots.split(6, false));
        assertEquals(new NeutralSlots(3, 2, 2), NeutralSlots.split(7, true));
        assertEquals(new NeutralSlots(2, 2, 3), NeutralSlots.split(7, false));
        assertEquals(new NeutralSlots(3, 2, 3), NeutralSlots.split(8, true));
    }
}
