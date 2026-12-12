package io.wifi.starrailexpress.game.modes.funny.draft;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.utils.RoleInstance;

import java.util.*;

public class PassThePackState {
    public static final int STEP_TIME_TICKS = 9 * 20;

    public static final class PackGroup {
        public final List<UUID> seats;
        public final List<RoleInstance> remainingPack;
        public int currentSeatIndex = 0;
        public int remainingTicks = STEP_TIME_TICKS;

        public PackGroup(List<UUID> seats, List<RoleInstance> initialPack) {
            this.seats = new ArrayList<>(seats);
            this.remainingPack = new ArrayList<>(initialPack);
        }

        public boolean isCompleted() {
            return currentSeatIndex >= seats.size();
        }

        public UUID activePlayer() {
            return isCompleted() ? null : seats.get(currentSeatIndex);
        }
    }

    private final List<PackGroup> groups = new ArrayList<>();
    private final Map<UUID, PackGroup> groupByPlayer = new HashMap<>();
    private final Map<UUID, SRERole> pickedRoles = new LinkedHashMap<>();
    private final Map<UUID, SRERole> cardTargets = new HashMap<>();
    private final Random random;
    private final int totalPlayers;

    public PassThePackState(List<UUID> players, List<RoleInstance> pool,
            Map<UUID, RoleInstance> reservedInstances, long seed) {
        this.random = new Random(seed);
        this.totalPlayers = players.size();
        buildGroups(players, pool, reservedInstances);
    }

    private void buildGroups(List<UUID> players, List<RoleInstance> rawPool,
            Map<UUID, RoleInstance> reservedInstances) {
        if (players.isEmpty())
            return;
        List<RoleInstance> availablePool = new ArrayList<>(rawPool);
        if (reservedInstances != null) {
            for (Map.Entry<UUID, RoleInstance> entry : reservedInstances.entrySet()) {
                availablePool.remove(entry.getValue());
                cardTargets.put(entry.getKey(), entry.getValue().role());
            }
        }
        Collections.shuffle(availablePool, random);

        int n = players.size();
        int groupCount = Math.max(1, (n + 3) / 4);
        int baseSize = n / groupCount;
        int extra = n % groupCount;

        // 自定义阵营卡玩家优先放到各组首座，保证拿到保底目标牌
        List<UUID> reservedPlayers = new ArrayList<>();
        List<UUID> normalPlayers = new ArrayList<>();
        for (UUID p : players) {
            if (reservedInstances != null && reservedInstances.containsKey(p)) {
                reservedPlayers.add(p);
            } else {
                normalPlayers.add(p);
            }
        }
        Collections.shuffle(reservedPlayers, random);
        Collections.shuffle(normalPlayers, random);

        List<List<UUID>> seatLists = new ArrayList<>(groupCount);
        int[] targetSizes = new int[groupCount];
        for (int g = 0; g < groupCount; g++) {
            targetSizes[g] = baseSize + (g < extra ? 1 : 0);
            seatLists.add(new ArrayList<>(targetSizes[g]));
        }

        int rpIdx = 0;
        // 先均匀填入各组首座，再填其余座位
        for (int slot = 0; slot < 4 && rpIdx < reservedPlayers.size(); slot++) {
            for (int g = 0; g < groupCount && rpIdx < reservedPlayers.size(); g++) {
                if (seatLists.get(g).size() < targetSizes[g]) {
                    seatLists.get(g).add(reservedPlayers.get(rpIdx++));
                }
            }
        }
        int npIdx = 0;
        for (int g = 0; g < groupCount; g++) {
            while (seatLists.get(g).size() < targetSizes[g] && npIdx < normalPlayers.size()) {
                seatLists.get(g).add(normalPlayers.get(npIdx++));
            }
        }

        int poolCursor = 0;
        for (List<UUID> seats : seatLists) {
            List<RoleInstance> pack = new ArrayList<>(seats.size());
            for (UUID seat : seats) {
                RoleInstance reserved = reservedInstances != null ? reservedInstances.get(seat) : null;
                if (reserved != null) {
                    pack.add(reserved);
                }
            }
            while (pack.size() < seats.size() && poolCursor < availablePool.size()) {
                pack.add(availablePool.get(poolCursor++));
            }
            Collections.shuffle(pack, random);
            PackGroup group = new PackGroup(seats, pack);
            groups.add(group);
            for (UUID seat : seats) {
                groupByPlayer.put(seat, group);
            }
            // 若该组仅 1 人，直接收下底牌
            if (seats.size() == 1 && !pack.isEmpty()) {
                RoleInstance only = pack.remove(0);
                pickedRoles.put(seats.get(0), only.role());
                group.currentSeatIndex = 1;
            }
        }
    }

    public boolean processPick(UUID playerId, int candidateIndex) {
        PackGroup group = groupByPlayer.get(playerId);
        if (group == null || group.isCompleted() || !playerId.equals(group.activePlayer()))
            return false;
        if (candidateIndex < 0 || candidateIndex >= group.remainingPack.size())
            return false;
        RoleInstance chosen = group.remainingPack.remove(candidateIndex);
        pickedRoles.put(playerId, chosen.role());
        advanceGroup(group);
        return true;
    }

    private void advanceGroup(PackGroup group) {
        group.currentSeatIndex++;
        if (group.currentSeatIndex < group.seats.size()) {
            if (group.remainingPack.size() == 1 && group.currentSeatIndex == group.seats.size() - 1) {
                UUID lastSeat = group.seats.get(group.currentSeatIndex);
                RoleInstance lastCard = group.remainingPack.remove(0);
                pickedRoles.put(lastSeat, lastCard.role());
                group.currentSeatIndex++;
            } else {
                group.remainingTicks = STEP_TIME_TICKS;
            }
        }
    }

    public boolean tick() {
        boolean changed = false;
        for (PackGroup group : groups) {
            if (group.isCompleted())
                continue;
            group.remainingTicks--;
            if (group.remainingTicks <= 0) {
                UUID active = group.activePlayer();
                if (active != null && !group.remainingPack.isEmpty()) {
                    int idx = pickAutoIndex(active, group.remainingPack);
                    RoleInstance chosen = group.remainingPack.remove(idx);
                    pickedRoles.put(active, chosen.role());
                    advanceGroup(group);
                    changed = true;
                }
            }
        }
        return changed;
    }

    public void forceFinish() {
        for (PackGroup group : groups) {
            while (!group.isCompleted() && !group.remainingPack.isEmpty()) {
                UUID active = group.activePlayer();
                int idx = pickAutoIndex(active, group.remainingPack);
                RoleInstance chosen = group.remainingPack.remove(idx);
                pickedRoles.put(active, chosen.role());
                group.currentSeatIndex++;
            }
        }
    }

    private int pickAutoIndex(UUID playerId, List<RoleInstance> pack) {
        SRERole target = cardTargets.get(playerId);
        if (target != null) {
            for (int i = 0; i < pack.size(); i++) {
                if (pack.get(i).role().equals(target)) {
                    return i;
                }
            }
        }
        return random.nextInt(pack.size());
    }

    public PackGroup getGroupOf(UUID playerId) {
        return groupByPlayer.get(playerId);
    }

    public List<PackGroup> getGroups() {
        return Collections.unmodifiableList(groups);
    }

    public boolean allCompleted() {
        return pickedRoles.size() >= totalPlayers;
    }

    public int getCompletedCount() {
        return pickedRoles.size();
    }

    public int getTotalPlayers() {
        return totalPlayers;
    }

    public Map<UUID, SRERole> getPickedRoles() {
        return Collections.unmodifiableMap(pickedRoles);
    }
}
