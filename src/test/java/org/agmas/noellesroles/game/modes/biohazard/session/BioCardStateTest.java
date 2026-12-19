package org.agmas.noellesroles.game.modes.biohazard.session;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId.*;
import static org.junit.jupiter.api.Assertions.*;

class BioCardStateTest {
    private final BioCardState state = new BioCardState();
    private final UUID a = new UUID(0, 1), b = new UUID(0, 2);

    @Test
    void focusCountsDistinctTicksAndResetsOnSwitchOrTimeout() {
        assertFalse(state.focused(a, 1));
        assertFalse(state.focused(a, 1));
        assertFalse(state.focused(a, 2));
        assertFalse(state.focused(b, 3));
        assertFalse(state.focused(b, 33));
        assertFalse(state.focused(b, 34));
        assertTrue(state.focused(b, 63));
        assertFalse(state.focused(b, 64));
    }

    @Test
    void retaliationAndCutHaveIndependentSingleUseWindows() {
        state.challenge(a, 10);
        state.markCut(b, 10);
        assertFalse(state.counter(b, 11));
        assertTrue(state.counter(a, 48));
        assertFalse(state.counter(a, 49));
        assertFalse(state.followUp(a, 50));
        assertTrue(state.followUp(b, 68));
        assertFalse(state.followUp(b, 69));
        state.challenge(a, 70);
        state.markCut(b, 70);
        assertFalse(state.counter(a, 110));
        assertFalse(state.followUp(b, 130));
        state.markCut(b, 140);
        state.respawn(141, false);
        assertFalse(state.followUp(b, 142));
    }

    @Test
    void gunCombosRequireTheCorrectTargetAndExpire() {
        var cards = List.of(H_SWITCHBACK, H_LAST_ROUND, H_QUICKDRAW);
        assertEquals(18, state.gunHit(cards, a, 10, true));
        assertEquals(0, state.gunHit(cards, a, 10, true));
        assertEquals(8, state.gunHit(cards, b, 11, false));
        assertFalse(state.consumeQuickdraw(a, 12));
        assertTrue(state.consumeQuickdraw(b, 12));
        assertFalse(state.consumeQuickdraw(b, 13));
        assertEquals(18, state.gunHit(cards, a, 50, true));
        assertFalse(state.consumeQuickdraw(a, 90));
    }

    @Test
    void crossfireAndStaticCannotFarmPellets() {
        for (int i = 0; i < 8; i++) assertEquals(0, state.receiveShot(a, 100, true, true));
        assertEquals(0, state.discharge());
        assertEquals(14, state.receiveShot(b, 101, true, true));
        assertEquals(0, state.receiveShot(a, 102, true, true));
        state.receiveShot(b, 103, true, true);
        assertEquals(0, state.discharge());
        state.receiveShot(a, 104, true, true);
        assertEquals(7, state.discharge());
        assertEquals(0, state.discharge());
        assertEquals(0, state.receiveShot(b, 124, true, true));
    }

    @Test
    void respawnClearsCombatWindowsButDoesNotResetDefiance() {
        assertEquals(8, state.surviveRanged(20, 8, 10));
        assertEquals(11, state.surviveRanged(12, 50, 11));
        state.leap(11);
        assertTrue(state.consumeInk(12));
        assertFalse(state.consumeInk(13));
        state.leap(14);
        state.respawn(15, true);
        assertFalse(state.consumeInk(16));
        assertTrue(state.resistsSlow(94));
        assertFalse(state.resistsSlow(95));
        assertEquals(20, state.surviveRanged(10, 20, 1210));
        assertEquals(9, state.surviveRanged(10, 20, 1211));
    }

    @Test
    void civilianKeepsBaseHealthAfterTemporaryShieldExpires() {
        var shields = new BioTemporaryShields();
        shields.add(100, 1);
        var result = shields.damage(52, 32, 1, 14);
        assertEquals(32, result.newHp() - shields.reconcile(Map.of(), result.newHp(), 32));
        assertTrue(shields.isEmpty());
    }
}
