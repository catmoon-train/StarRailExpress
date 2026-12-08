/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.backpack;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 自定义卡「每日个人职业池」的生成规则（纯 Java，不碰 Minecraft 运行时）。
 *
 * <p>
 * 关心的只有三件事：同一天同一人稳定、不同天 / 不同人不同、以及边界输入不炸。
 */
class CustomCardRolePoolTest {

    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000a11c");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-000000000b0b");

    /** 一个够大的候选集，保证每次都能抽出满额 30 个。 */
    private static List<String> candidates(int count) {
        List<String> roles = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            roles.add(String.format("test:role_%02d", i));
        }
        return roles;
    }

    @Test
    void sameDayAndPlayerAlwaysProducesTheSamePool() {
        List<String> roles = candidates(80);
        List<String> first = CustomCardRolePool.build(ALICE, 19_000L, roles, CustomCardRolePool.DEFAULT_SIZE);
        List<String> second = CustomCardRolePool.build(ALICE, 19_000L, roles,
                CustomCardRolePool.DEFAULT_SIZE);
        assertEquals(first, second);
        assertEquals(CustomCardRolePool.DEFAULT_SIZE, first.size());
        assertEquals(new HashSet<>(first).size(), first.size(), "池内不能有重复职业");
    }

    @Test
    void candidateIterationOrderDoesNotMatter() {
        List<String> roles = candidates(80);
        List<String> shuffled = new ArrayList<>(roles);
        Collections.shuffle(shuffled, new java.util.Random(2024L));
        assertEquals(
                CustomCardRolePool.build(ALICE, 19_004L, roles, CustomCardRolePool.DEFAULT_SIZE),
                CustomCardRolePool.build(ALICE, 19_004L, shuffled, CustomCardRolePool.DEFAULT_SIZE),
                "候选顺序不同不能导致不同池子（否则 HashMap 顺序会破坏可复现性）");
    }

    @Test
    void nextDayOrAnotherPlayerGetsADifferentPool() {
        List<String> roles = candidates(80);
        List<String> today = CustomCardRolePool.build(ALICE, 19_000L, roles, CustomCardRolePool.DEFAULT_SIZE);
        List<String> tomorrow = CustomCardRolePool.build(ALICE, 19_001L, roles, CustomCardRolePool.DEFAULT_SIZE);
        List<String> otherPlayer = CustomCardRolePool.build(BOB, 19_000L, roles, CustomCardRolePool.DEFAULT_SIZE);
        assertNotEquals(today, tomorrow);
        assertNotEquals(today, otherPlayer);
        assertNotEquals(CustomCardRolePool.seedFor(ALICE, 19_000L),
                CustomCardRolePool.seedFor(ALICE, 19_001L));
        assertNotEquals(CustomCardRolePool.seedFor(ALICE, 19_000L),
                CustomCardRolePool.seedFor(BOB, 19_000L));
    }

    @Test
    void poolIsAClosedSubsetOfTheCandidates() {
        List<String> roles = candidates(80);
        Set<String> candidateSet = new HashSet<>(roles);
        List<String> pool = CustomCardRolePool.build(ALICE, 19_000L, roles, 30);
        assertTrue(candidateSet.containsAll(pool), "不能凭空造出候选之外的职业");
    }

    @Test
    void smallCandidatesFallBackToEverythingAvailable() {
        List<String> roles = candidates(7);
        List<String> pool = CustomCardRolePool.build(ALICE, 19_000L, roles, 30);
        assertEquals(7, pool.size());
        assertEquals(new HashSet<>(roles), new HashSet<>(pool));
    }

    @Test
    void emptyOrNonPositiveInputsDegradeSafely() {
        assertTrue(CustomCardRolePool.build(ALICE, 1L, null, 30).isEmpty());
        assertTrue(CustomCardRolePool.build(ALICE, 1L, List.of(), 30).isEmpty());
        // size <= 0 退回默认容量，而不是返回空池
        assertEquals(30, CustomCardRolePool.build(ALICE, 19_000L, candidates(80), 0).size());
        assertEquals(30, CustomCardRolePool.build(ALICE, 19_000L, candidates(80), -5).size());
        // null 职业 ID 被跳过，不足以凑数时只回可用的
        List<String> withNulls = new ArrayList<>(candidates(3));
        withNulls.add(null);
        withNulls.add("  ");
        assertEquals(3, CustomCardRolePool.build(ALICE, 19_000L, withNulls, 30).size());
    }

    @Test
    void duplicatesInCandidatesDoNotEatSlots() {
        List<String> roles = new ArrayList<>(candidates(5));
        roles.addAll(candidates(5));
        List<String> pool = CustomCardRolePool.build(ALICE, 19_000L, roles, 30);
        assertEquals(5, pool.size());
        assertEquals(new HashSet<>(pool).size(), pool.size());
    }

    @Test
    void dayIndexMatchesTheDailyQuestWindow() {
        // 与 ProgressionDataManager 的每日刷新口径一致：epochMs / 86_400_000
        assertEquals(0L, CustomCardRolePool.dayIndex(0L));
        assertEquals(19_000L, CustomCardRolePool.dayIndex(19_000L * CustomCardRolePool.DAY_MS));
        assertEquals(19_000L, CustomCardRolePool.dayIndex(19_000L * CustomCardRolePool.DAY_MS
                + CustomCardRolePool.DAY_MS - 1L));
        assertEquals(19_001L, CustomCardRolePool.dayIndex(19_001L * CustomCardRolePool.DAY_MS));
    }

    @Test
    void seedsAreStableAcrossCallsSoThePoolSurvivesARestart() {
        long first = CustomCardRolePool.seedFor(ALICE, 19_000L);
        long second = CustomCardRolePool.seedFor(ALICE, 19_000L);
        assertEquals(first, second);
        assertFalse(CustomCardRolePool.build(ALICE, 19_000L, candidates(80), 30).isEmpty());
    }

    @Test
    void goldenVectorsForCrossLanguageParity() {
        long aliceSeed = CustomCardRolePool.seedFor(ALICE, 19_000L);
        List<String> alicePool = CustomCardRolePool.build(ALICE, 19_000L, candidates(40), 10);
        long bobSeed = CustomCardRolePool.seedFor(BOB, 20_400L);
        List<String> bobPool = CustomCardRolePool.build(BOB, 20_400L, candidates(60), 30);

        System.out.println("GOLDEN_ALICE_SEED=" + aliceSeed);
        System.out.println("GOLDEN_ALICE_POOL=" + String.join(",", alicePool));
        System.out.println("GOLDEN_BOB_SEED=" + bobSeed);
        System.out.println("GOLDEN_BOB_POOL=" + String.join(",", bobPool));

        assertEquals(10, alicePool.size());
        assertEquals(30, bobPool.size());
        assertEquals(aliceSeed, CustomCardRolePool.seedFor(ALICE, 19_000L));
        assertEquals(bobSeed, CustomCardRolePool.seedFor(BOB, 20_400L));
    }
}
