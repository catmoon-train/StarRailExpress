package org.agmas.noellesroles.game.modes.biohazard.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardSynergy;
import org.lwjgl.glfw.GLFW;

@Environment(EnvType.CLIENT)
public class BiohazardDraftScreen extends Screen {
    private final BiohazardCardId[] cards = new BiohazardCardId[3];
    private boolean freeReroll;

    public BiohazardDraftScreen(BiohazardPayloads.BioDraftOfferS2CPayload offer) {
        super(Component.translatable("biohazard.draft.title"));
        updateOffer(offer);
    }

    public void updateOffer(BiohazardPayloads.BioDraftOfferS2CPayload offer) {
        cards[0] = BiohazardCardId.byOrdinal(offer.card0() & 0xFF);
        cards[1] = BiohazardCardId.byOrdinal(offer.card1() & 0xFF);
        cards[2] = BiohazardCardId.byOrdinal(offer.card2() & 0xFF);
        this.freeReroll = offer.freeReroll();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, this.width, this.height, 0x88090C10);
        g.drawCenteredString(this.font, Component.translatable("biohazard.draft.title"),
                this.width / 2, Math.max(20, this.height / 2 - 110), 0xFFEBCB8B);
        g.drawCenteredString(this.font, Component.translatable("biohazard.draft.hint"),
                this.width / 2, Math.max(34, this.height / 2 - 94), 0xFFAAB4C0);

        int cardW = 136;
        int cardH = 160;
        int gap = 14;
        int totalW = cardW * 3 + gap * 2;
        int startX = (this.width - totalW) / 2;
        int startY = (this.height - cardH) / 2;

        for (int i = 0; i < 3; i++) {
            int cx = startX + i * (cardW + gap);
            int cy = startY;
            boolean hover = mouseX >= cx && mouseX <= cx + cardW && mouseY >= cy && mouseY <= cy + cardH;
            BiohazardCardId card = cards[i];
            int accent = card.rarity.accentColor;

            int bg = hover ? 0xE6222936 : 0xD8141820;
            g.fill(cx, cy, cx + cardW, cy + cardH, bg);
            g.renderOutline(cx, cy, cardW, cardH, hover ? 0xFFFFFFFF : accent);
            g.fill(cx + 1, cy + 1, cx + cardW - 1, cy + 5, accent);

            // 快捷键徽章 [1] [2] [3]
            g.drawString(this.font, "[" + (i + 1) + "]", cx + 8, cy + 12, 0xFFD8DEE9, true);
            Component rarityLabel = Component.translatable("biohazard.rarity." + card.rarity.name().toLowerCase());
            int rw = this.font.width(rarityLabel);
            g.drawString(this.font, rarityLabel, cx + cardW - rw - 8, cy + 12, accent, true);

            Component name = Component.translatable(card.nameKey());
            g.drawCenteredString(this.font, name, cx + cardW / 2, cy + 30, card.badgeColor);

            Component link = Component.translatable(card.linkKey());
            g.drawCenteredString(this.font, link, cx + cardW / 2, cy + 44, 0xFF88C0D0);

            // 共鸣羁绊标签 + 当前进度 (x/2)
            BiohazardSynergy syn = card.synergy;
            int ownedCount = BiohazardSynergy.countTag(BiohazardClientState.ownedCards(), syn);
            Component synTxt = Component.translatable(syn.nameKey())
                    .append(" (" + Math.min(syn.threshold, ownedCount + 1) + "/" + syn.threshold + ")");
            g.drawCenteredString(this.font, synTxt, cx + cardW / 2, cy + 58, syn.color);

            Component desc = Component.translatable(card.descKey());
            g.drawWordWrap(this.font, desc, cx + 10, cy + 76, cardW - 20, 0xFFE5E9F0);
        }

        // 重随按钮 [R]
        int rw = 152;
        int rh = 22;
        int rx = (this.width - rw) / 2;
        int ry = startY + cardH + 12;
        boolean rHover = mouseX >= rx && mouseX <= rx + rw && mouseY >= ry && mouseY <= ry + rh;
        int rBorder = freeReroll ? 0xFF4ECDC4 : 0xFFEBCB8B;
        g.fill(rx, ry, rx + rw, ry + rh, rHover ? 0xE6222D38 : 0xD412161E);
        g.renderOutline(rx, ry, rw, rh, rHover ? 0xFFFFFFFF : rBorder);
        Component rText = freeReroll
                ? Component.translatable("biohazard.draft.reroll_free")
                : Component.translatable("biohazard.draft.reroll_gold", BiohazardRules.DRAFT_REROLL_GOLD);
        g.drawCenteredString(this.font, rText, rx + rw / 2, ry + 7, freeReroll ? 0xFF4ECDC4 : 0xFFEBCB8B);

        super.render(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int cardW = 136;
            int cardH = 160;
            int gap = 14;
            int totalW = cardW * 3 + gap * 2;
            int startX = (this.width - totalW) / 2;
            int startY = (this.height - cardH) / 2;
            for (int i = 0; i < 3; i++) {
                int cx = startX + i * (cardW + gap);
                if (mouseX >= cx && mouseX <= cx + cardW && mouseY >= startY && mouseY <= startY + cardH) {
                    pickSlot(i);
                    return true;
                }
            }
            int rw = 152;
            int rh = 22;
            int rx = (this.width - rw) / 2;
            int ry = startY + cardH + 12;
            if (mouseX >= rx && mouseX <= rx + rw && mouseY >= ry && mouseY <= ry + rh) {
                requestReroll();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_1 || keyCode == GLFW.GLFW_KEY_KP_1) {
            pickSlot(0);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_2 || keyCode == GLFW.GLFW_KEY_KP_2) {
            pickSlot(1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_3 || keyCode == GLFW.GLFW_KEY_KP_3) {
            pickSlot(2);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_R) {
            requestReroll();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void pickSlot(int slot) {
        ClientPlayNetworking.send(new BiohazardPayloads.BioDraftPickC2SPayload((byte) slot));
        BiohazardClientState.clearDraftOffer();
        this.onClose();
    }

    private void requestReroll() {
        ClientPlayNetworking.send(new BiohazardPayloads.BioDraftPickC2SPayload(BiohazardPayloads.BioDraftPickC2SPayload.SLOT_REROLL));
    }
}
