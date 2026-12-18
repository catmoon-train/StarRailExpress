package org.agmas.noellesroles.wheelchair;

import org.agmas.noellesroles.wheelchair.client.ChairViewLock;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChairViewLockTest {
    @Test void enteringFromBehindBlendsOverRealTime() {
        var view = new ChairViewLock(0, 170);
        assertEquals(170, view.advance(0, 0, 0), .001);
        assertEquals(100, view.advance(0, 0, .075f), .001);
        assertEquals(30, view.advance(0, 0, .075f), .001);
        var fast = new ChairViewLock(0, 170);
        for (int i = 0; i < 18; i++) fast.advance(0, 0, 1f / 120);
        assertEquals(30, fast.advance(0, 0, 0), .001);
    }

    @Test void boundaryDoesNotAccumulateExcessMouseMovement() {
        var view = new ChairViewLock(60, 85);
        assertEquals(90, view.advance(60, 100, .01f), .001);
        assertEquals(89, view.advance(60, -1, .01f), .001);
        assertEquals(30, view.advance(60, -100, .01f), .001);
        assertEquals(31, view.advance(60, 1, .01f), .001);
    }

    @Test void followsShortestArcAndLimitsAbruptCorrections() {
        var view = new ChairViewLock(179, 189);
        assertEquals(191, view.advance(-179, 0, .01f), .001);
        assertEquals(198.2, view.advance(-89, 0, .01f), .001);
        assertEquals(270.2, view.advance(-89, 0, .1f), .001);
        assertEquals(281, view.advance(-89, 0, .05f), .001);
    }
}
