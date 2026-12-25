package io.wifi.starrailexpress.game.modes.funny.volunteer;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class VolunteerOpenDraftStateTest {
    private static VolunteerOpenDraftState confirming(int count) {
        List<UUID> players = IntStream.range(0, count).mapToObj(i -> new UUID(0, i + 1)).toList();
        var state = VolunteerOpenDraftState.createForTest(players, List.of());
        state.forceFillRemaining(); // 空池以 -1 表示兜底平民，也应有确认权。
        state.confirmRequired = true;
        state.confirmCountdown = 120;
        return state;
    }

    @Test
    void exactThresholdExcludesDepartedPlayersOnBothSides() {
        var state = confirming(20);
        var ids = state.playerOrder;
        ids.subList(0, 16).forEach(state::confirm);
        assertFalse(state.confirm(ids.getFirst()));
        assertFalse(state.confirm(UUID.randomUUID()));
        assertFalse(state.hasConfirmationQuorum(id -> true));
        assertTrue(state.confirm(ids.get(16)));
        assertTrue(state.hasConfirmationQuorum(id -> true)); // 17/20
        assertFalse(state.hasConfirmationQuorum(id -> !id.equals(ids.getFirst()))); // 16/19
        assertTrue(state.hasConfirmationQuorum(id -> !id.equals(ids.getLast()))); // 17/19
        assertFalse(state.hasConfirmationQuorum(id -> false));
    }

    @Test
    void smallGroupsRoundUpAndRejectEarlyOrLateConfirmations() {
        var state = confirming(7);
        var ids = state.playerOrder;
        state.phase = VolunteerOpenDraftState.Phase.OPEN;
        assertFalse(state.confirm(ids.getFirst()));
        state.phase = VolunteerOpenDraftState.Phase.CONFIRM;
        ids.subList(0, 5).forEach(state::confirm);
        assertFalse(state.hasConfirmationQuorum(id -> !id.equals(ids.getLast()))); // 5/6
        assertTrue(state.confirm(ids.get(5)));
        assertTrue(state.hasConfirmationQuorum(id -> true)); // 6/7
        state.confirmCountdown = 0;
        assertFalse(state.confirm(ids.getLast()));
    }

    @Test
    void finalFillPreservesExistingPicksAndConsumesOnlyFreeSlots() {
        var state = confirming(3);
        var ids = state.playerOrder;
        var role = new NormalRole(ResourceLocation.fromNamespaceAndPath("test", "draft"),
                0xFFFFFF, true, false, SRERole.MoodType.REAL, 200, false);
        var draft = VolunteerOpenDraftState.createForTest(ids,
                List.of(new RoleInstance(UUID.randomUUID(), role), new RoleInstance(UUID.randomUUID(), role)));
        draft.phase = VolunteerOpenDraftState.Phase.CONFIRM;
        draft.picks.put(ids.getFirst(), 1);
        draft.pickedBy[1] = ids.getFirst();
        draft.forceFillRemaining();
        assertEquals(1, draft.pickIndexOf(ids.getFirst()));
        assertEquals(0, draft.pickIndexOf(ids.get(1)));
        assertEquals(-1, draft.pickIndexOf(ids.getLast()));
        assertEquals(3, draft.picks.size());
    }

    @Test
    void volunteerHighlightFramesEverySlotShowingTheSameDisguisedRole() {
        List<UUID> ids = IntStream.range(0, 3).mapToObj(i -> new UUID(0, i + 1)).toList();
        var navigator = new NormalRole(ResourceLocation.fromNamespaceAndPath("test", "navigator"),
                0xFFFFFF, false, true, SRERole.MoodType.FAKE, 200, false);
        var conductor = new NormalRole(ResourceLocation.fromNamespaceAndPath("test", "conductor"),
                0xFFFFFF, true, false, SRERole.MoodType.REAL, 200, false);
        var doctor = new NormalRole(ResourceLocation.fromNamespaceAndPath("test", "doctor"),
                0xFFFFFF, true, false, SRERole.MoodType.REAL, 200, false);
        // 迷航者在选角界面上完全按船长展示
        navigator.setDisplayAliasRole(conductor);
        var draft = VolunteerOpenDraftState.createForTest(ids,
                List.of(new RoleInstance(UUID.randomUUID(), doctor),
                        new RoleInstance(UUID.randomUUID(), navigator),
                        new RoleInstance(UUID.randomUUID(), conductor)));

        // 志愿了迷航者：自己那一格（迷航者）和所有展示成船长的格子（真正的船长）都要框出来
        draft.volunteerRoleIds.put(ids.get(0), navigator.identifier().toString());
        assertEquals(Set.of(1, 2), draft.volunteerHighlightIndices(ids.get(0)));

        // 志愿普通职业（医生）：只框自己那一格
        draft.volunteerRoleIds.put(ids.get(1), doctor.identifier().toString());
        assertEquals(Set.of(0), draft.volunteerHighlightIndices(ids.get(1)));

        // 志愿的职业不在池里：一个都不框
        draft.volunteerRoleIds.put(ids.get(2), ResourceLocation.fromNamespaceAndPath("test", "ghost").toString());
        assertEquals(Set.of(), draft.volunteerHighlightIndices(ids.get(2)));
    }
}
