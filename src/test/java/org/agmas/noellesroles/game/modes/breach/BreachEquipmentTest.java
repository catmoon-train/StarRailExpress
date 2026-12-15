package org.agmas.noellesroles.game.modes.breach;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BreachEquipmentTest {
    @Test void lateJoinersWaitForPairsUnlessThereIsAVacancy() {
        assertEquals(-1, Reinforcements.team(4,4,1));
        assertEquals(0, Reinforcements.team(4,4,2));
        assertEquals(1, Reinforcements.team(5,4,1));
        assertEquals(0, Reinforcements.team(3,5,1));
    }

    @Test void waveExpandsAndStopsAtForty() {
        assertEquals(0, BreachNet.waveRadius(60));
        assertEquals(20, BreachNet.waveRadius(30));
        assertEquals(40, BreachNet.waveRadius(0));
        assertEquals(40, BreachNet.waveRadius(-1));
    }

    @Test void armorTradesOnlyChargeTheDifference() {
        var start = new ArmorTrade(0, 0, 0, 1000);
        var light = start.exchange(20, false);
        assertEquals(new ArmorTrade(0, 400, 25, 600), light);
        var heavy = light.exchange(21, false);
        assertEquals(new ArmorTrade(0, 1000, 50, 0), heavy);
        assertEquals(light, heavy.exchange(20, false));
        assertEquals(start, heavy.exchange(21, true));
        assertEquals(start, light.exchange(20, true));
    }

    @Test void noRefundForOldArmorOrWrongTier() {
        var start = new ArmorTrade(15, 0, 15, 800);
        assertSame(start, start.exchange(20, true));
        var light = start.exchange(20, false);
        assertSame(light, light.exchange(21, false));
        assertSame(light, light.exchange(21, true));
        assertSame(light, light.exchange(20, false));
        assertEquals(start, light.exchange(20, true));
    }

    @Test void fullHealthBladeHitCounts() {
        assertEquals(3, Math.ceilDiv(100, BladeStrike.points(false, 1)));
        assertEquals(3, Math.ceilDiv(100, BladeStrike.points(false, -1)));
        assertEquals(2, Math.ceilDiv(100, BladeStrike.points(true, 1)));
        assertEquals(2, Math.ceilDiv(100, BladeStrike.points(true, 0)));
        assertEquals(1, Math.ceilDiv(100, BladeStrike.points(true, -1)));
    }
}
