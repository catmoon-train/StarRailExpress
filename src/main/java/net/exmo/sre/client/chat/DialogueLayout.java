package net.exmo.sre.client.chat;

import net.exmo.sre.client.chat.ChatDialogueData.DialogueStyle;

/** 对话正文和选项的共用几何；选项在正文上方展开，不挤动已排好的台词。 */
record DialogueLayout(DialogueStyle style, int x, int width, int bottom, int topLimit, int rowsPerPage) {
    static final int ROW = 14;
    static final int CHOICE = 22;
    static final int PAD = 14;
    private static final int CHROME = 60;

    static DialogueLayout of(DialogueStyle style, int screenWidth, int screenHeight) {
        int margin = Math.max(12, screenWidth / 14);
        int width = switch (style) {
            case BRASS -> Math.min(596, screenWidth - margin * 2);
            case SUBTITLE -> Math.min(504, screenWidth - 32);
            case CINEMA -> Math.min(640, screenWidth - 24);
            case RADIO -> Math.min(308, screenWidth - 24);
        };
        int x = style == DialogueStyle.RADIO ? 12 : (screenWidth - width) / 2;
        int bottom = screenHeight - (style == DialogueStyle.CINEMA ? 0 : 12);
        int top = style == DialogueStyle.CINEMA || style == DialogueStyle.SUBTITLE ? 30 : 8;
        int rows = Math.clamp((bottom - top - CHROME - 6 - 3 * CHOICE) / ROW, 1, 5);
        return new DialogueLayout(style, x, width, bottom, top, rows);
    }

    boolean centered() {
        return style == DialogueStyle.SUBTITLE || style == DialogueStyle.CINEMA;
    }

    int textWidth() {
        return width - 2 * PAD;
    }

    int panelHeight(int rows) {
        return CHROME + Math.min(rowsPerPage, Math.max(2, rows)) * ROW;
    }

    int choicesShown(int rows, int count) {
        int room = bottom - panelHeight(rows) - 6 - topLimit;
        return Math.min(count, Math.clamp(room / CHOICE, 1, 8));
    }

    int choiceWidth() {
        return Math.min(width, centered() ? 392 : 336);
    }

    int choiceX() {
        return centered() ? x + (width - choiceWidth()) / 2 : x + width - choiceWidth();
    }
}
