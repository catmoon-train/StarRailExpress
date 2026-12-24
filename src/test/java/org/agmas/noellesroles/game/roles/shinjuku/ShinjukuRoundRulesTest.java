package org.agmas.noellesroles.game.roles.shinjuku;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShinjukuRoundRulesTest {
    @Test void onlyOneHeirAndOnlyAtTheOriginalBody() {
        var r = new ShinjukuRoundRules();
        assertFalse(r.claim(true, false, false));
        assertFalse(r.claim(false, true, false));
        assertFalse(r.claim(true, true, true));
        assertTrue(r.claim(true, true, false));
        assertFalse(r.claim(true, true, false));
        assertTrue(r.inherited());
    }

    @Test void failedRoleChangeReleasesTheClaimButSuccessfulInheritanceSurvivesRematch() {
        var r = new ShinjukuRoundRules();
        assertTrue(r.start());
        assertTrue(r.finish(2));
        assertTrue(r.claim(true, true, false));
        r.releaseFailedClaim();
        assertFalse(r.inherited());
        assertTrue(r.claim(true, true, false));
        assertTrue(r.start());
        assertTrue(r.finish(2));
        assertFalse(r.claim(true, true, false));
    }

    @Test void incarnationWaitsThirtySecondsAndCannotExtendTimeout() {
        var r = new ShinjukuRoundRules();
        assertTrue(r.fall());
        assertFalse(r.fall());
        assertTrue(r.delayAllKilled(true, true));
        assertFalse(r.delayAllKilled(false, true));
        assertFalse(r.delayAllKilled(true, false));
        for (int i = 0; i < 599; i++) assertFalse(r.advance());
        assertTrue(r.advance());
        assertFalse(r.advance());
        assertFalse(r.delayAllKilled(true, true));
        assertFalse(r.fall());
    }

    @Test void firstLethalHitAloneOwnsTheRound() {
        var r = new ShinjukuRoundRules();
        assertTrue(r.start());
        assertTrue(r.finish(1));
        assertFalse(r.finish(2));
        assertEquals(1, r.loser());
        assertTrue(r.start());
        assertTrue(r.finish(2));
        assertTrue(r.start());
        assertTrue(r.finish(1));
        assertFalse(r.start());
    }
}
