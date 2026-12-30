package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSettings.Band;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSettings.Invalid;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSettings.Teams;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class NianSettingsTest {
    private static NianSettings settings(Band... rows) {
        return new NianSettings(0, 30, NianGunDamage.DEFAULT, 7, List.of(rows));
    }

    @Test
    void untouchedSettingsGiveExactlyTheOriginalCountsAndHealth() {
        for (int n = 2; n <= 256; n++) {
            int beasts = Math.max(1, n / 6);
            int health = 60 + Math.ceilDiv(60 * (n - beasts), beasts);
            assertEquals(new Teams(beasts, health, n - beasts, 30, 0), NianSettings.DEFAULT.resolve(n));
        }
        assertThrows(IllegalArgumentException.class, () -> NianSettings.DEFAULT.resolve(1));
    }

    @Test
    void inclusiveUnsortedRangesOverrideOnlyTheirOwnFieldsAndGapsInherit() {
        var config = settings(new Band(12, 17, 3, 0, 35), new Band(2, 7, 1, 300, 0), new Band(18, 19, 0, 600, 40));
        assertEquals(new Teams(1, 300, 1, 30, 2), config.resolve(2));
        assertEquals(new Teams(1, 300, 6, 30, 2), config.resolve(7));
        assertEquals(NianSettings.DEFAULT.resolve(8), config.resolve(8));
        assertEquals(NianSettings.DEFAULT.resolve(11), config.resolve(11));
        assertEquals(new Teams(3, 240, 9, 35, 1), config.resolve(12));
        assertEquals(new Teams(3, 340, 14, 35, 1), config.resolve(17));
        assertEquals(new Teams(3, 600, 15, 40, 3), config.resolve(18));
        assertEquals(NianSettings.DEFAULT.resolve(20), config.resolve(20));
    }

    @Test
    void fixedValuesAndPerPlayerOverridesAreNeverSplitAcrossTeams() {
        var rows = new ArrayList<>(List.of(new Band(8, 15, 2, 450, 35), new Band(16, 20, 4, 0, 0)));
        var config = new NianSettings(800, 42, NianGunDamage.DEFAULT, 7, rows);
        rows.clear();
        assertEquals(new Teams(2, 450, 10, 35, 1), config.resolve(12));
        assertEquals(new Teams(4, 800, 12, 42, 2), config.resolve(16));
        assertEquals(new Teams(1, 800, 5, 42, 0), config.resolve(6));
    }

    @Test
    void customCountsDriveActualTeamsLastHuntersAndWinChecks() {
        var players = IntStream.range(0, 12).mapToObj(i -> new UUID(0, i)).toList();
        var rules = new NianShouRules(players, settings(new Band(12, 12, 4, 777, 51)));
        assertEquals(players.subList(0, 4), rules.beasts);
        assertEquals(777, rules.maxBeastHealth);
        assertEquals(51, rules.hunterHealth);
        for (int i = 4; i < 9; i++) rules.retire(players.get(i));
        assertFalse(rules.lastHunters());
        rules.retire(players.get(9));
        assertTrue(rules.lastHunters());
        for (int i = 0; i < 3; i++) rules.onZero(players.get(i)).run();
        assertEquals(NianShouRules.Outcome.PLAYING, rules.outcome(false));
        assertEquals(777, rules.maxBeastHealth);
        rules.onZero(players.get(3)).run();
        assertEquals(NianShouRules.Outcome.DEFEATED, rules.outcome(false));
    }

    @Test
    void bothTeamsAreNonemptyEvenAtTheLowestEndpoint() {
        assertEquals(new Teams(7, 69, 1, 30, 1), settings(new Band(8, 12, 7, 0, 0)).resolve(8));
        assertThrows(Invalid.class, () -> settings(new Band(8, 12, 8, 30, 30)));
        assertThrows(Invalid.class, () -> settings(new Band(2, 3, -1, 30, 30)));
        assertThrows(Invalid.class, () -> settings(new Band(2, 3, 1, 0, -1)));
        assertThrows(Invalid.class, () -> settings(new Band(9, 8, 1, 0, 0)));
        assertThrows(Invalid.class, () -> settings(new Band(1, 8, 1, 0, 0)));
        assertThrows(Invalid.class, () -> settings(new Band(2, 8, 1, NianSettings.MAX_HEALTH + 1, 0)));
        var overlap = assertThrows(Invalid.class, () -> settings(new Band(2, 8, 1, 0, 0), new Band(8, 9, 1, 0, 0)));
        assertEquals(2, overlap.row);
        assertEquals("overlap", overlap.getMessage());
    }

    @Test
    void rejectsTooManyRangesAndAllowsOnePlayerWideIntervals() {
        Band[] rows = IntStream.rangeClosed(2, 1 + NianSettings.MAX_BANDS)
                .mapToObj(n -> new Band(n, n, 1, n * 10, 0)).toArray(Band[]::new);
        int last = NianSettings.MAX_BANDS + 1;
        assertEquals(last * 10, settings(rows).resolve(last).beastHealth());
        var extra = java.util.Arrays.copyOf(rows, rows.length + 1);
        extra[rows.length] = new Band(last + 1, last + 1, 1, 0, 0);
        assertEquals("limit", assertThrows(Invalid.class, () -> settings(extra)).getMessage());
    }

    @Test
    void explicitMinutesWinOverTemporaryAndPersistentDefaults() {
        var config = settings();
        assertEquals(5, NianSettings.DEFAULT.startMinutes(-1, -1));
        assertEquals(7, config.startMinutes(-1, -1));
        assertEquals(7, config.startMinutes(-1, 0));
        assertEquals(8, config.startMinutes(-1, 8));
        assertEquals(5, config.startMinutes(5, 8));
        assertTrue(config.longerThanSafety(419));
        assertFalse(config.longerThanSafety(420));
        for (int invalid : new int[]{0, -1, 100, Integer.MAX_VALUE})
            assertThrows(Invalid.class, () -> new NianSettings(0, 30, NianGunDamage.DEFAULT, invalid, List.of()));
    }
}
