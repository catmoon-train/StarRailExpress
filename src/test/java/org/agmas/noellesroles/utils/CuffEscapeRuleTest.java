/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CuffEscapeRuleTest {

    @Test
    void baseRateConsumesFourDurabilityPerFourSeconds() {
        for (long start = 0; start < 12; start++) {
            int sum = 0;
            for (long i = 0; i < 4; i++) {
                sum += CuffEscapeRule.durabilityDamageForSecond(1.0D, start + i);
            }
            assertEquals(4, sum);
        }
    }

    @Test
    void psychoRateConsumesSevenDurabilityPerFourSeconds() {
        for (long start = 0; start < 12; start++) {
            int sum = 0;
            for (long i = 0; i < 4; i++) {
                sum += CuffEscapeRule.durabilityDamageForSecond(CuffEscapeRule.PSYCHO_ESCAPE_MULTIPLIER, start + i);
            }
            assertEquals(7, sum);
        }
    }

    @Test
    void looseEndRateConsumesNineDurabilityPerFourSeconds() {
        for (long start = 0; start < 12; start++) {
            int sum = 0;
            for (long i = 0; i < 4; i++) {
                sum += CuffEscapeRule.durabilityDamageForSecond(CuffEscapeRule.LOOSE_END_ESCAPE_MULTIPLIER, start + i);
            }
            assertEquals(9, sum);
        }
        long largeSecond = 1_000_000_000L;
        int largeSum = 0;
        for (long i = 0; i < 4; i++) {
            largeSum += CuffEscapeRule.durabilityDamageForSecond(CuffEscapeRule.LOOSE_END_ESCAPE_MULTIPLIER,
                    largeSecond + i);
        }
        assertEquals(9, largeSum);
    }
}
