package io.wifi.starrailexpress.content.vote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import io.wifi.starrailexpress.roster.pool.RolePool;

/**
 * 职业池投票的取票逻辑（{@link RolePoolVote#rankedIndices}）：
 * 票高者优先、同票随机、得票不足时随机补齐。
 */
class RolePoolVoteRankingTest {

    @Test
    void skipsRolePoolOnlyForModesWithTheirOwnAssignments() {
        for (String mode : List.of("biohazard", "echo_freight", "breach")) {
            assertEquals(false, RolePoolVote.supportsMode(mode), mode);
        }
        assertTrue(RolePoolVote.supportsMode("murder"));
        assertTrue(RolePoolVote.supportsMode("role_rotation"));
    }

    @Test
    void highestTalliesComeFirst() {
        assertEquals(List.of(1, 2), RolePoolVote.rankedIndices(List.of(0, 5, 3), 2, new Random(1)));
        assertEquals(List.of(0), RolePoolVote.rankedIndices(List.of(9, 1), 1, new Random(1)));
    }

    @Test
    void tiesAreDecidedByTheGivenRandom() {
        List<Integer> counts = List.of(2, 2, 2, 2);
        assertEquals(RolePoolVote.rankedIndices(counts, 2, new Random(42)),
                RolePoolVote.rankedIndices(counts, 2, new Random(42)));
    }

    @Test
    void zeroVotePoolsFillTheRemainingSlotsRandomly() {
        List<Integer> counts = List.of(0, 0, 0, 0);
        // 生产里用的是同一个静态 Random，所以这里也用同一个随机源连续抽 200 次
        Random shared = new Random(2026);
        Set<Integer> firstPicks = new HashSet<>();
        Set<String> combos = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            List<Integer> picked = RolePoolVote.rankedIndices(counts, 2, shared);
            firstPicks.add(picked.get(0));
            combos.add(picked.toString());
        }
        // 零票时也是随机补位：4 个池子都可能被先选中，组合也不止一种固定搭配
        assertEquals(Set.of(0, 1, 2, 3), firstPicks);
        assertTrue(combos.size() >= 6, "零票补位的组合应有多种，实际只有 " + combos.size() + " 种");
    }

    @Test
    void tiedTopTalliesOnlyPickFromTheTiedOnes() {
        List<Integer> counts = List.of(0, 3, 3, 3);
        for (int seed = 0; seed < 50; seed++) {
            List<Integer> picked = RolePoolVote.rankedIndices(counts, 2, new Random(seed));
            assertEquals(2, picked.size());
            assertTrue(picked.stream().allMatch(index -> index >= 1), "0 票的选项不该挤掉同票的选项：" + picked);
        }
        // 两个 5 票遥遥领先时结果固定
        assertEquals(List.of(1, 2), RolePoolVote.rankedIndices(List.of(1, 5, 5, 0), 2, new Random(7)));
    }
    @Test
    void selectIsClampedToTheOptionCount() {
        assertEquals(3, RolePoolVote.rankedIndices(List.of(1, 1, 1), 99, new Random(7)).size());
        assertTrue(RolePoolVote.rankedIndices(List.of(), 2, new Random(1)).isEmpty());
        assertTrue(RolePoolVote.rankedIndices(List.of(1, 1), 0, new Random(1)).isEmpty());
    }

    @Test
    void resultNeverRepeatsAnIndex() {
        List<Integer> picked = RolePoolVote.rankedIndices(List.of(3, 3, 3, 3), 3, new Random(5));
        assertEquals(3, new HashSet<>(picked).size());
    }

    @Test
    void candidatesDrawOnlyThreePoolsAtRandom() {
        List<RolePool> pools = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            pools.add(RolePool.of("pool" + i, "池" + i, List.of("telegrapher")));
        }
        Set<Set<String>> combos = new HashSet<>();
        for (int seed = 0; seed < 50; seed++) {
            List<RolePool> picked = RolePoolVote.candidates(pools,
                    RolePoolVote.CANDIDATE_POOL_COUNT, new Random(seed));
            assertEquals(RolePoolVote.CANDIDATE_POOL_COUNT, picked.size());
            assertEquals(picked.size(),
                    picked.stream().map(RolePool::id).collect(Collectors.toSet()).size(),
                    "同一批候选里不应出现重复池子：" + picked.stream().map(RolePool::id).toList());
            assertTrue(pools.containsAll(picked), "候选必须都来自给定的池子列表");
            combos.add(picked.stream().map(RolePool::id).collect(Collectors.toSet()));
        }
        assertTrue(combos.size() > 1, "随机抽候选不应每次都抽到同一组");
    }

    @Test
    void candidatesKeepEveryPoolWhenThereAreFewerThanThree() {
        List<RolePool> pools = List.of(RolePool.of("a", "A", List.of()), RolePool.of("b", "B", List.of()));
        List<RolePool> picked = RolePoolVote.candidates(pools, RolePoolVote.CANDIDATE_POOL_COUNT,
                new Random(3));
        assertEquals(2, picked.size());
        assertTrue(picked.containsAll(pools));
    }

    @Test
    void candidatesAreEmptyForNoPools() {
        assertTrue(RolePoolVote.candidates(List.of(), RolePoolVote.CANDIDATE_POOL_COUNT, new Random(1)).isEmpty());
        assertTrue(RolePoolVote.candidates(null, RolePoolVote.CANDIDATE_POOL_COUNT, new Random(1)).isEmpty());
    }
}
