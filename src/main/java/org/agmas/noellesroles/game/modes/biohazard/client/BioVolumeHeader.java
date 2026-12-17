package org.agmas.noellesroles.game.modes.biohazard.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.network.chat.Component;

public final class BioVolumeHeader extends StringWidget {
    public BioVolumeHeader(Font font) {
        super(310, 20, Component.translatable("text.autoconfig.starrailexpress-client.category.bioAudio"), font);
        alignCenter();
        setColor(0xFFFFDA85);
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int lineWidth = (getWidth() - getFont().width(getMessage())) / 2 - 10;
        if (lineWidth > 0) {
            int y = getY() + getHeight() / 2;
            graphics.fill(getX(), y, getX() + lineWidth, y + 1, 0xBBD8A54B);
            graphics.fill(getRight() - lineWidth, y, getRight(), y + 1, 0xBBD8A54B);
        }
        super.renderWidget(graphics, mouseX, mouseY, partialTick);
    }
}
