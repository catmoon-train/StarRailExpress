package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.game.modes.funny.nianshou.NianGunDamage;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSettings;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NianConfigDraftTest {
    @Test
    void emptyOverridesInheritButTypedZeroDoesNot() {
        var draft = new NianConfigDraft(NianSettings.DEFAULT);
        assertEquals(NianSettings.DEFAULT, draft.settings(30));
        var row = new NianConfigDraft.Row();
        draft.rows.add(row);
        row.min = "8";
        row.max = "15";
        row.beasts = "2";
        assertEquals(new NianSettings.Teams(2, 240, 6, 30, 1), draft.settings(30).resolve(8));
        row.hunterHp = "0";
        assertEquals(1, assertThrows(NianSettings.Invalid.class, () -> draft.settings(30)).row);
        row.hunterHp = "35";
        row.beasts = "0";
        assertThrows(NianSettings.Invalid.class, () -> draft.settings(30));
        row.beasts = "";
        assertEquals(new NianSettings.Teams(1, 480, 7, 35, 1), draft.settings(30).resolve(8));
    }

    @Test
    void draftsPreserveEveryFieldUntilSavedAndDefaultsAreIndependent() {
        var previous = new NianSettings(500, 35, new NianGunDamage(11, 12, 24), 6,
                List.of(new NianSettings.Band(6, 22, 3, 0, 54)));
        var draft = new NianConfigDraft(previous);
        assertEquals(previous, draft.settings(0));
        draft.dynamic = true;
        draft.rows.getFirst().beastHp = "750";
        draft.damage[2] = "32";
        draft.minutes = "2";
        assertThrows(NianSettings.Invalid.class, () -> draft.settings(120));
        var next = draft.settings(119);
        assertEquals(32, next.damage().second());
        assertEquals(750, next.resolve(6).beastHealth());
        assertEquals(120, next.resolve(2).beastHealth());
        assertEquals(500, previous.resolve(6).beastHealth());
        assertEquals(24, previous.damage().second());
        assertEquals(NianSettings.DEFAULT, new NianConfigDraft(NianSettings.DEFAULT).settings(30));
    }

    @Test
    void invalidInputNeverSilentlyBecomesTheDefault() {
        var draft = new NianConfigDraft(NianSettings.DEFAULT);
        draft.dynamic = false;
        assertThrows(NianSettings.Invalid.class, () -> draft.settings(30));
        draft.beastHealth = "1";
        for (String invalid : List.of("", "-1", "0", "10000", "1.5", "999999999999")) {
            draft.damage[0] = invalid;
            assertEquals("damage", assertThrows(NianSettings.Invalid.class, () -> draft.settings(30)).getMessage());
        }
    }
}
