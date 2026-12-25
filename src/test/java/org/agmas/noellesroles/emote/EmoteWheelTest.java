package org.agmas.noellesroles.emote;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class EmoteWheelTest {
    @Test void oldSaveHasTwoPagesAndEditsSurviveAStorageRoundTrip() {
        var wheel = EmoteWheel.load("default");
        assertEquals(12, wheel.slots().size());
        assertEquals("salute", wheel.slots().getFirst());
        String sticker = wheel.slots().get(6);
        var edited = wheel.assign(0, sticker, id -> true).assign(11, "", id -> false);
        var loaded = EmoteWheel.load(edited.encode());
        assertEquals(sticker, loaded.slots().get(0));
        assertEquals("salute", loaded.slots().get(6));
        assertEquals("", loaded.slots().getLast());
        assertEquals(edited, loaded);
        assertEquals(wheel, EmoteWheel.load("bad,save"));
    }

    @Test void onlyOwnedEquippedEntriesArePlayableAndRevocationIsImmediate() {
        var wheel = EmoteWheel.load(null);
        var owned = Set.of("salute", "addon");
        assertEquals(wheel, wheel.assign(0, "locked", owned::contains));
        assertEquals(wheel, wheel.assign(12, "addon", owned::contains));
        assertFalse(wheel.allows(-1, "salute", owned::contains));
        assertFalse(wheel.allows(12, "salute", owned::contains));
        assertFalse(wheel.allows(0, "addon", owned::contains));
        var changed = wheel.assign(0, "addon", owned::contains);
        assertTrue(changed.allows(0, "addon", owned::contains));
        assertFalse(changed.allows(0, "addon", id -> false));
        assertFalse(changed.assign(0, "", owned::contains).allows(0, "", id -> true));
    }
}
