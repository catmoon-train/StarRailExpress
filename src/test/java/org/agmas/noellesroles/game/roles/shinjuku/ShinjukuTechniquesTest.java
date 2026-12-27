package org.agmas.noellesroles.game.roles.shinjuku;

import org.junit.jupiter.api.Test;

import static org.agmas.noellesroles.game.roles.shinjuku.ShinjukuTechniques.*;
import static org.junit.jupiter.api.Assertions.*;

class ShinjukuTechniquesTest {
    @Test void onlySlashesAndPurpleIgnoreWalls() {
        for (int kind : new int[]{9, 10, 14, 18}) assertTrue(throughCover(kind));
        for (int kind : new int[]{1, 5, 13, 16, 17}) assertFalse(throughCover(kind));
    }

    @Test void smallCutsAccumulateSeparatelyAndHeavyCutsDoNotStackTheOldMultiplier() {
        var rules = new ShinjukuTechniques();
        int sum = 0;
        for (int i = 0; i < 4; i++) {
            int amount = rules.total(9, power(9, false), false);
            assertEquals(amount, rules.total(10, power(10, false), false));
            assertTrue(amount == 2 || amount == 3);
            sum += amount;
        }
        assertEquals(10, sum);
        assertEquals(21, rules.total(13, power(13, false), false));
        assertEquals(32, rules.total(13, power(13, true), false));
        assertEquals(30, rules.total(14, power(14, true), false));
        assertEquals(2, rules.total(23, 2, false));
        assertEquals(12, rules.total(12, 12, false));
        assertEquals(10, rules.total(5, 10, true));
    }

    @Test void fourPulsesShareOneRoundedTotalWithoutStackingThePreviousBuff() {
        var rules = new ShinjukuTechniques();
        for (int[] example : new int[][]{{16,6,12}, {17,9,17}, {18,14,32}, {ShinjukuNet.MERGE,36,36}}) {
            int kind = example[0];
            assertTrue(sustained(kind));
            for (int i = 1; i <= 2; i++) {
                int base = power(kind, i == 2);
                assertEquals(example[i], rules.total(kind, base, false));
                assertEquals(Math.round(example[i] * .85f), rules.total(kind, base, true));
            }
        }
        for (int total = 4; total <= 36; total++) {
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

    @Test void slashPressureAndOrbReachUseDuelValuesOnly() {
        for (int[] spec : new int[][]{{9,14,46,46}, {10,64,18,18}, {13,240,50,50}, {14,320,100,100},
                {16,60,24,44}, {17,64,24,44}, {18,160,100,100}}) {
            assertEquals(spec[1], cooldown(spec[0]));
            assertEquals(spec[2], range(spec[0], false));
            assertEquals(spec[3], range(spec[0], true));
        }
        assertEquals(3, stun(9, 3, 1));
        assertEquals(16, chant(true, 3, false, false));
        assertEquals(24, chant(true, 4, false, false));
        assertEquals(20, chant(true, 4, true, false));
        assertEquals(14, chant(false, 1, false, false));
        assertEquals(19, chant(false, 2, true, false));
        assertEquals(22, chant(false, 3, false, false));
        assertEquals(19, chant(false, 3, false, true));
        assertEquals(40, chant(false, 4, true, true));
        assertEquals(20, chant(true, 5, true, true));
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

    @Test void sukunaMeleeCadenceAndAmplificationDefenseHaveClearLimits() {
        assertEquals(5, meleeInterval(true, 1));
        assertEquals(5, meleeInterval(true, 2));
        assertEquals(6, meleeInterval(true, 3));
        assertEquals(9, meleeInterval(true, 4));
        assertEquals(6, meleeInterval(false, 1));
        // 展延只在面向时卸苍、赫；短冲可顶着术式，出拳收招期间失去减伤。
        assertTrue(dampens(16, true, true, false, false));
        assertTrue(dampens(17, true, true, false, false));
        assertTrue(dampens(16, true, true, true, true));
        assertFalse(dampens(16, true, true, false, true));
        assertFalse(dampens(16, true, false, false, false));
        assertFalse(dampens(16, false, true, false, false));
        // 虚式茈与交汇不靠展延减伤；格挡优先，且不与展延叠加。
        assertFalse(dampens(18, true, true, false, false));
        assertEquals(4, defendedDamage(12, true, false));
        assertEquals(6, defendedDamage(12, false, true));
        assertEquals(4, defendedDamage(7, false, true));
        assertEquals(12, defendedDamage(12, false, false));
        assertEquals(4, defendedDamage(12, true, true));
    }
}
