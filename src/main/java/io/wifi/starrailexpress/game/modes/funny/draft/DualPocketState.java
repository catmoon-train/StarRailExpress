package io.wifi.starrailexpress.game.modes.funny.draft;

import io.wifi.starrailexpress.api.SRERole;

import java.util.*;

public class DualPocketState {
    public static final int WINDOW_TICKS = 60 * 20;

    public static final class Entry {
        public final SRERole primary;
        public final SRERole secondary;
        public boolean locked;
        public SRERole lockedRole;

        public Entry(SRERole primary, SRERole secondary) {
            this.primary = primary;
            this.secondary = secondary;
            this.lockedRole = primary;
        }
    }

    private final Map<UUID, Entry> entries = new LinkedHashMap<>();
    private int remainingTicks = WINDOW_TICKS;
    private boolean expired = false;

    public void put(UUID playerId, SRERole primary, SRERole secondary) {
        if (playerId == null || primary == null)
            return;
        SRERole backup = secondary != null ? secondary : primary;
        entries.put(playerId, new Entry(primary, backup));
    }

    public SRERole lockChoice(UUID playerId, int choice) {
        if (expired || playerId == null)
            return null;
        Entry entry = entries.get(playerId);
        if (entry == null || entry.locked)
            return null;
        SRERole chosen = choice == 1 ? entry.secondary : entry.primary;
        entry.locked = true;
        entry.lockedRole = chosen;
        return chosen;
    }

    public boolean tick() {
        if (expired || entries.isEmpty())
            return false;
        remainingTicks--;
        if (remainingTicks <= 0) {
            remainingTicks = 0;
            expired = true;
            for (Entry entry : entries.values()) {
                if (!entry.locked) {
                    entry.locked = true;
                    entry.lockedRole = entry.primary;
                }
            }
            return true;
        }
        return false;
    }

    public boolean isActive() {
        return !expired && remainingTicks > 0 && !entries.isEmpty();
    }

    public boolean allLocked() {
        if (entries.isEmpty())
            return true;
        for (Entry entry : entries.values()) {
            if (!entry.locked)
                return false;
        }
        return true;
    }

    public Entry getEntry(UUID playerId) {
        return entries.get(playerId);
    }

    public Map<UUID, Entry> getEntries() {
        return Collections.unmodifiableMap(entries);
    }

    public int getRemainingTicks() {
        return remainingTicks;
    }
}
