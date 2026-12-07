package org.agmas.noellesroles.game.christmas.role;

import java.util.*;

/** 愿望按 UUID 计数，避免重复交付。 */
final class SantaProgress {
    private final Set<UUID> delivered = new HashSet<>();
    private final LinkedHashSet<UUID> wishes = new LinkedHashSet<>();
    private int target;

    void initialize(Collection<UUID> candidates, int required) {
        wishes.clear(); delivered.clear();
        for (UUID candidate : candidates) {
            if (wishes.size() >= Math.max(1, required)) break;
            wishes.add(candidate);
        }
        target = wishes.size();
    }
    boolean wants(UUID id) { return wishes.contains(id) && !delivered.contains(id); }
    boolean deliver(UUID id) { return wants(id) && delivered.add(id); }
    void replaceUnavailable(Collection<UUID> available) {
        if (won()) return;
        wishes.removeIf(id -> !delivered.contains(id) && !available.contains(id));
        for (UUID id : available) {
            if (wishes.size() >= target) break;
            wishes.add(id);
        }
        target = wishes.size();
    }
    List<UUID> pending() { return wishes.stream().filter(this::wants).toList(); }
    int delivered() { return delivered.size(); }
    int target() { return target; }
    boolean won() { return target > 0 && delivered.size() >= target; }
}
