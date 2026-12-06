package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.gui.screen.MinigameUI;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.agmas.noellesroles.game.roles.innocence.auto_mechanic.WheelchairWarrantyMenu;

import java.util.ArrayList;

public final class WheelchairWarrantyScreen extends AbstractContainerScreen<WheelchairWarrantyMenu> {
    private static final int PRODUCT_SIZE = 30;
    private static final int PRODUCT_SPACING = 38;
    private final Inventory inventory;

    public WheelchairWarrantyScreen(WheelchairWarrantyMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.inventory = inventory;
        this.imageWidth = 176;
        this.imageHeight = 96;
    }

    @Override
    protected void init() {
        super.init();
        int count = menu.offers().size();
        int firstX = leftPos + (imageWidth - PRODUCT_SIZE - (count - 1) * PRODUCT_SPACING) / 2;
        for (int index = 0; index < count; index++) {
            var button = new ProductButton(firstX + index * PRODUCT_SPACING, topPos + 48, index);
            addRenderableWidget(button);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        MinigameUI.panel(graphics, leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 24);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawCenteredString(font, title, imageWidth / 2, 8, MinigameUI.WHITE);
        var coins = ShopEntry.Currency.MONEY;
        var balance = coins.formatAmount(coins.getBalance(inventory.player));
        graphics.drawString(font, balance, imageWidth - font.width(balance) - 10, 28, coins.color());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        getChildAt(mouseX, mouseY).ifPresent(child -> {
            if (child instanceof ProductButton product) {
                var stack = product.offer.stack();
                var tooltip = new ArrayList<>(getTooltipFromItem(minecraft, stack));
                tooltip.add(Component.translatable("shop.noellesroles.warranty.buy", product.offer.price()));
                graphics.renderTooltip(font, tooltip, stack.getTooltipImage(), mouseX, mouseY);
            }
        });
    }

    private void buy(int index) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, index);
        }
    }

    private final class ProductButton extends Button {
        private final WheelchairWarrantyMenu.Offer offer;

        private ProductButton(int x, int y, int index) {
            super(x, y, PRODUCT_SIZE, PRODUCT_SIZE, menu.offers().get(index).stack().getHoverName(),
                    button -> buy(index), DEFAULT_NARRATION);
            this.offer = menu.offers().get(index);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            graphics.blitSprite(ShopEntry.Type.TOOL.getTexture(), x, y, PRODUCT_SIZE, PRODUCT_SIZE);
            graphics.renderItem(offer.stack(), x + 7, y + 7);
            if (isHoveredOrFocused()) {
                graphics.fill(x + 7, y + 7, x + 23, y + 23, 0x90FFBF49);
            }
            var coins = ShopEntry.Currency.MONEY;
            graphics.drawCenteredString(font, coins.formatAmount(offer.price()), x + PRODUCT_SIZE / 2,
                    y - 10, coins.color());
        }
    }
}
