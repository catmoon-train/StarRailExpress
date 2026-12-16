package org.agmas.noellesroles.game.modes.breach;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BreachSprintTest {
    @Test void smoothlyAcceleratesForEightTicksWithoutChangingTopSpeed() {
        var sprint = new BreachSprint();
        float previous = .7f;
        for (int tick = 1; tick <= 8; tick++) {
            assertTrue(sprint.advance(tick, true));
            assertEquals(previous, .7f + .3f*sprint.progress(0), .00001f);
            assertTrue(sprint.speedFactor() > previous);
            if (tick == 4) assertEquals(.85f, sprint.speedFactor(), .00001f);
            if (tick < 8) assertTrue(sprint.speedFactor() < 1f);
            previous = sprint.speedFactor();
        }
        assertEquals(1f, previous);
        sprint.advance(9, true);
        assertEquals(1f, sprint.progress(.25f));
        assertFalse(sprint.advance(10, false));
        assertEquals(0f, sprint.progress(1));
        assertTrue(sprint.advance(11, true));
        assertTrue(sprint.speedFactor() < .75f);
    }

    @Test void firingInterruptsEvenAtFullSpeedAndRepeatedShotsRefreshTheLock() {
        var sprint = new BreachSprint();
        for (int i=0; i<10; i++) sprint.advance(i, true);
        sprint.shot(10);
        assertEquals(0f, sprint.progress(1));
        for (int i=10; i<15; i++) assertFalse(sprint.advance(i, true));
        sprint.shot(15);
        for (int i=15; i<21; i++) assertFalse(sprint.advance(i, true));
        assertTrue(sprint.advance(21, true));
        assertTrue(sprint.speedFactor() < .75f);
        for (int i=22; i<=28; i++) sprint.advance(i, true);
        assertEquals(1f, sprint.speedFactor());
    }

    @Test void shootingWhileWalkingPreventsImmediateSprintButDoesNotCarryToNextRound() {
        var sprint = new BreachSprint();
        sprint.shot(42);
        assertFalse(sprint.advance(43, false));
        assertFalse(sprint.advance(44, true));
        sprint.reset();
        assertTrue(sprint.advance(45, true));
        assertEquals(0f, sprint.progress(0));
    }
}
