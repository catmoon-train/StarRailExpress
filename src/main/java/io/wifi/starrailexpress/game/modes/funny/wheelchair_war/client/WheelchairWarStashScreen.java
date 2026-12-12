package io.wifi.starrailexpress.game.modes.funny.wheelchair_war.client;

import com.google.gson.JsonParser;
import io.wifi.starrailexpress.game.modes.funny.wheelchair_war.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 轮椅大战战备仓库（左侧 10x12）与战备背包（右侧 8x6）交互界面。
 */
public final class WheelchairWarStashScreen extends Screen {
    private static final int CELL_SIZE = 16;
    private static final int GAP = 24;
    private static final int PANEL_PADDING = 16;
    private static final int TOP_OFFSET = 32;

    private static StashGrid cachedWarehouse = new StashGrid(StashGrid.WAREHOUSE_COLS, StashGrid.WAREHOUSE_ROWS);
    private static StashGrid cachedBackpack = new StashGrid(StashGrid.BACKPACK_COLS, StashGrid.BACKPACK_ROWS);

    public WheelchairWarStashScreen() {
        super(Component.translatable("gui.sre.wheelchair_war.stash.title"));
    }

    public static void handleSync(WheelchairWarStashSyncPayload payload) {
        try {
            cachedWarehouse = StashGrid.fromJson(
                    JsonParser.parseString(payload.warehouseJson()).getAsJsonObject(),
                    StashGrid.WAREHOUSE_COLS, StashGrid.WAREHOUSE_ROWS);
            cachedBackpack = StashGrid.fromJson(
                    JsonParser.parseString(payload.backpackJson()).getAsJsonObject(),
                    StashGrid.BACKPACK_COLS, StashGrid.BACKPACK_ROWS);
        } catch (Exception ignored) {
        }
        Minecraft mc = Minecraft.getInstance();
        if (payload.openScreen()) {
            mc.setScreen(new WheelchairWarStashScreen());
        }
    }

    private int warehouseWidth() {
        return cachedWarehouse.cols() * CELL_SIZE;
    }

    private int warehouseHeight() {
        return cachedWarehouse.rows() * CELL_SIZE;
    }

    private int backpackWidth() {
        return cachedBackpack.cols() * CELL_SIZE;
    }

    private int totalWidth() {
        return PANEL_PADDING * 2 + warehouseWidth() + GAP + backpackWidth();
    }

    private int totalHeight() {
        return TOP_OFFSET + warehouseHeight() + 34;
    }

    private int panelLeft() {
        return (this.width - totalWidth()) / 2;
    }

    private int panelTop() {
        return (this.height - totalHeight()) / 2;
    }

    private int warehouseX() {
        return panelLeft() + PANEL_PADDING;
    }

    private int backpackX() {
        return warehouseX() + warehouseWidth() + GAP;
    }

    private int gridY() {
        return panelTop() + TOP_OFFSET;
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(this.width / 2 - 40, panelTop() + totalHeight() - 24, 80, 20)
                .build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        int left = panelLeft();
        int top = panelTop();
        int w = totalWidth();
        int h = totalHeight();

        graphics.fill(left, top, left + w, top + h, 0xCC111827);
        graphics.renderOutline(left, top, w, h, 0xFF4B5563);

        graphics.drawCenteredString(font, title, this.width / 2, top + 8, 0xFFFFFFFF);
        int wx = warehouseX();
        int bx = backpackX();
        int gy = gridY();

        graphics.drawString(font,
                Component.translatable("gui.sre.wheelchair_war.warehouse", cachedWarehouse.cols(), cachedWarehouse.rows()),
                wx, gy - 12, 0xFF93C5FD);
        graphics.drawString(font,
                Component.translatable("gui.sre.wheelchair_war.backpack", cachedBackpack.cols(), cachedBackpack.rows()),
                bx, gy - 12, 0xFF86EFAC);

        HoveredEntry hovered = null;
        hovered = renderGrid(graphics, cachedWarehouse, wx, gy, mouseX, mouseY, true, hovered);
        hovered = renderGrid(graphics, cachedBackpack, bx, gy, mouseX, mouseY, false, hovered);

        super.render(graphics, mouseX, mouseY, partialTick);

        if (hovered != null && minecraft != null && minecraft.level != null) {
            ItemStack stack = WheelchairWarItemWeights.deserializeStack(hovered.item, minecraft.level.registryAccess());
            List<Component> tip = new ArrayList<>();
            if (!stack.isEmpty()) {
                tip.addAll(getTooltipFromItem(minecraft, stack));
            } else {
                tip.add(Component.literal(hovered.item.itemId()));
            }
            tip.add(Component.translatable("gui.sre.wheelchair_war.cell_size",
                    hovered.item.width(), hovered.item.height()).withStyle(ChatFormatting.AQUA));
            tip.add(Component.translatable(hovered.fromWarehouse
                            ? "gui.sre.wheelchair_war.click_to_backpack"
                            : "gui.sre.wheelchair_war.click_to_warehouse")
                    .withStyle(ChatFormatting.YELLOW));
            graphics.renderTooltip(font, tip, stack.getTooltipImage(), mouseX, mouseY);
        }
    }

    private record HoveredEntry(StashGridItem item, boolean fromWarehouse) {
    }

    private HoveredEntry renderGrid(GuiGraphics graphics, StashGrid grid, int gx, int gy,
                                    int mouseX, int mouseY, boolean isWarehouse, HoveredEntry currentHover) {
        int gw = grid.cols() * CELL_SIZE;
        int gh = grid.rows() * CELL_SIZE;
        graphics.fill(gx, gy, gx + gw, gy + gh, 0xAA0B0F17);
        for (int r = 0; r <= grid.rows(); r++) {
            int y = gy + r * CELL_SIZE;
            graphics.fill(gx, y, gx + gw, y + 1, 0xFF283244);
        }
        for (int c = 0; c <= grid.cols(); c++) {
            int x = gx + c * CELL_SIZE;
            graphics.fill(x, gy, x + 1, gy + gh, 0xFF283244);
        }

        var registries = minecraft != null && minecraft.level != null ? minecraft.level.registryAccess() : null;
        HoveredEntry hovered = currentHover;
        for (StashGridItem entry : grid.items()) {
            int ix = gx + entry.x() * CELL_SIZE + 1;
            int iy = gy + entry.y() * CELL_SIZE + 1;
            int iw = entry.width() * CELL_SIZE - 2;
            int ih = entry.height() * CELL_SIZE - 2;
            boolean inside = mouseX >= ix && mouseX < ix + iw && mouseY >= iy && mouseY < iy + ih;
            int bg = inside ? 0xCC374151 : (isWarehouse ? 0xAA1E3A5F : 0xAA14532D);
            int border = inside ? 0xFFFACC15 : (isWarehouse ? 0xFF60A5FA : 0xFF4ADE80);
            graphics.fill(ix, iy, ix + iw, iy + ih, bg);
            graphics.renderOutline(ix, iy, iw, ih, border);

            ItemStack stack = WheelchairWarItemWeights.deserializeStack(entry, registries);
            if (!stack.isEmpty()) {
                int iconX = ix + Math.max(0, (iw - 16) / 2);
                int iconY = iy + Math.max(0, (ih - 16) / 2);
                graphics.renderItem(stack, iconX, iconY);
            }
            if (entry.width() > 1 || entry.height() > 1) {
                graphics.drawString(font, entry.width() + "x" + entry.height(), ix + 2, iy + 2, 0xFFD1D5DB, false);
            }
            if (entry.count() > 1) {
                String cnt = String.valueOf(entry.count());
                graphics.drawString(font, cnt, ix + iw - font.width(cnt) - 1, iy + ih - 9, 0xFFFFFFFF, true);
            }
            if (inside) {
                hovered = new HoveredEntry(entry, isWarehouse);
            }
        }
        return hovered;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            StashGridItem whItem = hitTest(cachedWarehouse, warehouseX(), gridY(), mouseX, mouseY);
            if (whItem != null) {
                ClientPlayNetworking.send(new WheelchairWarStashActionPayload(
                        WheelchairWarStashActionPayload.ACTION_TO_BACKPACK, whItem.entryId()));
                return true;
            }
            StashGridItem bpItem = hitTest(cachedBackpack, backpackX(), gridY(), mouseX, mouseY);
            if (bpItem != null) {
                ClientPlayNetworking.send(new WheelchairWarStashActionPayload(
                        WheelchairWarStashActionPayload.ACTION_TO_WAREHOUSE, bpItem.entryId()));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static StashGridItem hitTest(StashGrid grid, int gx, int gy, double mouseX, double mouseY) {
        for (StashGridItem entry : grid.items()) {
            int ix = gx + entry.x() * CELL_SIZE + 1;
            int iy = gy + entry.y() * CELL_SIZE + 1;
            int iw = entry.width() * CELL_SIZE - 2;
            int ih = entry.height() * CELL_SIZE - 2;
            if (mouseX >= ix && mouseX < ix + iw && mouseY >= iy && mouseY < iy + ih) {
                return entry;
            }
        }
        return null;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
