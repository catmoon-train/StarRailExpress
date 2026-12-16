package io.wifi.starrailexpress.unlock;

import java.util.Set;

/** 大厅的只读快照。所有职业均使用完整 ID，池文件的 path 只在编辑边界使用。 */
public record JourneyState(boolean enabled, int games, int interval, int progress,
        boolean forceVote, boolean includeBase, boolean voteEnabled,
        Set<String> locked, Set<String> disabled, Set<String> eligible, Set<String> excludedPools,
        boolean canEdit, String latest) {
    static final JourneyState EMPTY = new JourneyState(false, 0, 1, 0, false, true, true,
            Set.of(), Set.of(), Set.of(), Set.of(), false, "");

    public JourneyState {
        excludedPools = Set.copyOf(excludedPools);
        locked = Set.copyOf(locked);
        disabled = Set.copyOf(disabled);
        eligible = Set.copyOf(eligible);
    }

    public boolean isVotable(String id) {
        return !io.wifi.starrailexpress.roster.pool.RolePoolRegistry.BASE_POOL_ID.equals(id)
                && !excludedPools.contains(id);
    }

    public boolean shouldVote() {
        return forceVote || (voteEnabled && (!enabled || locked.isEmpty()));
    }
}
