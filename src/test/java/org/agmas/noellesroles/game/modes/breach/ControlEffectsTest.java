package org.agmas.noellesroles.game.modes.breach;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ControlEffectsTest {
    @Test void slowerStrengthDoesNotStackAndExpiresAtItsOwnTimer() {
        var c = new ControlEffects();
        assertTrue(c.slow(30, 50));
        assertFalse(c.slow(20, 30));
        assertEquals(.5, c.movementFactor(), 1e-6);
        for (int i = 0; i < 29; i++) c.tick();
        assertTrue(c.slowTicks() > 0);
        assertEquals(.5, c.movementFactor(), 1e-6);
        c.tick();
        assertTrue(c.slowTicks() <= 0);
        assertEquals(1, c.movementFactor());
        assertTrue(c.slow(20, 30));
        assertTrue(c.slow(30, 60));
    }

    @Test void stunBlindSilenceAreIndependentAndCleansedTogether() {
        var c = new ControlEffects();
        c.stun(8); c.blind(10); c.silence(6);
        assertTrue(c.stunned()); assertTrue(c.blinded()); assertTrue(c.silenced());
        for (int i = 0; i < 6; i++) c.tick();
        assertFalse(c.silenced()); assertTrue(c.stunned() && c.blinded());
        assertTrue(c.cleanse());
        assertFalse(c.stunned() || c.blinded() || c.silenced());
        assertFalse(c.cleanse());
    }

    @Test void cleanseSlowKeepsOtherControls() {
        var c = new ControlEffects();
        c.slow(20, 60); c.stun(20);
        assertTrue(c.cleanseSlow());
        assertEquals(1, c.movementFactor());
        assertTrue(c.stunned());
        c.reset();
        assertEquals(0, c.stunTicks() + c.blindTicks() + c.silenceTicks() + c.slowTicks());
    }
}
