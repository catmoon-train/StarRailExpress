package net.exmo.sre.npc.client;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.exmo.sre.npc.data.NpcItemSpec;
import net.exmo.sre.npc.data.NpcTradeOffer;
import net.exmo.sre.npc.network.NpcPayloads;
import net.exmo.sre.npc.runtime.NpcItemStackHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * NPC 交易 / 以物换物界面：展示金币、兑换配方物品图标与限制状态。
 */
@Environment(EnvType.CLIENT)
public class NpcTradeScreen extends Screen {

    private static final int ROW_H = 38;
    private final int entityId;
    private final String titleText;
    private final int playerCoins;
    private final List<NpcTradeOffer> offers;
    private final Map<String, Boolean> lockedMap;
    private final Map<String, Integer> remainingUsesMap;
    private final List<HoverItem> hoverItems = new ArrayList<>();
    private int scrollOffset = 0;
    private int panelX, panelY, panelW, panelH;

    private record HoverItem(int x, int y, ItemStack stack) {
    }

    public NpcTradeScreen(int entityId, String titleText, int playerCoins,
                          List<NpcTradeOffer> offers, Map<String, Boolean> lockedMap,
                          Map<String, Integer> remainingUsesMap) {
        super(Component.literal(titleText == null || titleText.isBlank() ? SreI18n.tr("sre.auto.bc34e3874120") : titleText));
        this.entityId = entityId;
        this.titleText = titleText == null || titleText.isBlank() ? SreI18n.tr("sre.auto.bc34e3874120") : titleText;
        this.playerCoins = playerCoins;
        this.offers = offers != null ? offers : List.of();
        this.lockedMap = lockedMap != null ? lockedMap : Map.of();
        this.remainingUsesMap = remainingUsesMap != null ? remainingUsesMap : Map.of();
    }

    @Override
    protected void init() {
        this.panelW = Math.min(460, this.width - 30);
        this.panelH = Math.min(300, this.height - 30);
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = (this.height - this.panelH) / 2;
        rebuildTradeButtons();
    }

    private void rebuildTradeButtons() {
        this.clearWidgets();
        int listTop = panelY + 36;
        int visibleRows = Math.max(1, (panelH - 70) / ROW_H);
        int maxScroll = Math.max(0, offers.size() - visibleRows);
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset));

        for (int row = 0; row < visibleRows; row++) {
            int idx = scrollOffset + row;
            if (idx >= offers.size()) break;
            int ry = listTop + row * ROW_H;
            NpcTradeOffer offer = offers.get(idx);
            boolean locked = Boolean.TRUE.equals(lockedMap.get(String.valueOf(idx)));
            boolean enoughCoins = playerCoins >= offer.costCoins;
            boolean enoughItems = hasRequiredCostItems(offer);
            String label = locked ? SreI18n.tr("sre.auto.b12876c8489c")
                    : !enoughCoins ? SreI18n.tr("sre.auto.d4a216b1e3d0")
                    : !enoughItems ? SreI18n.tr("sre.auto.0a53edd536c3")
                    : SreI18n.tr("sre.auto.774e1765bea5");
            Button btn = Button.builder(Component.literal(label), b ->
                            ClientPlayNetworking.send(new NpcPayloads.ExecuteTradeC2SPayload(entityId, idx)))
                    .bounds(panelX + panelW - 76, ry + 8, 60, 20)
                    .build();
            btn.active = !locked && enoughCoins && enoughItems;
            this.addRenderableWidget(btn);
        }

        this.addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.b15d91274e9f")), b -> onClose())
                .bounds(panelX + panelW - 76, panelY + panelH - 28, 60, 20)
                .build());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int visibleRows = Math.max(1, (panelH - 70) / ROW_H);
        int maxScroll = Math.max(0, offers.size() - visibleRows);
        if (maxScroll > 0) {
            scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset - (int) Math.signum(scrollY)));
            rebuildTradeButtons();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, this.width, this.height, SRETheme.withAlpha(SRETheme.BLACK, 150));
        g.fill(panelX, panelY, panelX + panelW, panelY + panelH, SRETheme.SURFACE_TOP);
        drawBorder(g, panelX, panelY, panelW, panelH, SRETheme.BORDER);

        g.drawString(this.font, titleText, panelX + 14, panelY + 12, SRETheme.TITLE, false);
        String coinStr = SreI18n.tr("sre.auto.f61400f8583b") + playerCoins;
        g.drawString(this.font, coinStr, panelX + panelW - 14 - this.font.width(coinStr), panelY + 12, SRETheme.GOLD, false);
        g.fill(panelX + 10, panelY + 29, panelX + panelW - 10, panelY + 30, SRETheme.CARD_BORDER);

        hoverItems.clear();
        HolderLookup.Provider reg = this.minecraft != null && this.minecraft.level != null
                ? this.minecraft.level.registryAccess()
                : null;

        int listTop = panelY + 36;
        int visibleRows = Math.max(1, (panelH - 70) / ROW_H);
        if (offers.isEmpty()) {
            g.drawCenteredString(this.font, SreI18n.tr("sre.auto.f6fb2a95080b"), panelX + panelW / 2, listTop + 30, SRETheme.MUTED);
        } else {
            for (int row = 0; row < visibleRows; row++) {
                int idx = scrollOffset + row;
                if (idx >= offers.size()) break;
                NpcTradeOffer offer = offers.get(idx);
                int ry = listTop + row * ROW_H;
                g.fill(panelX + 12, ry, panelX + panelW - 12, ry + ROW_H - 4, SRETheme.CARD_BG);
                drawBorder(g, panelX + 12, ry, panelW - 24, ROW_H - 4, SRETheme.CARD_BORDER);

                int cx = panelX + 20;
                int cy = ry + 9;
                if (offer.costCoins > 0) {
                    boolean enoughCoins = playerCoins >= offer.costCoins;
                    String c = "-" + offer.costCoins + SreI18n.tr("sre.auto.c7a023e86ead");
                    g.drawString(this.font, c, cx, cy + 4, enoughCoins ? SRETheme.AMBER : SRETheme.RED, false);
                    cx += this.font.width(c) + 6;
                }
                for (NpcItemSpec spec : offer.costItems) {
                    ItemStack st = NpcItemStackHelper.toItemStack(spec, reg);
                    if (!st.isEmpty()) {
                        g.renderItem(st, cx, cy);
                        g.renderItemDecorations(this.font, st, cx, cy);
                        hoverItems.add(new HoverItem(cx, cy, st));
                        cx += 20;
                    }
                }

                g.drawString(this.font, "→", cx + 4, cy + 4, SRETheme.BRASS_BRIGHT, false);
                cx += 20;

                if (offer.rewardCoins > 0) {
                    String r = "+" + offer.rewardCoins + SreI18n.tr("sre.auto.c7a023e86ead");
                    g.drawString(this.font, r, cx, cy + 4, SRETheme.GREEN, false);
                    cx += this.font.width(r) + 6;
                }
                for (NpcItemSpec spec : offer.rewardItems) {
                    ItemStack st = NpcItemStackHelper.toItemStack(spec, reg);
                    if (!st.isEmpty()) {
                        g.renderItem(st, cx, cy);
                        g.renderItemDecorations(this.font, st, cx, cy);
                        hoverItems.add(new HoverItem(cx, cy, st));
                        cx += 20;
                    }
                }
                Integer rem = remainingUsesMap.get(String.valueOf(idx));
                String stockTag = offer.oncePerPlayer ? SreI18n.tr("sre.auto.69acaf631adf") : (rem != null && rem >= 0 ? SreI18n.tr("sre.auto.82b32841ef06") + rem : "");
                if (!stockTag.isEmpty()) {
                    int sw = this.font.width(stockTag);
                    g.drawString(this.font, stockTag, panelX + panelW - 84 - sw, cy + 4, SRETheme.MUTED, false);
                }
                if (!offer.description.isEmpty() && cx + 60 < panelX + panelW - 115) {
                    g.drawString(this.font, offer.description, cx + 6, cy + 4, SRETheme.MUTED, false);
                }
            }
        }

        super.render(g, mouseX, mouseY, delta);

        for (HoverItem hi : hoverItems) {
            if (mouseX >= hi.x && mouseX < hi.x + 16 && mouseY >= hi.y && mouseY < hi.y + 16) {
                g.renderTooltip(this.font, hi.stack, mouseX, mouseY);
                break;
            }
        }
    }

    private static void drawBorder(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    private boolean hasRequiredCostItems(NpcTradeOffer offer) {
        if (offer.costItems == null || offer.costItems.isEmpty()) return true;
        if (this.minecraft == null || this.minecraft.player == null || this.minecraft.level == null) return true;
        HolderLookup.Provider reg = this.minecraft.level.registryAccess();
        var inv = this.minecraft.player.getInventory();
        for (NpcItemSpec spec : offer.costItems) {
            if (spec == null || spec.isEmpty()) continue;
            int found = 0;
            for (int i = 0; i < 36; i++) {
                ItemStack st = inv.items.get(i);
                if (NpcItemStackHelper.matches(st, spec, reg)) {
                    found += st.getCount();
                }
            }
            if (found < spec.count) return false;
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
