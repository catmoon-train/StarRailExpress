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

package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.gui.SREPanelStyle;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.gui.widget.SreButton;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.ui.UiText;
import io.wifi.starrailexpress.content.minigame.QuestMinigame;
import io.wifi.starrailexpress.content.minigame.QuestMinigames;
import io.wifi.starrailexpress.network.MinigameQuestPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * 小游戏任务点配置界面
 * 左侧：可滚动的小游戏列表
 * 右侧：列向排列的配置控件
 */
public class MinigameQuestConfigScreen extends Screen {

    private static final int PANEL_WIDTH = 372;
    private static final int HEADER_H = 26;
    private static final int LIST_WIDTH = 200;
    private static final int ITEM_HEIGHT = 24;
    private static final int ITEM_SPACING = 2;

    private final BlockPos pos;
    private String selectedMinigameId;
    private int markerColor;
    private boolean isTaskMarker;
    private boolean isSabotageTrigger;
    private int sabotageDuration;
    private int sabotageCooldown;

    private int scrollOffset = 0;
    private int maxScroll = 0;
    private boolean draggingScrollbar = false;
    private int dragStartOffset = 0;
    private double dragStartY = 0;

    private EditBox colorInput;
    private EditBox sabotageDurationInput;
    private EditBox sabotageCooldownInput;
    private SreButton markerBtn;
    private SreButton sabotageBtn;

    private static final Component TITLE = Component.translatable("screen.starrailexpress.minigame_quest_config");

    public MinigameQuestConfigScreen(BlockPos pos, String selectedMinigameId, int markerColor, boolean isTaskMarker,
            boolean isSabotageTrigger, int sabotageDuration, int sabotageCooldown) {
        super(TITLE);
        this.pos = pos;
        this.selectedMinigameId = selectedMinigameId != null ? selectedMinigameId : QuestMinigames.getDefaultId();
        this.markerColor = markerColor;
        this.isTaskMarker = isTaskMarker;
        this.isSabotageTrigger = isSabotageTrigger;
        this.sabotageDuration = sabotageDuration > 0 ? sabotageDuration : 60;
        this.sabotageCooldown = sabotageCooldown > 0 ? sabotageCooldown : 300;
    }

    // ── 布局几何 ──

    private int panelHeight() {
        return Math.min(316, Math.max(200, this.height - 20));
    }

    private int panelLeft() {
        return (this.width - PANEL_WIDTH) / 2;
    }

    private int panelTop() {
        return (this.height - panelHeight()) / 2;
    }

    private int panelRight() {
        return panelLeft() + PANEL_WIDTH;
    }

    private int listCardX() {
        return panelLeft() + 8;
    }

    private int listCardY() {
        return panelTop() + HEADER_H + 8;
    }

    private int listCardH() {
        return panelHeight() - HEADER_H - 16;
    }

    private int listViewX() {
        return listCardX() + 4;
    }

    private int listViewY() {
        return listCardY() + 4;
    }

    private int listViewW() {
        return LIST_WIDTH - 14;
    }

    private int listViewH() {
        return Math.max(ITEM_HEIGHT, listCardH() - 8);
    }

    private int scrollbarX() {
        return listCardX() + LIST_WIDTH - UiSurface.SCROLL_WIDTH - 2;
    }

    private int rightCardX() {
        return listCardX() + LIST_WIDTH + 8;
    }

    private int rightCardW() {
        return panelRight() - 8 - rightCardX();
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();

        int rx = rightCardX() + 8;
        int innerW = rightCardW() - 16;
        int cy = listCardY() + 8;

        // ── 右侧列：颜色 ──
        String hexColor = String.format("%06X", markerColor & 0xFFFFFF);
        colorInput = new EditBox(this.font, rx, cy, 64, 18, Component.literal("Color"));
        colorInput.setValue(hexColor);
        colorInput.setMaxLength(6);
        colorInput.setFilter(s -> s.matches("[0-9a-fA-F]*"));
        colorInput.setTextColor(SRETheme.BODY);
        colorInput.setTextColorUneditable(SRETheme.MUTED);
        colorInput.setHint(SREPanelStyle.hint(Component.literal("RRGGBB")));
        colorInput.setResponder(val -> {
            if (val.length() == 6) {
                try {
                    markerColor = Integer.parseInt(val, 16);
                } catch (NumberFormatException ignored) {
                }
            }
        });
        addRenderableWidget(colorInput);
        cy += 24;

        // ── 任务路标开关 ──
        markerBtn = SreButton.create(
                Component.translatable(isTaskMarker ? "screen.starrailexpress.marker_on" : "screen.starrailexpress.marker_off"),
                btn -> {
                    isTaskMarker = !isTaskMarker;
                    btn.setMessage(Component.translatable(isTaskMarker
                            ? "screen.starrailexpress.marker_on"
                            : "screen.starrailexpress.marker_off"));
                })
                .bounds(rx, cy, innerW, 18)
                .build();
        addRenderableWidget(markerBtn);
        cy += 22;

        // ── 破坏任务触发开关 ──
        sabotageBtn = SreButton.create(
                Component.translatable(isSabotageTrigger
                        ? "screen.starrailexpress.sabotage_trigger_on"
                        : "screen.starrailexpress.sabotage_trigger_off"),
                btn -> {
                    isSabotageTrigger = !isSabotageTrigger;
                    btn.setMessage(Component.translatable(isSabotageTrigger
                            ? "screen.starrailexpress.sabotage_trigger_on"
                            : "screen.starrailexpress.sabotage_trigger_off"));
                    sabotageDurationInput.setEditable(isSabotageTrigger);
                    sabotageDurationInput.setVisible(isSabotageTrigger);
                    sabotageCooldownInput.setEditable(isSabotageTrigger);
                    sabotageCooldownInput.setVisible(isSabotageTrigger);
                })
                .bounds(rx, cy, innerW, 18)
                .build();
        addRenderableWidget(sabotageBtn);
        cy += 24;

        // ── 破坏任务持续 / 冷却输入 ──
        sabotageDurationInput = new EditBox(this.font, rx, cy, 50, 18, Component.literal("Dur"));
        sabotageDurationInput.setValue(String.valueOf(sabotageDuration));
        sabotageDurationInput.setFilter(s -> s.matches("[0-9]*"));
        sabotageDurationInput.setMaxLength(4);
        sabotageDurationInput.setTextColor(SRETheme.BODY);
        sabotageDurationInput.setTextColorUneditable(SRETheme.MUTED);
        sabotageDurationInput.setHint(SREPanelStyle.hint(Component.literal("60")));
        sabotageDurationInput.setEditable(isSabotageTrigger);
        sabotageDurationInput.setVisible(isSabotageTrigger);
        addRenderableWidget(sabotageDurationInput);
        cy += 22;

        sabotageCooldownInput = new EditBox(this.font, rx, cy, 50, 18, Component.literal("Cool"));
        sabotageCooldownInput.setValue(String.valueOf(sabotageCooldown));
        sabotageCooldownInput.setFilter(s -> s.matches("[0-9]*"));
        sabotageCooldownInput.setMaxLength(4);
        sabotageCooldownInput.setTextColor(SRETheme.BODY);
        sabotageCooldownInput.setTextColorUneditable(SRETheme.MUTED);
        sabotageCooldownInput.setHint(SREPanelStyle.hint(Component.literal("300")));
        sabotageCooldownInput.setEditable(isSabotageTrigger);
        sabotageCooldownInput.setVisible(isSabotageTrigger);
        addRenderableWidget(sabotageCooldownInput);

        // ── 保存按钮（固定在右侧卡片底部） ──
        int saveY = listCardY() + listCardH() - 26;
        addRenderableWidget(SreButton.create(
                Component.translatable("screen.starrailexpress.save"),
                btn -> saveConfig())
                .bounds(rx, saveY, innerW, 18)
                .build());

        recalcScrollBounds();
    }

    private void recalcScrollBounds() {
        List<QuestMinigame> allMinigames = QuestMinigames.getAll();
        int count = allMinigames.size();
        int totalHeight = count == 0 ? 0 : count * ITEM_HEIGHT + (count - 1) * ITEM_SPACING;
        maxScroll = Math.max(0, totalHeight - listViewH());
        scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        MinigameUI.dim(g, this.width, this.height);
        int left = panelLeft();
        int top = panelTop();
        int h = panelHeight();
        MinigameUI.panel(g, left, top, left + PANEL_WIDTH, top + h, HEADER_H);
        UiSurface.card(g, listCardX(), listCardY(), LIST_WIDTH, listCardH(), SRETheme.SURFACE_BOTTOM_ALT, SRETheme.CARD_BORDER);
        UiSurface.card(g, rightCardX(), listCardY(), rightCardW(), listCardH(), SRETheme.CARD_BG, SRETheme.CARD_BORDER);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        recalcScrollBounds();
        super.render(g, mouseX, mouseY, partialTick);

        UiText.drawCentered(g, this.font, this.title, this.width / 2, panelTop() + 9, SRETheme.TITLE);

        // 小游戏列表（enableScissor 裁剪，杜绝上下溢出）
        List<QuestMinigame> allMinigames = QuestMinigames.getAll();
        int vx = listViewX();
        int vy = listViewY();
        int vw = listViewW();
        int vh = listViewH();
        boolean inViewport = mouseX >= vx && mouseX < vx + vw && mouseY >= vy && mouseY < vy + vh;
        Component hoveredFullName = null;

        g.enableScissor(vx, vy, vx + vw, vy + vh);
        for (int i = 0; i < allMinigames.size(); i++) {
            int itemY = vy + i * (ITEM_HEIGHT + ITEM_SPACING) - scrollOffset;
            if (itemY + ITEM_HEIGHT <= vy || itemY >= vy + vh) {
                continue;
            }
            QuestMinigame minigame = allMinigames.get(i);
            boolean isSelected = minigame.id().equals(selectedMinigameId);
            boolean isHovered = inViewport && mouseY >= itemY && mouseY < itemY + ITEM_HEIGHT;

            UiSurface.rowHighlight(g, vx, itemY, vw, ITEM_HEIGHT, isSelected, isHovered);

            Component displayName = minigame.displayName();
            int maxTextW = vw - 14;
            boolean clipped = this.font.width(displayName) > maxTextW;
            String shown = clipped ? MapUiGraphics.clip(this.font, displayName.getString(), maxTextW)
                    : displayName.getString();
            int textColor = isSelected ? SRETheme.TITLE : (isHovered ? SRETheme.BRASS_BRIGHT : SRETheme.BODY);
            UiText.draw(g, this.font, Component.literal(shown), vx + 8, itemY + (ITEM_HEIGHT - 8) / 2, textColor);
            if (clipped && isHovered) {
                hoveredFullName = displayName;
            }
        }
        g.disableScissor();

        // 滚动条
        if (maxScroll > 0) {
            int sbX = scrollbarX();
            int thumbH = scrollThumbHeight(vh);
            int span = Math.max(0, vh - thumbH);
            int thumbY = vy + (span <= 0 ? 0 : (int) ((long) span * scrollOffset / maxScroll));
            boolean sbHover = draggingScrollbar || (mouseX >= sbX && mouseX <= sbX + UiSurface.SCROLL_WIDTH
                    && mouseY >= vy && mouseY <= vy + vh);
            UiSurface.scrollbar(g, sbX, vy, vh, thumbY, thumbH, sbHover);
        }

        // 右侧颜色预览块
        if (colorInput != null) {
            int prevX = colorInput.getX() + colorInput.getWidth() + 6;
            int prevY = colorInput.getY();
            UiSurface.card(g, prevX, prevY, 18, 18, 0xFF000000 | parseColorOrFallback(), SRETheme.BORDER, UiSurface.RADIUS_CHIP);
        }

        // 破坏任务标签（与输入框同一水平线）
        if (isSabotageTrigger && sabotageDurationInput != null && sabotageCooldownInput != null) {
            int lx = sabotageDurationInput.getX() + sabotageDurationInput.getWidth() + 5;
            UiText.draw(g, this.font, Component.translatable("screen.starrailexpress.sabotage_duration"),
                    lx, sabotageDurationInput.getY() + (sabotageDurationInput.getHeight() - 8) / 2, SRETheme.MUTED);
            UiText.draw(g, this.font, Component.translatable("screen.starrailexpress.sabotage_cooldown"),
                    lx, sabotageCooldownInput.getY() + (sabotageCooldownInput.getHeight() - 8) / 2, SRETheme.MUTED);
        }

        if (hoveredFullName != null) {
            g.renderTooltip(this.font, hoveredFullName, mouseX, mouseY);
        }
    }

    private int scrollThumbHeight(int vh) {
        return Math.min(vh, Math.max(SREPanelStyle.SCROLL_MIN_THUMB,
                (int) (vh * Math.min(1f, (float) vh / Math.max(1, vh + maxScroll)))));
    }

    private int parseColorOrFallback() {
        if (colorInput == null) {
            return markerColor;
        }
        try {
            String val = colorInput.getValue();
            return val.isEmpty() ? markerColor : Integer.parseInt(val, 16);
        } catch (NumberFormatException ignored) {
            return markerColor;
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int vx = listViewX();
            int vy = listViewY();
            int vw = listViewW();
            int vh = listViewH();

            if (maxScroll > 0) {
                int sbX = scrollbarX();
                if (mouseX >= sbX && mouseX <= sbX + UiSurface.SCROLL_WIDTH && mouseY >= vy && mouseY <= vy + vh) {
                    draggingScrollbar = true;
                    dragStartY = mouseY;
                    dragStartOffset = scrollOffset;
                    return true;
                }
            }

            if (mouseX >= vx && mouseX < vx + vw && mouseY >= vy && mouseY < vy + vh) {
                List<QuestMinigame> allMinigames = QuestMinigames.getAll();
                for (int i = 0; i < allMinigames.size(); i++) {
                    int itemY = vy + i * (ITEM_HEIGHT + ITEM_SPACING) - scrollOffset;
                    if (mouseY >= itemY && mouseY < itemY + ITEM_HEIGHT) {
                        selectedMinigameId = allMinigames.get(i).id();
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScrollbar && maxScroll > 0) {
            int vh = listViewH();
            int span = Math.max(1, vh - scrollThumbHeight(vh));
            int delta = (int) Math.round((mouseY - dragStartY) / span * maxScroll);
            scrollOffset = Mth.clamp(dragStartOffset + delta, 0, maxScroll);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            draggingScrollbar = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        recalcScrollBounds();
        scrollOffset = Mth.clamp(
                (int) (scrollOffset - scrollY * (ITEM_HEIGHT + ITEM_SPACING)),
                0, maxScroll);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        saveConfig();
        super.onClose();
    }

    private void saveConfig() {
        try {
            markerColor = Integer.parseInt(colorInput.getValue(), 16);
        } catch (NumberFormatException ignored) {
            markerColor = 0xFFD700;
        }

        CompoundTag data = new CompoundTag();
        data.putString("MinigameId", selectedMinigameId != null ? selectedMinigameId : QuestMinigames.getDefaultId());
        data.putInt("MarkerColor", markerColor);
        data.putBoolean("IsTaskMarker", isTaskMarker);
        data.putBoolean("IsSabotageTrigger", isSabotageTrigger);
        if (sabotageDurationInput != null) {
            try { sabotageDuration = Integer.parseInt(sabotageDurationInput.getValue()); }
            catch (NumberFormatException ignored) { sabotageDuration = 60; }
        }
        data.putInt("SabotageDuration", sabotageDuration);
        if (sabotageCooldownInput != null) {
            try { sabotageCooldown = Integer.parseInt(sabotageCooldownInput.getValue()); }
            catch (NumberFormatException ignored) { sabotageCooldown = 300; }
        }
        data.putInt("SabotageCooldown", sabotageCooldown);
        ClientPlayNetworking.send(new MinigameQuestPayload.SaveConfig(pos, data));
    }
}
