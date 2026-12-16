package org.agmas.noellesroles.game.modes.breach;

import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;
import org.agmas.noellesroles.game.modes.breach.SkillStock.Skill;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.*;

class SkillStockTest {
    @Test void bothSmokeKitsAllowOneExtraAndRechargeInSequence() {
        for (var agent : new Agent[]{Agent.MIRAGE, Agent.VORTEX}) {
            var stock = new SkillStock();
            stock.beginRound(agent.skills, true);
            assertEquals(1, stock.snapshot()[0]);
            assertEquals(199, stock.purchase(0, 199));
            assertEquals(600, stock.purchase(0, 800));
            assertEquals(600, stock.purchase(0, 600));
            assertEquals(2, stock.snapshot()[0]);
            assertNull(stock.use(0, 1, skill -> false));
            assertEquals(0, stock.refillTicks());
            assertNotNull(stock.use(0, 2, skill -> true));
            for (int i = 0; i < 400; i++) stock.tickSmoke();
            assertNotNull(stock.use(0, 402, skill -> true));
            assertEquals(400, stock.refillTicks());
            for (int i = 0; i < 399; i++) stock.tickSmoke();
            assertEquals(0, stock.snapshot()[0]);
            stock.tickSmoke();
            assertEquals(1, stock.snapshot()[0]);
            for (int i = 0; i < 1600; i++) stock.tickSmoke();
            assertEquals(2, stock.snapshot()[0]);
            assertEquals(0, stock.refillTicks());
            stock.beginRound(agent.skills, false);
            assertEquals(1, stock.snapshot()[0]);
            stock.purchase(0, 200);
            stock.beginRound(agent.skills, false);
            assertEquals(2, stock.snapshot()[0]);
            stock.beginRound(agent.skills, true);
            assertEquals(1, stock.snapshot()[0]);
        }
    }

    @Test void draftColumnsPairEveryRoleAndBothSmokeKitsRefill() {
        var roles = BreachNet.Role.values();
        assertEquals(5, roles.length);
        assertEquals(10, Agent.DRAFT.size());
        assertEquals(EnumSet.allOf(Agent.class), EnumSet.copyOf(Agent.DRAFT));
        for (int i = 0; i < Agent.DRAFT.size(); i++) {
            assertEquals(roles[i % roles.length], Agent.DRAFT.get(i).role);
        }
        assertEquals(Skill.DOME, Agent.MIRAGE.skills.getFirst());
        assertEquals(Skill.CURTAIN, Agent.VORTEX.skills.getFirst());
        assertEquals(BreachNet.Role.SMOKE, Agent.MIRAGE.role);
        assertEquals(BreachNet.Role.SMOKE, Agent.VORTEX.role);
        assertEquals(200, Skill.PULL.cost);
    }

    @Test void eachAgentHasOneSignatureAndTwoPurchases() {
        var seen = EnumSet.noneOf(Skill.class);
        assertEquals(10, Agent.values().length);
        for (Agent agent : Agent.values()) {
            assertEquals(3, agent.skills.size());
            for (int i = 0; i < 3; i++) {
                var skill = agent.skills.get(i);
                assertTrue(seen.add(skill), skill.name());
                assertEquals(i == 0, skill.cost == 0);
                assertTrue(skill.limit > 0);
            }
        }
        assertEquals(EnumSet.allOf(Skill.class), seen);
    }

    @Test void signatureRefillsOnlyAtRoundStartAndNeverStacks() {
        for (Agent agent : Agent.values()) {
            var stock = new SkillStock();
            stock.beginRound(agent.skills, true);
            stock.beginRound(agent.skills, false);
            assertArrayEquals(new int[]{1, 0, 0}, stock.snapshot());
            assertEquals(agent.skills.getFirst(), stock.use(0, 1, s -> true));
            assertEquals(800, stock.purchase(0, 800));
            assertNull(stock.use(0, 2000, s -> fail("主技能不应在回合内恢复")));
            stock.beginRound(agent.skills, false);
            assertArrayEquals(new int[]{1, 0, 0}, stock.snapshot());
        }
    }

    @Test void onlyBoughtChargesCarryAcrossRoundsUntilSideSwap() {
        var stock = new SkillStock();
        var kit = Agent.JETSTREAM.skills;
        stock.beginRound(kit, true);
        assertNull(stock.use(1, 1, s -> fail("未购买不能使用")));
        int cash = stock.purchase(1, 800);
        cash = stock.purchase(1, cash);
        cash = stock.purchase(2, cash);
        assertEquals(250, cash);
        assertEquals(250, stock.purchase(1, cash));
        assertEquals(250, stock.purchase(2, cash));
        assertArrayEquals(new int[]{1, 2, 1}, stock.snapshot());
        assertEquals(Skill.UPDRAFT, stock.use(1, 10, s -> true));
        assertNull(stock.use(1, 10, s -> true));
        stock.beginRound(kit, false);
        assertArrayEquals(new int[]{1, 1, 1}, stock.snapshot());
        stock.beginRound(kit, true);
        assertArrayEquals(new int[]{1, 0, 0}, stock.snapshot());
    }

    @Test void rejectedInputAndFailedCastsNeverConsumeCharges() {
        var stock = new SkillStock();
        stock.beginRound(Agent.BLOOM.skills, true);
        for (int slot : new int[]{-1, 3, Integer.MAX_VALUE}) {
            assertEquals(800, stock.purchase(slot, 800));
            assertNull(stock.use(slot, 1, s -> fail("非法槽位不能施放")));
        }
        assertEquals(199, stock.purchase(1, 199));
        assertEquals(0, stock.purchase(1, 200));
        assertNull(stock.use(1, 20, s -> false));
        assertArrayEquals(new int[]{1, 1, 0}, stock.snapshot());
        assertEquals(Skill.SEED, stock.use(1, 21, s -> true));
        assertArrayEquals(new int[]{1, 0, 0}, stock.snapshot());
    }

    @Test void refundOnlyCurrentPurchasesOneChargeAtATime() {
        for (Agent agent : Agent.values()) {
            var stock = new SkillStock();
            stock.beginRound(agent.skills, true);
            for (int i = 0; i < 3; i++) {
                var skill = agent.skills.get(i);
                int units = skill.limit - stock.snapshot()[i];
                int cash = 800;
                for (int n = 0; n < units; n++) cash = stock.purchase(i, cash);
                for (int n = units; n > 0; n--) {
                    assertEquals(n, stock.refundable()[i]);
                    assertEquals(800 - n * skill.price(), cash);
                    cash = stock.refund(i, cash);
                }
                assertEquals(800, cash);
                assertEquals(cash, stock.refund(i, cash));
                assertArrayEquals(new int[]{1, 0, 0}, stock.snapshot());
                assertArrayEquals(new int[3], stock.refundable());
            }
        }
    }

    @Test void refundsCannotCashOutCarryoversOrRegeneratedSmoke() {
        var stock = new SkillStock();
        stock.beginRound(Agent.JETSTREAM.skills, true);
        stock.purchase(1, 800);
        stock.beginRound(Agent.JETSTREAM.skills, false);
        assertEquals(800, stock.refund(1, stock.purchase(1, 800)));
        assertEquals(800, stock.refund(1, 800));
        assertEquals(1, stock.snapshot()[1]);
        for (var agent : new Agent[]{Agent.MIRAGE, Agent.VORTEX}) {
            stock.beginRound(agent.skills, true);
            assertEquals(800, stock.refund(0, stock.purchase(0, 800)));
            assertEquals(600, stock.purchase(0, 800));
            stock.beginRound(agent.skills, false);
            assertEquals(2, stock.snapshot()[0]);
            assertEquals(600, stock.refund(0, 600));
            assertNotNull(stock.use(0, 1, s -> true));
            for (int i = 0; i < SkillStock.REFILL_TICKS; i++) stock.tickSmoke();
            assertEquals(2, stock.snapshot()[0]);
            assertEquals(600, stock.refund(0, 600));
            assertEquals(600, stock.refund(-1, 600));
            assertEquals(600, stock.refund(3, 600));
        }
    }
}
