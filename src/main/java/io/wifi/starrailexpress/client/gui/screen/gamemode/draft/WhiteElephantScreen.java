package io.wifi.starrailexpress.client.gui.screen.gamemode.draft;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.content.vote.client.SpecialDraftClientCache;
import io.wifi.starrailexpress.network.packet.WhiteElephantActionC2SPacket;
import io.wifi.starrailexpress.network.packet.WhiteElephantSyncS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.List;

public class WhiteElephantScreen extends SpecialDraftScreen {
    private static final int COLS = 4;
    private static final int CARD_H = 44;

    private int hoveredSlot = -1;
    private int scrollOffset = 0;
    private int maxScroll = 0;

    public WhiteElephantScreen() {
        super(Component.translatable("gui.sre.white_elephant.title").withStyle(ChatFormatting.GOLD));
    }

    @Override
    public void tick() {
        super.tick();
        SpecialDraftClientCache.tickTimers();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        WhiteElephantSyncS2CPacket pkt = SpecialDraftClientCache.getWhiteElephant();
        if (pkt == null || !pkt.active())
            return;

        int seconds = Math.max(0, pkt.remainingTicks() / 20);
        boolean myTurn = minecraft != null && minecraft.player != null
                && minecraft.player.getUUID().toString().equals(pkt.activePlayerUuid());
        Component status = myTurn
                ? Component.translatable("gui.sre.white_elephant.your_turn", seconds).withStyle(ChatFormatting.GREEN)
                : Component.translatable("gui.sre.white_elephant.other_turn", seconds);
        drawTitleBar(g, title, status);

        int mainX = PAD;
        int mainY = PAD + 24;
        int mainW = width - PAD * 2;
        int detailH = 92;
        int boardH = Math.max(120, height - mainY - detailH - GAP - PAD);
        drawPanel(g, mainX, mainY, mainW, boardH);

        g.drawString(font, Component.translatable("gui.sre.white_elephant.hint", pkt.maxSteals()),
                mainX + PAD, mainY + PAD, TEXT, false);

        List<WhiteElephantSyncS2CPacket.SlotEntry> slots = pkt.slots();
        int gridX = mainX + PAD;
        int gridY = mainY + PAD + 18;
        int gridW = mainW - PAD * 2;
        int gridH = Math.max(48, boardH - PAD * 2 - 18);
        int cardW = Math.max(88, (gridW - GAP * (COLS - 1)) / COLS);
        int rows = (slots.size() + COLS - 1) / COLS;
        int contentH = rows * (CARD_H + GAP);
        maxScroll = Math.max(0, contentH - gridH);
        scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll);
        hoveredSlot = -1;
        String myUuid = minecraft != null && minecraft.player != null ? minecraft.player.getUUID().toString() : "";

        g.enableScissor(gridX, gridY, gridX + gridW, gridY + gridH);
        for (int i = 0; i < slots.size(); i++) {
            WhiteElephantSyncS2CPacket.SlotEntry slot = slots.get(i);
            int row = i / COLS;
            int col = i % COLS;
            int x = gridX + col * (cardW + GAP);
            int y = gridY - scrollOffset + row * (CARD_H + GAP);
            if (y + CARD_H < gridY || y > gridY + gridH)
                continue;

            boolean canFlip = myTurn && !slot.revealed();
            boolean canSteal = myTurn && slot.revealed()
                    && !myUuid.equals(slot.ownerUuid())
                    && slot.slotIndex() != pkt.forbiddenSlot()
                    && slot.stealCount() < pkt.maxSteals();
            boolean hover = inside(mouseX, mouseY, x, y, cardW, CARD_H)
                    && inside(mouseX, mouseY, gridX, gridY, gridW, gridH);
            if (hover)
                hoveredSlot = slot.slotIndex();

            int bgTop = !slot.revealed() ? 0xAA1F2937
                    : (myUuid.equals(slot.ownerUuid()) ? 0xAA163D24 : SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0xCC));
            int bgBottom = !slot.revealed() ? 0xAA111827
                    : (myUuid.equals(slot.ownerUuid()) ? 0xAA0E2516 : SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM_ALT, 0xCC));
            int outline = hover && (canFlip || canSteal) ? GOLD
                    : (slot.slotIndex() == pkt.forbiddenSlot() ? RED : SRETheme.CARD_BORDER);
            g.fillGradient(x, y, x + cardW, y + CARD_H, bgTop, bgBottom);
            g.renderOutline(x, y, cardW, CARD_H, outline);

            if (!slot.revealed()) {
                g.drawCenteredString(font, Component.translatable("gui.sre.white_elephant.mystery_slot", slot.slotIndex() + 1),
                        x + cardW / 2, y + 17, BLUE);
            } else {
                SRERole role = getRoleByPath(slot.roleId());
                Component roleName = role != null
                        ? RoleUtils.getRoleName(role).copy().withStyle(s -> s.withColor(getFactionColor(role)))
                        : Component.literal(slot.roleId());
                g.drawString(font, trim(roleName.getString(), cardW - 12), x + 6, y + 6, TEXT, false);
                // 匿名化：只区分自己的槽位与已被他人占据的槽位，不显示任何玩家名
                Component ownerInfo = Component.translatable(
                        myUuid.equals(slot.ownerUuid())
                                ? "gui.sre.white_elephant.owner_mine"
                                : "gui.sre.white_elephant.owner_other",
                        slot.stealCount(), pkt.maxSteals());
                g.drawString(font, trim(ownerInfo.getString(), cardW - 12), x + 6, y + 22, MUTED, false);
            }
        }
        g.disableScissor();

        int detailY = mainY + boardH + GAP;
        SRERole preview = null;
        if (hoveredSlot >= 0 && hoveredSlot < slots.size() && slots.get(hoveredSlot).revealed()) {
            preview = getRoleByPath(slots.get(hoveredSlot).roleId());
        }
        drawRoleDetailBox(g, mainX, detailY, mainW, detailH, preview);
    }

    @Override
    protected SRERole getInspectRole() {
        WhiteElephantSyncS2CPacket pkt = SpecialDraftClientCache.getWhiteElephant();
        if (pkt != null && hoveredSlot >= 0 && hoveredSlot < pkt.slots().size() && pkt.slots().get(hoveredSlot).revealed()) {
            return getRoleByPath(pkt.slots().get(hoveredSlot).roleId());
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        WhiteElephantSyncS2CPacket pkt = SpecialDraftClientCache.getWhiteElephant();
        if (button != 0 || pkt == null || hoveredSlot < 0 || hoveredSlot >= pkt.slots().size()) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        boolean myTurn = minecraft != null && minecraft.player != null
                && minecraft.player.getUUID().toString().equals(pkt.activePlayerUuid());
        if (!myTurn)
            return super.mouseClicked(mouseX, mouseY, button);

        WhiteElephantSyncS2CPacket.SlotEntry slot = pkt.slots().get(hoveredSlot);
        if (!slot.revealed()) {
            playClickSound();
            ClientPlayNetworking.send(new WhiteElephantActionC2SPacket(WhiteElephantActionC2SPacket.ACTION_FLIP, slot.slotIndex()));
            return true;
        }
        String myUuid = minecraft.player.getUUID().toString();
        if (!myUuid.equals(slot.ownerUuid()) && slot.slotIndex() != pkt.forbiddenSlot()
                && slot.stealCount() < pkt.maxSteals()) {
            playClickSound();
            ClientPlayNetworking.send(new WhiteElephantActionC2SPacket(WhiteElephantActionC2SPacket.ACTION_STEAL, slot.slotIndex()));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (maxScroll > 0) {
            scrollOffset = Mth.clamp(scrollOffset - (int) Math.signum(scrollY) * (CARD_H + GAP), 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
