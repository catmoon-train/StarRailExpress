package org.agmas.noellesroles.game.modes.breach;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BreachOpticsTest {
    @Test void zoomAndMouseScaleShareEasedTarget() {
        assertEquals(1.0, BreachOptics.zoom(0f, .38f), 1e-6);
        assertEquals(.38, BreachOptics.zoom(1f, .38f), 1e-6);
        double previous = 1;
        for (int i = 1; i <= 10; i++) {
            double next = BreachOptics.zoom(i / 10f, .38f);
            assertTrue(next < previous && next >= .3799);
            assertEquals(next, BreachOptics.look(i / 10f, .38f), 1e-6);
            previous = next;
        }
        assertEquals(1.0, BreachOptics.zoom(-3f, .38f), 1e-6);
        assertEquals(.38, BreachOptics.zoom(9f, .38f), 1e-6);
    }

    @Test void scopedRiflesHaveRealMagnificationComparedToPantryKinds() {
        assertTrue(Arsenal.Kind.SCOPE.zoom < .5f);
        assertTrue(Arsenal.Kind.SCOPE.aimTicks > Arsenal.Kind.SIDE.aimTicks);
        assertTrue(Arsenal.Kind.SCOPE.aimSpeed < Arsenal.Kind.RIFLE.aimSpeed);
    }
}
