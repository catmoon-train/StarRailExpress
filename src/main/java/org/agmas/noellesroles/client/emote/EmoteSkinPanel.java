package org.agmas.noellesroles.client.emote;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.emote.EmoteCatalog;
import org.agmas.noellesroles.emote.EmoteCatalog.Entry;
import org.agmas.noellesroles.emote.EmoteCooldowns.Kind;

import java.util.List;
import java.util.Locale;

import static org.agmas.noellesroles.emote.EmoteWheel.PAGE;

/** 复用皮肤页左侧分类和搜索框。中栏是可选内容，右栏是当前页的六个槽。 */
public final class EmoteSkinPanel extends AbstractWidget {
    private static final int TOP = 27, ROW = 46;
    private final int catalogWidth, right, rightWidth, pageY, slotHeight, columns, rows, cellWidth;
    private List<Entry> entries;
    private String query;
    private Kind kind = Kind.ACTION;
    private int selected, scroll;

    public EmoteSkinPanel(int x, int y, int w, int h, int rightX, int rightW, int searchHeight, String search) {
        super(x, y, rightX + rightW - x, h, Component.translatable("screen.sre.emote.title"));
        catalogWidth = w - 12;
        right = rightX + 6;
        rightWidth = rightW - 12;
        pageY = y + searchHeight + 12;
        slotHeight = Math.max(1, (y + h - pageY - 24) / PAGE);
        columns = Math.max(1, catalogWidth / 70);
        cellWidth = catalogWidth / columns;
        rows = Math.max(1, (h - TOP - 5) / ROW);
        filter(search);
    }

    public void filter(String search) {
        query = search;
        entries = EmoteCatalog.all().stream().filter(e -> e.kind() == kind && (e.id().contains(search)
                || Component.translatable(e.nameKey()).getString().toLowerCase(Locale.ROOT).contains(search))).toList();
        scroll = 0;
    }

    private int maxScroll() { return Math.max(0, (entries.size() + columns - 1) / columns - rows); }
    private int tabWidth() { return catalogWidth / 2; }
    private int pageStart() { return selected / PAGE * PAGE; }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void card(GuiGraphics g, int mx, int my, int x, int y, int w, int h, boolean active) {
        boolean hot = inside(mx, my, x, y, w, h);
        g.fill(x, y, x + w, y + h, hot || active ? SRETheme.CARD_BG_HOVER : SRETheme.CARD_BG);
        g.renderOutline(x, y, w, h, active ? SRETheme.GOLD : hot ? SRETheme.BRASS_BRIGHT : SRETheme.CARD_BORDER);
    }

    @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
        var mc = Minecraft.getInstance();
        var font = mc.font;
        var slots = EmoteClient.wheel().slots();
        int left = getX() + 6, top = getY() + TOP;
        for (int i = 0; i < 2; i++) {
            int x = left + i * tabWidth();
            boolean active = (i == 0) == (kind == Kind.ACTION);
            card(g, mx, my, x, getY() + 5, tabWidth() - 2, 18, active);
            var label = Component.translatable(i == 0 ? "screen.sre.emote.actions" : "screen.sre.emote.stickers");
            g.drawCenteredString(font, label, x + tabWidth() / 2 - 1, getY() + 10, active ? SRETheme.BRASS_BRIGHT : SRETheme.BODY);
        }
        if (entries.isEmpty()) g.drawCenteredString(font, Component.translatable("screen.sre.skins.no_items"),
                left + catalogWidth / 2, top + 12, SRETheme.MUTED);
        for (int i = 0; i < rows * columns && i + scroll * columns < entries.size(); i++) {
            var entry = entries.get(i + scroll * columns);
            int x = left + i % columns * cellWidth, y = top + i / columns * ROW;
            int cx = x + (cellWidth - 3) / 2;
            boolean owned = EmoteCatalog.owned(mc.player, entry.id());
            int slot = slots.indexOf(entry.id());
            card(g, mx, my, x, y, cellWidth - 3, ROW - 3, slot == selected);
            EmoteIcon.draw(g, entry, cx, y + 16, 26, inside(mx, my, x, y, cellWidth - 3, ROW - 3));
            if (slot >= 0) g.drawString(font, "" + (slot + 1), x + 3, y + 3, SRETheme.GOLD, false);
            var label = Component.translatable(owned ? entry.nameKey() : "screen.sre.emote.locked");
            g.drawCenteredString(font, font.plainSubstrByWidth(label.getString(), cellWidth - 6), cx, y + 31,
                    !owned ? SRETheme.MUTED : slot >= 0 ? SRETheme.BRASS_BRIGHT : SRETheme.TITLE);
        }
        if (maxScroll() > 0) {
            int bar = Math.max(6, rows * ROW * rows / (rows + maxScroll()));
            int y = top + (rows * ROW - bar) * scroll / maxScroll();
            g.fill(left + catalogWidth, y, left + catalogWidth + 2, y + bar, SRETheme.GOLD);
        }
        card(g, mx, my, right, pageY, rightWidth, 18, false);
        g.drawCenteredString(font, "<    " + (selected / PAGE + 1) + " / 2    >", right + rightWidth / 2, pageY + 5, SRETheme.GOLD);
        for (int i = 0; i < PAGE; i++) {
            int slot = pageStart() + i, y = pageY + 21 + i * slotHeight, cy = y + (slotHeight - 2) / 2;
            var entry = EmoteCatalog.get(slots.get(slot));
            card(g, mx, my, right, y, rightWidth, slotHeight - 2, selected == slot);
            g.drawString(font, Integer.toString(slot + 1), right + 4, cy - 4, SRETheme.GOLD, false);
            if (entry != null) EmoteIcon.draw(g, entry, right + 26, cy, Math.min(slotHeight - 4, 24), false);
            var label = Component.translatable(entry == null ? "screen.sre.emote.empty" : entry.nameKey());
            g.drawString(font, font.plainSubstrByWidth(label.getString(), rightWidth - 43), right + 39, cy - 4,
                    entry == null ? SRETheme.MUTED : SRETheme.TITLE, false);
        }
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (!isMouseOver(mx, my) || button > 1) return false;
        if (inside(mx, my, right, pageY, rightWidth, 18)) {
            selected = (selected + PAGE) % (2 * PAGE);
            return true;
        }
        if (inside(mx, my, right, pageY + 21, rightWidth, PAGE * slotHeight)) {
            selected = pageStart() + (int) (my - pageY - 21) / slotHeight;
            if (button == 1) EmoteClient.request(true, selected, "");
            return true;
        }
        int left = getX() + 6;
        if (button == 0 && inside(mx, my, left, getY() + 5, catalogWidth, 18)) {
            kind = mx < left + tabWidth() ? Kind.ACTION : Kind.STICKER;
            filter(query);
            return true;
        }
        if (button == 0 && inside(mx, my, left, getY() + TOP, columns * cellWidth, rows * ROW)) {
            int index = (scroll + (int) (my - getY() - TOP) / ROW) * columns + (int) (mx - left) / cellWidth;
            if (index < entries.size()) EmoteClient.request(true, selected, entries.get(index).id());
            return true;
        }
        return false;
    }

    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (dy == 0) return false;
        if (mx >= right) selected = (selected + PAGE) % (2 * PAGE);
        else scroll = Mth.clamp(scroll + (dy > 0 ? -1 : 1), 0, maxScroll());
        return true;
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
}
