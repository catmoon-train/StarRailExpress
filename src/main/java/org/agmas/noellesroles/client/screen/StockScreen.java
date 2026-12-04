package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.gui.widget.SreButton;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.agmas.noellesroles.packet.StockActionC2SPacket;
import org.agmas.noellesroles.role_data.neutral.InvestorRoleData;

import java.util.Arrays;

/** 投资人股票页：价格/持仓来自服务端快照，曲线只在客户端本地绘制。 */
public class StockScreen extends Screen {
    private static final int SYNC_TICKS = 20;
    private static final int GREEN = 0xFF72C17B;
    private static final int RED = 0xFFE06B65;
    private static final int GOLD = 0xFFD4AF37;
    private static final int TEXT = 0xFFFFF4DC;
    private static final int MUTED = 0xFF9E8B6E;
    private static final int BORDER = 0xFF8B6914;
    private static final String[] EVENT_KEYS = {
            "screen.noellesroles.stock.event.normal", "screen.noellesroles.stock.event.bull",
            "screen.noellesroles.stock.event.bear", "screen.noellesroles.stock.event.volatile",
            "screen.noellesroles.stock.event.flat"
    };

    private int page;
    private SreButton prevButton;
    private SreButton nextButton;

    public StockScreen() {
        super(Component.translatable("screen.noellesroles.stock.title"));
    }

    @Override
    protected void init() {
        int pw = Math.min(700, width - 40);
        int x = (width - pw) / 2;
        int y = height - 42;
        prevButton = addRenderableWidget(SreButton.create(
                Component.translatable("screen.noellesroles.stock.gold"), b -> {
                    playClick(1.0F);
                    setPage(0);
                }).bounds(x, y, 120, 20).build());
        nextButton = addRenderableWidget(SreButton.create(
                Component.translatable("screen.noellesroles.stock.token"), b -> {
                    playClick(1.0F);
                    setPage(1);
                }).bounds(x + 128, y, 120, 20).build());
        addRenderableWidget(SreButton.create(
                Component.translatable("screen.noellesroles.stock.buy"), b -> {
                    playClick(1.1F);
                    sendAction(1);
                }).bounds(x + pw - 228, y, 100, 20).build());
        addRenderableWidget(SreButton.create(
                Component.translatable("screen.noellesroles.stock.sell"), b -> {
                    playClick(0.9F);
                    sendAction(2);
                }).bounds(x + pw - 120, y, 100, 20).build());
        requestSync();
    }

    private static void playClick(float pitch) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
        }
    }

    private void setPage(int next) {
        if (page == next) {
            return;
        }
        page = next;
        requestSync();
    }

    private void sendAction(int action) {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        ClientPlayNetworking.send(new StockActionC2SPacket((byte) action, (byte) page));
    }

    private void requestSync() {
        ClientPlayNetworking.send(new StockActionC2SPacket((byte) 0, (byte) page));
    }

    @Override
    public void tick() {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        var data = RoleData.getOptional(InvestorRoleData.class, player);
        if (data.isPresent() && !data.get().tokenMarketAvailable && page == 1) {
            page = 0;
        }
        if (nextButton != null) {
            nextButton.active = data.isEmpty() || data.get().tokenMarketAvailable;
        }
        if (player.tickCount % SYNC_TICKS == 0) {
            requestSync();
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        int pw = Math.min(700, width - 40);
        int ph = Math.min(420, height - 40);
        int px = (width - pw) / 2;
        int py = (height - ph) / 2;
        g.fillGradient(px, py, px + pw, py + ph, 0xD81A1008, 0xD820140A);
        g.renderOutline(px, py, pw, ph, BORDER);
        g.fill(px + 1, py + 1, px + pw - 1, py + 2, 0x33FFE8C0);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int pw = Math.min(700, width - 40);
        int ph = Math.min(420, height - 40);
        int px = (width - pw) / 2;
        int py = (height - ph) / 2;

        g.drawString(font, title, px + 12, py + 10, GOLD, false);
        var player = Minecraft.getInstance().player;
        var dataOpt = player == null
                ? java.util.Optional.<InvestorRoleData>empty()
                : RoleData.getOptional(InvestorRoleData.class, player);
        if (dataOpt.isEmpty()) {
            g.drawString(font, Component.translatable("screen.noellesroles.stock.loading"),
                    px + 12, py + 34, MUTED, false);
            return;
        }
        InvestorRoleData data = dataOpt.get();

        String pageName = page == 0 ? "screen.noellesroles.stock.gold" : "screen.noellesroles.stock.token";
        g.drawString(font, Component.translatable(pageName).withStyle(net.minecraft.ChatFormatting.BOLD),
                px + 12, py + 28, TEXT, false);
        int currency = page == 0 ? data.price(0, true) : data.price(1, true);
        int selling = page == 0 ? data.price(0, false) : data.price(1, false);
        String prices = Component.translatable("screen.noellesroles.stock.prices", currency, selling).getString();
        int priceWidth = font.width(prices);
        g.drawString(font, prices, px + pw - priceWidth - 12, py + 28, GOLD, false);

        int chartX = px + 12;
        int chartY = py + 46;
        int chartW = pw - 24;
        int chartH = ph - 108;
        g.fill(chartX, chartY, chartX + chartW, chartY + chartH, 0x331A1008);
        g.renderOutline(chartX, chartY, chartW, chartH, 0xFF5A4530);
        drawChart(g, chartX + 3, chartY + 3, chartW - 6, chartH - 6, data.history(page));

        String holdings = Component.translatable("screen.noellesroles.stock.holdings",
                data.owned(page), data.bought(page), data.buyLimit).getString();
        g.drawString(font, holdings, px + 12, chartY + chartH + 8, TEXT, false);
        int eventId = Math.max(0, Math.min(EVENT_KEYS.length - 1, data.event(page)));
        g.drawString(font, Component.translatable(EVENT_KEYS[eventId]),
                px + 12, chartY + chartH + 20, eventColor(eventId), false);
        if (data.leaderBoosted) {
            g.drawString(font, Component.translatable("screen.noellesroles.stock.boosted"),
                    px + 12, chartY + chartH + 32, GOLD, false);
        }
    }

    private static int eventColor(int eventId) {
        return switch (eventId) {
            case 1 -> GREEN;
            case 2, 3 -> RED;
            case 4 -> MUTED;
            default -> GOLD;
        };
    }

    private static void drawChart(GuiGraphics g, int x, int y, int w, int h, int[] history) {
        if (history == null || history.length < 2) {
            return;
        }
        int min = Arrays.stream(history).min().orElse(0);
        int max = Arrays.stream(history).max().orElse(1);
        int span = Math.max(1, max - min);
        for (int i = 1; i < history.length; i++) {
            int x1 = x + (i - 1) * (w - 1) / (history.length - 1);
            int x2 = x + i * (w - 1) / (history.length - 1);
            int y1 = y + h - (history[i - 1] - min) * h / span;
            int y2 = y + h - (history[i] - min) * h / span;
            int color = history[i] > history[i - 1] ? GREEN : history[i] < history[i - 1] ? RED : GOLD;
            drawSegment(g, x1, y1, x2, y2, color);
        }
    }

    private static void drawSegment(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        int steps = Math.max(1, Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1)));
        for (int s = 0; s <= steps; s++) {
            int x = x1 + (x2 - x1) * s / steps;
            int y = y1 + (y2 - y1) * s / steps;
            g.fill(x, y, x + 2, y + 2, color);
        }
    }
}
