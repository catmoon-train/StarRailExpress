package io.wifi.starrailexpress.game.modes.funny.draft;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.utils.RoleInstance;

import java.util.*;

public class WhiteElephantState {
    public static final int TURN_TIME_TICKS = 10 * 20;
    public static final int DEFAULT_MAX_STEALS = 2;

    public static final class Slot {
        public final int index;
        public final RoleInstance roleInstance;
        public boolean revealed;
        public UUID ownerUuid;
        public int stealCount;

        public Slot(int index, RoleInstance roleInstance) {
            this.index = index;
            this.roleInstance = roleInstance;
        }
    }

    private final List<Slot> slots = new ArrayList<>();
    private final ArrayDeque<UUID> turnQueue = new ArrayDeque<>();
    private final List<UUID> participants;
    private final int maxSteals;
    private final Random random;

    private UUID activePlayer;
    private int forbiddenSlot = -1;
    private int remainingTicks = TURN_TIME_TICKS;

    public WhiteElephantState(List<UUID> players, List<RoleInstance> pool,
            Map<UUID, RoleInstance> reservedInstances, int maxSteals, long seed) {
        this.participants = new ArrayList<>(players);
        this.maxSteals = Math.max(1, maxSteals);
        this.random = new Random(seed);
        initialize(players, pool, reservedInstances);
    }

    private void initialize(List<UUID> players, List<RoleInstance> rawPool,
            Map<UUID, RoleInstance> reservedInstances) {
        List<RoleInstance> openPool = new ArrayList<>(rawPool);
        int idx = 0;
        if (reservedInstances != null) {
            for (Map.Entry<UUID, RoleInstance> entry : reservedInstances.entrySet()) {
                openPool.remove(entry.getValue());
                Slot lockedSlot = new Slot(idx++, entry.getValue());
                lockedSlot.revealed = true;
                lockedSlot.ownerUuid = entry.getKey();
                lockedSlot.stealCount = maxSteals;
                slots.add(lockedSlot);
            }
        }
        Collections.shuffle(openPool, random);
        List<UUID> queueOrder = new ArrayList<>();
        for (UUID p : players) {
            if (reservedInstances == null || !reservedInstances.containsKey(p)) {
                queueOrder.add(p);
            }
        }
        Collections.shuffle(queueOrder, random);

        int neededOpen = queueOrder.size();
        for (int i = 0; i < neededOpen && i < openPool.size(); i++) {
            slots.add(new Slot(idx++, openPool.get(i)));
        }
        Collections.shuffle(slots, random);
        for (int i = 0; i < slots.size(); i++) {
            Slot s = slots.get(i);
            slots.set(i, reindexSlot(s, i));
        }

        turnQueue.addAll(queueOrder);
        advanceTurn(-1);
    }

    private Slot reindexSlot(Slot old, int newIndex) {
        Slot copy = new Slot(newIndex, old.roleInstance);
        copy.revealed = old.revealed;
        copy.ownerUuid = old.ownerUuid;
        copy.stealCount = old.stealCount;
        return copy;
    }

    private void advanceTurn(int newForbiddenSlot) {
        this.activePlayer = turnQueue.pollFirst();
        this.forbiddenSlot = newForbiddenSlot;
        this.remainingTicks = TURN_TIME_TICKS;
    }

    public boolean flipSlot(UUID playerId, int slotIndex) {
        if (activePlayer == null || !activePlayer.equals(playerId))
            return false;
        if (slotIndex < 0 || slotIndex >= slots.size())
            return false;
        Slot slot = slots.get(slotIndex);
        if (slot.revealed || slot.ownerUuid != null)
            return false;
        slot.revealed = true;
        slot.ownerUuid = playerId;
        advanceTurn(-1);
        return true;
    }

    public boolean stealSlot(UUID playerId, int slotIndex) {
        if (activePlayer == null || !activePlayer.equals(playerId))
            return false;
        if (slotIndex < 0 || slotIndex >= slots.size() || slotIndex == forbiddenSlot)
            return false;
        Slot slot = slots.get(slotIndex);
        if (!slot.revealed || slot.ownerUuid == null || playerId.equals(slot.ownerUuid))
            return false;
        if (slot.stealCount >= maxSteals)
            return false;

        UUID victim = slot.ownerUuid;
        slot.ownerUuid = playerId;
        slot.stealCount++;
        // 被抢的玩家立刻在下一手行动，且本手不得立刻反抢刚被抢走的槽位
        turnQueue.addFirst(victim);
        advanceTurn(slotIndex);
        return true;
    }

    public boolean tick() {
        if (activePlayer == null)
            return false;
        remainingTicks--;
        if (remainingTicks <= 0) {
            return autoActForActive();
        }
        return false;
    }

    public void forceFinish() {
        while (activePlayer != null) {
            if (!autoActForActive()) {
                break;
            }
        }
    }

    private boolean autoActForActive() {
        if (activePlayer == null)
            return false;
        List<Integer> unrevealed = new ArrayList<>();
        for (Slot s : slots) {
            if (!s.revealed && s.ownerUuid == null) {
                unrevealed.add(s.index);
            }
        }
        if (!unrevealed.isEmpty()) {
            int pick = unrevealed.get(random.nextInt(unrevealed.size()));
            return flipSlot(activePlayer, pick);
        }
        List<Integer> stealable = new ArrayList<>();
        for (Slot s : slots) {
            if (s.revealed && s.ownerUuid != null && !activePlayer.equals(s.ownerUuid)
                    && s.index != forbiddenSlot && s.stealCount < maxSteals) {
                stealable.add(s.index);
            }
        }
        if (!stealable.isEmpty()) {
            int pick = stealable.get(random.nextInt(stealable.size()));
            return stealSlot(activePlayer, pick);
        }
        advanceTurn(-1);
        return true;
    }

    public boolean isCompleted() {
        return activePlayer == null && turnQueue.isEmpty();
    }

    public UUID getActivePlayer() {
        return activePlayer;
    }

    public int getForbiddenSlot() {
        return forbiddenSlot;
    }

    public int getRemainingTicks() {
        return remainingTicks;
    }

    public int getMaxSteals() {
        return maxSteals;
    }

    public List<Slot> getSlots() {
        return Collections.unmodifiableList(slots);
    }

    public List<UUID> getUpcomingTurnQueue() {
        List<UUID> result = new ArrayList<>();
        if (activePlayer != null)
            result.add(activePlayer);
        result.addAll(turnQueue);
        return result;
    }

    public Map<UUID, SRERole> getFinalRoles() {
        Map<UUID, SRERole> map = new LinkedHashMap<>();
        for (Slot s : slots) {
            if (s.ownerUuid != null) {
                map.put(s.ownerUuid, s.roleInstance.role());
            }
        }
        return map;
    }

    public List<UUID> getParticipants() {
        return Collections.unmodifiableList(participants);
    }
}
