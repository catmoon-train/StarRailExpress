package org.agmas.noellesroles.game.roles.shinjuku;

import org.junit.jupiter.api.Test;

import static org.agmas.noellesroles.game.roles.shinjuku.ShinjukuTechniques.*;
import static org.junit.jupiter.api.Assertions.*;

class ShinjukuTechniquesTest {
    @Test void onlySlashesAndPurpleIgnoreWalls() {
        for (int kind : new int[]{9, 10, 14, 18}) assertTrue(throughCover(kind));
        for (int kind : new int[]{1, 5, 13, 16, 17}) assertFalse(throughCover(kind));
    }

    @Test void independentRoundingGivesElevenDamageForFourSmallCuts() {
        var rules = new ShinjukuTechniques();
        int sum = 0;
        for (int i = 0; i < 4; i++) {
            int amount = rules.total(9, 2, false);
            assertEquals(amount, rules.total(10, 2, false));
            assertTrue(amount == 2 || amount == 3);
            sum += amount;
        }
        assertEquals(11, sum);
        assertEquals(25, rules.total(13, 18, false));
        assertEquals(39, rules.total(13, 28, false));
        assertEquals(36, rules.total(14, 26, false));
        assertEquals(2, rules.total(23, 2, false));
        assertEquals(12, rules.total(12, 12, false));
        assertEquals(10, rules.total(5, 10, true));
    }

    @Test void fourPulsesShareOneRoundedTotalWithoutStackingThePreviousBuff() {
        var rules = new ShinjukuTechniques();
        for (int[] example : new int[][]{{16,4,5}, {16,8,10}, {17,6,7}, {17,12,15},
                {18,10,12}, {18,24,29}, {ShinjukuNet.MERGE,28,34}}) {
            int kind = example[0], base = example[1];
            assertTrue(sustained(kind));
            assertEquals(example[2], rules.total(kind, base, false));
            assertEquals(Math.round(base * 1.225 * .85), rules.total(kind, base, true));
        }
        for (int total = 4; total <= 34; total++) {
            int sum = 0;
            for (int i = 0; i < 4; i++) {
                int part = pulse(total, i);
                assertTrue(part > 0);
                sum += part;
            }
            assertEquals(total, sum);
        }
        assertFalse(sustained(14));
    }

    @Test void onlyTwentyPercentOfEligibleHitsInterruptChants() {
        for (int roll = 0; roll < 100; roll++) {
            boolean interrupt = roll < 20;
            for (int slot = 1; slot <= 3; slot++) assertEquals(interrupt, interrupts(false, slot, 2, roll));
            assertEquals(interrupt, interrupts(true, 3, 2, roll));
            assertEquals(interrupt, interrupts(true, 4, 2, roll));
            assertFalse(interrupts(false, 4, 2, roll));
            assertEquals(interrupt, interrupts(false, 4, 5, roll));
            assertFalse(interrupts(false, 5, 3, roll));
            assertEquals(interrupt, interrupts(true, 5, 5, roll));
            assertFalse(interrupts(false, -1, 12, roll));
        }
    }

    @Test void staggerStillDiminishesIndependentlyOfInterruption() {
        assertTrue(stun(17, 7, 1) > stun(17, 7, 3));
        assertTrue(stun(9, 2, 1) > 0);
        assertTrue(stun(23, 2, 1) < 10);
    }
}
