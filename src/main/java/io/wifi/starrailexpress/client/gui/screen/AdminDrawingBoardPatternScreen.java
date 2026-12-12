package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.network.DrawingBoardPayload;
import io.wifi.starrailexpress.util.DrawingBoardRecognizer;
import io.wifi.starrailexpress.util.drawing.DrawingBoardPalette;
import io.wifi.starrailexpress.util.drawing.DrawingBoardTemplateExtractor;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 管理员画板 — 模版浏览器与快速添加新可画物品界面。
 */
@Environment(EnvType.CLIENT)
public class AdminDrawingBoardPatternScreen extends Screen {

    private static final int PREVIEW_PIXEL = 6;
    private static final int PREVIEW_SIZE = 16 * PREVIEW_PIXEL; // 96x96
    private static final int CARD_W = 148;
    private static final int CARD_H = 122;
    private static final int CARD_GAP = 8;

    private final AdminDrawingBoardScreen parentScreen;
    private final List<Integer> filteredCategories = new ArrayList<>();
    private int scrollOffset = 0;
    private int cols = 3;
    private int rows = 2;
    private int itemsPerPage = 6;

    private EditBox searchBox;
    private EditBox itemIdBox;
    private Button btnPrev, btnNext, btnBack;
    private Component statusMessage = Component.empty();
    private int statusColor = 0x55FF55;

    public AdminDrawingBoardPatternScreen(AdminDrawingBoardScreen parentScreen) {
        super(Component.translatable("starrailexpress.admin_drawing_board.view_templates"));
        this.parentScreen = parentScreen;
    }

    @Override
    protected void init() {
        super.init();
        topActionButtonsCache.clear();

        int topY = 22;
        int searchW = Math.min(180, Math.max(100, width / 4));
        searchBox = addRenderableWidget(new EditBox(font, 14, topY, searchW, 18,
                Component.translatable("starrailexpress.admin_drawing_board.search_hint")));
        searchBox.setHint(Component.translatable("starrailexpress.admin_drawing_board.search_hint"));
        searchBox.setResponder(text -> {
            scrollOffset = 0;
            rebuildFilterAndGrid();
        });

        int addX = 14 + searchW + 8;
        int remainingW = width - addX - 14;
        int idW = Math.min(170, Math.max(90, remainingW - 245));
        itemIdBox = addRenderableWidget(new EditBox(font, addX, topY, idW, 18,
                Component.translatable("starrailexpress.admin_drawing_board.item_id_hint")));
        itemIdBox.setMaxLength(128);
        itemIdBox.setHint(Component.translatable("starrailexpress.admin_drawing_board.item_id_hint"));

        int bx = addX + idW + 4;
        addTopActionButton(Button.builder(
                Component.translatable("starrailexpress.admin_drawing_board.fill_offhand"),
                b -> fillFromOffhand()).bounds(bx, topY, 52, 18).build());
        bx += 55;
        addTopActionButton(Button.builder(
                Component.translatable("starrailexpress.admin_drawing_board.extract_preview"),
                b -> previewExtractedToBoard()).bounds(bx, topY, 56, 18).build());
        bx += 59;
        addTopActionButton(Button.builder(
                Component.translatable("starrailexpress.admin_drawing_board.register_default"),
                b -> registerNewItem(false)).bounds(bx, topY, 64, 18).build());
        bx += 67;
        addTopActionButton(Button.builder(
                Component.translatable("starrailexpress.admin_drawing_board.register_current"),
                b -> registerNewItem(true)).bounds(bx, topY, 64, 18).build());

        btnPrev = addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            if (scrollOffset > 0) {
                scrollOffset = Math.max(0, scrollOffset - itemsPerPage);
                rebuildFilterAndGrid();
            }
        }).bounds(10, height / 2 - 10, 20, 20).build());

        btnNext = addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            if (scrollOffset + itemsPerPage < filteredCategories.size()) {
                scrollOffset += itemsPerPage;
                rebuildFilterAndGrid();
            }
        }).bounds(width - 30, height / 2 - 10, 20, 20).build());

        btnBack = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.admin_drawing_board.back"), b -> {
                    if (minecraft != null) {
                        minecraft.setScreen(parentScreen);
                    }
                }).bounds(width / 2 - 45, height - 26, 90, 20).build());

        rebuildFilterAndGrid();
    }

    private void fillFromOffhand() {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        ItemStack off = player.getOffhandItem();
        if (off.isEmpty()) {
            setStatus(Component.translatable("starrailexpress.admin_drawing_board.offhand_empty"), 0xFFAA33);
            return;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(off.getItem());
        itemIdBox.setValue(id.toString());
        setStatus(Component.translatable("starrailexpress.admin_drawing_board.filled_item", id.toString()), 0x55FF55);
    }

    private void previewExtractedToBoard() {
        ResourceLocation itemId = parseInputItemId();
        if (itemId == null) {
            return;
        }
        Item item = resolveItem(itemId);
        List<byte[][]> extracted = DrawingBoardTemplateExtractor.extractTemplates(itemId, item);
        if (extracted.isEmpty()) {
            setStatus(Component.translatable("starrailexpress.admin_drawing_board.extract_failed", itemId.toString()), 0xFF6666);
            return;
        }
        if (parentScreen != null && minecraft != null) {
            parentScreen.applyPattern(extracted.get(0));
            minecraft.setScreen(parentScreen);
        }
    }

    private void registerNewItem(boolean useCurrentCanvas) {
        ResourceLocation itemId = parseInputItemId();
        if (itemId == null) {
            return;
        }
        Item item = resolveItem(itemId);
        if (item == null) {
            setStatus(Component.translatable("starrailexpress.admin_drawing_board.invalid_item", itemId.toString()), 0xFF6666);
            return;
        }

        byte[] customBytes;
        String action;
        boolean overrideDefault;
        if (useCurrentCanvas && parentScreen != null) {
            byte[][] cur = parentScreen.copyCurrentPixels();
            customBytes = flatten(cur);
            action = "add_custom";
            overrideDefault = true;
            DrawingBoardRecognizer.getInstance().registerOrUpdateCustomItem(itemId, cur, true);
        } else {
            List<byte[][]> extracted = DrawingBoardTemplateExtractor.extractTemplates(itemId, item);
            customBytes = extracted.isEmpty() ? new byte[0] : flatten(extracted.get(0));
            action = "add_default";
            overrideDefault = false;
            DrawingBoardRecognizer.getInstance().registerOrUpdateCustomItem(itemId, null, false);
        }

        ClientPlayNetworking.send(new DrawingBoardPayload.DrawBoardAdminActionPayload(
                action, itemId.toString(), customBytes, overrideDefault));
        setStatus(Component.translatable("starrailexpress.admin_drawing_board.registered", item.getDescription()), 0x55FF55);
        rebuildFilterAndGrid();
    }

    private ResourceLocation parseInputItemId() {
        String raw = itemIdBox != null ? itemIdBox.getValue().trim() : "";
        if (raw.isEmpty()) {
            setStatus(Component.translatable("starrailexpress.admin_drawing_board.enter_item_id"), 0xFFAA33);
            return null;
        }
        ResourceLocation rl = ResourceLocation.tryParse(raw);
        if (rl == null) {
            setStatus(Component.translatable("starrailexpress.admin_drawing_board.invalid_item", raw), 0xFF6666);
            return null;
        }
        return rl;
    }

    private static Item resolveItem(ResourceLocation id) {
        if (!BuiltInRegistries.ITEM.containsKey(id)) {
            return null;
        }
        Item item = BuiltInRegistries.ITEM.get(id);
        return item == Items.AIR ? null : item;
    }

    private void setStatus(Component msg, int color) {
        this.statusMessage = msg;
        this.statusColor = color;
    }

    private void rebuildFilterAndGrid() {
        filteredCategories.clear();
        String query = searchBox != null ? searchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";
        int[] all = DrawingBoardRecognizer.getInstance().getAvailableCategories();
        for (int cat : all) {
            String name = DrawingBoardRecognizer.getCategoryDisplayName(cat).getString().toLowerCase(Locale.ROOT);
            ResourceLocation id = DrawingBoardRecognizer.getItemIdForCategory(cat);
            String idStr = id != null ? id.toString().toLowerCase(Locale.ROOT) : "";
            if (query.isEmpty() || name.contains(query) || idStr.contains(query)) {
                filteredCategories.add(cat);
            }
        }

        int gridAvailW = Math.max(CARD_W, width - 72);
        int gridAvailH = Math.max(CARD_H, height - 92);
        cols = Math.max(1, gridAvailW / (CARD_W + CARD_GAP));
        rows = Math.max(1, gridAvailH / (CARD_H + CARD_GAP));
        itemsPerPage = Math.max(1, cols * rows);
        scrollOffset = Mth.clamp(scrollOffset, 0, Math.max(0, filteredCategories.size() - 1));
        if (itemsPerPage > 0) {
            scrollOffset = (scrollOffset / itemsPerPage) * itemsPerPage;
        }

        // 保留顶部输入/按钮与导航键，仅重建卡片按钮
        clearWidgets();
        addRenderableWidget(searchBox);
        addRenderableWidget(itemIdBox);
        for (var child : topActionButtonsCache) {
            addRenderableWidget(child);
        }
        addRenderableWidget(btnPrev);
        addRenderableWidget(btnNext);
        addRenderableWidget(btnBack);

        btnPrev.visible = filteredCategories.size() > itemsPerPage;
        btnNext.visible = filteredCategories.size() > itemsPerPage;

        int gridTotalW = cols * CARD_W + (cols - 1) * CARD_GAP;
        int startX = Math.max(36, (width - gridTotalW) / 2);
        int startY = 52;

        int end = Math.min(filteredCategories.size(), scrollOffset + itemsPerPage);
        for (int idx = scrollOffset; idx < end; idx++) {
            int local = idx - scrollOffset;
            int col = local % cols;
            int row = local / cols;
            int x = startX + col * (CARD_W + CARD_GAP);
            int y = startY + row * (CARD_H + CARD_GAP);
            int cat = filteredCategories.get(idx);

            String label = DrawingBoardRecognizer.getCategoryDisplayName(cat).getString();
            boolean custom = DrawingBoardRecognizer.isCustomEntry(cat);
            int applyW = custom ? (CARD_W - 28) : (CARD_W - 8);

            addRenderableWidget(Button.builder(Component.literal(label), b -> {
                byte[][] pattern = DrawingBoardRecognizer.getInstance().getPatternForCategory(cat);
                if (pattern != null && parentScreen != null && minecraft != null) {
                    parentScreen.applyPattern(pattern);
                    minecraft.setScreen(parentScreen);
                }
            }).bounds(x + 4, y + CARD_H - 22, applyW, 18).build());

            if (custom) {
                ResourceLocation id = DrawingBoardRecognizer.getItemIdForCategory(cat);
                addRenderableWidget(Button.builder(Component.literal("×"), b -> {
                    if (id != null) {
                        DrawingBoardRecognizer.getInstance().removeCustomItem(id);
                        ClientPlayNetworking.send(new DrawingBoardPayload.DrawBoardAdminActionPayload(
                                "remove", id.toString(), new byte[0], false));
                        setStatus(Component.translatable("starrailexpress.admin_drawing_board.removed", id.toString()), 0xFFAA33);
                        rebuildFilterAndGrid();
                    }
                }).bounds(x + CARD_W - 22, y + CARD_H - 22, 18, 18).build());
            }
        }
    }

    private final List<Button> topActionButtonsCache = new ArrayList<>();

    private void addTopActionButton(Button btn) {
        topActionButtonsCache.add(btn);
        addRenderableWidget(btn);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fillGradient(0, 0, width, height, 0xC8101C2B, 0xE0080E16);

        graphics.drawCenteredString(font, title, width / 2, 6, 0xFFFFFF);
        if (!statusMessage.getString().isEmpty()) {
            graphics.drawString(font, statusMessage, 14, 42, statusColor);
        }

        int gridTotalW = cols * CARD_W + (cols - 1) * CARD_GAP;
        int startX = Math.max(36, (width - gridTotalW) / 2);
        int startY = 52;

        int end = Math.min(filteredCategories.size(), scrollOffset + itemsPerPage);
        for (int idx = scrollOffset; idx < end; idx++) {
            int local = idx - scrollOffset;
            int col = local % cols;
            int row = local / cols;
            int x = startX + col * (CARD_W + CARD_GAP);
            int y = startY + row * (CARD_H + CARD_GAP);
            int cat = filteredCategories.get(idx);

            graphics.fill(x, y, x + CARD_W, y + CARD_H, 0xAA1B2433);
            graphics.renderOutline(x, y, CARD_W, CARD_H,
                    DrawingBoardRecognizer.isCustomEntry(cat) ? 0xFF55AAFF : 0xFF3E4B5E);

            byte[][] pattern = DrawingBoardRecognizer.getInstance().getPatternForCategory(cat);
            int px0 = x + 6;
            int py0 = y + 4;
            graphics.fill(px0 - 1, py0 - 1, px0 + PREVIEW_SIZE + 1, py0 + PREVIEW_SIZE + 1, 0xFF2B3544);
            if (pattern != null) {
                for (int py = 0; py < 16; py++) {
                    for (int px = 0; px < 16; px++) {
                        int c = DrawingBoardPalette.getColorArgb(pattern[py][px] & 0xFF);
                        graphics.fill(px0 + px * PREVIEW_PIXEL, py0 + py * PREVIEW_PIXEL,
                                px0 + (px + 1) * PREVIEW_PIXEL, py0 + (py + 1) * PREVIEW_PIXEL, c);
                    }
                }
            }

            Item item = DrawingBoardRecognizer.getItemForCategory(cat);
            if (item != null) {
                graphics.renderFakeItem(new ItemStack(item), px0 + PREVIEW_SIZE + 12, py0 + 8);
            }
            ResourceLocation id = DrawingBoardRecognizer.getItemIdForCategory(cat);
            if (id != null) {
                String shortPath = id.getPath();
                if (shortPath.length() > 8) {
                    shortPath = shortPath.substring(0, 8);
                }
                graphics.drawString(font, shortPath, px0 + PREVIEW_SIZE + 5, py0 + 30, 0x8899AA);
            }
        }

        if (filteredCategories.size() > itemsPerPage) {
            int currentPage = scrollOffset / itemsPerPage + 1;
            int totalPages = (int) Math.ceil((double) filteredCategories.size() / itemsPerPage);
            graphics.drawCenteredString(font, currentPage + " / " + totalPages, width / 2, height - 38, 0xAABBCC);
        }

        super.render(graphics, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (filteredCategories.size() > itemsPerPage) {
            if (verticalAmount < 0 && scrollOffset + itemsPerPage < filteredCategories.size()) {
                scrollOffset += itemsPerPage;
                rebuildFilterAndGrid();
                return true;
            } else if (verticalAmount > 0 && scrollOffset > 0) {
                scrollOffset = Math.max(0, scrollOffset - itemsPerPage);
                rebuildFilterAndGrid();
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parentScreen);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static byte[] flatten(byte[][] grid) {
        byte[] out = new byte[256];
        for (int y = 0; y < 16; y++) {
            System.arraycopy(grid[y], 0, out, y * 16, 16);
        }
        return out;
    }
}
