package io.wifi.starrailexpress.game.modes.funny.volunteer;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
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
}
