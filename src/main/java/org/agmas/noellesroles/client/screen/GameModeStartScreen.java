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

import io.wifi.starrailexpress.api.GameModeIntroEntry;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * 「开始模式」页面：列出全部可发车的游戏模式，点击模式直接执行 {@code tmm:start <模式 ID>}。
 * <p>
 * 分类顺序固定为「传统选角模式 → 娱乐模式 → 其它模式」，传统选角模式永远在最上方且第一位固定是谋杀模式
 * （顺序由 {@link GameModeIntroEntry} 决定，本类只负责按分类排布）。
 * 每个模式右侧有一个「?」按钮，点击跳到 U 键职业介绍里「地图模式」对应的模式介绍页。
 * 点击模式时若当前还没用 {@code /tmm:switchmap} 选好地图，则关闭本页并在聊天栏提示；
 * 但自带程序生成地图的模式（{@link GameModeIntroEntry#usesProceduralMap()}，如诡门酒店、轮椅大战、棱界爆破）
 * 不选地图也允许直接开始。
 * <p>
 * 文案全部放在 {@code assets/gamemode_intro/lang}，本类不写死文本。
 */
public class GameModeStartScreen extends Screen {

    private static final int PANEL_MAX_W = 560;
    private static final int PANEL_MARGIN = 20;
    private static final int HEADER_H = 38;
    private static final int ROW_H = 20;
    private static final int GROUP_H = 16;
    private static final int ROW_GAP = 2;
    private static final int HELP_W = 14;
    private static final int SCROLL_W = 6;
    private static final int PAD = 8;

    /** 页面上的分类顺序：传统选角模式固定在最上方。 */
    private static final List<GameModeIntroEntry.Group> GROUP_ORDER = List.of(
            GameModeIntroEntry.Group.TRADITIONAL_PICK,
            GameModeIntroEntry.Group.ENTERTAINMENT,
            GameModeIntroEntry.Group.OTHER);

    /** 列表里的一行：{@code mode == null} 表示分组标题行。 */
    private record Row(GameModeIntroEntry.Group group, GameModeIntroEntry mode) {
        static Row ofHeader(GameModeIntroEntry.Group group) {
            return new Row(group, null);
        }

        static Row ofMode(GameModeIntroEntry mode) {
            return new Row(mode.group(), mode);
        }

        boolean isHeader() {
            return mode == null;
        }

        int height() {
            return isHeader() ? GROUP_H : ROW_H;
        }
    }

    private final List<Row> rows = new ArrayList<>();

    private int panelX, panelY, panelW, panelH;
    private int listX, listY, listW, listH;
    private int scrollOffset = 0;
    private int maxScroll = 0;
    private boolean draggingScroll = false;
    private double dragStartY = 0;
    private int dragStartOffset = 0;

    public GameModeStartScreen() {
        super(Component.translatable("gamemode_intro.start.title"));
        buildRows();
    }

    /** 按「传统选角模式 → 娱乐模式 → 其它模式」把模式排成行列表。 */
    private void buildRows() {
        rows.clear();
        for (GameModeIntroEntry.Group group : GROUP_ORDER) {
            List<GameModeIntroEntry> modes = new ArrayList<>();
            for (GameModeIntroEntry entry : GameModeIntroEntry.all()) {
                if (entry.group() == group && isStartable(entry))
                    modes.add(entry);
            }
            if (modes.isEmpty())
                continue;
            rows.add(Row.ofHeader(group));
            for (GameModeIntroEntry entry : modes)
                rows.add(Row.ofMode(entry));
        }
    }

    /** 训练场模式不通过发车指令开启，因此不在本页列出。 */
    private static boolean isStartable(GameModeIntroEntry entry) {
        return !"training".equals(entry.path());
    }

    @Override
    protected void init() {
        super.init();
        panelW = Math.min((int) (width * 0.9f), PANEL_MAX_W);
        panelH = Math.max(80, height - PANEL_MARGIN * 2);
        panelX = (width - panelW) / 2;
        panelY = PANEL_MARGIN;
        listX = panelX + PAD;
        listY = panelY + HEADER_H;
        listW = panelW - PAD * 2 - SCROLL_W - 2;
        listH = Math.max(20, panelH - HEADER_H - PAD);

        int total = 0;
        for (Row row : rows)
            total += row.height() + ROW_GAP;
        maxScroll = Math.max(0, total - listH);
        scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll);
    }

    // ══════════════════════════════════════════════════════════════════
    // 渲染
    // ══════════════════════════════════════════════════════════════════
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, width, height, SRETheme.SCREEN_TOP, SRETheme.SCREEN_BOTTOM);

        // 面板
        g.fill(panelX - 1, panelY - 1, panelX + panelW + 1, panelY + panelH + 1, SRETheme.CARD_BORDER);
        g.fillGradient(panelX, panelY, panelX + panelW, panelY + panelH,
                SRETheme.SURFACE_TOP, SRETheme.SURFACE_BOTTOM);
        g.fill(panelX, panelY, panelX + panelW, panelY + 1, SRETheme.BEVEL_TOP);

        // 标题与说明
        g.drawString(font, title, panelX + PAD, panelY + 8, SRETheme.TITLE, true);
        g.drawString(font, Component.translatable("gamemode_intro.start.subtitle"),
                panelX + PAD, panelY + 8 + font.lineHeight + 3, SRETheme.MUTED, false);
        renderMapBadge(g);

        // 列表
        g.enableScissor(listX, listY, listX + listW, listY + listH);
        int y = listY - scrollOffset;
        GameModeIntroEntry helpHovered = null;
        for (Row row : rows) {
            int h = row.height();
            if (y + h > listY && y < listY + listH) {
                if (row.isHeader()) {
                    renderHeader(g, row.group(), y);
                } else if (renderModeRow(g, row.mode(), y, mouseX, mouseY)) {
                    helpHovered = row.mode();
                }
            }
            y += h + ROW_GAP;
        }
        g.disableScissor();

        renderScrollbar(g, mouseX, mouseY);

        if (helpHovered != null) {
            g.renderTooltip(font, Component.translatable("gamemode_intro.start.help_tip"), mouseX, mouseY);
        }

        g.drawCenteredString(font, Component.translatable("gamemode_intro.start.hint"), width / 2,
                panelY + panelH + 4, SRETheme.MUTED);
    }

    /** 右上角显示当前地图；未选择时用红色提醒。 */
    private void renderMapBadge(GuiGraphics g) {
        String mapName = currentMapName();
        Component text = mapName == null
                ? Component.translatable("gamemode_intro.start.map.none")
                : Component.translatable("gamemode_intro.start.map", mapName);
        int color = mapName == null ? 0xFFE06B65 : SRETheme.GOLD_DIM;
        int w = font.width(text);
        g.drawString(font, text, panelX + panelW - PAD - w, panelY + 8 + font.lineHeight + 3, color, false);
    }

    private void renderHeader(GuiGraphics g, GameModeIntroEntry.Group group, int y) {
        Component label = group.getName();
        g.drawString(font, label, listX, y + (GROUP_H - font.lineHeight) / 2, group.color | 0xFF000000, true);
        int lineX = listX + font.width(label) + 6;
        int lineY = y + GROUP_H / 2;
        if (lineX < listX + listW)
            g.fill(lineX, lineY, listX + listW, lineY + 1, SRETheme.ROW_SEPARATOR);
    }

    /** 画一行模式，返回鼠标是否停在「?」按钮上。 */
    private boolean renderModeRow(GuiGraphics g, GameModeIntroEntry entry, int y, int mouseX, int mouseY) {
        int helpXPos = helpX();
        int helpYPos = y + (ROW_H - HELP_W) / 2;
        boolean helpHovered = isInRect(mouseX, mouseY, helpXPos, helpYPos, HELP_W, HELP_W);
        boolean hovered = !helpHovered && isInRect(mouseX, mouseY, listX, y, listW, ROW_H);

        g.fill(listX, y, listX + listW, y + ROW_H, hovered ? SRETheme.CARD_BG_HOVER : SRETheme.CARD_BG);
        g.fill(listX, y, listX + 2, y + ROW_H, entry.group().color | 0xFF000000);
        if (hovered)
            g.renderOutline(listX, y, listW, ROW_H, SRETheme.GOLD_DIM);

        int textY = y + (ROW_H - font.lineHeight) / 2;
        Component subText = Component.translatable("gamemode_intro.min_players", entry.minPlayerCount());
        if (entry.usesProceduralMap()) {
            subText = Component.translatable("gamemode_intro.start.builtin_map")
                    .append(Component.literal(" · ")).append(subText);
        }
        int subTextW = font.width(subText);
        int nameMaxW = Math.max(16, helpXPos - 8 - subTextW - 8 - (listX + PAD));
        g.drawString(font, font.plainSubstrByWidth(entry.getName().getString(), nameMaxW), listX + PAD, textY,
                hovered ? SRETheme.TITLE : SRETheme.BODY, false);
        g.drawString(font, subText, helpXPos - 8 - subTextW, textY, SRETheme.MUTED, false);
        g.fill(helpXPos, helpYPos, helpXPos + HELP_W, helpYPos + HELP_W,
                helpHovered ? SRETheme.GOLD : SRETheme.BRONZE);
        g.renderOutline(helpXPos, helpYPos, HELP_W, HELP_W,
                helpHovered ? SRETheme.BRASS_BRIGHT : SRETheme.CARD_BORDER);
        g.drawCenteredString(font, Component.literal("?"), helpXPos + HELP_W / 2,
                helpYPos + (HELP_W - font.lineHeight) / 2,
                helpHovered ? SRETheme.INK : SRETheme.TEXT);
        return helpHovered;
    }

    private void renderScrollbar(GuiGraphics g, int mouseX, int mouseY) {
        int sbX = listX + listW + 2;
        g.fill(sbX, listY, sbX + SCROLL_W, listY + listH, SRETheme.SCROLL_TRACK);
        if (maxScroll <= 0)
            return;
        int thumbH = Math.max(20, (int) (listH * Math.min(1f, (float) listH / (listH + maxScroll))));
        int trackH = listH - thumbH;
        int thumbY = listY + (trackH <= 0 ? 0 : (int) ((float) scrollOffset / maxScroll * trackH));
        boolean hovered = isInRect(mouseX, mouseY, sbX, thumbY, SCROLL_W, thumbH);
        g.fill(sbX, thumbY, sbX + SCROLL_W, thumbY + thumbH,
                hovered || draggingScroll ? SRETheme.SCROLL_THUMB_HOVER : SRETheme.SCROLL_THUMB);
    }

    // ══════════════════════════════════════════════════════════════════
    // 交互
    // ══════════════════════════════════════════════════════════════════
    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0)
            return super.mouseClicked(mx, my, button);

        // 滚动条拖拽
        int sbX = listX + listW + 2;
        if (maxScroll > 0 && isInRect((int) mx, (int) my, sbX, listY, SCROLL_W, listH)) {
            draggingScroll = true;
            dragStartY = my;
            dragStartOffset = scrollOffset;
            return true;
        }

        if (!isInRect((int) mx, (int) my, listX, listY, listW, listH))
            return super.mouseClicked(mx, my, button);

        int y = listY - scrollOffset;
        for (Row row : rows) {
            int h = row.height();
            if (!row.isHeader() && my >= y && my < y + h) {
                GameModeIntroEntry entry = row.mode();
                if (isInRect((int) mx, (int) my, helpX(), y + (ROW_H - HELP_W) / 2, HELP_W, HELP_W)) {
                    playClick();
                    openIntro(entry);
                } else if (mx >= listX && mx < helpX() - 4) {
                    playClick();
                    startMode(entry);
                }
                return true;
            }
            y += h + ROW_GAP;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (draggingScroll && maxScroll > 0) {
            int thumbH = Math.max(20, (int) (listH * Math.min(1f, (float) listH / (listH + maxScroll))));
            int trackH = listH - thumbH;
            if (trackH > 0)
                scrollOffset = Mth.clamp((int) (dragStartOffset + (my - dragStartY) / trackH * maxScroll), 0, maxScroll);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        draggingScroll = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (isInRect((int) mx, (int) my, panelX, panelY, panelW, panelH)) {
            scrollOffset = Mth.clamp(scrollOffset - (int) Math.round(scrollY * (ROW_H + ROW_GAP)), 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    private int helpX() {
        return listX + listW - HELP_W - 4;
    }

    private void playClick() {
        if (minecraft != null)
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    // ══════════════════════════════════════════════════════════════════
    // 行为
    // ══════════════════════════════════════════════════════════════════

    /** 跳到 U 键介绍里「地图模式」类别下这个模式的介绍页。 */
    private void openIntro(GameModeIntroEntry entry) {
        if (minecraft == null)
            return;
        RoleIntroduceScreen.openOn(entry, this);
    }

    /**
     * 执行 {@code tmm:start <模式 ID>}。
     * 没选地图时不开局：关掉本页并在聊天栏提示。
     */
    private void startMode(GameModeIntroEntry entry) {
        if (minecraft == null || minecraft.player == null || minecraft.getConnection() == null)
            return;
        // 自带程序生成地图的模式不选地图也能直接开始
        if (currentMapName() == null && !entry.usesProceduralMap()) {
            minecraft.setScreen(null);
            minecraft.player.displayClientMessage(
                    Component.translatable("gamemode_intro.start.no_map").withStyle(ChatFormatting.RED), false);
            return;
        }
        minecraft.getConnection().sendCommand("tmm:start " + entry.identifier());
        minecraft.setScreen(null);
    }

    /** 当前已选择的地图名；尚未用 {@code /tmm:switchmap} 选图时返回 {@code null}。 */
    private static String currentMapName() {
        if (SREClient.areaComponent == null)
            return null;
        String name = SREClient.areaComponent.mapName;
        return name == null || name.isBlank() ? null : name;
    }

    private static boolean isInRect(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }
}
