package org.agmas.noellesroles.emote;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.agmas.noellesroles.emote.EmoteCooldowns.Kind.*;
import static org.junit.jupiter.api.Assertions.*;

class EmoteCooldownsTest {
    @Test void changingSlotsCannotRestartOrBypassEitherPlayersTimers() {
        var cooldowns = new EmoteCooldowns();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        assertEquals(60, ACTION.ticks);
        assertEquals(30, STICKER.ticks);
        assertTrue(cooldowns.use(a, ACTION, 0));
        assertTrue(cooldowns.use(b, ACTION, 1));
        assertTrue(cooldowns.use(a, STICKER, 2));
        assertFalse(cooldowns.use(a, STICKER, 31));
        assertTrue(cooldowns.use(a, STICKER, 32));
        cooldowns.expire(59);
        assertFalse(cooldowns.use(a, ACTION, 59));
        assertTrue(cooldowns.use(a, ACTION, 60));
        assertFalse(cooldowns.use(b, ACTION, 60));
        assertTrue(cooldowns.use(b, ACTION, 61));
    }
}
