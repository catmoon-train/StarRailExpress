package org.agmas.noellesroles.emote;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.agmas.noellesroles.emote.EmoteCooldowns.Kind.*;
import static org.junit.jupiter.api.Assertions.*;

class EmoteCooldownsTest {
    @Test void changingSlotsCannotRestartOrBypassEitherPlayersTimers() {
        var cooldowns = new EmoteCooldowns();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        assertTrue(cooldowns.use(a, ACTION, 0));
        assertTrue(cooldowns.use(b, ACTION, 1));
        assertTrue(cooldowns.use(a, STICKER, 2));
        assertFalse(cooldowns.use(a, STICKER, 31));
        assertTrue(cooldowns.use(a, STICKER, 32));
        cooldowns.expire(149);
        assertFalse(cooldowns.use(a, ACTION, 149));
        assertTrue(cooldowns.use(a, ACTION, 150));
        assertFalse(cooldowns.use(b, ACTION, 150));
        assertTrue(cooldowns.use(b, ACTION, 151));
    }
}
