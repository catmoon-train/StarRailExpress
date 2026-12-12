package org.agmas.noellesroles.game.christmas.role;

import java.util.*;

/** 愿望按 UUID 计数，并追踪节日欢愉值与圣诞主星奇迹状态。 */
public final class SantaProgress {
    private final Set<UUID> delivered = new HashSet<>();
    private final Set<UUID> giftedRecipients = new HashSet<>();
    private final LinkedHashSet<UUID> wishes = new LinkedHashSet<>();
    private int target;
    private int cheer;
    private int cheerTarget = 100;
    private boolean miracleLit;

    public void initialize(Collection<UUID> candidates, int required) {
        initialize(candidates, required, 100);
    }

    public void initialize(Collection<UUID> candidates, int required, int cheerTarget) {
        wishes.clear();
        delivered.clear();
        giftedRecipients.clear();
        cheer = 0;
        this.cheerTarget = Math.max(1, cheerTarget);
        miracleLit = false;
        for (UUID candidate : candidates) {
            if (wishes.size() >= Math.max(1, required)) break;
            wishes.add(candidate);
        }
        target = wishes.size();
    }

    public boolean wants(UUID id) { return wishes.contains(id) && !delivered.contains(id); }

    public boolean hasGifted(UUID id) { return giftedRecipients.contains(id); }

    public boolean deliver(UUID id) {
        if (!wants(id)) return false;
        delivered.add(id);
        giftedRecipients.add(id);
        return true;
    }

    public boolean deliverSurprise(UUID id) {
        if (id == null || giftedRecipients.contains(id)) return false;
        giftedRecipients.add(id);
        return true;
    }

    public void addCheer(int amount) {
        if (amount <= 0) return;
        cheer = Math.min(cheerTarget, cheer + amount);
    }

    public boolean canLightMiracle() {
        return !miracleLit && (cheer >= cheerTarget || (target > 0 && delivered.size() >= target));
    }

    public boolean lightMiracle() {
        if (!canLightMiracle()) return false;
        miracleLit = true;
        return true;
    }

    public void replaceUnavailable(Collection<UUID> available) {
        if (won()) return;
        wishes.removeIf(id -> !delivered.contains(id) && !available.contains(id));
        for (UUID id : available) {
            if (wishes.size() >= target) break;
            wishes.add(id);
        }
        target = wishes.size();
    }

    public List<UUID> pending() { return wishes.stream().filter(this::wants).toList(); }
    public int delivered() { return delivered.size(); }
    public int target() { return target; }
    public int cheer() { return cheer; }
    public int cheerTarget() { return cheerTarget; }
    public boolean miracleLit() { return miracleLit; }
    public boolean won() { return miracleLit || cheer >= cheerTarget || (target > 0 && delivered.size() >= target); }
}
