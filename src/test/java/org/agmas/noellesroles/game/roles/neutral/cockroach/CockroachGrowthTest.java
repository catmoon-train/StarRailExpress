package org.agmas.noellesroles.game.roles.neutral.cockroach;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CockroachGrowthTest {
    @Test void roundsStartingPlayersUpByFour() {
        for (int players : new int[]{1, 4, 5, 8, 9, 12, 13, 16, 17}) {
            var growth = new CockroachGrowth(players);
            int cost = (int) Math.ceil(players / 4.0);
            assertEquals(1, growth.sizeSteps());
            for (int coin = 1; coin <= cost * 2; coin++) {
                assertEquals(coin % cost == 0, growth.collectCoin());
                assertEquals(1 + coin / cost, growth.sizeSteps());
            }
        }
    }

    @Test void unlocksAndWinsAtExactThresholds() {
        var growth = new CockroachGrowth(12);
        for (int coins = 0; coins <= 60; coins++) {
            int steps = growth.sizeSteps();
            assertEquals(coins >= 27, CockroachGrowth.canScare(steps));
            assertEquals(coins >= 57, CockroachGrowth.sharesWin(steps, true, true));
            assertFalse(CockroachGrowth.sharesWin(steps, false, true));
            assertFalse(CockroachGrowth.sharesWin(steps, true, false));
            growth.collectCoin();
        }
    }

    @Test void hatchingDropsEvenPartialProgressAndWinEligibility() {
        var growth = new CockroachGrowth(13);
        for (int i = 0; i < 79; i++) growth.collectCoin();
        assertEquals(20, growth.sizeSteps());
        growth.reset();
        assertEquals(1, growth.sizeSteps());
        assertFalse(CockroachGrowth.sharesWin(growth.sizeSteps(), true, true));
        assertFalse(CockroachGrowth.canScare(growth.sizeSteps()));
        for (int i = 0; i < 3; i++) assertFalse(growth.collectCoin());
        assertTrue(growth.collectCoin());
        assertEquals(2, growth.sizeSteps());
    }
}
