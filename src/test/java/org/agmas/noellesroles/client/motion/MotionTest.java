package org.agmas.noellesroles.client.motion;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MotionTest {
    @Test void tracksAreSeekableAndHoldUntilTheKey() {
        var track = new FloatTrack(-2).to(2, 6, Ease.LINEAR).to(5, 1, Ease.HOLD);
        assertEquals(1, track.sample(10));
        assertEquals(-2, track.sample(-1));
        assertEquals(2, track.sample(1));
        assertEquals(6, track.sample(4.99f));
        assertEquals(1, track.sample(5));
        assertThrows(IllegalArgumentException.class, () -> track.to(5, 4, Ease.LINEAR));
        assertThrows(IllegalArgumentException.class, () -> track.to(Float.NaN, 4, Ease.LINEAR));
    }

    @Test void handsAndBodyShareAuthoritativeAgeWithoutDriftOnLostUpdates() {
        var clock = new PoseClock();
        assertEquals(4.5f, clock.sample(1, 9, 4, 20, .5f));
        assertEquals(5.5f, clock.sample(1, 9, 4, 21, .5f));
        assertEquals(5.5f, clock.sample(1, 9, 4, 21, .25f));
        assertEquals(6, clock.sample(1, 9, 4, 29, .5f));
        assertEquals(6.5f, clock.sample(1, 9, 6, 30, .5f));
        assertEquals(.5f, clock.sample(1, 9, 0, 31, .5f));
        assertEquals(.25f, clock.sample(2, 9, 0, 31, .25f));
        assertEquals(0, clock.sample(2, 7, 0, 31, 0));
    }
}
