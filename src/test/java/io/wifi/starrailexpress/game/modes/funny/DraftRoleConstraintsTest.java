package io.wifi.starrailexpress.game.modes.funny;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.modes.funny.draft.DraftRoleConstraints;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class DraftRoleConstraintsTest {

    private static NormalRole role(String path, RoleTeam team) {
        return new NormalRole(
                ResourceLocation.fromNamespaceAndPath("test", path),
                0xFFFFFF,
                team,
                SRERole.MoodType.REAL,
                200,
                false);
    }

    @Test
    void primaryEligibilityRejectsLinkedMultiSlotNonAutoResetAndNonRandomRoles() {
        SRERole clean = role("dp_clean", RoleTeam.CIVILIAN);
        assertTrue(DraftRoleConstraints.isPrimaryEligibleForDualPocket(clean));

        SRERole nonRandom = role("dp_non_rand", RoleTeam.CIVILIAN).setCanBeRandomedByOtherRoles(false);
        assertFalse(DraftRoleConstraints.isPrimaryEligibleForDualPocket(nonRandom));

        SRERole nonAutoReset = role("dp_non_reset", RoleTeam.CIVILIAN).setAutoReset(false);
        assertFalse(DraftRoleConstraints.isPrimaryEligibleForDualPocket(nonAutoReset));

        SRERole multiSlot = role("dp_multi_slot", RoleTeam.SHERIFF).setOccupiedRoleCount(2);
        assertFalse(DraftRoleConstraints.isPrimaryEligibleForDualPocket(multiSlot));

        SRERole otherMode = role("dp_other_mode", RoleTeam.CIVILIAN).setOtherModeRole(true);
        assertFalse(DraftRoleConstraints.isPrimaryEligibleForDualPocket(otherMode));

        SRERole mainLinked = role("dp_linked_main", RoleTeam.KILLER);
        SRERole compLinked = role("dp_linked_comp", RoleTeam.CIVILIAN);
        mainLinked.addOccupationRoleOnce(compLinked);
        assertFalse(DraftRoleConstraints.isPrimaryEligibleForDualPocket(mainLinked));
        assertFalse(DraftRoleConstraints.isPrimaryEligibleForDualPocket(compLinked));
    }

    @Test
    void backupCandidateRespectsFactionOpposingLinkedAndMaxCountCaps() {
        SRERole primary = role("bk_primary", RoleTeam.CIVILIAN);
        SRERole goodBackup = role("bk_good", RoleTeam.CIVILIAN);
        SRERole killerSameDisabled = role("bk_killer", RoleTeam.KILLER);
        SRERole opposingWithActive = role("bk_opposing_active", RoleTeam.CIVILIAN);
        SRERole activeOther = role("bk_active_other", RoleTeam.SHERIFF);
        activeOther.opposingRoles.add(opposingWithActive);

        SRERole opposingWithReserved = role("bk_opposing_res", RoleTeam.CIVILIAN);
        SRERole reservedOne = role("bk_reserved_one", RoleTeam.CIVILIAN);
        opposingWithReserved.opposingRoles.add(reservedOne);

        SRERole linkedComp = role("bk_linked_c", RoleTeam.CIVILIAN);
        SRERole linkedRole = role("bk_linked", RoleTeam.CIVILIAN);
        linkedRole.addOccupationRoleOnce(linkedComp);

        SRERole limitedMax1 = role("bk_max1", RoleTeam.CIVILIAN);
        limitedMax1.setDefaultMax(1);
        SRERole mapEnabledZeroMax = role("bk_map_en", RoleTeam.CIVILIAN);
        mapEnabledZeroMax.setDefaultMax(1);

        Map<ResourceLocation, Integer> roleMax = new HashMap<>();
        roleMax.put(limitedMax1.identifier(), 1);
        roleMax.put(mapEnabledZeroMax.identifier(), 0);
        Set<ResourceLocation> mapEnabled = Set.of(mapEnabledZeroMax.identifier());

        List<SRERole> activeRoster = List.of(primary, activeOther, limitedMax1);
        List<SRERole> reserved = List.of(reservedOne);

        assertTrue(DraftRoleConstraints.isBackupCandidateCompatible(
                goodBackup, primary, activeRoster, reserved, roleMax, mapEnabled));
        assertFalse(DraftRoleConstraints.isBackupCandidateCompatible(
                primary, primary, activeRoster, reserved, roleMax, mapEnabled));
        assertFalse(DraftRoleConstraints.isBackupCandidateCompatible(
                killerSameDisabled, primary, activeRoster, reserved, roleMax, mapEnabled));
        assertFalse(DraftRoleConstraints.isBackupCandidateCompatible(
                opposingWithActive, primary, activeRoster, reserved, roleMax, mapEnabled));
        assertFalse(DraftRoleConstraints.isBackupCandidateCompatible(
                opposingWithReserved, primary, activeRoster, reserved, roleMax, mapEnabled));
        assertFalse(DraftRoleConstraints.isBackupCandidateCompatible(
                linkedRole, primary, activeRoster, reserved, roleMax, mapEnabled));
        assertFalse(DraftRoleConstraints.isBackupCandidateCompatible(
                limitedMax1, primary, activeRoster, reserved, roleMax, mapEnabled));
        assertTrue(DraftRoleConstraints.isBackupCandidateCompatible(
                mapEnabledZeroMax, primary, activeRoster, reserved, roleMax, mapEnabled));
    }

    @Test
    void hasIncompatibleCompanionDetectsBannedAndCyclicCompanions() {
        SRERole a = role("cyc_a", RoleTeam.KILLER);
        SRERole b = role("cyc_b", RoleTeam.CIVILIAN);
        SRERole c = role("cyc_c", RoleTeam.CIVILIAN);
        a.addOccupationRoleOnce(b);
        b.addOccupationRoleOnce(c);
        c.addOccupationRoleOnce(a);

        assertFalse(DraftRoleConstraints.hasIncompatibleCompanion(a, r -> true));
        assertTrue(DraftRoleConstraints.hasIncompatibleCompanion(a, r -> !r.equals(c)));

        SRERole conflictComp = role("comp_conflict", RoleTeam.CIVILIAN);
        a.opposingRoles.add(conflictComp);
        b.addOccupationRoleOnce(conflictComp);
        assertTrue(DraftRoleConstraints.hasIncompatibleCompanion(a, r -> true));
    }

    @Test
    void sanitizePostExpandPoolDropsBannedDisallowedAndOpposingRoles() {
        SRERole r1 = role("san_1", RoleTeam.KILLER);
        SRERole r2OpposesR1 = role("san_2", RoleTeam.CIVILIAN);
        r1.opposingRoles.add(r2OpposesR1);
        SRERole r3Banned = role("san_3", RoleTeam.CIVILIAN);
        SRERole r4Disallowed = role("san_4", RoleTeam.SHERIFF);
        SRERole r5Clean = role("san_5", RoleTeam.CIVILIAN);

        List<RoleInstance> pool = List.of(
                new RoleInstance(UUID.randomUUID(), r1),
                new RoleInstance(UUID.randomUUID(), r2OpposesR1),
                new RoleInstance(UUID.randomUUID(), r3Banned),
                new RoleInstance(UUID.randomUUID(), r4Disallowed),
                new RoleInstance(UUID.randomUUID(), r5Clean));

        List<RoleInstance> result = DraftRoleConstraints.sanitizePostExpandPool(
                pool,
                Set.of(r3Banned.identifier()),
                r -> !r.equals(r4Disallowed));

        assertEquals(List.of(r1, r5Clean), result.stream().map(RoleInstance::role).toList());
    }
}
