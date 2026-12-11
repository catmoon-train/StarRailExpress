package org.agmas.noellesroles.role_data.killer;

import org.junit.jupiter.api.Test;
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
}
