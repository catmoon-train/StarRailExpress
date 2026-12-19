package io.wifi.starrailexpress.game.modes.funny.draft;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.utils.RoleInstance;

import java.util.*;

public class BlindAuctionState {
    public static final int STARTING_CHIPS = 150;
    public static final int BATCH_SIZE = 3;
    public static final int MAX_HIGHLIGHT_LOTS = 9;
    public static final int BID_TIME_TICKS = 10 * 20;
    public static final int RESULT_TIME_TICKS = 3 * 20;

    public static final class Lot {
        public final int lotIndex;
        public final RoleInstance roleInstance;
        public UUID winner;
        public int winningBid;

        public Lot(int lotIndex, RoleInstance roleInstance) {
            this.lotIndex = lotIndex;
            this.roleInstance = roleInstance;
        }
    }

    public record BidEntry(int lotIndex, int amount) {
    }

    private final List<UUID> auctionPlayers = new ArrayList<>();
    private final Map<UUID, Integer> chips = new LinkedHashMap<>();
    private final Map<UUID, SRERole> wonRoles = new LinkedHashMap<>();
    private final List<RoleInstance> leftoverPool = new ArrayList<>();
    private final List<List<Lot>> batches = new ArrayList<>();
    private final Map<UUID, BidEntry> currentBids = new LinkedHashMap<>();
    private final Random random;

    public int batchIndex = 0;
    public boolean resultPhase = false;
    public boolean finished = false;
    public int remainingTicks = BID_TIME_TICKS;

    public BlindAuctionState(List<UUID> allPlayers, List<RoleInstance> pool,
            Map<UUID, RoleInstance> reservedInstances, long seed) {
        this.random = new Random(seed);
        initialize(allPlayers, pool, reservedInstances);
    }

    private void initialize(List<UUID> allPlayers, List<RoleInstance> rawPool,
            Map<UUID, RoleInstance> reservedInstances) {
        List<RoleInstance> openPool = new ArrayList<>(rawPool);
        if (reservedInstances != null) {
            for (Map.Entry<UUID, RoleInstance> entry : reservedInstances.entrySet()) {
                openPool.remove(entry.getValue());
                wonRoles.put(entry.getKey(), entry.getValue().role());
                chips.put(entry.getKey(), STARTING_CHIPS);
            }
        }
        for (UUID id : allPlayers) {
            chips.putIfAbsent(id, STARTING_CHIPS);
            if (!wonRoles.containsKey(id)) {
                auctionPlayers.add(id);
            }
        }

        // 优先拍卖杀手、警长、中立及特殊职业，剩余普通平民进入未竞拍兜底池
        List<RoleInstance> priority = new ArrayList<>();
        List<RoleInstance> secondary = new ArrayList<>();
        for (RoleInstance ri : openPool) {
            SRERole r = ri.role();
            if (r.canUseKiller() || r.isVigilanteTeam() || r.isNeutrals() || !r.isInnocent()) {
                priority.add(ri);
            } else {
                secondary.add(ri);
            }
        }
        Collections.shuffle(priority, random);
        Collections.shuffle(secondary, random);

        List<RoleInstance> orderedLots = new ArrayList<>(priority);
        orderedLots.addAll(secondary);

        int lotCap = Math.min(auctionPlayers.size(), Math.min(MAX_HIGHLIGHT_LOTS, orderedLots.size()));
        List<Lot> current = new ArrayList<>(BATCH_SIZE);
        for (int i = 0; i < lotCap; i++) {
            current.add(new Lot(i % BATCH_SIZE, orderedLots.get(i)));
            if (current.size() == BATCH_SIZE) {
                batches.add(current);
                current = new ArrayList<>(BATCH_SIZE);
            }
        }
        if (!current.isEmpty()) {
            batches.add(current);
        }
        for (int i = lotCap; i < orderedLots.size(); i++) {
            leftoverPool.add(orderedLots.get(i));
        }

        if (batches.isEmpty() || auctionPlayers.isEmpty()) {
            assignRemainingRoles();
            finished = true;
        }
    }

    public boolean submitBid(UUID playerId, int lotIndex, int amount) {
        if (finished || resultPhase || !chips.containsKey(playerId) || wonRoles.containsKey(playerId))
            return false;
        int myChips = chips.getOrDefault(playerId, 0);
        if (lotIndex < 0 || amount <= 0) {
            currentBids.put(playerId, new BidEntry(-1, 0));
            return true;
        }
        List<Lot> current = getCurrentBatch();
        if (lotIndex >= current.size() || amount > myChips)
            return false;
        currentBids.put(playerId, new BidEntry(lotIndex, amount));
        return true;
    }

    public boolean allEligibleResponded() {
        int eligible = 0;
        for (UUID id : auctionPlayers) {
            if (!wonRoles.containsKey(id)) {
                eligible++;
            }
        }
        return eligible == 0 || currentBids.size() >= eligible;
    }

    public void settleCurrentBatch() {
        if (resultPhase || finished)
            return;
        List<Lot> current = getCurrentBatch();
        Map<Integer, List<Map.Entry<UUID, Integer>>> bidsByLot = new HashMap<>();
        for (Map.Entry<UUID, BidEntry> entry : currentBids.entrySet()) {
            UUID playerId = entry.getKey();
            BidEntry bid = entry.getValue();
            if (wonRoles.containsKey(playerId) || bid.lotIndex() < 0 || bid.amount() <= 0)
                continue;
            if (bid.amount() > chips.getOrDefault(playerId, 0))
                continue;
            bidsByLot.computeIfAbsent(bid.lotIndex(), k -> new ArrayList<>())
                    .add(Map.entry(playerId, bid.amount()));
        }

        for (Lot lot : current) {
            List<Map.Entry<UUID, Integer>> contenders = bidsByLot.get(lot.lotIndex);
            if (contenders != null && !contenders.isEmpty()) {
                Collections.shuffle(contenders, random);
                contenders.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
                Map.Entry<UUID, Integer> win = contenders.get(0);
                UUID winnerId = win.getKey();
                int price = win.getValue();
                chips.put(winnerId, Math.max(0, chips.getOrDefault(winnerId, 0) - price));
                wonRoles.put(winnerId, lot.roleInstance.role());
                lot.winner = winnerId;
                lot.winningBid = price;
            } else {
                leftoverPool.add(lot.roleInstance);
            }
        }
        currentBids.clear();
        resultPhase = true;
        remainingTicks = RESULT_TIME_TICKS;
    }

    public boolean tick() {
        if (finished)
            return false;
        remainingTicks--;
        if (!resultPhase) {
            if (remainingTicks <= 0 || allEligibleResponded()) {
                settleCurrentBatch();
                return true;
            }
        } else {
            if (remainingTicks <= 0) {
                advanceAfterResult();
                return true;
            }
        }
        return false;
    }

    private void advanceAfterResult() {
        resultPhase = false;
        batchIndex++;
        if (batchIndex >= batches.size() || allPlayersAssigned()) {
            assignRemainingRoles();
            finished = true;
        } else {
            remainingTicks = BID_TIME_TICKS;
        }
    }

    private boolean allPlayersAssigned() {
        for (UUID id : auctionPlayers) {
            if (!wonRoles.containsKey(id))
                return false;
        }
        return true;
    }

    public void forceFinish() {
        if (!resultPhase && batchIndex < batches.size()) {
            settleCurrentBatch();
        }
        assignRemainingRoles();
        finished = true;
    }

    private void assignRemainingRoles() {
        for (int b = batchIndex + (resultPhase ? 1 : 0); b < batches.size(); b++) {
            for (Lot lot : batches.get(b)) {
                if (lot.winner == null) {
                    leftoverPool.add(lot.roleInstance);
                }
            }
        }
        Collections.shuffle(leftoverPool, random);
        int cursor = 0;
        for (UUID id : auctionPlayers) {
            if (!wonRoles.containsKey(id) && cursor < leftoverPool.size()) {
                wonRoles.put(id, leftoverPool.get(cursor++).role());
            }
        }
    }

    public List<Lot> getCurrentBatch() {
        if (batchIndex < 0 || batchIndex >= batches.size())
            return List.of();
        return Collections.unmodifiableList(batches.get(batchIndex));
    }

    public int getTotalBatches() {
        return batches.size();
    }

    public int getChips(UUID playerId) {
        return chips.getOrDefault(playerId, 0);
    }

    public BidEntry getBidOf(UUID playerId) {
        return currentBids.getOrDefault(playerId, new BidEntry(-1, 0));
    }

    public Map<UUID, SRERole> getFinalRoles() {
        return Collections.unmodifiableMap(wonRoles);
    }

    public Map<UUID, Integer> getBonusGoldMap() {
        Map<UUID, Integer> map = new LinkedHashMap<>();
        for (Map.Entry<UUID, Integer> entry : chips.entrySet()) {
            if (entry.getValue() > 0) {
                map.put(entry.getKey(), entry.getValue());
            }
        }
        return map;
    }
}
