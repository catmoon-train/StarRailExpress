package net.exmo.sre.client.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DialogueLayoutTest {
    @Test
    void longScriptsAndLargeHubsFitSmallAndWideScreens() {
        for (var style : ChatDialogueData.DialogueStyle.values()) {
            for (int[] size : new int[][]{{320, 240}, {427, 240}, {960, 540}, {1920, 1080}}) {
                DialogueLayout layout = DialogueLayout.of(style, size[0], size[1]);
                assertTrue(layout.textWidth() > 0 && layout.rowsPerPage() > 0);
                assertTrue(layout.x() >= 0 && layout.x() + layout.width() <= size[0]);
                assertTrue(layout.choiceX() >= 0 && layout.choiceX() + layout.choiceWidth() + 9 <= size[0]);
                assertTrue(layout.bottom() <= size[1]);
                for (int rows : new int[]{1, 3, 100}) {
                    int count = layout.choicesShown(rows, 64);
                    assertTrue(count >= 3 && count < 64);
                    assertTrue(layout.bottom() - layout.panelHeight(rows) - 6 - count * DialogueLayout.CHOICE >= layout.topLimit());
                    assertEquals(0, layout.choicesShown(rows, 0));
                }
            }
        }
    }

    @Test
    void floatingSubtitlesAreCenteredAndRadioIsDocked() {
        var subtitle = DialogueLayout.of(ChatDialogueData.DialogueStyle.SUBTITLE, 960, 540);
        assertTrue(subtitle.centered());
        assertEquals(480, subtitle.x() + subtitle.width() / 2);
        assertEquals(480, subtitle.choiceX() + subtitle.choiceWidth() / 2);
        var radio = DialogueLayout.of(ChatDialogueData.DialogueStyle.RADIO, 960, 540);
        assertFalse(radio.centered());
        assertTrue(radio.x() + radio.width() < 480);
    }
}
