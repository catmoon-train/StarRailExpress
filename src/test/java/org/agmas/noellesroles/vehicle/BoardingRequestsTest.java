package org.agmas.noellesroles.vehicle;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BoardingRequestsTest {
    @Test void noExtensionNoDoubleAcceptAndNoRemoteBoarding() {
        var queue = new BoardingRequests();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        assertTrue(queue.offer(a, 2, 0));
        var first = queue.head();
        assertTrue(queue.offer(b, 5, 5));
        assertFalse(queue.offer(a, 1, 200));
        queue.expire(299, id -> true);
        assertEquals(first, queue.head());
        queue.expire(300, id -> true);
        assertEquals(b, queue.head().player());
        assertNull(queue.answer(first.ticket()));
        assertEquals(5, queue.answer(queue.head().ticket()).seat());
        assertEquals(0, queue.size());
        assertTrue(queue.offer(a, 0, 301));
        queue.expire(302, id -> false);
        assertNull(queue.head());
    }
}
