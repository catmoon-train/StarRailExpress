package org.agmas.noellesroles.vehicle;

import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.function.Predicate;

/** 每辆车按申请顺序处理，重试不延时；回复必须对应屏幕上当时那条申请。 */
final class BoardingRequests {
    record Request(UUID player, int seat, int ticket, long until) {}
    private final LinkedHashMap<UUID, Request> queue = new LinkedHashMap<>();
    private int sequence;

    boolean offer(UUID player, int seat, long now) {
        if (queue.containsKey(player)) return false;
        queue.put(player, new Request(player, seat, ++sequence, now + 300));
        return true;
    }

    void expire(long now, Predicate<UUID> eligible) {
        queue.values().removeIf(q -> now >= q.until || !eligible.test(q.player));
    }

    Request head() { return queue.isEmpty() ? null : queue.firstEntry().getValue(); }
    int size() { return queue.size(); }
    void clear() { queue.clear(); }

    Request answer(int ticket) {
        Request first = head();
        return first != null && first.ticket == ticket ? queue.remove(first.player) : null;
    }
}
