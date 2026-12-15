package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BreachRulesTest {
    private final BreachRules rules = BreachRules.DEFAULT;

    @Test void victoryRequiresBothTargetAndTwoPointLead() {
        assertFalse(rules.won(6, 0));
        assertTrue(rules.won(7, 5));
        assertFalse(rules.won(7, 6));
        assertFalse(rules.won(8, 8));
        assertFalse(rules.won(8, 10));
        assertTrue(rules.won(10, 8));
    }

    @Test void overtimeStartsAtSevenSixInEitherOrder() {
        assertFalse(rules.overtime(6, 6));
        assertFalse(rules.overtime(7, 5));
        assertTrue(rules.overtime(7, 6));
        assertTrue(rules.overtime(6, 7));
        assertTrue(rules.overtime(7, 7));
        assertTrue(rules.overtime(8, 6));
    }

    @Test void alternatingAttackDoesNotResetEconomyInOvertime() {
        int[] attackers = {0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0, 1, 0, 1};
        for (int round = 1; round <= attackers.length; round++) {
            assertEquals(attackers[round - 1], rules.attack(round), "round " + round);
            assertEquals(round == 1 || round == 7, rules.reset(round), "round " + round);
        }
    }

    @Test void customTargetMovesAllBoundaries() {
        var custom = new BreachRules(4, 10, 60, 30, 0);
        assertTrue(custom.won(4, 2));
        assertFalse(custom.won(4, 3));
        assertTrue(custom.overtime(3, 4));
        assertEquals(0, custom.attack(3));
        assertEquals(1, custom.attack(4));
        assertTrue(custom.reset(4));
        assertFalse(custom.reset(7));
        assertEquals(1, custom.attack(7));
        assertEquals(0, custom.attack(8));
        assertEquals(1, custom.attack(9));
    }

    @Test void settingsRoundTripAndInvalidFieldsFallBackIndividually() {
        assertEquals(new BreachRules(7, 25, 100, 45, 500), BreachRules.read(new CompoundTag()));
        var custom = new BreachRules(5, 15, 90, 30, 0);
        var tag = custom.write(new CompoundTag());
        assertEquals(custom, BreachRules.read(tag));
        tag.putInt("target", 1);
        tag.remove("buy");
        tag.putInt("live", Integer.MAX_VALUE);
        tag.putString("bonus", "invalid");
        assertEquals(new BreachRules(7, 25, 100, 30, 500), BreachRules.read(tag));
    }
}
