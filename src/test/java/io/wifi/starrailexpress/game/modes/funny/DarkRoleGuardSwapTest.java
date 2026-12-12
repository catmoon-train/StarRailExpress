package io.wifi.starrailexpress.game.modes.funny;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class DarkRoleGuardSwapTest {

    private static final UUID G1 = UUID.fromString("00000000-0000-0000-0000-000000000101");
    private static final UUID G2 = UUID.fromString("00000000-0000-0000-0000-000000000102");
    private static final UUID C1 = UUID.fromString("00000000-0000-0000-0000-000000000201");
    private static final UUID C2 = UUID.fromString("00000000-0000-0000-0000-000000000202");
    private static final UUID K1 = UUID.fromString("00000000-0000-0000-0000-000000000301");
    private static final UUID N1 = UUID.fromString("00000000-0000-0000-0000-000000000401");

    private static NormalRole makeRole(String path, RoleTeam team) {
        return new NormalRole(
                ResourceLocation.fromNamespaceAndPath("test", path),
                0xFFFFFF,
                team,
                SRERole.MoodType.REAL,
                200,
                false);
    }

    @Test
    void killerFollowingGuardSwapsWithNonVigilanteInnocentNeverAnotherVigilante() {
        SRERole guardRole1 = makeRole("guard_1", RoleTeam.SHERIFF);
        SRERole guardRole2 = makeRole("guard_2", RoleTeam.SHERIFF);
        SRERole civRole = makeRole("civ_1", RoleTeam.CIVILIAN);
        SRERole killerRole = makeRole("killer_1", RoleTeam.KILLER);

        Map<UUID, SRERole> assigned = new LinkedHashMap<>();
        assigned.put(G1, guardRole1);
        assigned.put(G2, guardRole2);
        assigned.put(C1, civRole);
        assigned.put(K1, killerRole);

        // G1 选了 K1（随狼获胜）；G2（另一个警卫）选了 C1（随好人获胜）；C1 选了 G2（随好人获胜）
        Map<UUID, UUID> targets = new LinkedHashMap<>();
        targets.put(G1, K1);
        targets.put(G2, C1);
        targets.put(C1, G2);
        targets.put(K1, K1);

        SREDarkRoleGameMode.swapKillerFollowingGuards(
                assigned, targets, List.of(G1, G2, C1, K1), new Random(42L));

        // G1 只能和 C1（非警卫好人）互换，绝不能和 G2 互换
        assertEquals(civRole, assigned.get(G1));
        assertEquals(guardRole1, assigned.get(C1));
        assertEquals(guardRole2, assigned.get(G2));
        assertEquals(killerRole, assigned.get(K1));
        assertTrue(assigned.get(G1).winWithInnocent());
        assertTrue(assigned.get(C1).winWithInnocent());
    }

    @Test
    void multipleGuardsSwapWithoutReusingSameInnocentPartner() {
        SRERole guard1 = makeRole("m_guard_1", RoleTeam.SHERIFF);
        SRERole guard2 = makeRole("m_guard_2", RoleTeam.SHERIFF);
        SRERole civ1 = makeRole("m_civ_1", RoleTeam.CIVILIAN);
        SRERole civ2 = makeRole("m_civ_2", RoleTeam.CIVILIAN);
        SRERole killer = makeRole("m_killer", RoleTeam.KILLER);

        // 两个警卫都跟随杀手，但只有 C1 跟随好人（C2 跟随杀手）
        Map<UUID, SRERole> assigned = new LinkedHashMap<>();
        assigned.put(G1, guard1);
        assigned.put(G2, guard2);
        assigned.put(C1, civ1);
        assigned.put(C2, civ2);
        assigned.put(K1, killer);

        Map<UUID, UUID> targets = new LinkedHashMap<>();
        targets.put(G1, K1);
        targets.put(G2, K1);
        targets.put(C1, C2);
        targets.put(C2, K1);
        targets.put(K1, K1);

        SREDarkRoleGameMode.swapKillerFollowingGuards(
                assigned, targets, List.of(G1, G2, C1, C2, K1), new Random(7L));

        // 只有一个合格好人 C1：仅 1 个警卫能换到 civ1，C1 拿到其中一个警卫职业，另一名警卫不重复夺取 C1
        int guardsNowCivilian = (assigned.get(G1).equals(civ1) ? 1 : 0) + (assigned.get(G2).equals(civ1) ? 1 : 0);
        assertEquals(1, guardsNowCivilian);
        assertTrue(assigned.get(C1).isVigilanteTeam());
        assertEquals(civ2, assigned.get(C2));
    }

    @Test
    void guardFollowingInnocentOrNeutralIsNotSwappedAndAssignedReflectsTargetRole() {
        SRERole guardRole = makeRole("s_guard", RoleTeam.SHERIFF);
        SRERole civRole = makeRole("s_civ", RoleTeam.CIVILIAN);
        SRERole neutralRole = makeRole("s_neutral", RoleTeam.NEUTRAL_INDEPENDENT_WIN);

        Map<UUID, SRERole> assigned = new LinkedHashMap<>();
        assigned.put(G1, guardRole);
        assigned.put(C1, civRole);
        assigned.put(N1, neutralRole);

        Map<UUID, UUID> targets = new LinkedHashMap<>();
        targets.put(G1, N1); // 随中立获胜，不应触发互换
        targets.put(C1, C1);
        targets.put(N1, G1);

        SREDarkRoleGameMode.swapKillerFollowingGuards(
                assigned, targets, List.of(G1, C1, N1), new Random(19L));

        assertEquals(guardRole, assigned.get(G1));
        assertEquals(civRole, assigned.get(C1));
        assertEquals(neutralRole, assigned.get(N1));
    }
}
