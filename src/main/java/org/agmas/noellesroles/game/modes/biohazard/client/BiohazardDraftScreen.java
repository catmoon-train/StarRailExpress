package org.agmas.noellesroles.game.modes.biohazard.client;

import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardSynergy;
import org.lwjgl.glfw.GLFW;

@Environment(EnvType.CLIENT)
public class BiohazardDraftScreen extends Screen {
    private final BiohazardCardId[] cards = new BiohazardCardId[3];
    private boolean freeReroll;
    private final long openMs = System.currentTimeMillis();
    private int lastHoveredIdx = -1;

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
        float openU = Mth.clamp((System.currentTimeMillis() - openMs) / 180.0F, 0.0F, 1.0F);
        int slideY = Math.round((1.0F - openU) * (1.0F - openU) * 14.0F);

        g.drawCenteredString(this.font, Component.translatable("biohazard.draft.title"),
                this.width / 2, Math.max(20, this.height / 2 - 114) + slideY, 0xFFEBCB8B);
        g.drawCenteredString(this.font, Component.translatable("biohazard.draft.hint"),
                this.width / 2, Math.max(34, this.height / 2 - 98) + slideY, 0xFFAAB4C0);

        int balance = (this.minecraft != null && this.minecraft.player != null)
                ? SREPlayerShopComponent.KEY.get(this.minecraft.player).balance
                : 0;
        Component slotsInfo = Component.translatable("biohazard.draft.slots",
                BiohazardClientState.ownedCards().size(), BiohazardClientState.draftSlots(), balance);
        g.drawCenteredString(this.font, slotsInfo,
                this.width / 2, Math.max(46, this.height / 2 - 86) + slideY, 0xFF88C0D0);

        int cardW = 136;
        int cardH = 160;
        int gap = 14;
        int totalW = cardW * 3 + gap * 2;
        int startX = (this.width - totalW) / 2;
        int startY = (this.height - cardH) / 2 + slideY;

        int hoveredIdx = -1;
        for (int i = 0; i < 3; i++) {
            int cx = startX + i * (cardW + gap);
            boolean hover = mouseX >= cx && mouseX <= cx + cardW && mouseY >= startY && mouseY <= startY + cardH;
            if (hover) hoveredIdx = i;
            int cy = startY - (hover ? 4 : 0);
            BiohazardCardId card = cards[i];
            int accent = card.rarity.accentColor;

            int bg = hover ? 0xEA222A38 : 0xD8141820;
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
            boolean completesSyn = ownedCount + 1 == syn.threshold;
            Component synTxt = Component.literal(completesSyn ? "★ " : "")
                    .append(Component.translatable(syn.nameKey()))
                    .append(" (" + Math.min(syn.threshold, ownedCount + 1) + "/" + syn.threshold + ")");
            g.drawCenteredString(this.font, synTxt, cx + cardW / 2, cy + 58, completesSyn ? 0xFFFFD166 : syn.color);

            Component desc = Component.translatable(card.descKey());
            g.drawWordWrap(this.font, desc, cx + 10, cy + 76, cardW - 20, 0xFFE5E9F0);
        }

        if (hoveredIdx != lastHoveredIdx) {
            lastHoveredIdx = hoveredIdx;
            if (hoveredIdx >= 0 && this.minecraft != null && this.minecraft.player != null) {
                this.minecraft.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.28F, 1.35F);
            }
        }

        // 重随按钮 [R]
        int rw = 166;
        int rh = 22;
        int rx = (this.width - rw) / 2;
        int ry = startY + cardH + 10;
        boolean canAfford = freeReroll || balance >= BiohazardRules.DRAFT_REROLL_GOLD;
        boolean rHover = mouseX >= rx && mouseX <= rx + rw && mouseY >= ry && mouseY <= ry + rh;
        int rBorder = freeReroll ? 0xFF4ECDC4 : (canAfford ? 0xFFEBCB8B : 0xFFFF595E);
        g.fill(rx, ry, rx + rw, ry + rh, rHover ? 0xE6222D38 : 0xD412161E);
        g.renderOutline(rx, ry, rw, rh, rHover ? 0xFFFFFFFF : rBorder);
        Component rText = freeReroll
                ? Component.translatable("biohazard.draft.reroll_free")
                : Component.translatable("biohazard.draft.reroll_gold", BiohazardRules.DRAFT_REROLL_GOLD);
        g.drawCenteredString(this.font, rText, rx + rw / 2, ry + 7, rBorder);

        if (hoveredIdx >= 0) {
            BiohazardSynergy syn = cards[hoveredIdx].synergy;
            int boxW = Math.min(totalW, 380);
            int boxX = (this.width - boxW) / 2;
            int boxY = ry + rh + 8;
            g.fill(boxX, boxY, boxX + boxW, boxY + 28, 0xCC0D121A);
            g.renderOutline(boxX, boxY, boxW, 28, syn.color);
            Component preview = Component.translatable(syn.nameKey())
                    .append(": ").append(Component.translatable(syn.descKey()));
            g.drawWordWrap(this.font, preview, boxX + 8, boxY + 5, boxW - 16, 0xFFD8DEE9);
        }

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
            int rw = 166;
            int rh = 22;
            int rx = (this.width - rw) / 2;
            int ry = startY + cardH + 10;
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
        if (!BiohazardClientState.isActive()) return;
        ClientPlayNetworking.send(new BiohazardPayloads.BioDraftPickC2SPayload((byte) slot));
        BiohazardClientState.clearDraftOffer();
        this.onClose();
    }

    private void requestReroll() {
        if (!BiohazardClientState.isActive()) return;
        ClientPlayNetworking.send(new BiohazardPayloads.BioDraftPickC2SPayload(BiohazardPayloads.BioDraftPickC2SPayload.SLOT_REROLL));
    }
}
