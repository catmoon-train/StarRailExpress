package org.agmas.noellesroles.game.modes.biohazard.combat;

import org.agmas.noellesroles.game.modes.biohazard.BioStrain;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ClawTimingTest {
    @Test
    void heldAttackKeepsEachStrainsDamageInterval() {
        UUID target = UUID.randomUUID();
        for (BioStrain strain : BioStrain.values()) {
            ClawTiming timing = new ClawTiming();
            for (long tick = 0; tick < 200; tick++) {
                assertTrue(timing.beginCheck(tick));
                assertFalse(timing.beginCheck(tick));
                assertEquals(tick % 5 == 0, timing.startSwing(tick));
                boolean hit = timing.canHit(target, tick);
                assertEquals(tick % strain.clawTicks == 0, hit, strain.name());
                if (hit) timing.recordHit(target, tick + strain.clawTicks);
            }
        }
    }

    @Test
    void emptySwingDoesNotBlockContactAndTargetsRecoverIndependently() {
        ClawTiming timing = new ClawTiming();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        assertTrue(timing.startSwing(10));
        assertTrue(timing.canHit(first, 11));
        timing.recordHit(first, 11 + 26);
        assertTrue(timing.canHit(second, 12));
        timing.recordHit(second, 12 + 26 - 3);
        assertFalse(timing.canHit(second, 34));
        assertTrue(timing.canHit(second, 35));
        assertFalse(timing.canHit(first, 35));
        assertTrue(timing.canHit(first, 37));
    }
}
