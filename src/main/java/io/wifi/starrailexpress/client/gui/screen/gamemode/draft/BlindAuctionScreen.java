package io.wifi.starrailexpress.client.gui.screen.gamemode.draft;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.content.vote.client.SpecialDraftClientCache;
import io.wifi.starrailexpress.network.packet.BlindAuctionBidC2SPacket;
import io.wifi.starrailexpress.network.packet.BlindAuctionSyncS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.List;
import java.util.Map;

public class BlindAuctionScreen extends SpecialDraftScreen {
    private static final int CARD_H = 98;
    private static final int[] BID_STEPS = {10, 25, 50, 75, 100};

    private int hoveredLot = -1;
    private int selectedLot = 0;
    private int selectedAmount = 25;
    private int hoveredAmountIdx = -1;
    private boolean hoverSubmit = false;
    private boolean hoverPass = false;

    public BlindAuctionScreen() {
        super(Component.translatable("gui.sre.blind_auction.title").withStyle(ChatFormatting.GOLD));
    }

    @Override
    public void tick() {
        super.tick();
        SpecialDraftClientCache.tickTimers();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        BlindAuctionSyncS2CPacket pkt = SpecialDraftClientCache.getBlindAuction();
        if (pkt == null || !pkt.active())
            return;

        int seconds = Math.max(0, pkt.remainingTicks() / 20);
        Component status = Component.translatable("gui.sre.blind_auction.status",
                pkt.batchIndex(), pkt.totalBatches(), pkt.myChips(), seconds);
        drawTitleBar(g, title, status);

        int mainX = PAD;
        int mainY = PAD + 24;
        int mainW = width - PAD * 2;
        int panelH = Math.max(150, height - mainY - PAD);
        drawPanel(g, mainX, mainY, mainW, panelH);

        List<BlindAuctionSyncS2CPacket.LotEntry> lots = pkt.currentLots();
        if (!lots.isEmpty() && (selectedLot < 0 || selectedLot >= lots.size())) {
            selectedLot = 0;
        }
        if (pkt.myChips() > 0 && selectedAmount <= 0) {
            selectedAmount = Math.min(25, pkt.myChips());
        }
        selectedAmount = Math.min(pkt.myChips(), selectedAmount);

        g.drawString(font, Component.translatable("gui.sre.blind_auction.hint"), mainX + PAD, mainY + PAD, TEXT, false);

        int count = Math.max(1, lots.size());
        int innerW = mainW - PAD * 2;
        int cardW = Math.max(96, (innerW - GAP * (count - 1)) / count);
        int cardY = mainY + PAD + 18;
        hoveredLot = -1;

        for (int i = 0; i < lots.size(); i++) {
            BlindAuctionSyncS2CPacket.LotEntry lot = lots.get(i);
            int cx = mainX + PAD + i * (cardW + GAP);
            boolean hover = inside(mouseX, mouseY, cx, cardY, cardW, CARD_H);
            if (hover)
                hoveredLot = i;
            boolean isSelected = i == selectedLot || i == pkt.mySelectedLot();
            SRERole role = getRoleByPath(lot.roleId());

            g.fillGradient(cx, cardY, cx + cardW, cardY + CARD_H,
                    isSelected ? 0xFF3A2E12 : SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0xCC),
                    isSelected ? 0xFF1F1809 : SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM_ALT, 0xCC));
            g.renderOutline(cx, cardY, cardW, CARD_H, hover || isSelected ? GOLD : SRETheme.CARD_BORDER);

            if (role != null) {
                Component rName = RoleUtils.getRoleName(role).copy()
                        .withStyle(s -> s.withColor(getRoleDisplayColor(role)).withBold(true));
                g.drawCenteredString(font, trim(rName.getString(), cardW - 12), cx + cardW / 2, cardY + 18, TEXT);
                g.drawCenteredString(font, trim(getFactionName(role).getString(), cardW - 12),
                        cx + cardW / 2, cardY + 36, getFactionColor(role));
            }
            if (pkt.resultShown()) {
                // 暗标竞拍全程匿名：只显示是否成交与成交价，不显示中标者
                Component winText = lot.winningBid() <= 0
                        ? Component.translatable("gui.sre.blind_auction.unsold").withStyle(ChatFormatting.GRAY)
                        : Component.translatable("gui.sre.blind_auction.won_anonymous", lot.winningBid())
                                .withStyle(ChatFormatting.GREEN);
                g.drawCenteredString(font, trim(winText.getString(), cardW - 10), cx + cardW / 2, cardY + 68, GREEN);
            } else if (pkt.mySelectedLot() == i && pkt.myBidAmount() > 0) {
                g.drawCenteredString(font,
                        Component.translatable("gui.sre.blind_auction.my_bid", pkt.myBidAmount()),
                        cx + cardW / 2, cardY + 68, GOLD);
            }
        }

        // 出价按钮条
        int controlsY = cardY + CARD_H + GAP;
        hoveredAmountIdx = -1;
        hoverSubmit = false;
        hoverPass = false;

        boolean canBid = !pkt.resultShown() && pkt.myChips() > 0 && !lots.isEmpty()
                && !isAlreadyWinner(pkt);
        int bx = mainX + PAD;
        for (int i = 0; i < BID_STEPS.length; i++) {
            boolean isAllIn = (i == BID_STEPS.length - 1);
            int val = isAllIn ? pkt.myChips() : BID_STEPS[i];
            int bw = 52;
            boolean enabled = canBid && val > 0 && pkt.myChips() >= val;
            boolean hover = enabled && inside(mouseX, mouseY, bx, controlsY, bw, 22);
            if (hover)
                hoveredAmountIdx = i;
            boolean active = selectedAmount == val && val > 0;
            Component label = isAllIn
                    ? Component.translatable("gui.sre.blind_auction.all_in")
                    : Component.literal(String.valueOf(val));
            drawButton(g, bx, controlsY, bw, 22, label, hover || active, enabled);
            bx += bw + 6;
        }

        int submitX = bx + 6;
        int submitW = 112;
        hoverSubmit = canBid && selectedAmount > 0 && inside(mouseX, mouseY, submitX, controlsY, submitW, 22);
        drawButton(g, submitX, controlsY, submitW, 22,
                Component.translatable("gui.sre.blind_auction.submit", Math.max(1, selectedAmount)),
                hoverSubmit, canBid && selectedAmount > 0);

        int passX = submitX + submitW + 6;
        int passW = 92;
        hoverPass = canBid && inside(mouseX, mouseY, passX, controlsY, passW, 22);
        drawButton(g, passX, controlsY, passW, 22,
                Component.translatable("gui.sre.blind_auction.pass"), hoverPass, canBid);

        int detailY = controlsY + 30;
        int detailH = Math.max(66, mainY + panelH - PAD - detailY);
        int previewIdx = hoveredLot >= 0 ? hoveredLot : selectedLot;
        SRERole preview = previewIdx >= 0 && previewIdx < lots.size() ? getRoleByPath(lots.get(previewIdx).roleId()) : null;
        drawRoleDetailBox(g, mainX + PAD, detailY, innerW, detailH, preview);
    }

    private boolean isAlreadyWinner(BlindAuctionSyncS2CPacket pkt) {
        if (minecraft == null || minecraft.player == null)
            return false;
        String myName = minecraft.player.getName().getString();
        for (Map.Entry<String, String> entry : pkt.wonRoles().entrySet()) {
            if (myName.equals(entry.getKey()))
                return true;
        }
        return false;
    }

    @Override
    protected SRERole getInspectRole() {
        BlindAuctionSyncS2CPacket pkt = SpecialDraftClientCache.getBlindAuction();
        if (pkt == null || pkt.currentLots().isEmpty())
            return null;
        int idx = hoveredLot >= 0 ? hoveredLot : selectedLot;
        if (idx >= 0 && idx < pkt.currentLots().size()) {
            return getRoleByPath(pkt.currentLots().get(idx).roleId());
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        BlindAuctionSyncS2CPacket pkt = SpecialDraftClientCache.getBlindAuction();
        if (button != 0 || pkt == null || pkt.resultShown())
            return super.mouseClicked(mouseX, mouseY, button);
        if (hoveredLot >= 0 && hoveredLot < pkt.currentLots().size()) {
            playClickSound();
            selectedLot = hoveredLot;
            return true;
        }
        if (hoveredAmountIdx >= 0) {
            int val = (hoveredAmountIdx == BID_STEPS.length - 1)
                    ? pkt.myChips()
                    : BID_STEPS[hoveredAmountIdx];
            if (val > 0 && val <= pkt.myChips()) {
                playClickSound();
                selectedAmount = val;
            }
            return true;
        }
        if (hoverSubmit && selectedLot >= 0 && selectedLot < pkt.currentLots().size() && selectedAmount > 0) {
            playClickSound();
            ClientPlayNetworking.send(new BlindAuctionBidC2SPacket(selectedLot, Math.min(pkt.myChips(), selectedAmount)));
            return true;
        }
        if (hoverPass) {
            playClickSound();
            ClientPlayNetworking.send(new BlindAuctionBidC2SPacket(-1, 0));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
