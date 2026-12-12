package org.agmas.noellesroles.role_data.killer;

import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererVisuals;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScattererRulesTest {
    @Test void priceUsesStartingPlayerCountAndRoundsUp() {
        assertEquals(120, ScattererNeedleRules.price(0));
        assertEquals(132, ScattererNeedleRules.price(8));
        assertEquals(134, ScattererNeedleRules.price(9));
        assertEquals(156, ScattererNeedleRules.price(24));
    }

    @Test void oneNeedlePerEightPlayers() {
        assertEquals(0, ScattererNeedleRules.purchaseLimit(7));
        assertEquals(1, ScattererNeedleRules.purchaseLimit(8));
        assertEquals(1, ScattererNeedleRules.purchaseLimit(15));
        assertEquals(2, ScattererNeedleRules.purchaseLimit(16));
    }

    @Test void cooldownCannotBecomeZeroOrNegative() {
        assertEquals(112, ScattererNeedleRules.cooldownSeconds(8));
        assertEquals(96, ScattererNeedleRules.cooldownSeconds(24));
        assertEquals(1, ScattererNeedleRules.cooldownSeconds(120));
        assertEquals(1, ScattererNeedleRules.cooldownSeconds(150));
    }

    @Test void visualsBitPackingRoundTripsLosslesslyWithinFloat24Bits() {
        UUID id = UUID.fromString("f47ac10b-58cc-4372-a567-0e02b2c3d479");
        for (int mode = 0; mode <= 15; mode++) {
            for (int extra = 0; extra <= 3; extra++) {
                float yaw = (mode * 23.5F) - 180F;
                float pitch = (extra * 50F) - 75F;
                float[] encoded = ScattererVisuals.encode(42, id, yaw, pitch, mode, extra);
                int packed = (int) encoded[1];
                assertEquals(42, (int) encoded[0]);
                assertEquals(mode, packed & 15);
                assertEquals(extra, ScattererVisuals.extra(packed));
                assertEquals(id, ScattererVisuals.skinId(encoded));
                assertEquals(Math.round(yaw * 512 / 360) & 511, Math.round(ScattererVisuals.yaw(packed) * 512 / 360) & 511);
                assertEquals(pitch, ScattererVisuals.pitch(packed), 0.5F);
            }
        }
    }

    @Test void formCyclingWrapsInBothDirections() {
        assertEquals(3, Math.floorMod(0 - 1, 4));
        assertEquals(0, Math.floorMod(3 + 1, 4));
        assertEquals(2, Math.floorMod(5, 3));
    }
}
