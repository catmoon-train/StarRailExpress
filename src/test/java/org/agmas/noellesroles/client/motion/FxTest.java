package org.agmas.noellesroles.client.motion;

import org.agmas.noellesroles.client.motion.fx.FxTimeline;
import org.agmas.noellesroles.client.motion.fx.FxBudget;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FxTest {
    @Test void spendDetailByDistanceAndPreserveFrameBudget() {
        var all = new FxBudget(12);
        assertEquals(0, all.take(10, 110));
        assertEquals(3, all.take(12, 52));
        assertEquals(9, all.take(30, 3));
        assertEquals(0, all.take(1, 1));
    }

    @Test void unimportantBurstsCannotDisplaceWarningsAndOnlyTicksAdvanceAge() {
        var queue = new FxTimeline<String>(2);
        queue.add("warning", 4, 2);
        queue.add("dust", 8, 0);
        queue.add("strike", 2, 1);
        queue.add("noise", 20, 0);
        assertEquals(2, queue.size());
        assertEquals("warning", queue.get(0).value());
        assertEquals("strike", queue.get(1).value());
        queue.tick();
        assertEquals(1.25, queue.get(0).age(.25));
        assertEquals(1.25, queue.get(0).age(.25));
        queue.tick();
        assertEquals(1, queue.size());
        assertEquals("warning", queue.get(0).value());
        queue.clear();
        assertEquals(0, queue.size());
    }
}
