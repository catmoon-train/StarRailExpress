package org.agmas.noellesroles.game.christmas.role;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class SantaProgressTest {
    private final UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();

    @Test void distinctWishesAndDeliveries() {
        var progress = new SantaProgress();
        progress.initialize(List.of(a, a, b, c), 2);
        assertEquals(List.of(a, b), progress.pending());
        assertFalse(progress.deliver(c));
        assertTrue(progress.deliver(a));
        assertFalse(progress.deliver(a));
        assertFalse(progress.won());
        assertTrue(progress.deliver(b));
        assertTrue(progress.won());
        assertEquals(2, progress.delivered());
    }

    @Test void unavailableTargetCanBeReplacedWithoutReducingGoal() {
        var progress = new SantaProgress();
        progress.initialize(List.of(a, b, c), 2);
        assertTrue(progress.deliver(a));
        progress.replaceUnavailable(List.of(c));
        assertEquals(List.of(c), progress.pending());
        assertEquals(2, progress.target());
        assertFalse(progress.won());
        assertTrue(progress.deliver(c));
        assertTrue(progress.won());
    }

    @Test void unavailableTargetsReduceGoalIfNoReplacementExists() {
        var progress = new SantaProgress();
        progress.initialize(List.of(a, b, c), 3);
        assertTrue(progress.deliver(a));
        progress.replaceUnavailable(List.of());
        assertEquals(1, progress.target());
        assertTrue(progress.won());
        progress.replaceUnavailable(List.of(b, c));
        assertTrue(progress.won());
    }

    @Test void emptyRoundDoesNotWinAndNewRoundResetsProgress() {
        var progress = new SantaProgress();
        progress.initialize(List.of(a), 3);
        assertEquals(1, progress.target());
        assertTrue(progress.deliver(a));
        progress.initialize(List.of(), 3);
        assertEquals(0, progress.delivered());
        assertFalse(progress.won());
    }
}
