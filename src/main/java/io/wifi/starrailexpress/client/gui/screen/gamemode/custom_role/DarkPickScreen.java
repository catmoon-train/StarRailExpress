package io.wifi.starrailexpress.client.gui.screen.gamemode.custom_role;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.game.modes.funny.DarkPickMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.entity.player.Inventory;

public class DarkPickScreen extends Screen implements MenuAccess<DarkPickMenu> {
    private final DarkPickMenu menu;
    private boolean submitted;

    public DarkPickScreen(DarkPickMenu menu, Inventory inventory, Component title) {
        super(title);
        this.menu = menu;
    }

    @Override
    public DarkPickMenu getMenu() {
        return menu;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        int cardWidth = Math.min(240, width - 32);
        int top = height / 2 - menu.offer.choices().size() * 15 + 12;
        for (int i = 0; i < menu.offer.choices().size(); i++) {
            final int index = i;
            var card = new Button((width - cardWidth) / 2, top + i * 30, cardWidth, 26,
                    menu.offer.choices().get(i), button -> {
                        if (!submitted && minecraft.gameMode != null) {
                            submitted = true;
                            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, index);
                        }
                    }, label -> label.get()) {
                @Override
                protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                    boolean highlighted = isHoveredOrFocused() && !submitted;
                    graphics.fill(getX(), getY(), getRight(), getBottom(),
                            highlighted ? SRETheme.CARD_BG_HOVER : SRETheme.CARD_BG);
                    graphics.renderOutline(getX(), getY(), getWidth(), getHeight(),
                            highlighted ? SRETheme.GOLD : SRETheme.BORDER);
                    renderString(graphics, font, SRETheme.BODY);
                }
            };
            var hover = card.getMessage().getStyle().getHoverEvent();
            if (hover != null && hover.getAction() == HoverEvent.Action.SHOW_TEXT) {
                card.setTooltip(Tooltip.create(hover.getValue(HoverEvent.Action.SHOW_TEXT)));
            }
            addRenderableWidget(card);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int top = height / 2 - menu.offer.choices().size() * 15;
        graphics.drawCenteredString(font, title, width / 2, top - 23, SRETheme.TITLE);
        long ticks = Math.max(0, menu.offer.deadline() - minecraft.level.getGameTime());
        graphics.drawCenteredString(font, Component.translatable("sre.duration.seconds", (ticks + 19) / 20),
                width / 2, top - 7, SRETheme.MUTED);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, SRETheme.SCREEN_TOP, SRETheme.SCREEN_BOTTOM);
    }
}
