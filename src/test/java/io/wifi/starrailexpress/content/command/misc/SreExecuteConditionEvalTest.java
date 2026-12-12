package io.wifi.starrailexpress.content.command.misc;

import io.wifi.starrailexpress.content.command.misc.SreExecuteConditionEval.RoleFlags;
import io.wifi.starrailexpress.content.command.misc.SreExecuteConditionEval.TeamFilter;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SreExecuteConditionEvalTest {

    @Test
    void teamFilterParsingIsCaseInsensitiveAndSafe() {
        assertEquals(TeamFilter.INNOCENT, TeamFilter.fromName("innocent"));
        assertEquals(TeamFilter.KILLER_PURE, TeamFilter.fromName(" KILLER_PURE "));
        assertEquals(TeamFilter.NEUTRAL_SOLO, TeamFilter.fromName("Neutral_Solo"));
        assertNull(TeamFilter.fromName(null));
        assertNull(TeamFilter.fromName(""));
        assertNull(TeamFilter.fromName("unknown_team"));
        assertEquals(9, TeamFilter.allNames().size());
    }

    @Test
    void matchesTeamCoversAllRoleCategories() {
        RoleFlags civilian = new RoleFlags(true, false, false, false, false, false);
        RoleFlags sheriff = new RoleFlags(true, true, false, false, false, false);
        RoleFlags killer = new RoleFlags(false, false, false, false, true, true);
        RoleFlags neutralSolo = new RoleFlags(false, false, true, false, false, false);
        RoleFlags neutralKiller = new RoleFlags(false, false, true, true, true, true);

        assertTrue(SreExecuteConditionEval.matchesTeam(civilian, TeamFilter.INNOCENT));
        assertTrue(SreExecuteConditionEval.matchesTeam(civilian, TeamFilter.GOOD));
        assertFalse(SreExecuteConditionEval.matchesTeam(civilian, TeamFilter.VIGILANTE));

        assertFalse(SreExecuteConditionEval.matchesTeam(sheriff, TeamFilter.INNOCENT));
        assertTrue(SreExecuteConditionEval.matchesTeam(sheriff, TeamFilter.VIGILANTE));
        assertTrue(SreExecuteConditionEval.matchesTeam(sheriff, TeamFilter.GOOD));

        assertTrue(SreExecuteConditionEval.matchesTeam(killer, TeamFilter.KILLER));
        assertTrue(SreExecuteConditionEval.matchesTeam(killer, TeamFilter.KILLER_PURE));
        assertTrue(SreExecuteConditionEval.matchesTeam(killer, TeamFilter.CAN_USE_KILLER));

        assertTrue(SreExecuteConditionEval.matchesTeam(neutralSolo, TeamFilter.NEUTRAL));
        assertTrue(SreExecuteConditionEval.matchesTeam(neutralSolo, TeamFilter.NEUTRAL_SOLO));
        assertFalse(SreExecuteConditionEval.matchesTeam(neutralSolo, TeamFilter.NEUTRAL_KILLER));
        assertFalse(SreExecuteConditionEval.matchesTeam(neutralSolo, TeamFilter.KILLER));

        assertTrue(SreExecuteConditionEval.matchesTeam(neutralKiller, TeamFilter.NEUTRAL));
        assertTrue(SreExecuteConditionEval.matchesTeam(neutralKiller, TeamFilter.NEUTRAL_KILLER));
        assertTrue(SreExecuteConditionEval.matchesTeam(neutralKiller, TeamFilter.KILLER));
        assertFalse(SreExecuteConditionEval.matchesTeam(neutralKiller, TeamFilter.KILLER_PURE));

        assertFalse(SreExecuteConditionEval.matchesTeam(null, TeamFilter.INNOCENT));
        assertFalse(SreExecuteConditionEval.matchesTeam(civilian, null));
    }

    @Test
    void countRatioTimeAndTagHelpersBehaveCleanly() {
        assertEquals(0.0D, SreExecuteConditionEval.aliveRatio(3, 0));
        assertEquals(0.0D, SreExecuteConditionEval.aliveRatio(-2, 10));
        assertEquals(0.4D, SreExecuteConditionEval.aliveRatio(4, 10), 1e-6);

        assertEquals(6, SreExecuteConditionEval.deadCount(4, 10));
        assertEquals(0, SreExecuteConditionEval.deadCount(12, 10));

        assertEquals(0, SreExecuteConditionEval.ticksToSeconds(-10));
        assertEquals(15, SreExecuteConditionEval.ticksToSeconds(315));
        assertEquals(30, SreExecuteConditionEval.elapsedSeconds(2400, 1800));
        assertEquals(0, SreExecuteConditionEval.elapsedSeconds(1000, 1200));

        assertTrue(SreExecuteConditionEval.hasTagIgnoreCase(List.of("boss", " StealtH "), "stealth"));
        assertFalse(SreExecuteConditionEval.hasTagIgnoreCase(List.of("boss"), "missing"));
        assertFalse(SreExecuteConditionEval.hasTagIgnoreCase(null, "boss"));
    }
}
