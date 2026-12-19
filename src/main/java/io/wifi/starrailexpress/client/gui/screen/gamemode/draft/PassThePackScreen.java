package io.wifi.starrailexpress.client.gui.screen.gamemode.draft;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.content.vote.client.SpecialDraftClientCache;
import io.wifi.starrailexpress.network.packet.PassThePackPickC2SPacket;
import io.wifi.starrailexpress.network.packet.PassThePackSyncS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.List;

public class PassThePackScreen extends SpecialDraftScreen {
    private static final int CARD_H = 104;
    private int hoveredCard = -1;

    public PassThePackScreen() {
        super(Component.translatable("gui.sre.pass_the_pack.title").withStyle(ChatFormatting.GOLD));
    }

    @Override
    public void tick() {
        super.tick();
        SpecialDraftClientCache.tickTimers();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        PassThePackSyncS2CPacket pkt = SpecialDraftClientCache.getPassThePack();
        if (pkt == null || !pkt.active())
            return;

        int seconds = Math.max(0, pkt.remainingTicks() / 20);
        Component status = Component.translatable("gui.sre.pass_the_pack.status",
                pkt.stepIndex(), pkt.totalSteps(), pkt.completedCount(), pkt.totalPlayerCount(), seconds);
        drawTitleBar(g, title, status);

        int leftW = Math.min(240, Math.max(170, width / 4));
        int panelY = PAD + 24;
        int panelH = Math.max(120, height - panelY - PAD);
        drawPanel(g, PAD, panelY, leftW, panelH);

        g.drawString(font, Component.translatable("gui.sre.pass_the_pack.chain"), PAD + PAD, panelY + PAD, GOLD, false);
        // 匿名化：只按传递顺序显示第几号玩家，不再显示玩家名
        int seats = pkt.totalSteps();
        for (int i = 0; i < seats; i++) {
            int rowY = panelY + PAD + 22 + i * 26;
            boolean active = (i + 1) == pkt.stepIndex();
            boolean done = (i + 1) < pkt.stepIndex();
            int outline = active ? GOLD : (done ? GREEN : SRETheme.CARD_BORDER);
            g.fillGradient(PAD + PAD, rowY, PAD + leftW - PAD, rowY + 22,
                    SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, active ? 0xEE : 0x88),
                    SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM_ALT, active ? 0xEE : 0x88));
            g.renderOutline(PAD + PAD, rowY, leftW - PAD * 2, 22, outline);
            String label = trim(Component.translatable("gui.sre.pass_the_pack.seat", i + 1).getString(), leftW - 32);
            g.drawString(font, label, PAD + PAD + 6, rowY + 7, active ? GOLD : (done ? GREEN : TEXT), false);
        }

        int rightX = PAD + leftW + GAP;
        int rightW = Math.max(180, width - rightX - PAD);
        drawPanel(g, rightX, panelY, rightW, panelH);

        hoveredCard = -1;
        List<String> pack = pkt.currentPackRoleIds();
        SRERole lockedRole = getRoleByPath(pkt.myLockedRoleId());

        if (lockedRole != null) {
            Component pickedHint = Component.translatable("gui.sre.pass_the_pack.locked",
                    RoleUtils.getRoleName(lockedRole).copy().withStyle(s -> s.withColor(getRoleDisplayColor(lockedRole))));
            g.drawString(font, pickedHint, rightX + PAD, panelY + PAD, GREEN, false);
            drawRoleDetailBox(g, rightX + PAD, panelY + PAD + 24, rightW - PAD * 2, panelH - PAD * 2 - 24, lockedRole);
            return;
        }

        if (pack.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("gui.sre.pass_the_pack.waiting"),
                    rightX + rightW / 2, panelY + panelH / 2 - 4, MUTED);
            return;
        }

        g.drawString(font, Component.translatable("gui.sre.pass_the_pack.pick_hint", pack.size()),
                rightX + PAD, panelY + PAD, TEXT, false);

        int count = pack.size();
        int cardsW = rightW - PAD * 2;
        int cardW = Math.max(72, (cardsW - GAP * Math.max(0, count - 1)) / Math.max(1, count));
        int cardY = panelY + PAD + 22;
        for (int i = 0; i < count; i++) {
            int cx = rightX + PAD + i * (cardW + GAP);
            boolean hover = inside(mouseX, mouseY, cx, cardY, cardW, CARD_H);
            if (hover)
                hoveredCard = i;
            SRERole role = getRoleByPath(pack.get(i));
            g.fillGradient(cx, cardY, cx + cardW, cardY + CARD_H,
                    hover ? 0xFF3A2E12 : SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0xCC),
                    hover ? 0xFF1F1809 : SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM_ALT, 0xCC));
            g.renderOutline(cx, cardY, cardW, CARD_H, hover ? GOLD : SRETheme.CARD_BORDER);
            if (role != null) {
                Component rName = RoleUtils.getRoleName(role).copy()
                        .withStyle(s -> s.withColor(getRoleDisplayColor(role)).withBold(true));
                g.drawCenteredString(font, trim(rName.getString(), cardW - 10), cx + cardW / 2, cardY + 28, TEXT);
                Component team = getFactionName(role);
                g.drawCenteredString(font, trim(team.getString(), cardW - 10), cx + cardW / 2, cardY + 48,
                        getFactionColor(role));
            }
        }

        int detailY = cardY + CARD_H + GAP;
        int detailH = Math.max(70, panelY + panelH - PAD - detailY);
        SRERole preview = hoveredCard >= 0 && hoveredCard < pack.size() ? getRoleByPath(pack.get(hoveredCard)) : null;
        drawRoleDetailBox(g, rightX + PAD, detailY, cardsW, detailH, preview);
    }

    @Override
    protected SRERole getInspectRole() {
        PassThePackSyncS2CPacket pkt = SpecialDraftClientCache.getPassThePack();
        if (pkt == null)
            return null;
        if (hoveredCard >= 0 && hoveredCard < pkt.currentPackRoleIds().size()) {
            return getRoleByPath(pkt.currentPackRoleIds().get(hoveredCard));
        }
        return getRoleByPath(pkt.myLockedRoleId());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        PassThePackSyncS2CPacket pkt = SpecialDraftClientCache.getPassThePack();
        if (button == 0 && pkt != null && hoveredCard >= 0 && hoveredCard < pkt.currentPackRoleIds().size()
                && pkt.myLockedRoleId().isEmpty()) {
            playClickSound();
            ClientPlayNetworking.send(new PassThePackPickC2SPacket(hoveredCard));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
