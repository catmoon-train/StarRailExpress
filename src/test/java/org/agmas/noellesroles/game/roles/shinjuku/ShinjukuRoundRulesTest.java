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

    @Test void incarnationWaitsThirtyFiveSecondsAndCannotExtendTimeout() {
        var r = new ShinjukuRoundRules();
        assertTrue(r.fall());
        assertFalse(r.fall());
        assertTrue(r.delayAllKilled(true, true));
        assertFalse(r.delayAllKilled(false, true));
        assertFalse(r.delayAllKilled(true, false));
        assertEquals(700, r.remaining());
        for (int i = 0; i < 699; i++) assertFalse(r.advance());
        assertEquals(1, r.remaining());
        assertTrue(r.advance());
        assertFalse(r.advance());
        assertFalse(r.delayAllKilled(true, true));
        assertFalse(r.fall());
    }

    @Test void awaitingFallOnlyBeforeTheSelfRevivalIsScheduled() {
        var r = new ShinjukuRoundRules();
        assertFalse(r.awaitingFall());
        assertTrue(r.start());
        assertTrue(r.finish(1));
        // 败者已定、fall() 还没跑：死亡事件里其它监听器也要能认出「即将进入待复活」
        assertTrue(r.awaitingFall());
        assertTrue(r.fall());
        assertFalse(r.awaitingFall());
        for (int i = 0; i < ShinjukuNet.REBIRTH_TICKS; i++) r.advance();
        assertEquals(0, r.remaining());
        // 自身复活用完后是真正死亡，不再算待复活
        assertFalse(r.awaitingFall());
        assertFalse(r.fall());
        var other = new ShinjukuRoundRules();
        assertTrue(other.start());
        assertTrue(other.finish(2));
        assertFalse(other.awaitingFall());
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
