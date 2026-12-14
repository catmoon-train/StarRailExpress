package org.agmas.noellesroles.game.modes.biohazard;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InfectedGrowthTest {
    @Test
    void hpMultipliersStackOnlyForMothers() {
        int[][] tiers = {{12, 209, 273, 314}, {24, 251, 335, 377}, {32, 293, 377, 439}};
        for (int[] tier : tiers) {
            assertEquals(Math.round(tier[1] * 1.5F), BiohazardRules.infectedBaseHp(tier[0]));
            assertEquals(Math.round(tier[2] * 1.5F), BiohazardRules.bruteBaseHp(tier[0]));
            int previousMother = Math.round(tier[3] * 1.5F * 1.75F);
            assertEquals(Math.round(previousMother * 1.5F), BiohazardRules.terminatorBaseHp(tier[0]));
        }
    }

    @Test
    void survivalAndHitsCombineWithoutMultiHitFarming() {
        var growth = new InfectedGrowth();
        for (int i = 0; i < 99; i++) growth.tickAlive();
        assertEquals(0, growth.xp());
        growth.tickAlive();
        growth.onHit(100);
        growth.onHit(100);
        growth.onHit(119);
        assertEquals(15, growth.xp());
        growth.onHit(120);
        growth.gain(InfectedGrowth.INFECTION_XP);
        assertEquals(60, growth.xp());
        growth.gain(40);
        assertEquals(2, growth.level());
        assertEquals(420, growth.maxHp(400));
        growth.gain(500);
        assertEquals(400, growth.xp());
        assertEquals(5, growth.level());
        assertEquals(480, growth.maxHp(400));
        assertEquals(1, new InfectedGrowth().level());
    }

    @Test
    void combatResetsRecoveryButPreservesProgress() {
        var growth = new InfectedGrowth();
        growth.gain(400);
        for (int i = 0; i < 119; i++) assertEquals(0, growth.tickAlive());
        growth.onCombat();
        for (int i = 0; i < 119; i++) assertEquals(0, growth.tickAlive());
        assertEquals(12, growth.tickAlive());
        for (int i = 0; i < 99; i++) assertEquals(0, growth.tickAlive());
        assertEquals(12, growth.tickAlive());
        assertEquals(400, growth.xp());
    }
}
