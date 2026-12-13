/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.client.screen;
import io.wifi.utils.SreI18n;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.client.gui.anim.GuiAnim;
import io.wifi.starrailexpress.client.gui.screen.MinigameUI;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.ui.UiText;
import io.wifi.starrailexpress.util.ShopEntry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.packet.VendingMachinesBuyC2SPacket;
import org.jspecify.annotations.NonNull;
import pro.fazeclan.river.stupid_express.client.modifier.split_personality.SplitPersonalityControlClient;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class VendingMachinesGui extends AbstractPixelScreen {
    private static final int MAX_PANEL_WIDTH = 344;
    private static final int MAX_PANEL_HEIGHT = 236;
    private static final int HEADER_HEIGHT = 26;
    private static final int FOOTER_HEIGHT = 20;
    private static final int PANEL_PAD = 10;
    private static final int SECTION_GAP = 8;

    private static final int GRID_COLUMNS = 5;
    private static final int DEFAULT_VISIBLE_ROWS = 3;
    private static final int COL_GAP = 6;
    private static final int ROW_GAP = 12;
    private static final int MIN_SLOT_SIZE = 18;
    private static final int MAX_SLOT_SIZE = 26;

    private static final float OPEN_ANIM_MS = 280.0f;
    private static final float KNOB_ANIM_DURATION = 0.38f;
    private static final float DROP_FALL_DURATION = 0.46f;
    private static final float COLLECT_ANIM_DURATION = 0.26f;
    private static final float PREVIEW_POP_DURATION = 0.22f;
    private static final float HOVER_SPEED = 12.0f;
    private static final long PURCHASE_MESSAGE_DURATION_MS = 2800L;

    private static final Component TITLE_COMPONENT = UiText.of("VENDING MACHINE")
            .copy().withStyle(ChatFormatting.BOLD);
    private static final Component BUY_LABEL = UiText.of("BUY");
    private static final Component COLLECT_LABEL = UiText.of("Collect");
    private static final Component PICK_HINT = UiText.of("screen.vending_machine.click_to_pick");
    private static final Component KNOB_TOOLTIP = Component.translatableWithFallback(
            "gui.vendingmachine.knob.tooltip", SreI18n.tr("sre.auto.cc5b95b39785"));
    private static final Component COLLECT_TOOLTIP = Component.translatableWithFallback(
            "gui.vendingmachine.collect.tooltip", SreI18n.tr("sre.auto.82937e8cc610"));

    // Reserved texture layers (safe to replace with real textures later).
    private static final ResourceLocation LAYER_BG_TEXTURE = ResourceLocation.fromNamespaceAndPath("noellesroles",
            "textures/gui/vending_machine/layer_bg.png");
    private static final ResourceLocation LAYER_MACHINE_TEXTURE = ResourceLocation.fromNamespaceAndPath("noellesroles",
            "textures/gui/vending_machine/layer_machine.png");
    private static final ResourceLocation LAYER_FOREGROUND_TEXTURE = ResourceLocation
            .fromNamespaceAndPath("noellesroles", "textures/gui/vending_machine/layer_foreground.png");
    private static final ResourceLocation LAYER_KNOB_TEXTURE = ResourceLocation.fromNamespaceAndPath("noellesroles",
            "textures/gui/vending_machine/layer_knob.png");
    private static final ResourceLocation LAYER_DROP_SLOT_TEXTURE = ResourceLocation
            .fromNamespaceAndPath("noellesroles", "textures/gui/vending_machine/layer_drop_slot.png");

    private final List<VendingGoods> goods = new ArrayList<>();
    private final DroppedItem droppedItem = new DroppedItem();
    private final Map<Long, String> purchaseMessages = new LinkedHashMap<>();

    private Predicate<VendingGoods> purchaseCheck = item -> {
        Player body = SplitPersonalityControlClient.resolveBodyPlayer(Minecraft.getInstance().player);
        if (body == null) {
            return false;
        }
        return item.currency.getBalance(body) >= item.price;
    };
    private BiConsumer<ItemStack, Integer> onPurchaseTriggered = (stack, price) -> {
    };
    private Consumer<ItemStack> onCollectDroppedItem = stack -> {
    };

    private BlockPos blockPos;
    private VendingGoods pendingPurchaseGoods;

    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;

    private int shelfX;
    private int shelfY;
    private int shelfW;
    private int shelfH;

    private int gridLeft;
    private int gridTop;
    private int gridWidth;
    private int gridHeight;
    private int visibleRows = DEFAULT_VISIBLE_ROWS;
    private int slotSize = 22;

    private int scrollTrackX;
    private int scrollTrackTop;
    private int scrollTrackHeight;

    private int controlLeft;
    private int controlTop;
    private int controlWidth;
    private int controlHeight;
    private int previewX;
    private int previewY;
    private int previewSize;

    private int knobCenterX;
    private int knobCenterY;
    private int knobRadius = 16;

    private int dropZoneX;
    private int dropZoneY;
    private int dropZoneW;
    private int dropZoneH;
    private int dropSlotX;
    private int dropSlotY;
    private int dropSlotSize;

    private int selectedIndex = -1;
    private int scrollRows = 0;

    private boolean hasBgLayerTexture;
    private boolean hasMachineLayerTexture;
    private boolean hasForegroundLayerTexture;
    private boolean hasKnobLayerTexture;
    private boolean hasDropSlotLayerTexture;

    private long openAtMs = 0L;
    private float knobAnimElapsed = KNOB_ANIM_DURATION;
    private float collectAnimElapsed = COLLECT_ANIM_DURATION;
    private float previewPopElapsed = PREVIEW_POP_DURATION;
    private float dropReadyElapsed = 0.0f;

    private float[] slotHoverAnim = new float[0];
    private float knobHoverAnim = 0.0f;
    private float dropSlotHoverAnim = 0.0f;
    private float scrollbarHoverAnim = 0.0f;

    private boolean isKnobHovered = false;
    private boolean isDropSlotHovered = false;
    private boolean isScrollbarHovered = false;
    private boolean draggingScrollbar = false;
    private int hoveredGoodsIndex = -1;

    public VendingMachinesGui(Map<ItemStack, Integer> vendingItems) {
        this(Component.translatable("Vending Machine"), vendingItems);
    }

    public VendingMachinesGui(List<ShopEntry> vendingItems) {
        this(Component.translatable("Vending Machine"), vendingItems);
    }

    public VendingMachinesGui setBlockPos(BlockPos blockPos) {
        this.blockPos = blockPos;
        return this;
    }

    public VendingMachinesGui(Component title, Map<ItemStack, Integer> vendingItems) {
        super(title == null ? Component.empty() : title);
        setGoods(vendingItems);
    }

    public VendingMachinesGui(Component title, List<ShopEntry> vendingItems) {
        super(title == null ? Component.empty() : title);
        setGoods(vendingItems);
    }

    public VendingMachinesGui(Component title, Map<ItemStack, Integer> vendingItems,
            BiPredicate<ItemStack, Integer> purchaseCheck,
            BiConsumer<ItemStack, Integer> onPurchaseTriggered,
            Consumer<ItemStack> onCollectDroppedItem) {
        this(title, vendingItems);
        setPurchaseCheck(purchaseCheck);
        setOnPurchaseTriggered(onPurchaseTriggered);
        setOnCollectDroppedItem(onCollectDroppedItem);
    }

    public final void setGoods(Map<ItemStack, Integer> vendingItems) {
        this.goods.clear();
        if (vendingItems != null) {
            for (Map.Entry<ItemStack, Integer> entry : vendingItems.entrySet()) {
                ItemStack stack = entry.getKey();
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                Integer price = entry.getValue();
                this.goods.add(new VendingGoods(stack.copy(), Math.max(0, price == null ? 0 : price),
                        ShopEntry.Currency.MONEY));
            }
        }
        onGoodsUpdated();
    }

    public final void setGoods(List<ShopEntry> vendingItems) {
        this.goods.clear();
        if (vendingItems != null) {
            for (ShopEntry entry : vendingItems) {
                if (entry == null || entry.stack().isEmpty()) {
                    continue;
                }
                this.goods.add(new VendingGoods(entry.stack().copy(), Math.max(0, entry.price()), entry.currency()));
            }
        }
        onGoodsUpdated();
    }

    private void onGoodsUpdated() {
        this.selectedIndex = this.goods.isEmpty() ? -1 : 0;
        this.scrollRows = 0;
        this.slotHoverAnim = new float[this.goods.size()];
        this.previewPopElapsed = 0.0f;
        clampScrollRows();
    }

    public void setPurchaseCheck(BiPredicate<ItemStack, Integer> purchaseCheck) {
        if (purchaseCheck != null) {
            this.purchaseCheck = item -> purchaseCheck.test(item.stack, item.price);
        }
    }

    public void setOnPurchaseTriggered(BiConsumer<ItemStack, Integer> onPurchaseTriggered) {
        if (onPurchaseTriggered != null) {
            this.onPurchaseTriggered = onPurchaseTriggered;
        }
    }

    public void setOnCollectDroppedItem(Consumer<ItemStack> onCollectDroppedItem) {
        if (onCollectDroppedItem != null) {
            this.onCollectDroppedItem = onCollectDroppedItem;
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (Minecraft.getInstance().options.keyInventory.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected void init() {
        super.init();
        if (this.openAtMs == 0L) {
            this.openAtMs = System.currentTimeMillis();
        }
        rebuildLayout();
        this.hasBgLayerTexture = hasTexture(LAYER_BG_TEXTURE);
        this.hasMachineLayerTexture = hasTexture(LAYER_MACHINE_TEXTURE);
        this.hasForegroundLayerTexture = hasTexture(LAYER_FOREGROUND_TEXTURE);
        this.hasKnobLayerTexture = hasTexture(LAYER_KNOB_TEXTURE);
        this.hasDropSlotLayerTexture = hasTexture(LAYER_DROP_SLOT_TEXTURE);
    }

    @Override
    public void tick() {
        super.tick();
        cleanupExpiredPurchaseMessages();
    }

    @Override
    public void renderBackground(@NonNull GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
        MinigameUI.dim(guiGraphics, this.width, this.height);
    }

    @Override
    public void render(@NonNull GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
        super.render(guiGraphics, mouseX, mouseY, delta);

        float dt = GuiAnim.frameDeltaSeconds();
        advanceAnimations(dt);

        float slideY = getOpenSlideY();
        int adjMouseY = Math.round(mouseY - slideY);
        updateHoverStates(mouseX, adjMouseY, dt);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0f, slideY, 0.0f);

        renderOptionalBackgroundLayer(guiGraphics);
        renderMachinePanel(guiGraphics);
        renderHeaderAndBalance(guiGraphics);
        renderGoodsShelf(guiGraphics);
        renderControlPanel(guiGraphics);
        renderDropZone(guiGraphics);
        renderFooterStatus(guiGraphics);

        guiGraphics.pose().popPose();

        renderPurchaseMessages(guiGraphics);
        renderTooltips(guiGraphics, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double adjY = mouseY - getOpenSlideY();
        if (button == 0) {
            if (isInsideDropSlot(mouseX, adjY) && this.droppedItem.phase == DropPhase.READY_TO_COLLECT) {
                collectDroppedItem();
                return true;
            }

            if (isInsideKnob(mouseX, adjY)) {
                onKnobPressed();
                return true;
            }

            if (getMaxScrollRows() > 0 && isInsideScrollbarTrack(mouseX, adjY)) {
                this.draggingScrollbar = true;
                updateScrollFromMouseY(adjY);
                return true;
            }

            int goodsIndex = getGoodsIndexAt(mouseX, adjY);
            if (goodsIndex >= 0) {
                if (this.selectedIndex != goodsIndex) {
                    this.selectedIndex = goodsIndex;
                    this.previewPopElapsed = 0.0f;
                }
                playClickSound();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && this.draggingScrollbar) {
            this.draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && this.draggingScrollbar && getMaxScrollRows() > 0) {
            updateScrollFromMouseY(mouseY - getOpenSlideY());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int maxScroll = getMaxScrollRows();
        if (maxScroll <= 0) {
            return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        }
        double adjY = mouseY - getOpenSlideY();
        if (isInsideRect(mouseX, adjY, this.shelfX, this.shelfY, this.shelfW, this.shelfH)) {
            if (verticalAmount > 0) {
                this.scrollRows--;
            } else if (verticalAmount < 0) {
                this.scrollRows++;
            }
            clampScrollRows();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void rebuildLayout() {
        int rawW = Math.min(MAX_PANEL_WIDTH, this.width - 16);
        int rawH = Math.min(MAX_PANEL_HEIGHT, this.height - 16);
        this.panelWidth = Math.max(220, (rawW / 4) * 4);
        this.panelHeight = Math.max(176, (rawH / 4) * 4);
        this.panelLeft = (this.width - this.panelWidth) / 2;
        this.panelTop = (this.height - this.panelHeight) / 2;

        int bodyTop = this.panelTop + HEADER_HEIGHT + 6;
        int bodyBottom = this.panelTop + this.panelHeight - FOOTER_HEIGHT - 4;
        int bodyHeight = Math.max(100, bodyBottom - bodyTop);

        this.controlWidth = clampInt((int) (this.panelWidth * 0.32f), 94, 114);
        this.controlLeft = this.panelLeft + this.panelWidth - PANEL_PAD - this.controlWidth;
        this.controlTop = bodyTop;
        this.controlHeight = bodyHeight;

        this.shelfX = this.panelLeft + PANEL_PAD;
        this.shelfY = bodyTop;
        this.shelfW = this.controlLeft - SECTION_GAP - this.shelfX;

        int scrollReserve = UiSurface.SCROLL_WIDTH + 6;
        int shelfInnerPadX = 8;
        int shelfInnerPadTop = 8;
        int shelfInnerPadBottom = 10;

        int availGridW = Math.max(96, this.shelfW - shelfInnerPadX * 2 - scrollReserve);
        int minDropZoneH = 44;
        int maxShelfH = Math.max(76, bodyHeight - minDropZoneH - 6);
        int availGridH = maxShelfH - shelfInnerPadTop - shelfInnerPadBottom;

        int widthLimitedSize = (availGridW - COL_GAP * (GRID_COLUMNS - 1)) / GRID_COLUMNS;
        int heightLimitedSize = (availGridH - ROW_GAP * (DEFAULT_VISIBLE_ROWS - 1)) / DEFAULT_VISIBLE_ROWS;
        this.slotSize = clampInt(Math.min(widthLimitedSize, heightLimitedSize), MIN_SLOT_SIZE, MAX_SLOT_SIZE);

        this.visibleRows = DEFAULT_VISIBLE_ROWS;
        if (heightLimitedSize < MIN_SLOT_SIZE) {
            this.visibleRows = 2;
            int twoRowSize = (availGridH - ROW_GAP) / 2;
            this.slotSize = clampInt(Math.min(widthLimitedSize, twoRowSize), MIN_SLOT_SIZE, MAX_SLOT_SIZE);
        }

        this.gridWidth = this.slotSize * GRID_COLUMNS + COL_GAP * (GRID_COLUMNS - 1);
        this.gridHeight = this.slotSize * this.visibleRows + ROW_GAP * (this.visibleRows - 1);
        this.gridLeft = this.shelfX + (this.shelfW - scrollReserve - this.gridWidth) / 2;
        this.gridTop = this.shelfY + shelfInnerPadTop;
        this.shelfH = shelfInnerPadTop + this.gridHeight + shelfInnerPadBottom;

        this.scrollTrackX = this.shelfX + this.shelfW - UiSurface.SCROLL_WIDTH - 5;
        this.scrollTrackTop = this.gridTop;
        this.scrollTrackHeight = this.gridHeight;

        this.dropZoneX = this.shelfX;
        this.dropZoneY = this.shelfY + this.shelfH + 6;
        this.dropZoneW = this.shelfW;
        this.dropZoneH = Math.max(36, bodyBottom - this.dropZoneY);

        this.dropSlotSize = clampInt(this.dropZoneH - 12, 26, 36);
        this.dropSlotX = this.dropZoneX + 12;
        this.dropSlotY = this.dropZoneY + (this.dropZoneH - this.dropSlotSize) / 2;

        this.previewSize = clampInt(this.controlWidth - 44, 34, 42);
        this.previewX = this.controlLeft + (this.controlWidth - this.previewSize) / 2;
        this.previewY = this.controlTop + 10;

        this.knobRadius = 15;
        this.knobCenterX = this.controlLeft + this.controlWidth / 2;
        int labelBottomLimit = this.controlTop + this.controlHeight - 18;
        this.knobCenterY = Math.min(labelBottomLimit - this.knobRadius,
                this.previewY + this.previewSize + 36 + this.knobRadius);

        clampScrollRows();
    }

    private void advanceAnimations(float dt) {
        if (this.knobAnimElapsed < KNOB_ANIM_DURATION) {
            this.knobAnimElapsed = Math.min(KNOB_ANIM_DURATION, this.knobAnimElapsed + dt);
        }
        if (this.collectAnimElapsed < COLLECT_ANIM_DURATION) {
            this.collectAnimElapsed = Math.min(COLLECT_ANIM_DURATION, this.collectAnimElapsed + dt);
        }
        if (this.previewPopElapsed < PREVIEW_POP_DURATION) {
            this.previewPopElapsed = Math.min(PREVIEW_POP_DURATION, this.previewPopElapsed + dt);
        }
        updateDropAnimation(dt);
    }

    private void updateHoverStates(int mouseX, int mouseY, float dt) {
        this.isKnobHovered = isInsideKnob(mouseX, mouseY);
        this.isDropSlotHovered = isInsideDropSlot(mouseX, mouseY);
        this.isScrollbarHovered = getMaxScrollRows() > 0 && isInsideScrollbarTrack(mouseX, mouseY);
        this.hoveredGoodsIndex = getGoodsIndexAt(mouseX, mouseY);

        this.knobHoverAnim = GuiAnim.toggle(this.knobHoverAnim, this.isKnobHovered, HOVER_SPEED, dt);
        this.dropSlotHoverAnim = GuiAnim.toggle(this.dropSlotHoverAnim, this.isDropSlotHovered, HOVER_SPEED, dt);
        this.scrollbarHoverAnim = GuiAnim.toggle(this.scrollbarHoverAnim,
                this.isScrollbarHovered || this.draggingScrollbar, HOVER_SPEED, dt);

        if (this.slotHoverAnim.length != this.goods.size()) {
            this.slotHoverAnim = new float[this.goods.size()];
        }
        for (int i = 0; i < this.slotHoverAnim.length; i++) {
            this.slotHoverAnim[i] = GuiAnim.toggle(this.slotHoverAnim[i], i == this.hoveredGoodsIndex, HOVER_SPEED, dt);
        }
    }

    private float getOpenProgress() {
        if (this.openAtMs <= 0L) {
            return 1.0f;
        }
        return GuiAnim.openBezier((System.currentTimeMillis() - this.openAtMs) / OPEN_ANIM_MS);
    }

    private float getOpenSlideY() {
        return (1.0f - getOpenProgress()) * 16.0f;
    }

    private void renderOptionalBackgroundLayer(GuiGraphics guiGraphics) {
        if (this.hasBgLayerTexture) {
            blitLayer(guiGraphics, LAYER_BG_TEXTURE, this.panelLeft, this.panelTop, this.panelWidth, this.panelHeight);
        }
    }

    private void renderMachinePanel(GuiGraphics guiGraphics) {
        MinigameUI.panel(guiGraphics, this.panelLeft, this.panelTop,
                this.panelLeft + this.panelWidth, this.panelTop + this.panelHeight, HEADER_HEIGHT);

        if (this.hasMachineLayerTexture) {
            blitLayer(guiGraphics, LAYER_MACHINE_TEXTURE, this.panelLeft, this.panelTop,
                    this.panelWidth, this.panelHeight);
        }
    }

    private void renderHeaderAndBalance(GuiGraphics guiGraphics) {
        int titleY = this.panelTop + (HEADER_HEIGHT - this.font.lineHeight) / 2;
        int rightEdge = this.panelLeft + this.panelWidth - PANEL_PAD;

        Player body = this.minecraft != null
                ? SplitPersonalityControlClient.resolveBodyPlayer(this.minecraft.player)
                : null;
        if (body != null) {
            int balance = SREPlayerShopComponent.KEY.get(body).balance;
            int tokens = SREPlayerMinigameTaskComponent.KEY.get(body).getTokens();

            Component moneyText = ShopEntry.Currency.MONEY.formatAmount(balance);
            Component tokenText = ShopEntry.Currency.MINIGAME_TOKEN.formatAmount(tokens);

            int chipH = 16;
            int chipY = this.panelTop + (HEADER_HEIGHT - chipH) / 2;

            int tokenW = this.font.width(tokenText) + 10;
            int tokenX = rightEdge - tokenW;
            UiSurface.card(guiGraphics, tokenX, chipY, tokenW, chipH,
                    SRETheme.CARD_BG, SRETheme.CARD_BORDER, UiSurface.RADIUS_CHIP);
            UiText.drawCentered(guiGraphics, this.font, tokenText,
                    tokenX + tokenW / 2, chipY + (chipH - this.font.lineHeight) / 2 + 1,
                    ShopEntry.Currency.MINIGAME_TOKEN.color());

            int moneyW = this.font.width(moneyText) + 10;
            int moneyX = tokenX - 4 - moneyW;
            UiSurface.card(guiGraphics, moneyX, chipY, moneyW, chipH,
                    SRETheme.CARD_BG, SRETheme.CARD_BORDER, UiSurface.RADIUS_CHIP);
            UiText.drawCentered(guiGraphics, this.font, moneyText,
                    moneyX + moneyW / 2, chipY + (chipH - this.font.lineHeight) / 2 + 1,
                    ShopEntry.Currency.MONEY.color());

            rightEdge = moneyX - 8;
        }

        int maxTitleW = Math.max(40, rightEdge - (this.panelLeft + PANEL_PAD));
        String clippedTitle = MapUiGraphics.clip(this.font, TITLE_COMPONENT.getString(), maxTitleW);
        UiText.draw(guiGraphics, this.font,
                Component.literal(clippedTitle).withStyle(ChatFormatting.BOLD),
                this.panelLeft + PANEL_PAD, titleY + 1, SRETheme.TITLE);
    }

    private void renderGoodsShelf(GuiGraphics guiGraphics) {
        UiSurface.card(guiGraphics, this.shelfX, this.shelfY, this.shelfW, this.shelfH,
                SRETheme.SURFACE_BOTTOM_ALT, SRETheme.CARD_BORDER, UiSurface.RADIUS_CARD);

        int startIndex = this.scrollRows * GRID_COLUMNS;
        int endExclusive = Math.min(this.goods.size(), startIndex + this.visibleRows * GRID_COLUMNS);

        for (int index = startIndex; index < endExclusive; index++) {
            int displayIndex = index - startIndex;
            int row = displayIndex / GRID_COLUMNS;
            int col = displayIndex % GRID_COLUMNS;

            int slotX = this.gridLeft + col * (this.slotSize + COL_GAP);
            int slotY = this.gridTop + row * (this.slotSize + ROW_GAP);

            boolean selected = index == this.selectedIndex;
            float hover = index < this.slotHoverAnim.length ? this.slotHoverAnim[index] : 0.0f;

            int baseFill = selected ? SRETheme.SELECTED_TOP : SRETheme.CARD_BG;
            int targetFill = selected
                    ? SRETheme.blendColors(SRETheme.SELECTED_TOP, SRETheme.CARD_BG_HOVER, 0.35f)
                    : SRETheme.CARD_BG_HOVER;
            int fill = SRETheme.blendColors(baseFill, targetFill, hover);

            int baseBorder = selected ? SRETheme.BRASS : SRETheme.CARD_BORDER;
            int targetBorder = selected ? SRETheme.BRASS_BRIGHT : SRETheme.BORDER;
            int border = SRETheme.blendColors(baseBorder, targetBorder, hover);

            UiSurface.card(guiGraphics, slotX, slotY, this.slotSize, this.slotSize,
                    fill, border, UiSurface.RADIUS_ROW);

            if (selected) {
                guiGraphics.fill(slotX + 3, slotY + 1, slotX + this.slotSize - 3, slotY + 2, SRETheme.BRASS_BRIGHT);
            }

            VendingGoods item = this.goods.get(index);
            int itemX = slotX + (this.slotSize - 16) / 2;
            int itemY = slotY + (this.slotSize - 16) / 2;
            guiGraphics.renderItem(item.stack, itemX, itemY);

            int count = item.stack.getCount();
            if (count > 1) {
                float countScale = 0.72f;
                String countText = String.valueOf(count);
                guiGraphics.pose().pushPose();
                guiGraphics.pose().scale(countScale, countScale, 1.0f);
                UiText.drawOutlined(guiGraphics, this.font, UiText.literal(countText),
                        (int) ((slotX + this.slotSize - 2) / countScale) - this.font.width(countText),
                        (int) ((slotY + this.slotSize - 2) / countScale) - this.font.lineHeight,
                        SRETheme.BODY);
                guiGraphics.pose().popPose();
            }

            boolean affordable = canAfford(item);
            int priceColor = affordable ? item.currency.color() : SRETheme.RED;
            float priceScale = 0.56f;
            Component priceText = formatPrice(item);

            guiGraphics.pose().pushPose();
            guiGraphics.pose().scale(priceScale, priceScale, 1.0f);
            int px = (int) ((slotX + this.slotSize / 2.0f) / priceScale) - this.font.width(priceText) / 2;
            int py = (int) ((slotY + this.slotSize + 2) / priceScale);
            UiText.draw(guiGraphics, this.font, priceText, px, py, priceColor);
            guiGraphics.pose().popPose();
        }

        if (getMaxScrollRows() > 0) {
            int maxScroll = getMaxScrollRows();
            int totalRows = getTotalRows();
            int thumbH = Math.max(minScrollbarThumb(),
                    (this.scrollTrackHeight * this.visibleRows) / Math.max(1, totalRows));
            int range = Math.max(1, this.scrollTrackHeight - thumbH);
            int thumbY = this.scrollTrackTop + (range * this.scrollRows) / Math.max(1, maxScroll);
            UiSurface.scrollbar(guiGraphics, this.scrollTrackX, this.scrollTrackTop, this.scrollTrackHeight,
                    thumbY, thumbH, this.scrollbarHoverAnim > 0.2f);
        }

        if (this.hasForegroundLayerTexture) {
            blitLayer(guiGraphics, LAYER_FOREGROUND_TEXTURE, this.panelLeft, this.panelTop,
                    this.panelWidth, this.panelHeight);
        }
    }

    private int minScrollbarThumb() {
        return Math.min(20, this.scrollTrackHeight / 2);
    }

    private void renderControlPanel(GuiGraphics guiGraphics) {
        UiSurface.card(guiGraphics, this.controlLeft, this.controlTop, this.controlWidth, this.controlHeight,
                SRETheme.SURFACE_BOTTOM_ALT, SRETheme.CARD_BORDER, UiSurface.RADIUS_CARD);

        UiSurface.card(guiGraphics, this.previewX, this.previewY, this.previewSize, this.previewSize,
                SRETheme.CARD_BG, isSelectedIndexValid() ? SRETheme.BORDER : SRETheme.CARD_BORDER,
                UiSurface.RADIUS_CARD);

        if (isSelectedIndexValid()) {
            VendingGoods selected = this.goods.get(this.selectedIndex);
            float popT = clampFloat(this.previewPopElapsed / PREVIEW_POP_DURATION, 0.0f, 1.0f);
            float popScale = popT < 1.0f ? lerp(0.86f, 1.0f, GuiAnim.easeOutBack(popT)) : 1.0f;

            float centerX = this.previewX + this.previewSize / 2.0f;
            float centerY = this.previewY + this.previewSize / 2.0f;
            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(centerX, centerY, 0.0f);
            guiGraphics.pose().scale(popScale, popScale, 1.0f);
            guiGraphics.renderItem(selected.stack, -8, -8);
            guiGraphics.pose().popPose();

            int count = selected.stack.getCount();
            if (count > 1) {
                String countText = String.valueOf(count);
                UiText.drawOutlined(guiGraphics, this.font, UiText.literal(countText),
                        this.previewX + this.previewSize - this.font.width(countText) - 3,
                        this.previewY + this.previewSize - this.font.lineHeight - 1,
                        SRETheme.BODY);
            }

            int infoY = this.previewY + this.previewSize + 5;
            String itemName = MapUiGraphics.clip(this.font, selected.stack.getHoverName().getString(),
                    this.controlWidth - 10);
            UiText.drawCentered(guiGraphics, this.font, UiText.literal(itemName),
                    this.controlLeft + this.controlWidth / 2, infoY, SRETheme.BODY);

            boolean affordable = canAfford(selected);
            Component priceText = formatPrice(selected);
            UiText.drawCentered(guiGraphics, this.font, priceText,
                    this.controlLeft + this.controlWidth / 2, infoY + this.font.lineHeight + 2,
                    affordable ? selected.currency.color() : SRETheme.RED);
        }

        renderKnob(guiGraphics, getKnobAngle());

        int buyLabelColor = isSelectedIndexValid()
                ? SRETheme.blendColors(SRETheme.TEXT, SRETheme.BRASS_BRIGHT, this.knobHoverAnim)
                : SRETheme.MUTED;
        UiText.drawCentered(guiGraphics, this.font, BUY_LABEL,
                this.knobCenterX, this.knobCenterY + this.knobRadius + 5, buyLabelColor);
    }

    private void renderKnob(GuiGraphics guiGraphics, float angle) {
        boolean readyToBuy = isSelectedIndexValid()
                && this.droppedItem.phase == DropPhase.NONE
                && canAfford(this.goods.get(this.selectedIndex));

        if (this.knobHoverAnim > 0.02f) {
            int haloAlpha = Math.round(this.knobHoverAnim * (readyToBuy ? 56.0f : 30.0f));
            UiSurface.circle(guiGraphics, this.knobCenterX, this.knobCenterY, this.knobRadius + 3,
                    SRETheme.withAlpha(readyToBuy ? SRETheme.BRASS_BRIGHT : SRETheme.GOLD_DIM, haloAlpha));
        }

        PoseStack poseStack = guiGraphics.pose();
        poseStack.pushPose();
        poseStack.translate(this.knobCenterX, this.knobCenterY, 0.0f);
        poseStack.mulPose(Axis.ZP.rotationDegrees(angle));

        if (this.hasKnobLayerTexture) {
            poseStack.translate(-this.knobRadius, -this.knobRadius, 0.0f);
            guiGraphics.blit(
                    LAYER_KNOB_TEXTURE,
                    0, 0,
                    this.knobRadius * 2, this.knobRadius * 2,
                    0, 0,
                    this.knobRadius * 2, this.knobRadius * 2,
                    this.knobRadius * 2, this.knobRadius * 2);
        } else {
            int outerRing = readyToBuy
                    ? SRETheme.blendColors(SRETheme.BORDER, SRETheme.BRASS_BRIGHT, this.knobHoverAnim)
                    : SRETheme.blendColors(SRETheme.BRONZE, SRETheme.GOLD_DIM, this.knobHoverAnim * 0.5f);
            int innerDisc = SRETheme.blendColors(SRETheme.CARD_BG, SRETheme.CARD_BG_HOVER, this.knobHoverAnim);
            int pointerColor = readyToBuy
                    ? SRETheme.blendColors(SRETheme.GOLD, SRETheme.BRASS_BRIGHT, this.knobHoverAnim)
                    : SRETheme.MUTED;

            UiSurface.circle(guiGraphics, 0, 0, this.knobRadius, outerRing);
            UiSurface.circle(guiGraphics, 0, 0, this.knobRadius - 2, innerDisc);
            guiGraphics.fill(-1, -(this.knobRadius - 4), 2, -2, pointerColor);
            UiSurface.circle(guiGraphics, 0, 0, 2, outerRing);
        }

        poseStack.popPose();
    }

    private void renderDropZone(GuiGraphics guiGraphics) {
        boolean ready = this.droppedItem.phase == DropPhase.READY_TO_COLLECT;
        boolean falling = this.droppedItem.phase == DropPhase.FALLING;

        float collectT = clampFloat(this.collectAnimElapsed / COLLECT_ANIM_DURATION, 0.0f, 1.0f);
        boolean animatingCollect = collectT < 1.0f;

        int barBorder = ready
                ? SRETheme.blendColors(SRETheme.BORDER, SRETheme.GREEN,
                        0.45f + 0.35f * MinigameUI.pulse(this.dropReadyElapsed, 3.9f))
                : SRETheme.CARD_BORDER;
        UiSurface.card(guiGraphics, this.dropZoneX, this.dropZoneY, this.dropZoneW, this.dropZoneH,
                SRETheme.SURFACE_BOTTOM_ALT, barBorder, UiSurface.RADIUS_CARD);

        int slotX = this.dropSlotX;
        int slotY = this.dropSlotY;
        int slotSz = this.dropSlotSize;

        if (animatingCollect) {
            float pop = 1.0f + 0.10f * (float) Math.sin(collectT * Math.PI);
            int scaled = Math.round(this.dropSlotSize * pop);
            int cx = this.dropSlotX + this.dropSlotSize / 2;
            int cy = this.dropSlotY + this.dropSlotSize / 2;
            slotX = cx - scaled / 2;
            slotY = cy - scaled / 2;
            slotSz = scaled;

            int glowAlpha = Math.round((1.0f - collectT) * 90.0f);
            UiSurface.card(guiGraphics, slotX - 2, slotY - 2, slotSz + 4, slotSz + 4,
                    SRETheme.withAlpha(SRETheme.BRASS_BRIGHT, glowAlpha), SRETheme.TRANSPARENT, UiSurface.RADIUS_CARD);
        }

        int slotFill = SRETheme.blendColors(SRETheme.SURFACE_TOP, SRETheme.CARD_BG_HOVER,
                ready ? Math.max(this.dropSlotHoverAnim, 0.25f) : this.dropSlotHoverAnim * 0.6f);
        int slotBorder = ready
                ? SRETheme.blendColors(SRETheme.GREEN, SRETheme.BRASS_BRIGHT, this.dropSlotHoverAnim)
                : SRETheme.blendColors(SRETheme.CARD_BORDER, SRETheme.BORDER, this.dropSlotHoverAnim);

        UiSurface.buttonCard(guiGraphics, slotX, slotY, slotSz, slotSz,
                slotFill, slotBorder, ready ? this.dropSlotHoverAnim : 0.0f, ready || this.isDropSlotHovered);

        if (this.hasDropSlotLayerTexture) {
            guiGraphics.blit(
                    LAYER_DROP_SLOT_TEXTURE,
                    slotX, slotY,
                    slotSz, slotSz,
                    0, 0,
                    slotSz, slotSz,
                    slotSz, slotSz);
        }

        int textX = this.dropSlotX + this.dropSlotSize + 10;
        int textMaxW = Math.max(40, this.dropZoneX + this.dropZoneW - textX - 8);
        int labelY = this.dropZoneY + (this.dropZoneH - this.font.lineHeight * 2 - 2) / 2;

        int collectLabelColor = ready ? SRETheme.GREEN : SRETheme.TEXT;
        UiText.draw(guiGraphics, this.font, COLLECT_LABEL, textX, labelY, collectLabelColor);

        Component subHint;
        int subColor;
        if (ready) {
            subHint = PICK_HINT;
            subColor = SRETheme.GREEN;
        } else if (falling && !this.droppedItem.stack.isEmpty()) {
            subHint = this.droppedItem.stack.getHoverName();
            subColor = SRETheme.BRASS_BRIGHT;
        } else if (isSelectedIndexValid()) {
            subHint = this.goods.get(this.selectedIndex).stack.getHoverName();
            subColor = SRETheme.MUTED;
        } else {
            subHint = Component.empty();
            subColor = SRETheme.MUTED;
        }
        if (!subHint.getString().isEmpty()) {
            String clippedSub = MapUiGraphics.clip(this.font, subHint.getString(), textMaxW);
            UiText.draw(guiGraphics, this.font, UiText.literal(clippedSub),
                    textX, labelY + this.font.lineHeight + 3, subColor);
        }

        renderDroppedItem3D(guiGraphics);
    }

    private void renderDroppedItem3D(GuiGraphics guiGraphics) {
        if (this.droppedItem.phase == DropPhase.NONE || this.droppedItem.stack.isEmpty() || this.minecraft == null) {
            return;
        }

        float renderX = this.droppedItem.x;
        float renderY = this.droppedItem.y;
        float renderScale = this.droppedItem.scale;
        float spin = this.droppedItem.spinY;

        if (this.droppedItem.phase == DropPhase.READY_TO_COLLECT) {
            renderY += (float) Math.sin(this.dropReadyElapsed * 3.8f) * 1.4f;
            spin = this.dropReadyElapsed * 105.0f;
            renderScale = this.droppedItem.scale * 0.96f;
        }

        PoseStack pose = guiGraphics.pose();
        pose.pushPose();
        pose.translate(renderX, renderY, 160.0f);
        pose.scale(renderScale, renderScale, renderScale);
        pose.mulPose(Axis.XP.rotationDegrees(22.0f));
        pose.mulPose(Axis.YP.rotationDegrees(spin));

        ItemRenderer itemRenderer = Minecraft.getInstance().getItemRenderer();
        BakedModel model = itemRenderer.getModel(this.droppedItem.stack, null, null, 0);

        RenderSystem.enableDepthTest();
        itemRenderer.render(
                this.droppedItem.stack,
                ItemDisplayContext.FIXED,
                false,
                pose,
                guiGraphics.bufferSource(),
                0xF000F0,
                OverlayTexture.NO_OVERLAY,
                model);
        guiGraphics.flush();
        pose.popPose();
    }

    private void renderFooterStatus(GuiGraphics guiGraphics) {
        int dividerY = this.panelTop + this.panelHeight - FOOTER_HEIGHT;
        UiSurface.divider(guiGraphics, this.panelLeft + 1, dividerY, this.panelWidth - 2);

        int textY = dividerY + (FOOTER_HEIGHT - this.font.lineHeight) / 2 + 1;
        int leftX = this.panelLeft + PANEL_PAD;
        int rightX = this.panelLeft + this.panelWidth - PANEL_PAD;

        int reservedRight = 0;
        if (this.droppedItem.phase == DropPhase.READY_TO_COLLECT) {
            reservedRight = this.font.width(PICK_HINT) + 10;
            UiText.drawRight(guiGraphics, this.font, PICK_HINT, rightX, textY, SRETheme.GREEN);
        }

        VendingGoods infoGoods = null;
        if (this.hoveredGoodsIndex >= 0 && this.hoveredGoodsIndex < this.goods.size()) {
            infoGoods = this.goods.get(this.hoveredGoodsIndex);
        } else if (isSelectedIndexValid()) {
            infoGoods = this.goods.get(this.selectedIndex);
        }

        if (infoGoods != null) {
            String summary = infoGoods.stack.getHoverName().getString() + " · " + formatPrice(infoGoods).getString();
            int maxLeftW = Math.max(40, rightX - leftX - reservedRight);
            String clipped = MapUiGraphics.clip(this.font, summary, maxLeftW);
            int color = canAfford(infoGoods) ? SRETheme.TEXT : SRETheme.RED;
            UiText.draw(guiGraphics, this.font, UiText.literal(clipped), leftX, textY, color);
        }
    }

    private void updateDropAnimation(float dt) {
        if (this.droppedItem.phase == DropPhase.FALLING) {
            this.droppedItem.elapsed += dt;
            float progress = clampFloat(this.droppedItem.elapsed / DROP_FALL_DURATION, 0.0f, 1.0f);
            float easedX = GuiAnim.easeOutCubic(progress);

            float yProgress;
            if (progress < 0.82f) {
                float p = progress / 0.82f;
                yProgress = p * p;
            } else {
                float bounceT = (progress - 0.82f) / 0.18f;
                yProgress = 1.0f - 0.12f * (float) Math.sin(bounceT * Math.PI);
            }

            this.droppedItem.x = lerp(this.droppedItem.startX, this.droppedItem.endX, easedX);
            this.droppedItem.y = lerp(this.droppedItem.startY, this.droppedItem.endY, yProgress);
            float targetScale = 15.0f + this.slotSize * 0.35f;
            this.droppedItem.scale = lerp(8.0f, targetScale, GuiAnim.easeOutCubic(clampFloat(progress * 1.8f, 0.0f, 1.0f)));
            this.droppedItem.spinY = 540.0f * GuiAnim.easeOutCubic(progress);

            if (progress >= 1.0f) {
                this.droppedItem.phase = DropPhase.READY_TO_COLLECT;
                this.droppedItem.x = this.droppedItem.endX;
                this.droppedItem.y = this.droppedItem.endY;
                this.droppedItem.scale = targetScale;
                this.dropReadyElapsed = 0.0f;
                playDropReadySound();
            }
        } else if (this.droppedItem.phase == DropPhase.READY_TO_COLLECT) {
            this.dropReadyElapsed += dt;
        }
    }

    private void onKnobPressed() {
        if (!isSelectedIndexValid()) {
            playClickSound();
            return;
        }
        if (this.droppedItem.phase != DropPhase.NONE) {
            playClickSound();
            return;
        }

        this.knobAnimElapsed = 0.0f;
        playClickSound();

        VendingGoods selected = this.goods.get(this.selectedIndex);
        ItemStack purchaseStack = selected.stack.copy();
        if (!this.purchaseCheck.test(selected)) {
            addPurchaseMessage(selected.currency == ShopEntry.Currency.MINIGAME_TOKEN
                    ? "noellesroles.not_enough_minigame_token"
                    : "noellesroles.not_enough_money");
            return;
        }

        this.pendingPurchaseGoods = selected;
        ClientPlayNetworking.send(new VendingMachinesBuyC2SPacket(blockPos,
                BuiltInRegistries.ITEM.getKey(purchaseStack.getItem()).toString(), this.selectedIndex));
        this.onPurchaseTriggered.accept(purchaseStack.copy(), selected.price);
    }

    private void startDropAnimationForSelection(VendingGoods selected) {
        float startX = getSlotCenterX(this.selectedIndex);
        float startY = getSlotCenterY(this.selectedIndex);

        ItemStack droppedStack = selected.stack.copy();
        droppedStack.setCount(1);

        this.droppedItem.stack = droppedStack;
        this.droppedItem.startX = startX;
        this.droppedItem.startY = startY;
        this.droppedItem.endX = this.dropSlotX + this.dropSlotSize / 2.0f;
        this.droppedItem.endY = this.dropSlotY + this.dropSlotSize / 2.0f - 1.0f;
        this.droppedItem.x = startX;
        this.droppedItem.y = startY;
        this.droppedItem.scale = 8.0f;
        this.droppedItem.spinY = 0.0f;
        this.droppedItem.elapsed = 0.0f;
        this.droppedItem.phase = DropPhase.FALLING;
    }

    private void collectDroppedItem() {
        if (this.droppedItem.phase != DropPhase.READY_TO_COLLECT || this.droppedItem.stack.isEmpty()) {
            return;
        }

        this.collectAnimElapsed = 0.0f;
        this.onCollectDroppedItem.accept(this.droppedItem.stack.copy());
        this.droppedItem.clear();
        playCollectSound();
    }

    private int getGoodsIndexAt(double mouseX, double mouseY) {
        if (!isInsideGoodsArea(mouseX, mouseY)) {
            return -1;
        }

        for (int row = 0; row < this.visibleRows; row++) {
            for (int col = 0; col < GRID_COLUMNS; col++) {
                int slotX = this.gridLeft + col * (this.slotSize + COL_GAP);
                int slotY = this.gridTop + row * (this.slotSize + ROW_GAP);
                if (!isInsideRect(mouseX, mouseY, slotX, slotY, this.slotSize, this.slotSize)) {
                    continue;
                }

                int index = (this.scrollRows + row) * GRID_COLUMNS + col;
                if (index >= 0 && index < this.goods.size()) {
                    return index;
                }
                return -1;
            }
        }

        return -1;
    }

    private float getSlotCenterX(int index) {
        int visibleRow = index / GRID_COLUMNS - this.scrollRows;
        int col = index % GRID_COLUMNS;
        if (visibleRow < 0 || visibleRow >= this.visibleRows) {
            return this.previewX + this.previewSize / 2.0f;
        }
        return this.gridLeft + col * (this.slotSize + COL_GAP) + this.slotSize / 2.0f;
    }

    private float getSlotCenterY(int index) {
        int visibleRow = index / GRID_COLUMNS - this.scrollRows;
        if (visibleRow < 0 || visibleRow >= this.visibleRows) {
            return this.previewY + this.previewSize / 2.0f;
        }
        return this.gridTop + visibleRow * (this.slotSize + ROW_GAP) + this.slotSize / 2.0f;
    }

    private float getKnobAngle() {
        if (this.knobAnimElapsed >= KNOB_ANIM_DURATION) {
            return 0.0f;
        }
        float t = clampFloat(this.knobAnimElapsed / KNOB_ANIM_DURATION, 0.0f, 1.0f);
        if (t < 0.35f) {
            float p = GuiAnim.easeOutCubic(t / 0.35f);
            return -120.0f * p;
        }
        float back = GuiAnim.easeOutBack((t - 0.35f) / 0.65f);
        return -120.0f * (1.0f - back);
    }

    private boolean canAfford(VendingGoods item) {
        return item != null && this.purchaseCheck.test(item);
    }

    private boolean isInsideGoodsArea(double mouseX, double mouseY) {
        return isInsideRect(mouseX, mouseY, this.gridLeft, this.gridTop, this.gridWidth, this.gridHeight);
    }

    private boolean isInsideDropSlot(double mouseX, double mouseY) {
        return isInsideRect(mouseX, mouseY, this.dropSlotX, this.dropSlotY, this.dropSlotSize, this.dropSlotSize);
    }

    private boolean isInsideScrollbarTrack(double mouseX, double mouseY) {
        return isInsideRect(mouseX, mouseY, this.scrollTrackX - 2, this.scrollTrackTop,
                UiSurface.SCROLL_WIDTH + 4, this.scrollTrackHeight);
    }

    private void updateScrollFromMouseY(double mouseY) {
        int maxScroll = getMaxScrollRows();
        if (maxScroll <= 0 || this.scrollTrackHeight <= 0) {
            return;
        }
        float ratio = clampFloat((float) ((mouseY - this.scrollTrackTop) / this.scrollTrackHeight), 0.0f, 1.0f);
        this.scrollRows = Math.round(ratio * maxScroll);
        clampScrollRows();
    }

    private boolean isInsideKnob(double mouseX, double mouseY) {
        double dx = mouseX - this.knobCenterX;
        double dy = mouseY - this.knobCenterY;
        return dx * dx + dy * dy <= (double) this.knobRadius * this.knobRadius;
    }

    private boolean isSelectedIndexValid() {
        return this.selectedIndex >= 0 && this.selectedIndex < this.goods.size();
    }

    private Component formatPrice(VendingGoods item) {
        return item.currency.formatAmount(item.price);
    }

    private int getTotalRows() {
        if (this.goods.isEmpty()) {
            return 0;
        }
        return (this.goods.size() + GRID_COLUMNS - 1) / GRID_COLUMNS;
    }

    private int getMaxScrollRows() {
        return Math.max(0, getTotalRows() - this.visibleRows);
    }

    private void clampScrollRows() {
        this.scrollRows = clampInt(this.scrollRows, 0, getMaxScrollRows());
    }

    private boolean hasTexture(ResourceLocation location) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return false;
        }
        return client.getResourceManager().getResource(location).isPresent();
    }

    private void blitLayer(GuiGraphics guiGraphics, ResourceLocation texture, int x, int y, int width, int height) {
        guiGraphics.blit(texture, x, y, width, height, 0, 0, width, height, width, height);
    }

    private void playClickSound() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    private void playDropReadySound() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_FRAME_REMOVE_ITEM, 1.0F));
        }
    }

    private void playCollectSound() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) {
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_PICKUP, 1.2F, 1.0F));
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8F, 1.3F));
        }
    }

    private static int clampInt(int value, int min, int max) {
        return Math.min(max, Math.max(min, value));
    }

    private static float clampFloat(float value, float min, float max) {
        return Math.min(max, Math.max(min, value));
    }

    private static boolean isInsideRect(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    private static float lerp(float from, float to, float progress) {
        return from + (to - from) * progress;
    }

    private void renderTooltips(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (this.isKnobHovered) {
            guiGraphics.renderTooltip(this.font, KNOB_TOOLTIP, mouseX, mouseY);
            return;
        }

        if (this.isDropSlotHovered && this.droppedItem.phase == DropPhase.READY_TO_COLLECT) {
            guiGraphics.renderTooltip(this.font, COLLECT_TOOLTIP, mouseX, mouseY);
            return;
        }

        if (this.hoveredGoodsIndex >= 0 && this.hoveredGoodsIndex < this.goods.size()) {
            VendingGoods hoveredItem = this.goods.get(this.hoveredGoodsIndex);
            if (hoveredItem != null && !hoveredItem.stack.isEmpty()) {
                guiGraphics.renderTooltip(this.font, hoveredItem.stack, mouseX, mouseY);
            }
        }
    }

    public void addPurchaseMessage(String key) {
        if ("noellesroles.bought_item".equals(key) && this.pendingPurchaseGoods != null) {
            startDropAnimationForSelection(this.pendingPurchaseGoods);
            this.pendingPurchaseGoods = null;
        }
        long timestamp = System.currentTimeMillis();
        while (this.purchaseMessages.containsKey(timestamp)) {
            timestamp++;
        }
        this.purchaseMessages.put(timestamp, key);
    }

    private void cleanupExpiredPurchaseMessages() {
        long currentTime = System.currentTimeMillis();
        Iterator<Map.Entry<Long, String>> it = this.purchaseMessages.entrySet().iterator();
        while (it.hasNext()) {
            if (currentTime - it.next().getKey() > PURCHASE_MESSAGE_DURATION_MS) {
                it.remove();
            }
        }
    }

    private void renderPurchaseMessages(GuiGraphics guiGraphics) {
        if (this.purchaseMessages.isEmpty()) {
            return;
        }
        long currentTime = System.currentTimeMillis();
        int baseY = Math.max(10, this.panelTop - 26);
        int messageIndex = 0;

        for (Map.Entry<Long, String> entry : this.purchaseMessages.entrySet()) {
            long ageMs = currentTime - entry.getKey();
            if (ageMs < 0 || ageMs >= PURCHASE_MESSAGE_DURATION_MS) {
                continue;
            }

            float inT = GuiAnim.easeOutCubic(clampFloat(ageMs / 200.0f, 0.0f, 1.0f));
            float outT = ageMs > PURCHASE_MESSAGE_DURATION_MS - 350L
                    ? clampFloat((PURCHASE_MESSAGE_DURATION_MS - ageMs) / 350.0f, 0.0f, 1.0f)
                    : 1.0f;
            float alpha = Math.min(inT, outT);
            int alphaByte = GuiAnim.alphaOf(alpha);
            if (alphaByte <= 4) {
                continue;
            }

            String key = entry.getValue();
            Component message = UiText.of(key);
            int textWidth = this.font.width(message);
            int bgWidth = textWidth + 20;
            int bgHeight = this.font.lineHeight + 8;

            int yOffset = Math.round((1.0f - inT) * 6.0f - (1.0f - outT) * 4.0f);
            int xPos = this.width / 2 - bgWidth / 2;
            int yPos = baseY - messageIndex * (bgHeight + 4) + yOffset;

            boolean isSuccess = "noellesroles.bought_item".equals(key);
            int statusColor = isSuccess ? SRETheme.GREEN : SRETheme.RED;

            int fill = SRETheme.withAlpha(SRETheme.SURFACE_TOP, Math.round(alpha * 235));
            int border = SRETheme.withAlpha(SRETheme.BORDER, alphaByte);
            UiSurface.card(guiGraphics, xPos, yPos, bgWidth, bgHeight, fill, border, UiSurface.RADIUS_ROW);
            guiGraphics.fill(xPos + 2, yPos + 3, xPos + 4, yPos + bgHeight - 3,
                    SRETheme.withAlpha(statusColor, alphaByte));

            UiText.draw(guiGraphics, this.font, message, xPos + 10, yPos + 4,
                    SRETheme.withAlpha(SRETheme.TEXT, alphaByte));

            messageIndex++;
        }
    }

    private static final class VendingGoods {
        private final ItemStack stack;
        private final int price;
        private final ShopEntry.Currency currency;

        private VendingGoods(ItemStack stack, int price, ShopEntry.Currency currency) {
            this.stack = stack;
            this.price = price;
            this.currency = currency == null ? ShopEntry.Currency.MONEY : currency;
        }
    }

    private enum DropPhase {
        NONE,
        FALLING,
        READY_TO_COLLECT
    }

    private static final class DroppedItem {
        private ItemStack stack = ItemStack.EMPTY;
        private float startX;
        private float startY;
        private float endX;
        private float endY;
        private float x;
        private float y;
        private float scale;
        private float spinY;
        private float elapsed;
        private DropPhase phase = DropPhase.NONE;

        private void clear() {
            this.stack = ItemStack.EMPTY;
            this.phase = DropPhase.NONE;
            this.elapsed = 0.0f;
            this.spinY = 0.0f;
        }
    }
}
