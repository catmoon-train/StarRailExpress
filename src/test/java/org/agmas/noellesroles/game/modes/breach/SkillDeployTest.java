package org.agmas.noellesroles.game.modes.breach;

import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;
import org.agmas.noellesroles.game.modes.breach.SkillStock.Skill;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SkillDeployTest {
    @Test void everyAimedSkillRequiresCurrentHandAndTokenAndConsumesOnlyOnSuccess() {
        int aimed = 0;
        for (Agent agent : Agent.values()) for (int i = 0; i < 3; i++) {
            var stock = new SkillStock();
            stock.beginRound(agent.skills, true);
            if (i != 0) stock.purchase(i, 800);
            Skill skill = agent.skills.get(i);
            assertTrue(skill.castTicks() > 0 && skill.cooldownTicks() >= skill.castTicks());
            assertEquals(skill.aimRange() > 0, stock.prepare(i, 2, 10, 27));
            if (skill.aimRange() == 0) continue;
            aimed++;
            int ready = 10 + skill.prepareTicks();
            assertNull(stock.deploy(27, 2, ready - 1, s -> fail()));
            assertNull(stock.deploy(26, 2, ready, s -> fail()));
            assertNull(stock.deploy(27, 2, ready, s -> false));
            assertNotNull(stock.equipped());
            assertEquals(1, stock.snapshot()[i]);
            assertEquals(skill, stock.deploy(27, 2, ready, s -> true));
            assertNull(stock.deploy(27, 2, ready + 100, s -> fail()));
            assertEquals(0, stock.snapshot()[i]);
            assertEquals(skill.cooldownTicks(), stock.cooldowns(ready)[i]);
        }
        assertEquals(11, aimed);
    }

    @Test void switchControlTimeoutAndRoundResetNeverSpendOrReviveAnOldRequest() {
        var stock = new SkillStock();
        stock.beginRound(Agent.LATTICE.skills, true);
        assertTrue(stock.prepare(0, 0, 0, 1));
        assertNull(stock.deploy(1, 1, 10, s -> fail()));
        assertNull(stock.equipped());
        stock.prepare(0, 1, 11, 2);
        stock.validateHand(1, 12, true);
        assertNull(stock.equipped());
        stock.prepare(0, 1, 13, 3);
        assertNull(stock.deploy(3, 1, 413, s -> fail()));
        assertTrue(stock.prepare(0, 1, 414, 4));
        stock.beginRound(Agent.LATTICE.skills, false);
        assertNull(stock.deploy(4, 1, 430, s -> fail()));
        assertEquals(1, stock.snapshot()[0]);
    }

    @Test void twoSensorsShareCooldownWithoutBlockingAnotherSlot() {
        var stock = new SkillStock();
        stock.beginRound(Agent.LATTICE.skills, true);
        stock.purchase(1, 800);
        stock.purchase(1, 800);
        assertTrue(stock.prepare(1, 0, 0, 1));
        assertEquals(Skill.SNARE, stock.deploy(1, 0, 5, s -> true));
        assertFalse(stock.available(0, 6));
        assertTrue(stock.available(0, 12));
        assertFalse(stock.prepare(1, 0, 54, 2));
        assertTrue(stock.prepare(1, 0, 55, 3));
        stock.cancel();
        assertNull(stock.equipped());
        assertEquals(1, stock.snapshot()[1]);
    }
}
