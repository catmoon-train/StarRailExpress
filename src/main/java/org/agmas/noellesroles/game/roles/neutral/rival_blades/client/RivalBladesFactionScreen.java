package org.agmas.noellesroles.game.roles.neutral.rival_blades.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.packet.RivalBladesChooseFactionC2SPacket;

/**
 * 「对立双刀」胜者阵营抉择界面：
 * 实时展示场上剩余平民、杀手、中立人数，由胜出者决定最终与谁一同获胜。
 */
public class RivalBladesFactionScreen extends Screen {
    private int civilianCount;
    private int killerCount;
    private int neutralCount;

    public RivalBladesFactionScreen(int civilianCount, int killerCount, int neutralCount) {
        super(Component.translatable("screen.noellesroles.rival_blades.title"));
        this.civilianCount = civilianCount;
        this.killerCount = killerCount;
        this.neutralCount = neutralCount;
    }

    public void updateCounts(int civilianCount, int killerCount, int neutralCount) {
        this.civilianCount = civilianCount;
        this.killerCount = killerCount;
        this.neutralCount = neutralCount;
    }

    @Override
    protected void init() {
        int cardW = 148;
        int cardH = 112;
        int gap = 14;
        int totalW = cardW * 3 + gap * 2;
        int startX = (this.width - totalW) / 2;
        int topY = (this.height - cardH) / 2 + 6;
        int btnY = topY + cardH - 28;

        this.addRenderableWidget(Button.builder(
                        Component.translatable("screen.noellesroles.rival_blades.btn_civilian"),
                        b -> choose(1))
                .bounds(startX + 14, btnY, cardW - 28, 20)
                .build());

        this.addRenderableWidget(Button.builder(
                        Component.translatable("screen.noellesroles.rival_blades.btn_killer"),
                        b -> choose(2))
                .bounds(startX + cardW + gap + 14, btnY, cardW - 28, 20)
                .build());

        this.addRenderableWidget(Button.builder(
                        Component.translatable("screen.noellesroles.rival_blades.btn_neutral"),
                        b -> choose(3))
                .bounds(startX + (cardW + gap) * 2 + 14, btnY, cardW - 28, 20)
                .build());
    }

    private void choose(int factionOrdinal) {
        ClientPlayNetworking.send(new RivalBladesChooseFactionC2SPacket(factionOrdinal));
        this.onClose();
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);

        int cardW = 148;
        int cardH = 112;
        int gap = 14;
        int totalW = cardW * 3 + gap * 2;
        int startX = (this.width - totalW) / 2;
        int topY = (this.height - cardH) / 2 + 6;

        guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, topY - 36, 0xFFFFD166);
        guiGraphics.drawCenteredString(this.font,
                Component.translatable("screen.noellesroles.rival_blades.subtitle"),
                this.width / 2, topY - 22, 0xFFCCCCCC);

        renderCard(guiGraphics, startX, topY, cardW, cardH, 0xFF33AA55,
                Component.translatable("screen.noellesroles.rival_blades.faction_civilian"),
                Component.translatable("screen.noellesroles.rival_blades.count_civilian", civilianCount),
                Component.translatable("screen.noellesroles.rival_blades.perk_civilian"));

        renderCard(guiGraphics, startX + cardW + gap, topY, cardW, cardH, 0xFFCC3344,
                Component.translatable("screen.noellesroles.rival_blades.faction_killer"),
                Component.translatable("screen.noellesroles.rival_blades.count_killer", killerCount),
                Component.translatable("screen.noellesroles.rival_blades.perk_killer"));

        renderCard(guiGraphics, startX + (cardW + gap) * 2, topY, cardW, cardH, 0xFFD4A024,
                Component.translatable("screen.noellesroles.rival_blades.faction_neutral"),
                Component.translatable("screen.noellesroles.rival_blades.count_neutral", neutralCount),
                Component.translatable("screen.noellesroles.rival_blades.perk_neutral"));

        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    private void renderCard(GuiGraphics g, int x, int y, int w, int h, int accentColor,
            Component header, Component countLine, Component perkLine) {
        g.fill(x, y, x + w, y + h, 0xD0141720);
        g.fill(x, y, x + w, y + 3, accentColor);
        g.drawCenteredString(this.font, header, x + w / 2, y + 12, accentColor);
        g.drawCenteredString(this.font, countLine, x + w / 2, y + 32, 0xFFFFFFFF);
        g.drawWordWrap(this.font, perkLine, x + 10, y + 50, w - 20, 0xFFBBBBBB);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
