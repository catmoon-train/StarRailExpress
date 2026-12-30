package io.wifi.starrailexpress.game.modes.funny;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.modes.funny.draft.BanPickState;
import io.wifi.starrailexpress.game.modes.funny.draft.BlindAuctionState;
import io.wifi.starrailexpress.game.modes.funny.draft.DualPocketState;
import io.wifi.starrailexpress.game.modes.funny.draft.PassThePackState;
import io.wifi.starrailexpress.game.modes.funny.draft.WhiteElephantState;
import io.wifi.starrailexpress.game.modes.funny.rotation.LightningDraftState;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import io.wifi.starrailexpress.network.packet.RoleRotationSyncS2CPacket;
import net.minecraft.resources.ResourceLocation;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class SixDraftModesAndHiddenModifierTest {

    private static final UUID P1 = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID P2 = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID P3 = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID P4 = UUID.fromString("00000000-0000-0000-0000-000000000004");

    private static NormalRole role(String path, boolean killer, boolean innocent) {
        return new NormalRole(
                ResourceLocation.fromNamespaceAndPath("test", path),
                0xFFFFFF,
                innocent,
                killer,
                SRERole.MoodType.REAL,
                200,
                false);
    }

    private static SREModifier mod(String path) {
        return new SREModifier(
                ResourceLocation.fromNamespaceAndPath("test", path),
                0xFFFFFF,
                null,
                null,
                false,
                false);
    }

    @Test
    void perPlayerHiddenModifiersIsolateHiddenAndDisplayState() {
        WorldModifierComponent.Store store = new WorldModifierComponent.Store();
        SREModifier visibleMod = mod("visible_mod");
        SREModifier hiddenNegMod = mod("hidden_neg_mod");

        store.addModifier(P1, visibleMod);
        store.addHiddenModifier(P1, hiddenNegMod);
        store.addModifier(P2, hiddenNegMod);

        assertTrue(store.isModifier(P1, visibleMod));
        assertTrue(store.isModifier(P1, hiddenNegMod));
        assertFalse(store.isHiddenForPlayer(P1, visibleMod));
        assertTrue(store.isHiddenForPlayer(P1, hiddenNegMod));
        assertEquals(List.of(visibleMod), store.getDisplayableModifiers(P1));

        // 同一修饰符若按常规方式发给 P2，则 P2 不应被视为隐藏
        assertFalse(store.isHiddenForPlayer(P2, hiddenNegMod));
        assertEquals(List.of(hiddenNegMod), store.getDisplayableModifiers(P2));

        store.removeModifier(P1, hiddenNegMod);
        assertFalse(store.isModifier(P1, hiddenNegMod));
        assertFalse(store.isHiddenForPlayer(P1, hiddenNegMod));

        store.clearAll();
        assertTrue(store.modifiers.isEmpty());
        assertTrue(store.hiddenModifiers.isEmpty());
    }

    @Test
    void riskyRerollEnforcesCapAndGatedSyncPacket() {
        LightningDraftState state = new LightningDraftState(List.of());
        state.isSelecting = true;
        state.playerOrder.addAll(List.of(P1, P2));
        List<RoleInstance> initial = new ArrayList<>();
        for (int i = 0; i < LightningDraftState.PLAYER_SELECT_COUNT; i++) {
            RoleInstance ri = new RoleInstance(UUID.randomUUID(), role("init_" + i, false, true));
            initial.add(ri);
            state.rolePool.add(ri);
        }
        for (int i = 0; i < initial.size() * LightningDraftState.MAX_REROLLS; i++) {
            state.rolePool.add(new RoleInstance(UUID.randomUUID(), role("extra_" + i, false, true)));
        }
        state.roundCandidates.put(P1, initial);

        for (int i = 0; i < LightningDraftState.MAX_REROLLS; i++) {
            assertTrue(state.rerollCandidatesCore(P1), "reroll #" + (i + 1) + " should succeed");
            assertEquals(initial.size(), state.roundCandidates.get(P1).size());
        }
        assertEquals(LightningDraftState.MAX_REROLLS, state.rerollCounts.getOrDefault(P1, 0));
        assertFalse(state.rerollCandidatesCore(P1), "must stop after MAX_REROLLS");

        // 池中无剩余可换候选时不消耗次数
        LightningDraftState exhausted = new LightningDraftState(List.of());
        exhausted.isSelecting = true;
        exhausted.playerOrder.add(P1);
        RoleInstance only = new RoleInstance(UUID.randomUUID(), role("only", false, true));
        exhausted.rolePool.add(only);
        exhausted.roundCandidates.put(P1, List.of(only));
        assertFalse(exhausted.rerollCandidatesCore(P1));
        assertNull(exhausted.rerollCounts.get(P1));

        // 普通轮抽不得携带重随计数，代价轮抽携带计数且编解码无损
        RoleRotationSyncS2CPacket normalPkt = SRERoleRotationGameMode.buildSyncPacketForReceiver(state, P1, false, false);
        assertFalse(normalPkt.rerollEnabled());
        assertTrue(normalPkt.remainingRerolls().isEmpty());

        RoleRotationSyncS2CPacket riskyPkt = SRERoleRotationGameMode.buildSyncPacketForReceiver(state, P1, false, true);
        assertTrue(riskyPkt.rerollEnabled());
        assertEquals(0, riskyPkt.remainingRerolls().get(P1));
        assertEquals(LightningDraftState.MAX_REROLLS, riskyPkt.usedRerolls().get(P1));

        ByteBuf buf = Unpooled.buffer();
        RoleRotationSyncS2CPacket.CODEC.encode(buf, riskyPkt);
        RoleRotationSyncS2CPacket decoded = RoleRotationSyncS2CPacket.CODEC.decode(buf);
        assertEquals(riskyPkt, decoded);
    }

    @Test
    void banPickCountsAnonymousVotesAndRespectsMaxBans() {
        ResourceLocation r1 = ResourceLocation.fromNamespaceAndPath("test", "ban_1");
        ResourceLocation r2 = ResourceLocation.fromNamespaceAndPath("test", "ban_2");
        ResourceLocation r3 = ResourceLocation.fromNamespaceAndPath("test", "ban_3");
        int maxBans = 2;
        BanPickState bp = new BanPickState(List.of(P1, P2, P3, P4), List.of(r1, r2, r3), maxBans, 42L);

        assertTrue(bp.submitBan(P1, r2));
        assertTrue(bp.submitBan(P2, r2));
        assertTrue(bp.submitBan(P3, r1));
        assertFalse(bp.allVoted());
        assertTrue(bp.submitBan(P4, r3));
        assertTrue(bp.allVoted());

        bp.settleBans();
        assertTrue(bp.resultPhase);
        assertEquals(maxBans, bp.getBannedRoles().size());
        assertEquals(r2, bp.getBannedRoles().get(0));

        BanPickState noVotes = new BanPickState(List.of(P1, P2), List.of(r1, r2), maxBans, 7L);
        noVotes.settleBans();
        assertTrue(noVotes.getBannedRoles().isEmpty());
    }

    @Test
    void passThePackChainsAndAutoAssignsLastSeatAndCardTarget() {
        RoleInstance a = new RoleInstance(UUID.randomUUID(), role("ptp_a", true, false));
        RoleInstance b = new RoleInstance(UUID.randomUUID(), role("ptp_b", false, true));
        RoleInstance c = new RoleInstance(UUID.randomUUID(), role("ptp_c", false, true));
        RoleInstance d = new RoleInstance(UUID.randomUUID(), role("ptp_d", false, false));

        List<UUID> players = List.of(P1, P2, P3, P4);
        PassThePackState state = new PassThePackState(players, List.of(a, b, c, d), Map.of(P1, a), 99L);

        PassThePackState.PackGroup group = state.getGroupOf(P1);
        assertNotNull(group);
        assertEquals(players.size(), group.seats.size());
        assertEquals(P1, group.activePlayer());
        assertEquals(players.size(), group.remainingPack.size());

        // 每人拿走一张，最后一席自动收到剩余的牌。
        for (int seat = 0; seat < players.size() - 1; seat++) {
            assertEquals(players.size() - seat, group.remainingPack.size());
            assertTrue(state.processPick(group.seats.get(seat), 0));
        }
        assertTrue(state.allCompleted());
        assertEquals(Set.copyOf(players), state.getPickedRoles().keySet());
    }

    @Test
    void whiteElephantPreventsImmediateStealBackAndTerminates() {
        List<RoleInstance> pool = List.of(
                new RoleInstance(UUID.randomUUID(), role("we_1", true, false)),
                new RoleInstance(UUID.randomUUID(), role("we_2", false, true)),
                new RoleInstance(UUID.randomUUID(), role("we_3", false, true)));
        WhiteElephantState state = new WhiteElephantState(
                List.of(P1, P2, P3), pool, Map.of(), 2, 123L);

        UUID first = state.getActivePlayer();
        assertNotNull(first);
        assertTrue(state.flipSlot(first, 0));

        UUID second = state.getActivePlayer();
        assertNotNull(second);
        assertNotEquals(first, second);
        // Second steals slot 0 from First
        assertTrue(state.stealSlot(second, 0));
        // First immediately acts next and cannot immediately steal back slot 0
        assertEquals(first, state.getActivePlayer());
        assertEquals(0, state.getForbiddenSlot());
        assertFalse(state.stealSlot(first, 0));

        // Force-finish ensures deterministic termination with 1 role per player
        state.forceFinish();
        assertTrue(state.isCompleted());
        assertEquals(pool.size(), state.getFinalRoles().size());
    }

    @Test
    void blindAuctionAwardsHighestBidAndConvertsUnspentChipsToGold() {
        RoleInstance k = new RoleInstance(UUID.randomUUID(), role("auc_k", true, false));
        RoleInstance v = new RoleInstance(UUID.randomUUID(), role("auc_v", false, true));
        RoleInstance c = new RoleInstance(UUID.randomUUID(), role("auc_c", false, true));

        BlindAuctionState state = new BlindAuctionState(
                List.of(P1, P2, P3), List.of(k, v, c), Map.of(), 55L);
        assertFalse(state.finished);
        assertFalse(state.getCurrentBatch().isEmpty());

        int startingChips = BlindAuctionState.STARTING_CHIPS;
        assertEquals(startingChips, state.getChips(P1));
        assertFalse(state.submitBid(P1, 0, startingChips + 1), "不能超出筹码余额出价");
        int losingBid = startingChips / 2;
        int winningBid = losingBid + 1;
        assertTrue(state.submitBid(P1, 0, winningBid));
        assertTrue(state.submitBid(P2, 0, losingBid));
        assertTrue(state.submitBid(P3, -1, 0));
        state.settleCurrentBatch();

        assertEquals(startingChips - winningBid, state.getChips(P1));
        assertEquals(startingChips, state.getChips(P2));
        assertEquals(startingChips, state.getChips(P3));
        assertSame(state.getCurrentBatch().getFirst().roleInstance.role(), state.getFinalRoles().get(P1));

        state.forceFinish();
        assertTrue(state.finished);
        assertEquals(Set.of(P1, P2, P3), state.getFinalRoles().keySet());
        Map<UUID, Integer> gold = state.getBonusGoldMap();
        assertEquals(startingChips - winningBid, gold.getOrDefault(P1, 0));
        assertEquals(startingChips, gold.get(P2));
        assertEquals(startingChips, gold.get(P3));
    }

    @Test
    void dualPocketAllowsSingleChoiceAndAutoLocksOnTimeout() {
        SRERole primary1 = role("dp_a1", false, true);
        SRERole backup1 = role("dp_b1", false, true);
        SRERole primary2 = role("dp_a2", true, false);
        SRERole backup2 = role("dp_b2", true, false);

        DualPocketState state = new DualPocketState();
        state.put(P1, primary1, backup1);
        state.put(P2, primary2, backup2);

        assertEquals(backup1, state.lockChoice(P1, 1));
        assertNull(state.lockChoice(P1, 0), "cannot lock twice");

        for (int i = 0; i < DualPocketState.WINDOW_TICKS; i++) {
            state.tick();
        }
        assertFalse(state.isActive());
        assertEquals(primary2, state.getEntry(P2).lockedRole);
        assertNull(state.lockChoice(P2, 1), "cannot switch after window expiry");
    }
}
