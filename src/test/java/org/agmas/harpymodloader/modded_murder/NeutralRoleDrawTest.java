package org.agmas.harpymodloader.modded_murder;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.WeightedUtil;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class NeutralRoleDrawTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static SRERole role(String path, RoleTeam team) {
        return new NormalRole(ResourceLocation.fromNamespaceAndPath("sretest", path),
                0xffffff, team, SRERole.MoodType.REAL, 200, false);
    }

    private static RoleAssignmentPool pool(SRERole... roles) {
        Map<SRERole, Float> weights = new HashMap<>();
        Map<ResourceLocation, Integer> counts = new HashMap<>();
        for (SRERole role : roles) {
            weights.put(role, 1f);
            counts.merge(role.identifier(), 1, Integer::sum);
        }
        return new RoleAssignmentPool("Neutrals", new WeightedUtil<>(weights), counts, false);
    }

    @Test
    void threeSlotGodfatherUsesBothIndependentSeatsBeforeBorrowingOneKillerSeat() {
        SRERole godfather = role("godfather", RoleTeam.NEUTRAL).setOccupiedRoleCount(3);
        SRERole independent = role("solo", RoleTeam.NEUTRAL);
        SRERole killer = role("ally", RoleTeam.NEUTRAL_KILLER);
        SRERole other = role("support", RoleTeam.NEUTRAL_INNOCENT);
        var draw = new NeutralRoleDraw(6, List.of(godfather));
        var drawn = draw.select(pool(independent, killer, killer, other, other, other), List.of());
        assertEquals(3, drawn.size());
        assertEquals(1, drawn.stream().filter(r -> r == killer).count());
        assertEquals(2, drawn.stream().filter(r -> r == other).count());
    }

    @Test
    void selfBoundInitiateReservesOtherThenIndependentAndLeavesTheKillerAlly() {
        SRERole initiate = role("initiate", RoleTeam.NEUTRAL_INNOCENT);
        initiate.addOccupationRoleOnce(initiate);
        SRERole independent = role("solo", RoleTeam.NEUTRAL);
        SRERole killer = role("ally", RoleTeam.NEUTRAL_KILLER);
        SRERole other = role("special", RoleTeam.NEUTRAL_SPECIAL);
        Harpymodloader.MAP_FORCED_ROLES.add(initiate.identifier());
        try {
            var small = new NeutralRoleDraw(3, List.of()).select(pool(independent, killer, initiate, other), List.of());
            assertEquals(List.of(initiate, killer), small, "第二名初学者预占独胜位，在绑定展开时才加入");
            var large = new NeutralRoleDraw(6, List.of()).select(
                    pool(independent, independent, killer, killer, initiate, other), List.of());
            assertEquals(5, large.size());
            assertFalse(large.contains(other), "两个初学者须先用完同类的两个位置");
        } finally {
            Harpymodloader.MAP_FORCED_ROLES.remove(initiate.identifier());
        }
    }

    @Test
    void forcedSelfBindingUsesTwoSeatsOnlyInLargeMatches() {
        SRERole initiate = role("initiate", RoleTeam.NEUTRAL_INNOCENT);
        initiate.addOccupationRoleOnce(initiate);
        var entries = Map.of(UUID.randomUUID(), initiate);
        var old = ForcedRolePlanner.resolve(entries,
                new ForcedRolePlanner.Context(null, null, 17, List.of(initiate), r -> true));
        assertEquals(1, old.neutralSlots());
        var large = ForcedRolePlanner.resolve(entries,
                new ForcedRolePlanner.Context(null, null, 18, List.of(initiate), r -> true));
        assertEquals(List.of(initiate), large.companions());
        assertEquals(2, large.neutralSlots());
        SRERole killer = role("ally", RoleTeam.NEUTRAL_KILLER);
        assertEquals(List.of(killer), new NeutralRoleDraw(3, large.members()).select(
                pool(killer, role("solo", RoleTeam.NEUTRAL)), List.of()));
    }

    @Test
    void leaderUsesOriginalIndependentShareNotTheRemainingShare() {
        SRERole leader = role("leader", RoleTeam.NEUTRAL);
        SRERole solo = role("solo", RoleTeam.NEUTRAL);
        SRERole ally = role("ally", RoleTeam.NEUTRAL_KILLER);
        SRERole other = role("other", RoleTeam.NEUTRAL_SPECIAL);
        var three = new NeutralRoleDraw(3, List.of(leader)).select(pool(solo, ally, other), List.of());
        assertTrue(three.contains(solo));
        assertFalse(three.contains(other));
        var six = new NeutralRoleDraw(6, List.of(solo, leader)).select(pool(solo, ally, ally, other, other), List.of());
        assertEquals(4, six.size());
        assertFalse(six.contains(solo));
    }

    @Test
    void conflictingCandidateCannotReturnEvenWhenTheOtherBucketIsEmpty() {
        SRERole blocker = role("blocker", RoleTeam.NEUTRAL);
        SRERole denied = role("denied", RoleTeam.NEUTRAL_INNOCENT);
        denied.addOpposingRole(blocker);
        SRERole ally = role("ally", RoleTeam.NEUTRAL_KILLER);
        var drawn = new NeutralRoleDraw(3, List.of()).select(pool(denied, ally, ally), List.of(blocker));
        assertEquals(List.of(ally, ally), drawn);
    }

    @Test
    void sharedPoolExpandsInitiateExactlyOnceAndKeepsThePlayerCount() {
        SRERole initiate = role("initiate", RoleTeam.NEUTRAL_INNOCENT);
        initiate.addOccupationRoleOnce(initiate);
        SRERole killer = role("ally", RoleTeam.NEUTRAL_KILLER);
        SRERole civilian = role("civilian", RoleTeam.CIVILIAN);
        Harpymodloader.MAP_FORCED_ROLES.add(initiate.identifier());
        try {
            var roles = SREMurderGameMode.getAllRoles(0, 0, 3, 18, 0, pool(),
                    pool(initiate, killer, role("solo", RoleTeam.NEUTRAL)), pool(),
                    pool(java.util.Collections.nCopies(18, civilian).toArray(SRERole[]::new)),
                    true, ForcedRolePlanner.ForcedSet.empty()).stream().map(RoleInstance::role).toList();
            assertEquals(18, roles.size());
            assertEquals(2, roles.stream().filter(r -> r == initiate).count());
            assertEquals(1, roles.stream().filter(r -> r == killer).count());
            assertEquals(15, roles.stream().filter(r -> r == civilian).count());
        } finally {
            Harpymodloader.MAP_FORCED_ROLES.remove(initiate.identifier());
        }
    }

    @Test
    void neutralPoolFlagAndCrossCategoryBindingBothConsumeSlots() {
        // 旧职业（如藤原妹红）保留了平民标记，但显式进入中立池并带出杀手方中立。
        SRERole legacy = role("legacy", RoleTeam.CIVILIAN).setNeutrals(true);
        SRERole ally = role("ally", RoleTeam.NEUTRAL_KILLER);
        legacy.addOccupationRoleOnce(ally);
        SRERole solo = role("solo", RoleTeam.NEUTRAL);
        var drawn = new NeutralRoleDraw(3, List.of()).select(
                pool(solo, ally, role("other", RoleTeam.NEUTRAL_SPECIAL)), List.of(legacy));
        assertEquals(List.of(solo), drawn);
    }

    @Test
    void zeroCostDoesNotConsumeASeatAndOversizedRoleCannotDisplaceAnEarlierPick() {
        SRERole free = role("free", RoleTeam.NEUTRAL).setOccupiedRoleCount(0);
        SRERole tooBig = role("big", RoleTeam.NEUTRAL).setOccupiedRoleCount(3);
        SRERole solo = role("solo", RoleTeam.NEUTRAL);
        SRERole ally = role("ally", RoleTeam.NEUTRAL_KILLER);
        SRERole other = role("other", RoleTeam.NEUTRAL_SPECIAL);
        Harpymodloader.MAP_FORCED_ROLES.add(free.identifier());
        try {
            var drawn = new NeutralRoleDraw(3, List.of(ally)).select(pool(free, tooBig, solo, other), List.of());
            assertEquals(3, drawn.size());
            assertTrue(drawn.containsAll(List.of(free, solo, other)));
        } finally {
            Harpymodloader.MAP_FORCED_ROLES.remove(free.identifier());
        }
    }

    @Test
    void unrecruitableLeaderIsReplacedInTheSameBucket() {
        SRERole leader = role("leader", RoleTeam.NEUTRAL);
        SRERole fake = role("fake_steve", RoleTeam.NEUTRAL);
        SRERole ally = role("ally", RoleTeam.NEUTRAL_KILLER);
        SRERole other = role("other", RoleTeam.NEUTRAL_INNOCENT);
        Harpymodloader.MAP_FORCED_ROLES.add(leader.identifier());
        try {
            var drawn = new NeutralRoleDraw(3, List.of()).select(pool(leader, fake, ally, other, ally), List.of());
            assertEquals(3, drawn.size());
            assertTrue(drawn.containsAll(List.of(fake, ally, other)));
        } finally {
            Harpymodloader.MAP_FORCED_ROLES.remove(leader.identifier());
        }
    }

    @Test
    void fiveExtraDraftChoicesDoNotEnableTheSplitAtSeventeen() {
        SRERole initiate = role("initiate", RoleTeam.NEUTRAL_INNOCENT);
        initiate.addOccupationRoleOnce(initiate);
        SRERole ally = role("ally", RoleTeam.NEUTRAL_KILLER);
        SRERole civilian = role("civilian", RoleTeam.CIVILIAN);
        Harpymodloader.MAP_FORCED_ROLES.add(initiate.identifier());
        try {
            // 手动设置一个中立位：旧池允许先抽主职业再置换平民；分组池要求整组能放下。
            for (int participants : List.of(17, 18)) {
                var roles = SREMurderGameMode.getAllRoles(0, 0, 1, participants + 5, 0, pool(),
                        pool(initiate, ally), pool(), pool(java.util.Collections.nCopies(23, civilian).toArray(SRERole[]::new)),
                        true, ForcedRolePlanner.ForcedSet.empty(), 10, participants);
                assertEquals(participants + 5, roles.size());
                assertEquals(participants == 17 ? 2 : 0, roles.stream().filter(r -> r.role() == initiate).count());
                assertEquals(participants == 17 ? 0 : 1, roles.stream().filter(r -> r.role() == ally).count());
            }
        } finally {
            Harpymodloader.MAP_FORCED_ROLES.remove(initiate.identifier());
        }
    }

    @Test
    void removingGodfatherRefundsThreeSeatsButOnlyOnePlayer() {
        SRERole blocker = role("blocker", RoleTeam.CIVILIAN);
        SRERole godfather = role("godfather", RoleTeam.NEUTRAL).setOccupiedRoleCount(3);
        godfather.addOpposingRole(blocker);
        SRERole filler = role("filler", RoleTeam.CIVILIAN);
        SRERole solo = role("solo", RoleTeam.NEUTRAL);
        SRERole ally = role("ally", RoleTeam.NEUTRAL_KILLER);
        SRERole other = role("other", RoleTeam.NEUTRAL_SPECIAL);
        var roles = List.of(blocker, godfather, filler, filler).stream()
                .map(r -> new RoleInstance(UUID.randomUUID(), r)).toList();
        var resolved = RoleAssignmentManager.removeOpposingJobs(roles, pool(), pool(solo, ally, other),
                pool(), pool(), false, 10, new NeutralRoleDraw(3, List.of())).stream().map(RoleInstance::role).toList();
        assertEquals(4, resolved.size());
        assertTrue(resolved.containsAll(List.of(blocker, solo, ally, other)));
    }

    @Test
    void safeLeaderWithoutRecruitReturnsItsOtherSeatAndPlayerToThePool() {
        SRERole leader = role("leader", RoleTeam.NEUTRAL);
        SRERole fake = role("fake_steve", RoleTeam.NEUTRAL);
        SRERole ally = role("ally", RoleTeam.NEUTRAL_KILLER);
        SRERole other = role("other", RoleTeam.NEUTRAL_INNOCENT);
        SRERole civilian = role("civilian", RoleTeam.CIVILIAN);
        var forced = new ForcedRolePlanner.ForcedSet(List.of(leader), List.of(), java.util.Set.of(),
                Map.of(UUID.randomUUID(), leader), List.of(), List.of(leader));
        var result = SREMurderGameMode.getAllRoles(0, 0, 2, 18, 1, pool(), pool(fake, ally, other, leader, ally),
                pool(), pool(java.util.Collections.nCopies(18, civilian).toArray(SRERole[]::new)), true, forced)
                .stream().map(RoleInstance::role).toList();
        assertTrue(forced.isVoided(leader));
        assertEquals(18, result.size());
        assertTrue(result.containsAll(List.of(fake, ally, other)));
        assertFalse(result.contains(leader));
    }
}
