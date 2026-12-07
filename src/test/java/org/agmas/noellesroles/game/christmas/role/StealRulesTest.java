package org.agmas.noellesroles.game.christmas.role;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StealRulesTest {
    @Test void onlyEligibleEventItemsCanBeStolen() {
        assertTrue(StealRules.eligible(true, false, false, 1));
        assertFalse(StealRules.eligible(false, false, false, 4));
        assertFalse(StealRules.eligible(true, true, false, 1));
        assertFalse(StealRules.eligible(true, false, true, 1));
        assertFalse(StealRules.eligible(true, false, false, 0));
    }

    @Test void unsuccessfulTransferDoesNotQualify() {
        assertTrue(StealRules.canTransfer(true, true, 0));
        assertFalse(StealRules.canTransfer(false, true, 0));
        assertFalse(StealRules.canTransfer(true, false, 0));
        assertFalse(StealRules.canTransfer(true, true, 1));
    }
}
