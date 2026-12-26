package io.wifi.starrailexpress.backpack;

import io.wifi.starrailexpress.api.LooseEndRole;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.modes.funny.volunteer.VolunteerOpenDraftState;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.minecraft.resources.ResourceLocation;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentManager;
import org.agmas.noellesroles.game.roles.special.variant_loose_end.VariantLooseEndRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CustomCardFilterAndVolunteerTest {

    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000a11c");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-000000000b0b");

    @AfterEach
    void cleanup() {
        FactionCardForcing.clearAll();
    }

    private static NormalRole makeNormalRole(String path) {
        return new NormalRole(
                ResourceLocation.fromNamespaceAndPath("test", path),
                0xFFFFFF,
                true,
                false,
                SRERole.MoodType.REAL,
                200,
                false);
    }

    // ==================== 职业池过滤规则 ====================

    @Test
    void structuralFilterRejectsUnselectableRolesAndKeepsNormalRoles() {
        assertFalse(BackpackManager.isStructurallySelectable(null));

        NormalRole normal = makeNormalRole("normal_role");
        normal.setDefaultMax(1);
        assertTrue(BackpackManager.isStructurallySelectable(normal));

        // 关键回归护栏：-1 表示“未覆盖默认配置”，绝不是 0，必须保持可选！
        NormalRole unsetMaxAndChance = makeNormalRole("unset_max_chance");
        unsetMaxAndChance.setDefaultMax(-1);
        unsetMaxAndChance.setDefaultEnableChance(-1);
        assertTrue(BackpackManager.isStructurallySelectable(unsetMaxAndChance));

        // defaultMax = 0（如 cat_killer、伴生职业 doctor/firefighter/locksmith/nurse/pilot/diver 等）必须排除
        NormalRole zeroMax = makeNormalRole("zero_max");
        zeroMax.setDefaultMax(0);
        assertFalse(BackpackManager.isStructurallySelectable(zeroMax));

        // defaultEnableChance = 0（只能通过特定机制转化，不自然刷出）必须排除
        NormalRole zeroChance = makeNormalRole("zero_chance");
        zeroChance.setDefaultEnableChance(0);
        assertFalse(BackpackManager.isStructurallySelectable(zeroChance));

        // 其它模式职业必须排除
        NormalRole otherMode = makeNormalRole("other_mode");
        otherMode.setOtherModeRole(true);
        assertFalse(BackpackManager.isStructurallySelectable(otherMode));

        // 事件中立职业必须排除
        NormalRole eventNeutral = makeNormalRole("event_neutral");
        eventNeutral.setEventNeutral(true);
        assertFalse(BackpackManager.isStructurallySelectable(eventNeutral));

        // 亡命徒及变种亡命徒必须排除
        LooseEndRole looseEnd = new LooseEndRole(
                ResourceLocation.fromNamespaceAndPath("test", "loose_end"),
                0x9F0000, false, false, SRERole.MoodType.NONE, -1, false);
        assertFalse(BackpackManager.isStructurallySelectable(looseEnd));

        VariantLooseEndRole variantLooseEnd = new VariantLooseEndRole(
                ResourceLocation.fromNamespaceAndPath("test", "variant_loose_end"),
                0xAA0000, false, false, SRERole.MoodType.NONE, -1, false) {
        };
        assertFalse(BackpackManager.isStructurallySelectable(variantLooseEnd));
    }

    @Test
    void priorityDrawRespectsCountsAndOccupiedSlotsWithoutRandomMisses() throws Exception {
        NormalRole wanted = makeNormalRole("card_priority");
        NormalRole ordinary = makeNormalRole("ordinary");
        NormalRole oversized = makeNormalRole("oversized");
        oversized.setOccupiedRoleCount(2);
        var weights = new org.agmas.harpymodloader.WeightedUtil<>(java.util.Map.<SRERole, Float>of(
                wanted, 0.001f, ordinary, 1000f, oversized, 1000f));
        var counts = new java.util.HashMap<>(java.util.Map.of(wanted.identifier(), 1,
                ordinary.identifier(), 2, oversized.identifier(), 1));
        var ctor = org.agmas.harpymodloader.modded_murder.RoleAssignmentPool.class.getDeclaredConstructor(
                String.class, org.agmas.harpymodloader.WeightedUtil.class, java.util.Map.class, boolean.class);
        ctor.setAccessible(true);
        var pool = ctor.newInstance("test", weights, counts, false);
        var field = pool.getClass().getDeclaredField("cardRequests");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var requests = (java.util.Map<ResourceLocation, Integer>) field.get(pool);
        requests.put(oversized.identifier(), 1);
        requests.put(wanted.identifier(), 2);
        assertEquals(List.of(wanted), pool.selectRoles(1));
        assertEquals(0, counts.get(wanted.identifier()));
        assertEquals(List.of(ordinary), pool.selectRoles(1));
        assertEquals(List.of(oversized), pool.selectRoles(2));
    }

    @Test
    void cardTargetNeedsCompanionsAndRejectsOppositionInEitherDirection() {
        NormalRole wanted = makeNormalRole("wanted");
        NormalRole companion = makeNormalRole("companion");
        NormalRole opposing = makeNormalRole("opposing");
        wanted.addOccupationRole(companion);
        assertFalse(FactionCardForcing.hasLegalRoleRelations(wanted, List.of(wanted)));
        assertTrue(FactionCardForcing.hasLegalRoleRelations(wanted, List.of(wanted, companion)));
        opposing.opposingRoles.add(wanted);
        assertFalse(FactionCardForcing.hasLegalRoleRelations(wanted, List.of(wanted, companion, opposing)));
        opposing.opposingRoles.clear();
        companion.opposingRoles.add(opposing);
        assertFalse(FactionCardForcing.hasLegalRoleRelations(wanted, List.of(wanted, companion, opposing)));
        companion.opposingRoles.clear();
        wanted.addOccupationRole(wanted);
        assertFalse(FactionCardForcing.hasLegalRoleRelations(wanted, List.of(wanted, companion)));
        assertTrue(FactionCardForcing.hasLegalRoleRelations(wanted, List.of(wanted, wanted, companion)));
    }

    // ==================== 海选模式（VolunteerOpenDraftState）适配 ====================

    @Test
    void volunteerDraftAutoSelectsCustomTargetHighlightsItAndAutoPicksWhenPresent() {
        NormalRole detective = makeNormalRole("detective");
        detective.setHiddenForRoleRotation(true);
        NormalRole chef = makeNormalRole("chef");

        FactionCardForcing.registerRole(ALICE, FactionCardType.CUSTOM, detective);

        List<RoleInstance> pool = List.of(
                new RoleInstance(UUID.randomUUID(), chef),
                new RoleInstance(UUID.randomUUID(), detective));
        VolunteerOpenDraftState state = VolunteerOpenDraftState.createForTest(List.of(ALICE, BOB), pool);

        // 一阶段自动填入志愿并定位到池中下标 1
        assertEquals("test:detective", state.volunteerRoleIds.get(ALICE));
        assertEquals(1, state.volunteerPoolIndex.get(ALICE));
        // 仅对卡主自己明文高亮揭示（即使该职业设置了 isHiddenForRoleRotation）
        assertEquals("test:detective", state.visibleRolesFor(ALICE).get(1));
        assertTrue(state.highlightedRevealsFor(ALICE).contains(1));
        assertFalse(state.hiddenVisibleFor(ALICE).contains(1));
        assertFalse(state.visibleRolesFor(BOB).containsKey(1));

        // 轮到 ALICE 时，池子里仍有该职业 -> 自动锁定下标 1
        int pickedIndex = state.resolveAutoPickForCustomCard(ALICE);
        assertEquals(1, pickedIndex);
        assertEquals(1, state.pickIndexOf(ALICE));
        assertEquals(ALICE, state.pickedBy[1]);
    }

    @Test
    void volunteerDraftReturnsMinusOneWhenCustomTargetMissingOrAlreadyTaken() {
        NormalRole targetRole = makeNormalRole("absent_role");
        NormalRole otherRole = makeNormalRole("other_role");
        NormalRole chef = makeNormalRole("chef");

        FactionCardForcing.registerRole(ALICE, FactionCardType.CUSTOM, targetRole);

        // 场景 A：海选池根本没有目标职业
        VolunteerOpenDraftState missingState = VolunteerOpenDraftState.createForTest(
                List.of(ALICE, BOB),
                List.of(new RoleInstance(UUID.randomUUID(), otherRole), new RoleInstance(UUID.randomUUID(), chef)));
        assertEquals(-1, missingState.indexOfUnpickedRole(targetRole));
        assertEquals(-1, missingState.resolveAutoPickForCustomCard(ALICE));
        assertEquals(-1, missingState.pickIndexOf(ALICE));

        // 场景 B：目标职业存在但已经被别人先挑走了
        VolunteerOpenDraftState takenState = VolunteerOpenDraftState.createForTest(
                List.of(BOB, ALICE),
                List.of(new RoleInstance(UUID.randomUUID(), targetRole), new RoleInstance(UUID.randomUUID(), chef)));
        takenState.pickedBy[0] = BOB;
        takenState.picks.put(BOB, 0);
        assertEquals(-1, takenState.indexOfUnpickedRole(targetRole));
        assertEquals(-1, takenState.resolveAutoPickForCustomCard(ALICE));
        assertEquals(-1, takenState.pickIndexOf(ALICE));
    }

    @Test
    void volunteerDraftReservesCustomTargetBeforeOpenPicksSoOthersCannotSnatchIt() {
        NormalRole detective = makeNormalRole("detective");
        NormalRole chef = makeNormalRole("chef");

        FactionCardForcing.registerRole(ALICE, FactionCardType.CUSTOM, detective);

        List<RoleInstance> pool = List.of(
                new RoleInstance(UUID.randomUUID(), chef),
                new RoleInstance(UUID.randomUUID(), detective));
        VolunteerOpenDraftState state = VolunteerOpenDraftState.createForTest(List.of(BOB, ALICE), pool);
        state.reserveCustomCardsForTest();

        assertEquals(1, state.pickIndexOf(ALICE));
        assertEquals(ALICE, state.pickedBy[1]);
        assertEquals(-1, state.indexOfUnpickedRole(detective));
    }

    @Test
    void volunteerDraftForceFillPreservesCustomTargetBeforeRandomFill() {
        NormalRole detective = makeNormalRole("detective");
        NormalRole chef = makeNormalRole("chef");

        FactionCardForcing.registerRole(ALICE, FactionCardType.CUSTOM, detective);

        List<RoleInstance> pool = List.of(
                new RoleInstance(UUID.randomUUID(), chef),
                new RoleInstance(UUID.randomUUID(), detective));
        VolunteerOpenDraftState state = VolunteerOpenDraftState.createForTest(List.of(BOB, ALICE), pool);
        state.forceFillRemaining();

        assertEquals(1, state.pickIndexOf(ALICE));
        assertEquals(0, state.pickIndexOf(BOB));
        assertEquals(VolunteerOpenDraftState.Phase.CONFIRM, state.phase);
    }

    @Test
    void companionExpansionProtectsRequestedRolesOverOrdinaryRoles() {
        NormalRole main = makeNormalRole("main_with_companion");
        NormalRole companion = makeNormalRole("companion_slot");
        NormalRole protectedTarget = makeNormalRole("protected_target");
        NormalRole ordinary = makeNormalRole("ordinary_slot");
        main.addOccupationRole(companion);

        List<RoleInstance> list = new ArrayList<>(List.of(
                new RoleInstance(UUID.randomUUID(), main),
                new RoleInstance(UUID.randomUUID(), protectedTarget),
                new RoleInstance(UUID.randomUUID(), ordinary)));

        List<RoleInstance> expanded = RoleAssignmentManager.expandWithCompanionRoles(
                list, Set.of(protectedTarget.identifier()));
        List<SRERole> roles = expanded.stream().map(RoleInstance::role).toList();

        assertTrue(roles.contains(protectedTarget));
        assertTrue(roles.contains(companion));
        assertFalse(roles.contains(ordinary));
    }

    @Test
    void opposingRoleRemovalKeepsEarlierProtectedRoleOnOneWayDeclaration() {
        NormalRole protectedRole = makeNormalRole("protected_first");
        NormalRole laterOpposing = makeNormalRole("later_opposing");
        laterOpposing.opposingRoles.add(protectedRole);

        List<RoleInstance> result = RoleAssignmentManager.removeOpposingJobs(
                List.of(
                        new RoleInstance(UUID.randomUUID(), protectedRole),
                        new RoleInstance(UUID.randomUUID(), laterOpposing)),
                null, null, null, null, false, 0);
        List<SRERole> roles = result.stream().map(RoleInstance::role).toList();

        assertEquals(List.of(protectedRole), roles);
    }

    @Test
    void customCardExcludedRoleStateIsDeduplicatedAndNullSafe() {
        io.wifi.ConfigCompact.ui.RoleManageConfigUI.setCustomCardDisabledRoles(null);
        assertTrue(io.wifi.ConfigCompact.ui.RoleManageConfigUI.customCardPoolSynced);
        assertFalse(io.wifi.ConfigCompact.ui.RoleManageConfigUI.isCustomCardRoleDisabled("test:alpha"));

        io.wifi.ConfigCompact.ui.RoleManageConfigUI.setCustomCardDisabledRoles(
                java.util.Arrays.asList("test:alpha", "test:alpha", " ", null, "test:beta"));
        assertTrue(io.wifi.ConfigCompact.ui.RoleManageConfigUI.isCustomCardRoleDisabled("test:alpha"));
        assertTrue(io.wifi.ConfigCompact.ui.RoleManageConfigUI.isCustomCardRoleDisabled("test:beta"));
        assertFalse(io.wifi.ConfigCompact.ui.RoleManageConfigUI.isCustomCardRoleDisabled("test:gamma"));

        io.wifi.ConfigCompact.ui.RoleManageConfigUI.setCustomCardRoleDisabledLocal("test:alpha", false);
        assertFalse(io.wifi.ConfigCompact.ui.RoleManageConfigUI.isCustomCardRoleDisabled("test:alpha"));
        io.wifi.ConfigCompact.ui.RoleManageConfigUI.setCustomCardRoleDisabledLocal("test:gamma", true);
        assertTrue(io.wifi.ConfigCompact.ui.RoleManageConfigUI.isCustomCardRoleDisabled("test:gamma"));
        io.wifi.ConfigCompact.ui.RoleManageConfigUI.setCustomCardDisabledRoles(List.of());
    }
}
