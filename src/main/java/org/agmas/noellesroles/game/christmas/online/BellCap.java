package org.agmas.noellesroles.game.christmas.online;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 单局每位参赛者独立累计，离线或死亡不重置额度。 */
public final class BellCap {
    private final Set<UUID> participants;
    private final int limit;
    private final Map<UUID, Integer> totals = new HashMap<>();

    public BellCap(Collection<UUID> participants, int limit) {
        this.participants = Set.copyOf(participants);
        if (limit < 0) throw new IllegalArgumentException("Negative bell cap");
        this.limit = limit;
    }

    public int reward(UUID player, int amount) {
        if (amount <= 0 || !participants.contains(player)) return 0;
        int old = totals.getOrDefault(player, 0);
        int granted = Math.min(amount, limit - old);
        if (granted > 0) totals.put(player, old + granted);
        return granted;
    }

    public Map<UUID, Integer> totals() { return Map.copyOf(totals); }
}
