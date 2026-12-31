package io.wifi.starrailexpress.station;

import io.wifi.starrailexpress.content.vote.RolePoolVote;
import io.wifi.starrailexpress.content.vote.VoteOption;
import io.wifi.starrailexpress.content.vote.client.VoteModePresentation;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StationNianVoteTest {
    @Test void firstPageIncludesOneRegisteredHuntAndItSkipsRolePools() {
        var ids = StationModeVoteService.modeOptions(path -> true).stream().map(VoteOption::resultId).toList();
        assertEquals("mode:role_rotation", ids.getFirst());
        assertEquals("mode:nianshou", ids.get(1));
        assertEquals(1, Collections.frequency(ids, "mode:nianshou"));
        assertEquals("nianshou", VoteModePresentation.path(ids.get(1)));
        assertFalse(RolePoolVote.supportsMode("nianshou"));
        assertEquals(ids.stream().filter(id -> !id.equals("mode:nianshou")).toList(),
                StationModeVoteService.modeOptions(path -> !path.equals("nianshou")).stream().map(VoteOption::resultId).toList());
    }

    @Test void huntMustOutvoteThePreviousLeaders() {
        assertEquals("nianshou", StationModeVoteService.winningMode(List.of("mode:nianshou")));
        assertEquals("murder", StationModeVoteService.winningMode(List.of("mode:nianshou", "mode:murder", "mode:lover")));
        assertEquals("role_rotation", StationModeVoteService.winningMode(List.of("mode:role_rotation", "mode:nianshou")));
        assertEquals("murder", StationModeVoteService.winningMode(List.of()));
    }
}
