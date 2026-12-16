package io.wifi.starrailexpress.unlock;

import java.util.List;
import java.util.Set;

import io.wifi.starrailexpress.roster.pool.RolePoolLoader;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JourneyPoolTest {
    @Test
    void excludesOnlyChosenCandidatesAndBase() {
        assertTrue(JourneyState.EMPTY.isVotable("all_roles"));
        var state = new JourneyState(false, 0, 1, 0, false, true, true, Set.of(), Set.of(), Set.of(),
                Set.of("all_roles", "demo"), true, "");
        assertFalse(state.isVotable("resident"));
        assertFalse(state.isVotable("all_roles"));
        assertFalse(state.isVotable("demo"));
        assertTrue(state.isVotable("dark_hours"));
    }

    @Test
    void exclusionsSurviveReloadWithoutDeletingPools() {
        var data = JourneyData.load(new CompoundTag(), null);
        assertTrue(data.excludedPools.isEmpty());
        data.edits.put("demo", new JourneyData.Edit("demo", "测试池", List.of("ticket_agent")));
        data.excludedPools.addAll(Set.of("all_roles", "demo"));
        var loaded = JourneyData.load(data.save(new CompoundTag(), null), null);
        assertEquals(data.excludedPools, loaded.excludedPools);
        assertEquals(data.edits, loaded.edits);
        assertTrue(loaded.overlay(RolePoolLoader.loadFromClasspath()).pools().stream()
                .anyMatch(pool -> pool.id().equals("all_roles") && pool.allRoles()));
    }
}
