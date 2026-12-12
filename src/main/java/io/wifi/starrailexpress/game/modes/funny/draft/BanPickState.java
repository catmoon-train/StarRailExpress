package io.wifi.starrailexpress.game.modes.funny.draft;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

public class BanPickState {
    public static final int BAN_TIME_TICKS = 9 * 20;
    public static final int RESULT_SHOW_TICKS = 2 * 20;

    private final List<UUID> participants;
    private final List<ResourceLocation> candidateRoles;
    private final int maxBans;
    private final Random random;
    private final Map<UUID, ResourceLocation> votes = new LinkedHashMap<>();
    private final Map<ResourceLocation, Integer> voteCounts = new LinkedHashMap<>();
    private final List<ResourceLocation> bannedRoles = new ArrayList<>();

    public boolean resultPhase = false;
    public int remainingTicks = BAN_TIME_TICKS;

    public BanPickState(Collection<UUID> participants, List<ResourceLocation> candidateRoles, int maxBans, long seed) {
        this.participants = new ArrayList<>(participants);
        this.candidateRoles = new ArrayList<>(candidateRoles);
        this.maxBans = Math.max(1, maxBans);
        this.random = new Random(seed);
    }

    public boolean submitBan(UUID playerId, ResourceLocation roleId) {
        if (resultPhase || playerId == null || roleId == null)
            return false;
        if (!participants.contains(playerId) || !candidateRoles.contains(roleId))
            return false;
        votes.put(playerId, roleId);
        return true;
    }

    public boolean allVoted() {
        return votes.size() >= participants.size() && !participants.isEmpty();
    }

    public void settleBans() {
        if (resultPhase)
            return;
        voteCounts.clear();
        for (ResourceLocation roleId : votes.values()) {
            voteCounts.merge(roleId, 1, Integer::sum);
        }
        List<Map.Entry<ResourceLocation, Integer>> entries = new ArrayList<>(voteCounts.entrySet());
        Collections.shuffle(entries, random);
        entries.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));

        bannedRoles.clear();
        for (Map.Entry<ResourceLocation, Integer> entry : entries) {
            if (bannedRoles.size() >= maxBans)
                break;
            if (entry.getValue() > 0) {
                bannedRoles.add(entry.getKey());
            }
        }
        resultPhase = true;
        remainingTicks = RESULT_SHOW_TICKS;
    }

    public Set<ResourceLocation> getBannedRoleSet() {
        return new LinkedHashSet<>(bannedRoles);
    }

    public List<ResourceLocation> getBannedRoles() {
        return Collections.unmodifiableList(bannedRoles);
    }

    public List<ResourceLocation> getCandidateRoles() {
        return Collections.unmodifiableList(candidateRoles);
    }

    public Map<ResourceLocation, Integer> getVoteCounts() {
        return Collections.unmodifiableMap(voteCounts);
    }

    public ResourceLocation getVoteOf(UUID playerId) {
        return votes.get(playerId);
    }

    public int getVotedCount() {
        return votes.size();
    }

    public int getParticipantCount() {
        return participants.size();
    }
}
