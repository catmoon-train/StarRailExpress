package org.agmas.noellesroles.game.christmas.online;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class BellCapTest {
    @Test void clipsEachPlayerIndependentlyAndRejectsInvalidAwards() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), outsider = UUID.randomUUID();
        BellCap cap = new BellCap(List.of(a, b), 20);
        assertEquals(18, cap.reward(a, 18));
        assertEquals(2, cap.reward(a, Integer.MAX_VALUE));
        assertEquals(0, cap.reward(a, 1));
        assertEquals(0, cap.reward(b, -1));
        assertEquals(0, cap.reward(b, 0));
        assertEquals(0, cap.reward(outsider, 100));
        assertEquals(20, cap.reward(b, 21));
        assertEquals(Map.of(a, 20, b, 20), cap.totals());
    }

    @Test void snapshotAndParticipantSetAreIndependentOfLaterChanges() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        var participants = new ArrayList<>(List.of(a));
        BellCap cap = new BellCap(participants, 3);
        participants.add(b);
        cap.reward(a, 1);
        var first = cap.totals();
        cap.reward(a, 10);
        assertEquals(0, cap.reward(b, 1));
        assertEquals(Map.of(a, 1), first);
        assertEquals(Map.of(a, 3), cap.totals());
        assertEquals(3, new BellCap(participants, 3).reward(a, 10));
    }

    @Test void zeroAndMaximumCapsDoNotOverflow() {
        UUID a = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> new BellCap(List.of(a), -1));
        assertEquals(0, new BellCap(List.of(a), 0).reward(a, 1));
        BellCap cap = new BellCap(List.of(a), Integer.MAX_VALUE);
        assertEquals(Integer.MAX_VALUE - 1, cap.reward(a, Integer.MAX_VALUE - 1));
        assertEquals(1, cap.reward(a, Integer.MAX_VALUE));
        assertEquals(0, cap.reward(a, 1));
    }
}
