package org.agmas.noellesroles.client.motion;

import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PunchyHandsTest {
    public static class Legacy {
        static Predicate<Object> hand;
        public static void leaveItemsToMinecraft(String id, Predicate<Object> filter) { hand = filter; }
    }
    public static class Both extends Legacy {
        static Predicate<Object> pair;
        public static void leaveBothHandsToMinecraft(String id, Predicate<Object> filter) { pair = filter; }
    }

    @Test void onlyDesignatedActionsOwnTheHandsOnNewAndLegacyPunchy() throws Exception {
        var item = new Object();
        PunchyHands.bind(Legacy.class, v -> v == item, v -> false);
        assertTrue(Legacy.hand.test(item));
        assertFalse(Legacy.hand.test(null));
        PunchyHands.bind(Both.class, v -> v == item, v -> v == null);
        assertTrue(Both.pair.test(null));
        assertFalse(Both.pair.test(item));
        assertFalse(Both.hand.test(new Object()));
    }
}
