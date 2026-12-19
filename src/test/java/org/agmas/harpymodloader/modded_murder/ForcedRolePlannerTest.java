package org.agmas.harpymodloader.modded_murder;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.agmas.harpymodloader.Harpymodloader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 强制职业解析（{@link ForcedRolePlanner}）的单元测试。
 *
 * <p>覆盖需求里的几个要点：绑定生成、互斥生成、占用位置、迷航者这种「既互斥又绑定」的特殊组合、
 * 多条件叠加（祈月者 + 摘星者）以及 safe 模式的放行判定。
 *
 * <p>单元测试环境里加载不了游戏运行时（配置目录、物品注册表等），
 * 所以这里不登记职业表，而是把「职业注册表」与「地图条件判定」通过
 * {@link ForcedRolePlanner.Context} 注入替身。
 */
class ForcedRolePlannerTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** 造一个测试用职业（不登记进全局职业表）。 */
    private static NormalRole role(String path, RoleTeam team) {
        return new NormalRole(
                ResourceLocation.fromNamespaceAndPath("sretest", path),
                0xFFFFFF,
                team,
                SRERole.MoodType.REAL,
                200,
                false);
    }

    /** 解析上下文：不做地图限制，职业注册表由测试自己给。 */
    private static ForcedRolePlanner.Context context(SRERole... registry) {
        return new ForcedRolePlanner.Context(null, null, 12, java.util.Arrays.asList(registry), role -> true);
    }

    /** 解析上下文：注入自定义的地图条件判定。 */
    private static ForcedRolePlanner.Context mapContext(Predicate<SRERole> mapCondition, SRERole... registry) {
        return new ForcedRolePlanner.Context("desert_map", null, 12, java.util.Arrays.asList(registry), mapCondition);
    }

    // ───────────────────────── 绑定生成 ─────────────────────────

    @Test
    void expandBindingsPullsInTheWholeCompanionChain() {
        NormalRole boomManiac = role("boom_maniac", RoleTeam.KILLER);
        NormalRole nurse = role("nurse", RoleTeam.CIVILIAN);
        NormalRole guestGhost = role("guest_ghost", RoleTeam.CIVILIAN);
        boomManiac.addOccupationRoleOnce(nurse);
        nurse.addOccupationRoleOnce(guestGhost);

        List<SRERole> expanded = ForcedRolePlanner.expandBindings(boomManiac);
        assertEquals(List.of(boomManiac, nurse, guestGhost), expanded);
    }

    @Test
    void expandBindingsDoesNotPullBackTheBindingSource() {
        NormalRole pooler = role("pooler", RoleTeam.KILLER);
        NormalRole starGatherer = role("star_gatherer", RoleTeam.SHERIFF);
        pooler.addOccupationRoleOnce(starGatherer);

        // 绑定是单向的：强制摘星者不会把祈月者带出来
        assertEquals(List.of(starGatherer), ForcedRolePlanner.expandBindings(starGatherer));
    }

    @Test
    void expandBindingsSurvivesSelfAndCyclicBindings() {
        NormalRole rivalBlades = role("rival_blades", RoleTeam.KILLER);
        rivalBlades.addOccupationRoleOnce(rivalBlades);
        assertEquals(List.of(rivalBlades), ForcedRolePlanner.expandBindings(rivalBlades));

        NormalRole a = role("cycle_a", RoleTeam.KILLER);
        NormalRole b = role("cycle_b", RoleTeam.CIVILIAN);
        a.addOccupationRoleOnce(b);
        b.addOccupationRoleOnce(a);
        assertEquals(List.of(a, b), ForcedRolePlanner.expandBindings(a));
    }

    // ───────────────────────── 互斥生成 ─────────────────────────

    @Test
    void collectOpposingFindsBothDeclaredAndReverseRelations() {
        NormalRole pooler = role("pooler_opposing", RoleTeam.KILLER);
        NormalRole waterGhost = role("water_ghost", RoleTeam.NEUTRAL);
        NormalRole theFool = role("the_fool", RoleTeam.NEUTRAL);

        // 双向互斥
        pooler.opposingRoles.add(waterGhost);
        waterGhost.opposingRoles.add(pooler);
        // 单向互斥：只有愚者声明了与祈月者互斥
        theFool.opposingRoles.add(pooler);

        Set<SRERole> opposing = ForcedRolePlanner.collectOpposing(List.of(pooler),
                List.of(pooler, waterGhost, theFool));
        assertTrue(opposing.contains(waterGhost), "双向互斥必须被收集");
        assertTrue(opposing.contains(theFool), "反向声明的互斥必须被收集");
        assertFalse(opposing.contains(pooler), "自己不能算作互斥对象");
    }

    @Test
    void opposingInsideTheSameGroupIsNotExcluded() {
        // 迷航者：与船长单向互斥，同时绑定生成一个船长
        NormalRole navigator = role("navigator", RoleTeam.KILLER);
        NormalRole conductor = role("conductor", RoleTeam.NEUTRAL);
        navigator.opposingRoles.add(conductor);
        navigator.addOccupationRoleOnce(conductor);

        List<SRERole> group = ForcedRolePlanner.expandBindings(navigator);
        assertEquals(List.of(navigator, conductor), group);

        Set<SRERole> opposing = ForcedRolePlanner.collectOpposing(group, List.of(navigator, conductor));
        assertFalse(opposing.contains(conductor), "组内成员不能因为互斥关系被踢掉");
    }

    // ───────────────────────── 占用位置 ─────────────────────────

    @Test
    void slotCountFollowsOccupiedRoleCount() {
        assertEquals(2, ForcedRolePlanner.slotCount(role("dio", RoleTeam.KILLER).setOccupiedRoleCount(2)));
        assertEquals(3, ForcedRolePlanner.slotCount(role("godfather", RoleTeam.NEUTRAL).setOccupiedRoleCount(3)));
        assertEquals(0, ForcedRolePlanner.slotCount(role("lost_killer", RoleTeam.KILLER).setOccupiedRoleCount(0)));
        assertEquals(1, ForcedRolePlanner.slotCount(role("single_slot", RoleTeam.CIVILIAN)));
    }

    @Test
    void poolTypeMatchesFactionOfTheRole() {
        assertEquals(ForcedRolePlanner.POOL_KILLER, ForcedRolePlanner.poolTypeOf(role("pool_killer", RoleTeam.KILLER)));
        assertEquals(ForcedRolePlanner.POOL_VIGILANTE,
                ForcedRolePlanner.poolTypeOf(role("pool_vigilante", RoleTeam.SHERIFF)));
        assertEquals(ForcedRolePlanner.POOL_NEUTRAL, ForcedRolePlanner.poolTypeOf(role("pool_neutral", RoleTeam.NEUTRAL)));
        assertEquals(ForcedRolePlanner.POOL_CIVILIAN,
                ForcedRolePlanner.poolTypeOf(role("pool_civilian", RoleTeam.CIVILIAN)));
    }

    // ───────────────────────── 组合场景 ─────────────────────────

    @Test
    void resolveExpandsBindingsAndCountsOccupiedSlots() {
        // 爆炸狂 + 护士：绑定生成，占位各 1
        NormalRole boomManiac = role("boom_maniac_resolve", RoleTeam.KILLER);
        NormalRole nurse = role("nurse_resolve", RoleTeam.CIVILIAN);
        boomManiac.addOccupationRoleOnce(nurse);

        UUID playerId = UUID.randomUUID();
        Map<UUID, SRERole> forced = new HashMap<>();
        forced.put(playerId, boomManiac);

        ForcedRolePlanner.ForcedSet set = ForcedRolePlanner.resolve(forced, context(boomManiac, nurse));
        assertEquals(List.of(boomManiac), set.primaries());
        assertEquals(List.of(nurse), set.companions(), "绑定生成的职业必须进池");
        assertEquals(2, set.memberCount());
        assertEquals(1, set.killerSlots());
        assertEquals(0, set.vigilanteSlots());
        assertEquals(0, set.neutralSlots());
        assertEquals(boomManiac, set.applied().get(playerId));
    }

    @Test
    void resolveHandlesPoolerAndStarGathererCombination() {
        // 祈月者 + 摘星者：既是绑定刷新，又与水鬼 / 愚者互斥，而且各占 2 个位置
        SRERole pooler = role("pooler_combo", RoleTeam.KILLER).setOccupiedRoleCount(2);
        SRERole starGatherer = role("star_gatherer_combo", RoleTeam.SHERIFF).setOccupiedRoleCount(2);
        NormalRole waterGhost = role("water_ghost_combo", RoleTeam.NEUTRAL);
        NormalRole theFool = role("the_fool_combo", RoleTeam.NEUTRAL);
        pooler.addOccupationRoleOnce(starGatherer);
        pooler.opposingRoles.add(waterGhost);
        waterGhost.opposingRoles.add(pooler);
        pooler.opposingRoles.add(theFool);

        UUID playerId = UUID.randomUUID();
        Map<UUID, SRERole> forced = new HashMap<>();
        forced.put(playerId, pooler);

        ForcedRolePlanner.ForcedSet set = ForcedRolePlanner.resolve(forced,
                context(pooler, starGatherer, waterGhost, theFool));
        assertEquals(List.of(pooler), set.primaries());
        assertEquals(List.of(starGatherer), set.companions());
        assertEquals(2, set.memberCount());
        assertEquals(2, set.killerSlots(), "祈月者占 2 个杀手位");
        assertEquals(2, set.vigilanteSlots(), "摘星者占 2 个警长位");
        assertTrue(set.opposing().contains(waterGhost));
        assertTrue(set.opposing().contains(theFool));
        assertFalse(set.opposing().contains(starGatherer), "绑定职业不能被当成互斥职业剔除");
    }

    @Test
    void resolveKeepsNavigatorWithItsConductor() {
        NormalRole navigator = role("navigator_resolve", RoleTeam.KILLER);
        NormalRole conductor = role("conductor_resolve", RoleTeam.NEUTRAL);
        navigator.opposingRoles.add(conductor);
        navigator.addOccupationRoleOnce(conductor);

        UUID playerId = UUID.randomUUID();
        Map<UUID, SRERole> forced = new HashMap<>();
        forced.put(playerId, navigator);

        ForcedRolePlanner.ForcedSet set = ForcedRolePlanner.resolve(forced, context(navigator, conductor));
        assertEquals(List.of(navigator), set.primaries());
        assertEquals(List.of(conductor), set.companions(), "迷航者必须带上船长");
        assertTrue(set.opposing().isEmpty(), "船长既在组内就不该再被剔除");
    }

    @Test
    void zeroSlotRoleDoesNotConsumeFactionBudget() {
        // 迷失杀手：占 0 个位置
        SRERole lostKiller = role("lost_killer_resolve", RoleTeam.KILLER).setOccupiedRoleCount(0);

        UUID playerId = UUID.randomUUID();
        Map<UUID, SRERole> forced = new HashMap<>();
        forced.put(playerId, lostKiller);

        ForcedRolePlanner.ForcedSet set = ForcedRolePlanner.resolve(forced, context(lostKiller));
        assertEquals(1, set.memberCount(), "迷失杀手照样要有人扮演");
        assertEquals(0, set.killerSlots(), "迷失杀手不占杀手位");
    }

    @Test
    void multiSlotRoleConsumesItsRealOccupancy() {
        SRERole dio = role("dio_resolve", RoleTeam.KILLER).setOccupiedRoleCount(2);
        NormalRole jojo = role("jojo_resolve", RoleTeam.KILLER);
        dio.addOccupationRoleOnce(jojo);

        UUID playerId = UUID.randomUUID();
        Map<UUID, SRERole> forced = new HashMap<>();
        forced.put(playerId, dio);

        ForcedRolePlanner.ForcedSet set = ForcedRolePlanner.resolve(forced, context(dio, jojo));
        assertEquals(List.of(jojo), set.companions());
        assertEquals(3, set.killerSlots(), "迪奥 2 位 + 乔乔 1 位");
    }

    // ───────────────────────── safe 模式 ─────────────────────────

    @Test
    void safeForcedRoleIsDroppedWhenMapDoesNotAllowIt() {
        NormalRole pooler = role("pooler_safe", RoleTeam.KILLER);

        UUID playerId = UUID.randomUUID();
        Harpymodloader.FORCED_MODDED_ROLE_SAFE.put(playerId, Boolean.TRUE);
        try {
            Map<UUID, SRERole> forced = new HashMap<>();
            forced.put(playerId, pooler);

            ForcedRolePlanner.ForcedSet set = ForcedRolePlanner.resolve(forced,
                    mapContext(member -> !member.equals(pooler), pooler));
            assertTrue(set.primaries().isEmpty(), "地图不满足时强制职业不生效");
            assertTrue(set.companions().isEmpty());
            assertEquals(List.of(pooler), set.dropped());
        } finally {
            Harpymodloader.FORCED_MODDED_ROLE_SAFE.remove(playerId);
        }
    }

    @Test
    void unsafeForcedRoleIgnoresMapRestriction() {
        NormalRole pooler = role("pooler_unsafe", RoleTeam.KILLER);

        UUID playerId = UUID.randomUUID();
        Map<UUID, SRERole> forced = new HashMap<>();
        forced.put(playerId, pooler);

        ForcedRolePlanner.ForcedSet set = ForcedRolePlanner.resolve(forced,
                mapContext(member -> !member.equals(pooler), pooler));
        assertEquals(List.of(pooler), set.primaries(), "unsafe 模式不做前置校验");
        assertTrue(set.dropped().isEmpty());
    }

    @Test
    void safeModeDropsWholeGroupWhenAnyMemberFailsMapCheck() {
        NormalRole pooler = role("pooler_group_safe", RoleTeam.KILLER);
        NormalRole starGatherer = role("star_gatherer_group_safe", RoleTeam.SHERIFF);
        pooler.addOccupationRoleOnce(starGatherer);

        UUID playerId = UUID.randomUUID();
        Harpymodloader.FORCED_MODDED_ROLE_SAFE.put(playerId, Boolean.TRUE);
        try {
            Map<UUID, SRERole> forced = new HashMap<>();
            forced.put(playerId, pooler);

            // 主职业满足条件、绑定职业不满足 → 整组作废
            ForcedRolePlanner.ForcedSet set = ForcedRolePlanner.resolve(forced,
                    mapContext(member -> !member.equals(starGatherer), pooler, starGatherer));
            assertTrue(set.primaries().isEmpty(), "绑定职业不满足地图条件时整组都不生效");
            assertEquals(List.of(pooler), set.dropped());
        } finally {
            Harpymodloader.FORCED_MODDED_ROLE_SAFE.remove(playerId);
        }
    }

    @Test
    void safeLeaderNeedsRecruitableNeutralInSafeMode() {
        NormalRole leader = role("leader", RoleTeam.NEUTRAL);
        assertTrue(ForcedRolePlanner.isLeaderRole(leader));
        assertFalse(ForcedRolePlanner.isSafeApplicable(leader, true, false), "没有可招募中立时领袖不能生效");
        assertTrue(ForcedRolePlanner.isSafeApplicable(leader, true, true));
        assertFalse(ForcedRolePlanner.isSafeApplicable(leader, false, true), "地图不满足时领袖也不能生效");
    }

    @Test
    void safeLeaderIsNeverGivenAFollower() {
        NormalRole leader = role("leader_safe", RoleTeam.NEUTRAL);
        UUID playerId = UUID.randomUUID();
        Harpymodloader.FORCED_MODDED_ROLE_SAFE.put(playerId, Boolean.TRUE);
        try {
            Map<UUID, SRERole> forced = new HashMap<>();
            forced.put(playerId, leader);

            ForcedRolePlanner.ForcedSet set = ForcedRolePlanner.resolve(forced, context(leader));
            assertEquals(List.of(leader), set.primaries());
            assertTrue(set.companions().isEmpty(), "safe 模式不应该给领袖安排追随者");
            assertTrue(set.safePrimaries().contains(leader),
                    "safe 领袖要留给开池后的判定：场上没有可招募中立时整条作废");
        } finally {
            Harpymodloader.FORCED_MODDED_ROLE_SAFE.remove(playerId);
        }
    }

    @Test
    void voidedForcedRolesAreTracked() {
        NormalRole leader = role("leader_voided", RoleTeam.NEUTRAL);
        ForcedRolePlanner.ForcedSet set = ForcedRolePlanner.ForcedSet.empty();
        assertFalse(set.isVoided(leader));
        set.markVoided(leader);
        assertTrue(set.isVoided(leader));
        assertEquals(List.of(leader), set.voided());
    }

    @Test
    void safeFlagIsStoredPerPlayer() {
        UUID playerId = UUID.randomUUID();
        assertFalse(Harpymodloader.isForcedRoleSafe(playerId));
        Harpymodloader.FORCED_MODDED_ROLE_SAFE.put(playerId, Boolean.TRUE);
        try {
            assertTrue(Harpymodloader.isForcedRoleSafe(playerId));
        } finally {
            Harpymodloader.FORCED_MODDED_ROLE_SAFE.remove(playerId);
        }
        assertFalse(Harpymodloader.isForcedRoleSafe(playerId));
    }

    @Test
    void emptyForcedSetHasNoMembers() {
        ForcedRolePlanner.ForcedSet set = ForcedRolePlanner.resolve(new HashMap<>(), context());
        assertEquals(0, set.memberCount());
        assertTrue(set.members().isEmpty());
        assertTrue(set.opposing().isEmpty());
        assertEquals(new ArrayList<>(), set.primaries());
    }
    // ───────────────────────── 地图 forcedRoles 的人数门槛 ─────────────────────────

    @Test
    void mapForcedRoleRespectsMinPlayerCountOfBindings() {
        NormalRole sackGhost = role("ma_chen_xu", RoleTeam.KILLER);
        NormalRole guestGhost = role("guest_ghost", RoleTeam.CIVILIAN);
        sackGhost.addOccupationRoleOnce(guestGhost);
        sackGhost.setDefaultEnableNeededPlayerCount(18);

        assertFalse(ForcedRolePlanner.isPlayerCountAllowed(sackGhost, 17), "布袋鬼至少要 18 人");
        assertTrue(ForcedRolePlanner.isPlayerCountAllowed(sackGhost, 18));

        // 绑定生成的职业人数不够时，整条强制职业都算不满足
        guestGhost.setDefaultEnableNeededPlayerCount(20);
        assertFalse(ForcedRolePlanner.isPlayerCountAllowed(sackGhost, 18));
        assertTrue(ForcedRolePlanner.isPlayerCountAllowed(sackGhost, 20));
    }

    @Test
    void mapForcedRoleRespectsMaxPlayerCount() {
        NormalRole capped = role("capped_role", RoleTeam.KILLER);
        assertTrue(ForcedRolePlanner.isPlayerCountAllowed(capped, 100), "未设置人数限制时不做判定");
        capped.setDefaultEnableMaxPlayerCount(18);
        assertTrue(ForcedRolePlanner.isPlayerCountAllowed(capped, 18));
        assertFalse(ForcedRolePlanner.isPlayerCountAllowed(capped, 19));
    }

}
