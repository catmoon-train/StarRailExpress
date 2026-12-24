package io.wifi.starrailexpress.client.gui.screen.gamemode.custom_role;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.game.modes.funny.DarkPickMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;

public class DarkPickScreen extends Screen implements MenuAccess<DarkPickMenu> {
    private static final String KEY = "gui.sre.dark_pick.";
    private static final int MARGIN = 12;
    private static final int TOP = 34;
    private static final int GAP = 4;
    private static final int ROW_HEIGHT = 26;

    private final DarkPickMenu menu;
    private final List<Integer> visibleSlots = new ArrayList<>();
    private DarkPickMenu.Offer view;
    private EditBox search;
    private int leftWidth;
    private int contentX;
    private int contentWidth;
    private int gridTop;
    private int gridRows;
    private int columns;
    private int gridScroll;
    private int detailSlot = -1;
    private int detailScroll;
    private List<FormattedCharSequence> detailLines = List.of();

    public DarkPickScreen(DarkPickMenu menu, Inventory inventory, Component title) {
        super(title);
        this.menu = menu;
    }

    public static void registerReceiver() {
        ClientPlayNetworking.registerGlobalReceiver(DarkPickMenu.Update.TYPE, (update, context) -> {
            var player = context.client().player;
            if (player != null && player.containerMenu instanceof DarkPickMenu menu
                    && menu.containerId == update.containerId()) {
                menu.update(update.offer());
            }
        });
    }

    @Override public DarkPickMenu getMenu() { return menu; }
    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        leftWidth = Mth.clamp(width / 4, 80, 260);
        contentX = MARGIN + leftWidth + 18;
        contentWidth = width - MARGIN - contentX - 10;
        gridTop = TOP + 51;
        columns = Mth.clamp(contentWidth / 92, 1, 6);
        gridRows = Math.max(1, (height - gridTop - MARGIN) * 45 / 100 / ROW_HEIGHT);
        String query = search == null ? "" : search.getValue();
        search = new EditBox(font, contentX + 1, gridTop - 24, contentWidth - 2, 18,
                Component.translatable(KEY + "search"));
        search.setHint(Component.translatable(KEY + "search"));
        search.setValue(query);
        search.setResponder(value -> {
            gridScroll = 0;
            filterSlots();
        });
        addRenderableWidget(search);
        view = menu.offer();
        filterSlots();
        setDetail(detailSlot);
    }

    private void refreshOffer() {
        if (view == menu.offer()) return;
        DarkPickMenu.Offer previous = view;
        boolean newRound = view.turn().targetRound() != menu.offer().turn().targetRound();
        view = menu.offer();
        if (newRound) {
            gridScroll = 0;
            search.setValue("");
            setDetail(-1);
        } else if (detailSlot >= 0
                && !previous.choices().get(detailSlot).label().equals(view.choices().get(detailSlot).label())) {
            setDetail(detailSlot);
        }
        filterSlots();
    }

    private void filterSlots() {
        visibleSlots.clear();
        String query = search.getValue().strip().toLowerCase(Locale.ROOT);
        for (int slot = 0; slot < view.choices().size(); slot++) {
            if (view.choices().get(slot).label().getString().toLowerCase(Locale.ROOT).contains(query)) {
                visibleSlots.add(slot);
            }
        }
        gridScroll = Math.min(gridScroll, maxGridScroll());
    }

    private int maxGridScroll() {
        return Math.max(0, (visibleSlots.size() + columns - 1) / columns - gridRows);
    }

    private int gridBottom() { return gridTop + gridRows * ROW_HEIGHT; }
    private int detailTop() { return gridBottom() + 8; }
    private int cardWidth() { return (contentWidth - 7 - (columns - 1) * GAP) / columns; }

    private List<FormattedCharSequence> description(DarkPickMenu.Choice choice) {
        var hover = choice.label().getStyle().getHoverEvent();
        return hover == null || hover.getAction() != HoverEvent.Action.SHOW_TEXT ? List.of()
                : font.split(hover.getValue(HoverEvent.Action.SHOW_TEXT), Math.max(1, contentWidth - 20));
    }

    private void setDetail(int slot) {
        detailSlot = slot;
        detailScroll = 0;
        detailLines = slot < 0 || slot >= view.choices().size() ? List.of() : description(view.choices().get(slot));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        refreshOffer();
        int hovered = slotAt(mouseX, mouseY);
        if (hovered >= 0 && hovered != detailSlot) setDetail(hovered);

        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawString(font, title, MARGIN, 12, SRETheme.TITLE);
        Component phase = Component.translatable(KEY + (view.turn().targetRound() ? "phase_target" : "phase_role"));
        graphics.drawString(font, phase, width - MARGIN - font.width(phase), 12, SRETheme.GOLD);
        renderGroups(graphics);

        long ticks = Math.max(0, view.turn().deadline() - minecraft.level.getGameTime());
        Component timer = Component.translatable("sre.duration.seconds", (ticks + 19) / 20);
        graphics.drawString(font, shorten(view.instruction(), contentWidth - font.width(timer) - 8),
                contentX, TOP + 10, SRETheme.TITLE);
        graphics.drawString(font, timer, contentX + contentWidth - font.width(timer), TOP + 10, SRETheme.GOLD);

        renderChoices(graphics, hovered);
        renderDetail(graphics);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        UiSurface.backdrop(graphics, width, height);
        int panelHeight = height - TOP - MARGIN;
        UiSurface.panel(graphics, MARGIN, TOP, leftWidth, panelHeight);
        UiSurface.panel(graphics, contentX - 8, TOP, contentWidth + 18, panelHeight);
    }

    private void renderGroups(GuiGraphics graphics) {
        int x = MARGIN + 8;
        graphics.drawString(font, Component.translatable(KEY + "groups"), x, TOP + 10, SRETheme.GOLD);
        for (int group = 0; group < view.groups().size(); group++) {
            var entry = view.groups().get(group);
            boolean current = group == view.turn().activeGroup();
            int y = TOP + 25 + group * 34;
            UiSurface.card(graphics, x, y, leftWidth - 16, 30, SRETheme.CARD_BG,
                    current ? SRETheme.GOLD : SRETheme.CARD_BORDER);
            Component label = Component.translatable(KEY + (group == view.turn().ownGroup() ? "your_group" : "group"),
                    group + 1);
            graphics.drawString(font, shorten(label, leftWidth - 28), x + 6, y + 4, SRETheme.BODY);
            graphics.drawString(font, entry.picked() + " / " + entry.size(), x + 6, y + 16,
                    current ? SRETheme.GOLD : SRETheme.MUTED);
        }
    }

    private void renderChoices(GuiGraphics graphics, int hovered) {
        int first = gridScroll * columns;
        int end = Math.min(visibleSlots.size(), first + gridRows * columns);
        for (int cell = first; cell < end; cell++) {
            int slot = visibleSlots.get(cell);
            var choice = view.choices().get(slot);
            int x = contentX + (cell - first) % columns * (cardWidth() + GAP);
            int y = gridTop + (cell - first) / columns * ROW_HEIGHT;
            boolean active = choice.selectable();
            UiSurface.card(graphics, x, y, cardWidth(), ROW_HEIGHT - GAP,
                    hovered == slot ? SRETheme.CARD_BG_HOVER : SRETheme.CARD_BG,
                    hovered == slot && active ? SRETheme.GOLD : SRETheme.CARD_BORDER);
            Component label = choice.taken()
                    ? choice.label().copy().withStyle(ChatFormatting.STRIKETHROUGH).withColor(SRETheme.MUTED)
                    : choice.label();
            graphics.drawCenteredString(font, shorten(label, cardWidth() - 10), x + cardWidth() / 2, y + 7,
                    active ? SRETheme.BODY : SRETheme.MUTED);
        }
        if (visibleSlots.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable(KEY + "no_results"),
                    contentX + contentWidth / 2, gridTop + 7, SRETheme.MUTED);
        }
        int maxScroll = maxGridScroll();
        if (maxScroll > 0) {
            int height = gridBottom() - gridTop;
            int thumb = Math.max(8, height * gridRows / (gridRows + maxScroll));
            int y = gridTop + (height - thumb) * gridScroll / maxScroll;
            UiSurface.scrollbar(graphics, contentX + contentWidth - 3, gridTop, height, y, thumb, false);
        }
    }

    private void renderDetail(GuiGraphics graphics) {
        int top = detailTop();
        int bottom = height - MARGIN - 8;
        if (top + 25 >= bottom) return;
        UiSurface.panel(graphics, contentX, top, contentWidth, bottom - top);
        Component status = Component.translatable(KEY + (view.turn().picked() ? "picked"
                : view.turn().ownGroup() == view.turn().activeGroup() ? "select_hint" : "waiting"));
        graphics.drawString(font, shorten(status, contentWidth - 16), contentX + 8, top + 7, SRETheme.GOLD);
        if (detailSlot < 0 || top + 38 >= bottom) return;
        int labelY = top + 22;
        graphics.drawString(font, shorten(view.choices().get(detailSlot).label(), contentWidth - 16),
                contentX + 8, labelY, SRETheme.BODY);
        graphics.enableScissor(contentX + 8, labelY + 12, contentX + contentWidth - 8, bottom - 4);
        for (int line = detailScroll, y = labelY + 12; line < detailLines.size() && y < bottom; line++, y += 11) {
            graphics.drawString(font, detailLines.get(line), contentX + 8, y, SRETheme.BODY);
        }
        graphics.disableScissor();
    }

    private Component shorten(Component text, int maxWidth) {
        if (font.width(text) <= maxWidth) return text;
        return Component.literal(font.plainSubstrByWidth(text.getString(), Math.max(0, maxWidth - font.width("…"))) + "…")
                .withStyle(text.getStyle());
    }

    private int slotAt(double mouseX, double mouseY) {
        if (mouseX < contentX || mouseX >= contentX + contentWidth || mouseY < gridTop || mouseY >= gridBottom()) return -1;
        int x = (int) mouseX - contentX;
        int y = (int) mouseY - gridTop;
        int step = cardWidth() + GAP;
        int col = x / step;
        if (col >= columns || x % step >= cardWidth() || y % ROW_HEIGHT >= ROW_HEIGHT - GAP) return -1;
        int cell = (gridScroll + y / ROW_HEIGHT) * columns + col;
        return cell < visibleSlots.size() ? visibleSlots.get(cell) : -1;
    }

    /** 选择职业时的界面点击音效（与职业轮选 / 志愿海选界面保持一致）。 */
    private void playClickSound() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        int slot = slotAt(mouseX, mouseY);
        if (button == 0 && slot >= 0 && view.choices().get(slot).selectable()) {
            playClickSound();
            ClientPlayNetworking.send(new DarkPickMenu.Pick(menu.containerId, view.turn().id(), slot));
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (mouseX < contentX || mouseX >= contentX + contentWidth || vertical == 0) return false;
        int step = vertical < 0 ? 1 : -1;
        if (mouseY >= gridTop && mouseY < gridBottom()) {
            gridScroll = Mth.clamp(gridScroll + step, 0, maxGridScroll());
            return true;
        }
        if (mouseY >= detailTop()) {
            int visible = Math.max(1, (height - MARGIN - 12 - detailTop() - 34) / 11);
            detailScroll = Mth.clamp(detailScroll + step, 0, Math.max(0, detailLines.size() - visible));
            return true;
        }
        return false;
    }
}
