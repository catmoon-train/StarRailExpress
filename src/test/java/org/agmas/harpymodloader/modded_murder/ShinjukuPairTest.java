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
import org.agmas.noellesroles.game.roles.shinjuku.GojoRole;
import org.agmas.noellesroles.game.roles.shinjuku.SukunaRole;
import org.agmas.noellesroles.utils.TestRoleHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ShinjukuPairTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private final SRERole sukuna = new SukunaRole(id("sukuna"));
    // 不加载 TMMRoles：其静态注册依赖 Fabric 配置目录。补位职业也由测试池提供。
    private final SRERole gojo = new GojoRole(id("gojo"), 200);
    private final SRERole blades = role("rival_blades", RoleTeam.NEUTRAL_SPECIAL);
    private final SRERole killer = role("killer", RoleTeam.KILLER);
    private final SRERole sheriff = role("sheriff", RoleTeam.SHERIFF);
    private final SRERole civilian = role("civilian", RoleTeam.CIVILIAN);

    @BeforeEach
    void bind() {
        sukuna.addOccupationRoleOnce(gojo);
        gojo.addOccupationRoleOnce(sukuna);
        blades.addOccupationRoleOnce(blades);
        sukuna.addTwoWayOpposingRole(blades);
        gojo.addTwoWayOpposingRole(blades);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("sretest", path);
    }

    private static SRERole role(String path, RoleTeam team) {
        return new NormalRole(id(path), 0xFFFFFF, team, SRERole.MoodType.REAL, 200, false);
    }

    private static RoleAssignmentPool pool(SRERole... roles) {
        Map<SRERole, Float> weights = new HashMap<>();
        Map<ResourceLocation, Integer> counts = new HashMap<>();
        for (var role : roles) {
            weights.put(role, 1f);
            counts.merge(role.identifier(), 1, Integer::sum);
        }
        return new RoleAssignmentPool("Test", new WeightedUtil<>(weights), counts, false);
    }

    private static List<RoleInstance> instances(SRERole... roles) {
        return Arrays.stream(roles).map(r -> new RoleInstance(UUID.randomUUID(), r)).toList();
    }

    private ForcedRolePlanner.ForcedSet force(SRERole... roles) {
        var entries = new LinkedHashMap<UUID, SRERole>();
        for (var role : roles) entries.put(UUID.randomUUID(), role);
        return ForcedRolePlanner.resolve(entries,
                new ForcedRolePlanner.Context(null, null, 12, List.of(sukuna, gojo, blades), r -> true));
    }

    private List<SRERole> draw(int killers, int sheriffs, RoleAssignmentPool k, RoleAssignmentPool s,
            ForcedRolePlanner.ForcedSet forced) {
        var civilians = pool(Collections.nCopies(12, civilian).toArray(SRERole[]::new));
        return SREMurderGameMode.getAllRoles(killers, sheriffs, 0, 12, forced.memberCount(), k, pool(), s,
                civilians, true, forced).stream().map(RoleInstance::role).toList();
    }

    @Test
    void naturalPairUsesExactlyOneSeatPerTeamEvenWithRaisedMaxima() {
        assertTrue(RoleTeam.KILLER.matches(sukuna) && RoleTeam.SHERIFF.matches(gojo));
        assertTrue(TestRoleHelper.isTestRole(sukuna) && TestRoleHelper.isTestRole(gojo));
        assertNotNull(sukuna.getRoleDataFunc());
        assertNotNull(gojo.getRoleDataFunc());
        var roles = draw(2, 2, pool(sukuna, sukuna, killer), pool(gojo, gojo, sheriff), ForcedRolePlanner.ForcedSet.empty());
        assertEquals(12, roles.size());
        for (var role : List.of(sukuna, gojo, killer, sheriff)) assertEquals(1, Collections.frequency(roles, role));
        assertEquals(8, Collections.frequency(roles, civilian));
    }

    @Test
    void eitherSideCanStartTheBindingAndExpansionDoesNotChargeTwice() {
        for (var roster : List.of(instances(sukuna, sheriff, civilian), instances(killer, gojo, civilian))) {
            var paired = RoleAssignmentManager.removeOpposingJobs(roster, pool(sukuna), pool(), pool(gojo), pool(), false, 1);
            var expanded = RoleAssignmentManager.expandWithCompanionRoles(paired);
            assertEquals(List.of(sukuna, gojo, civilian), expanded.stream().map(RoleInstance::role).toList());
        }
    }

    @Test
    void mapForcingOneMemberDrawsBothButDoesNotCreateAMissingSeat() {
        for (var selected : List.of(sukuna, gojo)) {
            Harpymodloader.MAP_FORCED_ROLES.add(selected.identifier());
            try {
                var roles = draw(1, 1, pool(killer, sukuna), pool(sheriff, gojo), ForcedRolePlanner.ForcedSet.empty());
                assertTrue(roles.containsAll(List.of(sukuna, gojo)));
                assertEquals(10, Collections.frequency(roles, civilian));
                roles = draw(1, 0, pool(killer, sukuna), pool(sheriff, gojo), ForcedRolePlanner.ForcedSet.empty());
                assertEquals(1, Collections.frequency(roles, killer));
                assertEquals(11, Collections.frequency(roles, civilian));
                roles = draw(0, 1, pool(killer, sukuna), pool(sheriff, gojo), ForcedRolePlanner.ForcedSet.empty());
                assertEquals(1, Collections.frequency(roles, sheriff));
                assertEquals(11, Collections.frequency(roles, civilian));
            } finally {
                Harpymodloader.MAP_FORCED_ROLES.remove(selected.identifier());
            }
        }
    }

    @Test
    void missingOrProtectedSeatsAndDisabledPartnersCannotDisplaceCivilians() {
        for (var only : List.of(sukuna, gojo)) {
            var result = ShinjukuPair.complete(instances(only, civilian), pool(killer, sukuna), pool(sheriff, gojo), Set.of());
            assertEquals(List.of(only == sukuna ? killer : sheriff, civilian), result.stream().map(RoleInstance::role).toList());
        }
        var protectedRole = instances(sukuna, sheriff, civilian);
        var blocked = ShinjukuPair.complete(protectedRole, pool(killer), pool(gojo), Set.of(sheriff.identifier()));
        assertEquals(List.of(killer, sheriff, civilian), blocked.stream().map(RoleInstance::role).toList());
        var disabled = ShinjukuPair.complete(protectedRole, pool(killer), pool(), Set.of());
        assertEquals(List.of(killer, sheriff, civilian), disabled.stream().map(RoleInstance::role).toList());
        for (int slots : List.of(0, 2)) {
            var reserved = instances(sukuna, sheriff.setOccupiedRoleCount(slots), civilian);
            assertFalse(ShinjukuPair.complete(reserved, pool(killer), pool(gojo), Set.of()).stream()
                    .anyMatch(instance -> ShinjukuPair.member(instance.role())));
        }
    }

    @Test
    void anotherBindingAlreadyReservingBothSheriffSeatsTakesPrecedence() {
        var pooler = role("pooler", RoleTeam.KILLER);
        var gatherer = role("star_gatherer", RoleTeam.SHERIFF).setOccupiedRoleCount(2);
        pooler.addOccupationRoleOnce(gatherer);
        var roster = instances(sukuna, pooler, sheriff, sheriff, civilian);
        var result = ShinjukuPair.complete(roster, pool(killer), pool(gojo), Set.of());
        assertEquals(List.of(killer, pooler, sheriff, sheriff, civilian), result.stream().map(RoleInstance::role).toList());
    }

    @Test
    void forcingEitherOrBothConsumesOnePairAndNoExtraDraw() {
        for (SRERole forced : List.of(sukuna, gojo)) {
            var plan = force(forced);
            SRERole partner = forced == sukuna ? gojo : sukuna;
            assertEquals(List.of(forced), plan.primaries());
            assertEquals(List.of(partner), plan.companions());
            assertEquals(1, plan.killerSlots());
            assertEquals(1, plan.vigilanteSlots());
            assertTrue(plan.opposing().contains(blades));
            var roles = draw(1, 1, pool(sukuna, sukuna, killer), pool(gojo, gojo, sheriff), plan);
            assertEquals(11, roles.size());
            assertEquals(8, Collections.frequency(roles, civilian));
            assertEquals(1, Collections.frequency(roles, partner));
            assertFalse(roles.contains(forced));
        }
        var both = force(gojo, sukuna, gojo);
        assertEquals(2, both.applied().size());
        assertTrue(both.companions().isEmpty());
        assertEquals(List.of(gojo), both.dropped());
        assertEquals(1, both.killerSlots());
        assertEquals(1, both.vigilanteSlots());
    }

    @Test
    void exhaustedForcedSlotsAndRivalBladesRejectTheWholePairInEitherOrder() {
        var fullKiller = role("double_killer", RoleTeam.KILLER).setOccupiedRoleCount(2);
        var fullSheriff = role("double_sheriff", RoleTeam.SHERIFF).setOccupiedRoleCount(2);
        for (var other : List.of(fullKiller, fullSheriff, blades)) {
            for (var plan : List.of(force(other, gojo), force(sukuna, other), force(gojo, other, sukuna))) {
                assertFalse(plan.members().stream().anyMatch(ShinjukuPair::member));
                assertEquals(List.of(other), plan.primaries());
            }
        }
        assertTrue(force(blades).opposing().containsAll(List.of(sukuna, gojo)));
        assertTrue(RoleAssignmentManager.conflictsWithExisting(sukuna, List.of(blades)));
        assertTrue(RoleAssignmentManager.conflictsWithExisting(blades, List.of(gojo)));
        var roster = ShinjukuPair.complete(instances(sukuna, gojo, blades, civilian), pool(killer), pool(sheriff), Set.of());
        assertEquals(List.of(killer, sheriff, blades, civilian), roster.stream().map(RoleInstance::role).toList());
    }

    @Test
    void safeForceValidatesBothMembers() {
        UUID player = UUID.randomUUID();
        Harpymodloader.FORCED_MODDED_ROLE_SAFE.put(player, true);
        try {
            var plan = ForcedRolePlanner.resolve(Map.of(player, gojo),
                    new ForcedRolePlanner.Context(null, null, 12, List.of(sukuna, gojo), r -> r != sukuna));
            assertTrue(plan.applied().isEmpty());
            assertEquals(0, plan.memberCount());
            assertEquals(List.of(gojo), plan.dropped());
        } finally {
            Harpymodloader.FORCED_MODDED_ROLE_SAFE.remove(player);
        }
    }
}
