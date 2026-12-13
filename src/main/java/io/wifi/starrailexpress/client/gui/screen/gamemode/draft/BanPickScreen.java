package io.wifi.starrailexpress.client.gui.screen.gamemode.draft;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.content.vote.client.SpecialDraftClientCache;
import io.wifi.starrailexpress.network.packet.BanPickSubmitC2SPacket;
import io.wifi.starrailexpress.network.packet.BanPickSyncS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.*;

public class BanPickScreen extends SpecialDraftScreen {
    private static final int COLS = 4;
    private static final int CARD_H = 34;

    private int hoveredIndex = -1;
    private int scrollOffset = 0;
    private int maxScroll = 0;

    public BanPickScreen() {
        super(Component.translatable("gui.sre.ban_pick.title").withStyle(ChatFormatting.GOLD));
    }

    @Override
    public void tick() {
        super.tick();
        SpecialDraftClientCache.tickTimers();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        BanPickSyncS2CPacket pkt = SpecialDraftClientCache.getBanPick();
        if (pkt == null || !pkt.active())
            return;

        int seconds = Math.max(0, pkt.remainingTicks() / 20);
        Component status = pkt.resultShown()
                ? Component.translatable("gui.sre.ban_pick.result_status", seconds)
                : Component.translatable("gui.sre.ban_pick.progress", pkt.votedPlayerCount(), pkt.totalPlayerCount(),
                        seconds);
        drawTitleBar(g, title, status);

        int mainX = PAD;
        int mainY = PAD + 24;
        int mainW = width - PAD * 2;
        int detailH = 92;
        int gridPanelH = Math.max(120, height - mainY - detailH - GAP - PAD);
        drawPanel(g, mainX, mainY, mainW, gridPanelH);

        Component subTitle = pkt.resultShown()
                ? Component.translatable("gui.sre.ban_pick.banned_summary")
                : Component.translatable("gui.sre.ban_pick.hint");
        g.drawString(font, subTitle, mainX + PAD, mainY + PAD, TEXT, false);

        List<String> candidates = pkt.candidateRoleIds();
        int gridX = mainX + PAD;
        int gridY = mainY + PAD + 18;
        int gridW = mainW - PAD * 2;
        int gridH = Math.max(48, gridPanelH - PAD * 2 - 18);
        int cardW = Math.max(96, (gridW - GAP * (COLS - 1)) / COLS);
        int rows = (candidates.size() + COLS - 1) / COLS;
        int contentH = rows * (CARD_H + GAP);
        maxScroll = Math.max(0, contentH - gridH);
        scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll);

        hoveredIndex = -1;
        Set<String> bannedSet = new HashSet<>(pkt.bannedRoleIds());
        g.enableScissor(gridX, gridY, gridX + gridW, gridY + gridH);
        for (int i = 0; i < candidates.size(); i++) {
            int row = i / COLS;
            int col = i % COLS;
            int x = gridX + col * (cardW + GAP);
            int y = gridY - scrollOffset + row * (CARD_H + GAP);
            if (y + CARD_H < gridY || y > gridY + gridH)
                continue;

            String roleId = candidates.get(i);
            SRERole role = getRoleByPath(roleId);
            boolean isMyBan = roleId.equals(pkt.myBanRoleId());
            boolean isBanned = bannedSet.contains(roleId);
            boolean hover = inside(mouseX, mouseY, x, y, cardW, CARD_H)
                    && inside(mouseX, mouseY, gridX, gridY, gridW, gridH);
            if (hover) {
                hoveredIndex = i;
            }

            int bgTop = isBanned ? 0x88521616 : (isMyBan ? 0x88423110 : SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0xCC));
            int bgBottom = isBanned ? 0x88310B0B : (isMyBan ? 0x88241B08 : SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM_ALT, 0xCC));
            int outline = isBanned ? RED : (hover || isMyBan ? GOLD : SRETheme.CARD_BORDER);
            g.fillGradient(x, y, x + cardW, y + CARD_H, bgTop, bgBottom);
            g.renderOutline(x, y, cardW, CARD_H, outline);

            Component name = role != null
                    ? RoleUtils.getRoleName(role).copy().withStyle(s -> s.withColor(getFactionColor(role)))
                    : Component.literal(roleId);
            g.drawString(font, trim(name.getString(), cardW - 12), x + 6, y + 6, TEXT, false);

            if (pkt.resultShown()) {
                int votes = pkt.voteCounts().getOrDefault(roleId, 0);
                String tag = isBanned ? "BAN (" + votes + ")" : (votes > 0 ? votes + SreI18n.tr("sre.auto.be0e0309517a") : "");
                if (!tag.isEmpty()) {
                    g.drawString(font, tag, x + 6, y + 20, isBanned ? RED : MUTED, false);
                }
            } else if (isMyBan) {
                g.drawString(font, Component.translatable("gui.sre.ban_pick.my_vote"), x + 6, y + 20, GOLD, false);
            }
        }
        g.disableScissor();

        int detailY = mainY + gridPanelH + GAP;
        SRERole previewRole = (hoveredIndex >= 0 && hoveredIndex < candidates.size())
                ? getRoleByPath(candidates.get(hoveredIndex))
                : getRoleByPath(pkt.myBanRoleId());
        drawRoleDetailBox(g, mainX, detailY, mainW, detailH, previewRole);
    }

    @Override
    protected SRERole getInspectRole() {
        BanPickSyncS2CPacket pkt = SpecialDraftClientCache.getBanPick();
        if (pkt == null)
            return null;
        if (hoveredIndex >= 0 && hoveredIndex < pkt.candidateRoleIds().size()) {
            return getRoleByPath(pkt.candidateRoleIds().get(hoveredIndex));
        }
        return getRoleByPath(pkt.myBanRoleId());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        BanPickSyncS2CPacket pkt = SpecialDraftClientCache.getBanPick();
        if (button == 0 && pkt != null && !pkt.resultShown()
                && hoveredIndex >= 0 && hoveredIndex < pkt.candidateRoleIds().size()) {
            playClickSound();
            ClientPlayNetworking.send(new BanPickSubmitC2SPacket(pkt.candidateRoleIds().get(hoveredIndex)));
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
