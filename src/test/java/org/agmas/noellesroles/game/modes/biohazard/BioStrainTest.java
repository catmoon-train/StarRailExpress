package org.agmas.noellesroles.game.modes.biohazard;

import org.junit.jupiter.api.Test;
import java.util.EnumSet;
import static org.junit.jupiter.api.Assertions.*;

class BioStrainTest {
    @Test
    void twoDistinctPoolsRejectForgedAndClosedSelections() {
        var seen = EnumSet.noneOf(BioStrain.class);
        for (boolean mother : new boolean[]{false, true}) {
            var pool = BioStrain.pool(mother);
            assertEquals(5, pool.size());
            for (BioStrain s : pool) {
                assertTrue(seen.add(s));
                assertSame(s, BioStrain.resolve(mother, s.ordinal(), 99, 100));
                assertNull(BioStrain.resolve(!mother, s.ordinal(), 99, 100));
                assertNull(BioStrain.resolve(mother, s.ordinal(), 99, 0));
                assertSame(pool.getFirst(), BioStrain.resolve(mother, s.ordinal(), 100, 100));
            }
            assertNull(BioStrain.resolve(mother, -1, 99, 100));
            assertNull(BioStrain.resolve(mother, 127, 99, 100));
        }
        assertEquals(EnumSet.allOf(BioStrain.class), seen);
    }

    @Test
    void scalesAcrossAllTiersWithoutTurningEvolutionIntoALoss() {
        for (int players : new int[]{12, 24, 32}) {
            for (BioStrain s : BioStrain.values()) {
                int base = s.baseHp(players, false);
                int evolved = s.baseHp(players, true);
                if (s.mother) assertEquals(base, evolved);
                else assertTrue(evolved > base + 40, s.name());
                int reference = s.mother ? BiohazardRules.terminatorBaseHp(players) : BiohazardRules.infectedBaseHp(players);
                assertEquals(Math.round(reference * s.hpPercent / 100F), base);
                assertEquals(base, BioStrain.adjustedHp(200, 200, base));
                assertEquals(base / 2.0, BioStrain.adjustedHp(100, 200, base), 0.5);
                assertEquals(0, BioStrain.adjustedHp(0, 200, base));
            }
        }
    }

    @Test
    void clawDamageHasSeparateSustainedOutputBudgets() {
        for (var s : BioStrain.values()) {
            assertEquals(s.mother, s.damage(false) >= BiohazardRules.BASE_VIRTUAL_HP);
            double heroDps = s.damage(true) * 20.0 / s.clawTicks;
            assertTrue(s.mother ? heroDps >= 27 && heroDps <= 34 : heroDps >= 20 && heroDps <= 24, s.name());
            assertTrue(s.cooldownSeconds >= 14 && s.cooldownSeconds <= 25);
        }
    }
}
