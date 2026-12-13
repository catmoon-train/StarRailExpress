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

package io.wifi.starrailexpress.client.gui.screen.map_dev;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.api.InvNoMoveScreen;
import io.wifi.starrailexpress.client.gui.SREPanelStyle;
import io.wifi.starrailexpress.client.gui.screen.EditorLayout;
import io.wifi.starrailexpress.client.gui.screen.map_dev.modules.*;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapIntroClientCache;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.gui.widget.SreButton;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.ui.UiText;
import io.wifi.starrailexpress.content.command.argument.MapLoadArgumentType;
import io.wifi.starrailexpress.mapsystem.client.MapEditorClient;
import io.wifi.starrailexpress.network.MapDisplayInfo;
import io.wifi.starrailexpress.network.MapIntroRequestPayload;
import io.wifi.starrailexpress.scenery.client.SceneAssetClient;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.*;
import java.util.function.Consumer;

/**
 * 地图构建助手：全屏黄铜 HUD 工作台（顶部配置切换条 + 左侧导航/坐标/TP 栏 + 右侧模块工作区）。
 */
public class MapBuildHelperScreen extends Screen implements ModuleContext, InvNoMoveScreen {

    private static final int PAD = 8;
    private static final int ROW1_H = 24;
    private static final int ROW2_H = 24;
    private static final int FOOTER_H = 18;
    private static final int WHEEL_STEP = 26;
    private static final int DROP_ROW_H = 20;
    private static final int DROP_ROW_GAP = 2;

    private static final String[][] TP_ENTRIES = {
            { "sre.map_helper.tp.auto", null },
            { "sre.map_helper.tp.template", "template" },
            { "sre.map_helper.tp.paste", "paste" },
            { "sre.map_helper.tp.play", "play" },
            { "sre.map_helper.tp.spectator", "spectator" },
            { "sre.map_helper.tp.room", "room" }
    };

    private static double offsetX = 0.5;
    private static double offsetY = 1;
    private static double offsetZ = 0.5;

    private final BlockPos position;
    private final List<Runnable> onCloseEvents = new ArrayList<>();
    private final Map<String, TabModule> modules = new LinkedHashMap<>();
    private final List<AbstractWidget> fixedWidgets = new ArrayList<>();
    private final List<WidgetPlacement> currentTabPlacements = new ArrayList<>();
    private final List<AbstractWidget> sidebarTabButtons = new ArrayList<>();

    private String activeTab = "";
    private EditBox dxBox, dyBox, dzBox;
    private LayoutContext layoutCtx;

    // 面板与工作区几何
    private int panelX, panelY, panelW, panelH;
    private int row1Y, row2Y, bodyTop, bodyBottom, footerY;
    private int saveBtnX;
    private int configLabelX, configStripX, configStripEnd;
    private boolean dualColumn;
    private int sideX, sideY, sideW, sideH;
    private int navCardY, navCardH, coordsCardY, coordsCardH, tpCardY, tpCardH;
    private int coordTextY, coordLabelY, coordFieldW, coordLabelW;
    private int rightX, rightY, rightW, rightH;
    private int modStripTop, modContentStartY, modContentEndY;
    private int rightSbX, rightSbTop, rightSbH;

    // 滚动状态
    private int scrollOffset = 0;
    private int contentHeight = 0;
    private boolean isDraggingScroll = false;
    private double dragStartY = 0;
    private int dragStartScroll = 0;

    // 顶部配置切换条与下拉浮层
    private int configPageOffset = 0;
    private int visibleConfigCount = 0;
    private boolean configDropdownOpen = false;
    private SreButton allMapsBtn;
    private EditBox configSearchBox;
    private String configSearchQuery = "";
    private int dropX, dropY, dropW, dropH;
    private int dropListX, dropListY, dropListW, dropListH;
    private int dropdownScroll = 0;
    private int dropdownMaxScroll = 0;
    private boolean draggingDropdownScroll = false;
    private double dropdownDragStartY = 0;
    private int dropdownDragStartScroll = 0;

    // 状态条与同步检测
    private Component statusMessage = Component.empty();
    private int statusColor = SRETheme.MUTED;
    private String lastObservedMapName = null;
    private Object lastObservedSettings = null;
    private boolean pendingRebuild = false;
    private boolean pendingModuleRefresh = false;

    public MapBuildHelperScreen(BlockPos position) {
        this(position, 0);
    }

    public MapBuildHelperScreen(BlockPos position, int initialTab) {
        super(Component.translatable("sre.map_helper.title"));
        this.position = position;
        registerModules();
        List<String> keys = new ArrayList<>(modules.keySet());
        this.activeTab = keys.isEmpty() ? "" : keys.get(Mth.clamp(initialTab, 0, keys.size() - 1));
    }

    private void registerModules() {
        modules.put("spawn_offset", new PositionsModule());
        modules.put("aabb_areas", new AreasModule());
        modules.put("rooms_config", new RoomsModule());
        modules.put("all", new AllSettingsModule());
        modules.put("meeting", new MeetingModule());
        modules.put("scene", new SceneModule());
        modules.put("map", new MapModule());
    }

    public void onMapListUpdated() {
        pendingRebuild = true;
    }

    public void teleportToRegion(@Nullable String target) {
        String mapName = currentMapName();
        if (mapName.isEmpty()) {
            setStatus(Component.translatable("sre.map_helper.status.no_map_name"), SRETheme.RED);
            if (!"map".equals(activeTab)) {
                activeTab = "map";
                refreshScreen();
            }
            return;
        }
        String cmd = "tmm:switchmap tp " + MapLoadArgumentType.escapeIfRequired(mapName)
                + (target == null || target.isBlank() ? "" : " " + target);
        sendAndClose(cmd);
    }

    private void setStatus(Component message, int color) {
        this.statusMessage = message == null ? Component.empty() : message;
        this.statusColor = color;
    }

    private String currentMapName() {
        AreasWorldComponent areas = SREClient.areaComponent;
        if (areas == null || areas.mapName == null) {
            return "";
        }
        return areas.mapName.trim();
    }

    // ── ModuleContext implementation ─────────────────────────────────

    @Override
    public void registerCloseHook(Runnable runner) {
        if (runner != null) {
            onCloseEvents.add(runner);
        }
    }

    @Override
    public void requestModuleRefresh() {
        pendingModuleRefresh = true;
    }

    @Override
    public void refreshScreen() {
        pendingRebuild = true;
    }

    @Override
    public double ax() {
        return position.getX() + offsetX;
    }

    @Override
    public double ay() {
        return position.getY() + offsetY;
    }

    @Override
    public double az() {
        return position.getZ() + offsetZ;
    }

    @Override
    public float playerYaw() {
        var p = Minecraft.getInstance().player;
        return p != null ? p.getYRot() : 0f;
    }

    @Override
    public float playerPitch() {
        var p = Minecraft.getInstance().player;
        return p != null ? p.getXRot() : 0f;
    }

    @Override
    public void sendOnly(String cmd) {
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.connection.sendCommand(cmd);
        }
    }

    @Override
    public void sendAndClose(String cmd) {
        sendOnly(cmd);
        onClose();
    }

    @Override
    public double getOffsetX() {
        return offsetX;
    }

    @Override
    public double getOffsetY() {
        return offsetY;
    }

    @Override
    public double getOffsetZ() {
        return offsetZ;
    }

    @Override
    public void setOffsetX(double v) {
        offsetX = v;
    }

    @Override
    public void setOffsetY(double v) {
        offsetY = v;
    }

    @Override
    public void setOffsetZ(double v) {
        offsetZ = v;
    }

    @Override
    public void resetOffsets() {
        offsetX = 0.5;
        offsetY = 1;
        offsetZ = 0.5;
        if (dxBox != null)
            dxBox.setValue("0.5");
        if (dyBox != null)
            dyBox.setValue("1");
        if (dzBox != null)
            dzBox.setValue("0.5");
    }

    @Override
    public String quoteCommandArgument(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    @Override
    public Screen screen() {
        return this;
    }

    @Nullable
    public String activeTab() {
        return activeTab;
    }

    // ── Screen init ─────────────────────────────────────────────────

    @Override
    protected void init() {
        fixedWidgets.clear();
        currentTabPlacements.clear();
        sidebarTabButtons.clear();
        onCloseEvents.clear();
        isDraggingScroll = false;
        draggingDropdownScroll = false;

        AreasWorldComponent areaComp = SREClient.areaComponent;
        lastObservedMapName = areaComp == null ? null : areaComp.mapName;
        lastObservedSettings = areaComp == null ? null : areaComp.areasSettings;

        if ((!MapIntroClientCache.isIncludeAll() || MapIntroClientCache.isEmpty())
                && !MapIntroClientCache.isRefreshPending()) {
            requestMapListSync();
        }

        computeGeometry();
        buildTopRow1();
        buildTopRow2();
        buildDropdownWidget();

        if (dualColumn) {
            buildSidebarWidgets();
        } else {
            buildCompactHeaderWidgets();
        }

        TabModule module = modules.get(activeTab);
        if (module != null) {
            module.buildTopStrip(layoutCtx, this, fixedWidgets);
            module.init(layoutCtx, this, currentTabPlacements);
            contentHeight = module.getContentHeight();
        } else {
            contentHeight = 0;
        }

        fixedWidgets.forEach(this::addRenderableWidget);
        currentTabPlacements.forEach(p -> addRenderableWidget(p.widget));
        addWidget(configSearchBox);
        clampScroll();
    }

    private void requestMapListSync() {
        MapIntroClientCache.beginRefresh(true);
        ClientPlayNetworking.send(new MapIntroRequestPayload(true));
    }

    private void computeGeometry() {
        panelX = 6;
        panelY = 6;
        panelW = Math.max(320, width - 12);
        panelH = Math.max(220, height - 12);

        row1Y = panelY + 4;
        row2Y = row1Y + ROW1_H + 2;
        bodyTop = row2Y + ROW2_H + 2;
        footerY = panelY + panelH - FOOTER_H;
        bodyBottom = footerY - 2;

        dualColumn = panelW >= 460 && (bodyBottom - (bodyTop + 4) - 4) >= 218;
        TabModule active = modules.get(activeTab);
        int topStrip = active == null ? 0 : active.topStripHeight();

        if (dualColumn) {
            sideW = Mth.clamp((int) (panelW * 0.24f), 156, 224);
            sideX = panelX + PAD;
            sideY = bodyTop + 4;
            sideH = Math.max(218, bodyBottom - sideY - 4);

            rightX = sideX + sideW + 8;
            rightY = sideY;
            rightW = Math.max(120, panelX + panelW - PAD - rightX);
            rightH = sideH;

            layoutSidebarCards();
        } else {
            int compactTopH = 66;
            sideX = panelX + PAD;
            sideY = bodyTop + 4;
            sideW = panelW - PAD * 2;
            sideH = compactTopH;

            rightX = panelX + PAD;
            rightY = sideY + compactTopH + 4;
            rightW = panelW - PAD * 2;
            rightH = Math.max(60, bodyBottom - rightY - 4);
        }

        modStripTop = rightY + 6;
        int modStripBottom = modStripTop + topStrip;
        modContentStartY = modStripBottom + (topStrip > 0 ? 4 : 0);
        modContentEndY = rightY + rightH - 6;

        rightSbX = rightX + rightW - 6 - EditorLayout.SCROLL_W;
        rightSbTop = modContentStartY;
        rightSbH = Math.max(1, modContentEndY - modContentStartY);

        layoutCtx = new LayoutContext(
                rightX, rightY, rightW, rightH,
                modContentStartY, modContentEndY,
                PAD, font, rightSbX - EditorLayout.GUTTER_GAP,
                rightY + 6, rightY + 6,
                modStripTop, modStripBottom);
    }

    private void layoutSidebarCards() {
        boolean tight = sideH < 252;
        int gap = tight ? 4 : 5;
        int btnH = tight ? 14 : 16;
        int rowGap = 2;

        // 卡片 1：7 个功能页签（2 列 × 4 行）
        navCardY = sideY;
        int navRows = 4;
        navCardH = 17 + navRows * btnH + (navRows - 1) * rowGap + 4;

        // 卡片 2：坐标与偏移
        coordsCardY = navCardY + navCardH + gap;
        coordsCardH = tight ? 58 : 62;

        // 卡片 3：快速传送 (2 列 × 3 行)，底边严格不超过 sideY + sideH
        tpCardY = coordsCardY + coordsCardH + gap;
        int remainH = Math.max(0, sideY + sideH - tpCardY);
        int tpBtnH = Mth.clamp((remainH - 20 - 4) / 3, 13, 18);
        int tpIdealH = 16 + 3 * tpBtnH + 2 * rowGap + 4;
        tpCardH = Math.min(remainH, tpIdealH);
    }

    private void buildTopRow1() {
        int innerRight = panelX + panelW - PAD;
        int btnY = row1Y + 2;
        int btnH = 20;

        int closeW = 20;
        int closeX = innerRight - closeW;
        fixedWidgets.add(SreButton.create(Component.literal("×"), b -> onClose())
                .bounds(closeX, btnY, closeW, btnH).build());

        Component workbenchText = Component.translatable("sre.map_helper.open_workbench");
        int wbW = Mth.clamp(font.width(workbenchText) + 14, 52, 92);
        int wbX = closeX - 4 - wbW;
        fixedWidgets.add(SreButton.create(workbenchText, b -> MapEditorClient.openWorkbench())
                .bounds(wbX, btnY, wbW, btnH).build());

        Component saveText = Component.translatable("sre.map_helper.quick_save");
        int saveW = Mth.clamp(font.width(saveText) + 22, 72, 128);
        saveBtnX = wbX - 6 - saveW;
        SreButton saveBtn = SreButton.create(saveText, b -> quickSaveCurrentMap())
                .bounds(saveBtnX, btnY, saveW, btnH)
                .primary()
                .build();
        saveBtn.setTooltip(Tooltip.create(Component.translatable("sre.map_helper.quick_save.tooltip")));
        fixedWidgets.add(saveBtn);
    }

    private void quickSaveCurrentMap() {
        String name = currentMapName();
        if (name.isEmpty()) {
            setStatus(Component.translatable("sre.map_helper.status.no_map_name"), SRETheme.RED);
            if (!"map".equals(activeTab)) {
                activeTab = "map";
                refreshScreen();
            }
            return;
        }
        sendOnly("sre:area_manager map save " + quoteCommandArgument(name) + " force");
        setStatus(Component.translatable("sre.map_helper.status.saved", name), SRETheme.GREEN);
    }

    private void buildTopRow2() {
        List<String> mapIds = collectSortedMapIds();
        int innerLeft = panelX + PAD;
        int innerRight = panelX + panelW - PAD;
        int btnY = row2Y + 3;
        int btnH = 18;

        Component label = Component.translatable("sre.map_helper.config_list.label");
        configLabelX = innerLeft;
        int labelW = Math.min(72, font.width(label) + 4);
        int leftArrowX = innerLeft + labelW + 4;
        int arrowW = 18;

        // 右侧固定按钮：刷新 + 全部 (N) + 右翻页
        int refreshW = 20;
        int refreshX = innerRight - refreshW;
        SreButton refreshBtn = SreButton.create(Component.literal("↻"), b -> {
            requestMapListSync();
            refreshScreen();
        }).bounds(refreshX, btnY, refreshW, btnH).build();
        fixedWidgets.add(refreshBtn);

        Component allText = Component.translatable("sre.map_helper.config_list.all", mapIds.size());
        int allW = Mth.clamp(font.width(allText) + 14, 58, 98);
        int allX = refreshX - 4 - allW;
        allMapsBtn = SreButton.create(allText, b -> toggleConfigDropdown())
                .bounds(allX, btnY, allW, btnH)
                .style(configDropdownOpen ? SreButton.Style.ACCENT : SreButton.Style.DEFAULT)
                .build();
        fixedWidgets.add(allMapsBtn);

        int rightArrowX = allX - 4 - arrowW;
        configStripX = leftArrowX + arrowW + 4;
        configStripEnd = rightArrowX - 4;

        // 计算并排布中间快捷切换配置按钮
        String curName = currentMapName();
        configPageOffset = Mth.clamp(configPageOffset, 0, Math.max(0, mapIds.size() - 1));
        visibleConfigCount = 0;
        int cx = configStripX;
        for (int i = configPageOffset; i < mapIds.size(); i++) {
            String id = mapIds.get(i);
            int w = Mth.clamp(font.width(id) + 14, 52, 130);
            if (cx + w > configStripEnd) {
                if (visibleConfigCount == 0 && configStripEnd - cx >= 36) {
                    w = configStripEnd - cx;
                } else {
                    break;
                }
            }
            boolean isCurrent = id.equals(curName);
            SreButton chip = SreButton.create(Component.literal(id), b -> switchToMapConfig(id))
                    .bounds(cx, btnY, w, btnH)
                    .style(isCurrent ? SreButton.Style.ACCENT : SreButton.Style.DEFAULT)
                    .build();
            fixedWidgets.add(chip);
            cx += w + 3;
            visibleConfigCount++;
        }

        SreButton leftArrowBtn = SreButton.create(Component.literal("◀"), b -> {
            if (configPageOffset > 0) {
                configPageOffset = Math.max(0, configPageOffset - Math.max(1, visibleConfigCount));
                refreshScreen();
            }
        }).bounds(leftArrowX, btnY, arrowW, btnH).build();
        leftArrowBtn.active = configPageOffset > 0;
        fixedWidgets.add(leftArrowBtn);

        boolean canNext = configPageOffset + visibleConfigCount < mapIds.size();
        SreButton rightArrowBtn = SreButton.create(Component.literal("▶"), b -> {
            if (configPageOffset + visibleConfigCount < mapIds.size()) {
                configPageOffset = Math.min(Math.max(0, mapIds.size() - 1),
                        configPageOffset + Math.max(1, visibleConfigCount));
                refreshScreen();
            }
        }).bounds(rightArrowX, btnY, arrowW, btnH).build();
        rightArrowBtn.active = canNext;
        fixedWidgets.add(rightArrowBtn);
    }

    private void buildDropdownWidget() {
        int innerRight = panelX + panelW - PAD;
        dropW = Mth.clamp(256, 200, panelW - PAD * 2);
        dropX = Math.max(panelX + PAD, innerRight - dropW);
        dropY = row2Y + ROW2_H + 1;
        dropH = Math.min(230, Math.max(96, bodyBottom - dropY - 4));

        dropListX = dropX + 6;
        dropListY = dropY + 28;
        dropListW = dropW - 12 - UiSurface.SCROLL_WIDTH - 4;
        dropListH = Math.max(DROP_ROW_H, dropH - 34);

        if (configSearchBox == null) {
            configSearchBox = new EditBox(font, dropX + 6, dropY + 6, dropW - 12, 18, Component.empty());
            configSearchBox.setMaxLength(64);
            configSearchBox.setHint(SREPanelStyle.hint(Component.translatable("sre.map_helper.config_list.search_hint")));
            configSearchBox.setResponder(val -> {
                String next = val == null ? "" : val.trim().toLowerCase(Locale.ROOT);
                if (!next.equals(configSearchQuery)) {
                    configSearchQuery = next;
                    dropdownScroll = 0;
                }
            });
        } else {
            configSearchBox.setX(dropX + 6);
            configSearchBox.setY(dropY + 6);
            configSearchBox.setWidth(dropW - 12);
            configSearchBox.setHeight(18);
        }
        configSearchBox.setVisible(configDropdownOpen);
        configSearchBox.setEditable(configDropdownOpen);
        recalcDropdownScroll();
    }

    private void toggleConfigDropdown() {
        configDropdownOpen = !configDropdownOpen;
        if (configSearchBox != null) {
            configSearchBox.setVisible(configDropdownOpen);
            configSearchBox.setEditable(configDropdownOpen);
            configSearchBox.setFocused(configDropdownOpen);
            if (configDropdownOpen) {
                setFocused(configSearchBox);
            }
        }
        if (allMapsBtn != null) {
            allMapsBtn.setStyle(configDropdownOpen ? SreButton.Style.ACCENT : SreButton.Style.DEFAULT);
        }
        if (configDropdownOpen) {
            recalcDropdownScroll();
        }
    }

    private void closeConfigDropdown() {
        if (!configDropdownOpen) {
            return;
        }
        configDropdownOpen = false;
        draggingDropdownScroll = false;
        if (configSearchBox != null) {
            configSearchBox.setVisible(false);
            configSearchBox.setEditable(false);
            configSearchBox.setFocused(false);
        }
        if (allMapsBtn != null) {
            allMapsBtn.setStyle(SreButton.Style.DEFAULT);
        }
    }

    private void switchToMapConfig(String mapId) {
        if (mapId == null || mapId.isBlank()) {
            return;
        }
        sendOnly("sre:area_manager map load " + quoteCommandArgument(mapId));
        setStatus(Component.translatable("sre.map_helper.status.switched", mapId), SRETheme.GOLD);
    }

    private List<String> collectSortedMapIds() {
        Set<String> ids = new LinkedHashSet<>();
        for (MapDisplayInfo info : MapIntroClientCache.all()) {
            if (info != null && info.id() != null && !info.id().isBlank()) {
                ids.add(info.id().trim());
            }
        }
        String cur = currentMapName();
        if (!cur.isEmpty()) {
            ids.add(cur);
        }
        List<String> list = new ArrayList<>(ids);
        list.sort(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()));
        return list;
    }

    private List<String> filteredDropdownMapIds() {
        List<String> all = collectSortedMapIds();
        if (configSearchQuery.isEmpty()) {
            return all;
        }
        List<String> out = new ArrayList<>();
        for (String id : all) {
            if (id.toLowerCase(Locale.ROOT).contains(configSearchQuery)) {
                out.add(id);
            }
        }
        return out;
    }

    private void recalcDropdownScroll() {
        int count = filteredDropdownMapIds().size();
        int totalH = count == 0 ? 0 : count * DROP_ROW_H + (count - 1) * DROP_ROW_GAP;
        dropdownMaxScroll = Math.max(0, totalH - dropListH);
        dropdownScroll = Mth.clamp(dropdownScroll, 0, dropdownMaxScroll);
    }

    private void buildSidebarWidgets() {
        int innerX = sideX + 6;
        int innerW = sideW - 12;
        int gap = 4;
        boolean tight = sideH < 252;

        // 1. 导航页签（2 列 × 4 行）
        int navBtnH = tight ? 14 : 16;
        int colW = Math.max(36, (innerW - gap) / 2);
        int navStartY = navCardY + 17;
        List<String> keys = new ArrayList<>(modules.keySet());
        for (int i = 0; i < keys.size(); i++) {
            final String key = keys.get(i);
            TabModule mod = modules.get(key);
            Component title = mod == null ? Component.literal("?") : mod.getTabTitle();
            int col = i % 2;
            int row = i / 2;
            int bx = innerX + col * (colW + gap);
            int by = navStartY + row * (navBtnH + 2);
            boolean selected = key.equals(activeTab);
            SreButton tabBtn = SreButton.create(title, b -> {
                if (!key.equals(activeTab)) {
                    activeTab = key;
                    refreshScreen();
                }
            }).bounds(bx, by, colW, navBtnH)
                    .style(selected ? SreButton.Style.ACCENT : SreButton.Style.DEFAULT)
                    .build();
            fixedWidgets.add(tabBtn);
            if (selected) {
                sidebarTabButtons.add(tabBtn);
            }
        }

        // 2. 坐标与偏移卡片
        int resetW = 36;
        fixedWidgets.add(SreButton.create(Component.translatable("sre.map_helper.reset"), b -> resetOffsets())
                .bounds(sideX + sideW - 6 - resetW, coordsCardY + 3, resetW, 13).build());

        coordTextY = coordsCardY + 18;
        int boxH = 15;
        coordLabelY = coordsCardY + coordsCardH - boxH - 5 + (boxH - 8) / 2;
        int boxY = coordsCardY + coordsCardH - boxH - 5;

        coordLabelW = 9;
        int groupGap = 4;
        coordFieldW = Math.max(24, (innerW - groupGap * 2 - (coordLabelW + 2) * 3) / 3);
        int groupW = coordLabelW + 2 + coordFieldW;

        dxBox = makeField(innerX + coordLabelW + 2, boxY, coordFieldW, boxH, v -> {
            try {
                setOffsetX(Double.parseDouble(v));
            } catch (Exception ignored) {
            }
        });
        dxBox.setValue(fmtDouble(offsetX));
        fixedWidgets.add(dxBox);

        int yx = innerX + groupW + groupGap;
        dyBox = makeField(yx + coordLabelW + 2, boxY, coordFieldW, boxH, v -> {
            try {
                setOffsetY(Double.parseDouble(v));
            } catch (Exception ignored) {
            }
        });
        dyBox.setValue(fmtDouble(offsetY));
        fixedWidgets.add(dyBox);

        int zx = yx + groupW + groupGap;
        dzBox = makeField(zx + coordLabelW + 2, boxY, coordFieldW, boxH, v -> {
            try {
                setOffsetZ(Double.parseDouble(v));
            } catch (Exception ignored) {
            }
        });
        dzBox.setValue(fmtDouble(offsetZ));
        fixedWidgets.add(dzBox);

        // 3. 快速传送卡片 (2 列 × 3 行)
        int tpBtnH = Mth.clamp((tpCardH - 20 - 4) / 3, 13, 18);
        int tpStartY = tpCardY + 16;
        for (int i = 0; i < TP_ENTRIES.length; i++) {
            String labelKey = TP_ENTRIES[i][0];
            String target = TP_ENTRIES[i][1];
            int col = i % 2;
            int row = i / 2;
            int bx = innerX + col * (colW + gap);
            int by = tpStartY + row * (tpBtnH + 2);
            fixedWidgets.add(SreButton.create(Component.translatable(labelKey), b -> teleportToRegion(target))
                    .bounds(bx, by, colW, tpBtnH).build());
        }
    }

    private void buildCompactHeaderWidgets() {
        int innerX = sideX + 4;
        int innerW = sideW - 8;
        int y1 = sideY + 4;
        int fieldW = Mth.clamp((innerW - 46 - 48) / 3, 28, 56);
        int x = innerX;
        dxBox = makeField(x + 12, y1, fieldW, 16, v -> {
            try { setOffsetX(Double.parseDouble(v)); } catch (Exception ignored) {}
        });
        dxBox.setValue(fmtDouble(offsetX));
        fixedWidgets.add(dxBox);
        x += 14 + fieldW;

        dyBox = makeField(x + 12, y1, fieldW, 16, v -> {
            try { setOffsetY(Double.parseDouble(v)); } catch (Exception ignored) {}
        });
        dyBox.setValue(fmtDouble(offsetY));
        fixedWidgets.add(dyBox);
        x += 14 + fieldW;

        dzBox = makeField(x + 12, y1, fieldW, 16, v -> {
            try { setOffsetZ(Double.parseDouble(v)); } catch (Exception ignored) {}
        });
        dzBox.setValue(fmtDouble(offsetZ));
        fixedWidgets.add(dzBox);
        x += 16 + fieldW;

        fixedWidgets.add(SreButton.create(Component.translatable("sre.map_helper.reset"), b -> resetOffsets())
                .bounds(x, y1, Math.min(44, innerX + innerW - x), 16).build());

        // 单行横排页签
        List<String> keys = new ArrayList<>(modules.keySet());
        int tabY = sideY + 24;
        int tabW = Math.max(30, (innerW - (keys.size() - 1) * 2) / Math.max(1, keys.size()));
        for (int i = 0; i < keys.size(); i++) {
            final String key = keys.get(i);
            TabModule mod = modules.get(key);
            Component title = mod == null ? Component.literal("?") : mod.getTabTitle();
            boolean selected = key.equals(activeTab);
            fixedWidgets.add(SreButton.create(title, b -> {
                if (!key.equals(activeTab)) {
                    activeTab = key;
                    refreshScreen();
                }
            }).bounds(innerX + i * (tabW + 2), tabY, tabW, 18)
                    .style(selected ? SreButton.Style.ACCENT : SreButton.Style.DEFAULT)
                    .build());
        }

        // 紧凑快速传送条
        int tpY = sideY + 46;
        int tpW = Math.max(34, (innerW - (TP_ENTRIES.length - 1) * 2) / TP_ENTRIES.length);
        for (int i = 0; i < TP_ENTRIES.length; i++) {
            String labelKey = TP_ENTRIES[i][0];
            String target = TP_ENTRIES[i][1];
            fixedWidgets.add(SreButton.create(Component.translatable(labelKey), b -> teleportToRegion(target))
                    .bounds(innerX + i * (tpW + 2), tpY, tpW, 16).build());
        }
    }

    private void rebuildActiveModule() {
        var focused = getFocused();
        if (focused != null && currentTabPlacements.stream().anyMatch(p -> p.widget == focused)) {
            setFocused(null);
        }
        for (WidgetPlacement p : currentTabPlacements) {
            removeWidget(p.widget);
        }
        currentTabPlacements.clear();

        TabModule module = modules.get(activeTab);
        if (module != null) {
            int hooksBefore = onCloseEvents.size();
            module.init(layoutCtx, this, currentTabPlacements);
            while (onCloseEvents.size() > hooksBefore) {
                onCloseEvents.remove(onCloseEvents.size() - 1);
            }
            contentHeight = module.getContentHeight();
            currentTabPlacements.forEach(p -> addRenderableWidget(p.widget));
        }
        clampScroll();
    }

    // ── Helpers ─────────────────────────────────────────────────────

    private static String fmtDouble(double v) {
        if (v == Math.floor(v) && !Double.isInfinite(v) && Math.abs(v) < 1e9) {
            return String.valueOf((long) v);
        }
        String s = String.format("%.4f", v);
        return s.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    static EditBox makeField(Font font, int x, int y, int w, int h, Consumer<String> responder) {
        EditBox box = new EditBox(font, x, y, w, h, Component.empty());
        box.setMaxLength(20);
        box.setValue("0");
        box.setResponder(responder);
        return box;
    }

    private EditBox makeField(int x, int y, int w, int h, Consumer<String> responder) {
        return makeField(font, x, y, w, h, responder);
    }

    // ── Scrolling ───────────────────────────────────────────────────

    private int visibleContentHeight() {
        return Math.max(1, modContentEndY - modContentStartY);
    }

    private int maxScroll() {
        return Math.max(0, contentHeight - visibleContentHeight());
    }

    private void clampScroll() {
        scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll());
    }

    private void scrollBy(float delta) {
        scrollOffset = Mth.clamp(scrollOffset + Math.round(delta), 0, maxScroll());
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horiz, double vert) {
        if (configDropdownOpen) {
            recalcDropdownScroll();
            if (dropdownMaxScroll > 0 && inside(mx, my, dropX, dropY, dropW, dropH)) {
                dropdownScroll = Mth.clamp((int) (dropdownScroll - vert * WHEEL_STEP), 0, dropdownMaxScroll);
            }
            return true;
        }
        if (maxScroll() > 0 && inside(mx, my, rightX, modContentStartY, rightW, visibleContentHeight())) {
            scrollBy((float) (-vert * WHEEL_STEP));
            return true;
        }
        return super.mouseScrolled(mx, my, horiz, vert);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (configDropdownOpen) {
            if (button == 0 && allMapsBtn != null && allMapsBtn.isMouseOver(mx, my)) {
                toggleConfigDropdown();
                return true;
            }
            if (!inside(mx, my, dropX, dropY, dropW, dropH)) {
                closeConfigDropdown();
                return true;
            }
            if (configSearchBox != null && configSearchBox.mouseClicked(mx, my, button)) {
                setFocused(configSearchBox);
                return true;
            }
            if (button == 0) {
                recalcDropdownScroll();
                if (dropdownMaxScroll > 0) {
                    int sbX = dropListX + dropListW + 4;
                    if (inside(mx, my, sbX - 1, dropListY, UiSurface.SCROLL_WIDTH + 2, dropListH)) {
                        draggingDropdownScroll = true;
                        dropdownDragStartY = my;
                        dropdownDragStartScroll = dropdownScroll;
                        int thumbH = EditorLayout.thumbHeight(dropListH, dropdownMaxScroll);
                        double track = Math.max(1, dropListH - thumbH);
                        dropdownScroll = Mth.clamp(
                                (int) ((my - dropListY - thumbH / 2.0) / track * dropdownMaxScroll),
                                0, dropdownMaxScroll);
                        return true;
                    }
                }
                if (inside(mx, my, dropListX, dropListY, dropListW, dropListH)) {
                    List<String> items = filteredDropdownMapIds();
                    for (int i = 0; i < items.size(); i++) {
                        int itemY = dropListY + i * (DROP_ROW_H + DROP_ROW_GAP) - dropdownScroll;
                        if (my >= itemY && my < itemY + DROP_ROW_H) {
                            String id = items.get(i);
                            int tpW = 32;
                            int tpX = dropListX + dropListW - tpW - 2;
                            if (mx >= tpX && mx <= tpX + tpW) {
                                sendAndClose("tmm:switchmap tp " + MapLoadArgumentType.escapeIfRequired(id));
                            } else {
                                switchToMapConfig(id);
                                closeConfigDropdown();
                            }
                            return true;
                        }
                    }
                }
            }
            return true;
        }

        if (button == 0 && maxScroll() > 0 && inside(mx, my, rightSbX - 1, rightSbTop,
                EditorLayout.SCROLL_W + 2, rightSbH)) {
            isDraggingScroll = true;
            dragStartY = my;
            dragStartScroll = scrollOffset;
            int thumbH = EditorLayout.thumbHeight(rightSbH, maxScroll());
            double track = Math.max(1, rightSbH - thumbH);
            scrollOffset = Mth.clamp((int) ((my - rightSbTop - thumbH / 2.0) / track * maxScroll()),
                    0, maxScroll());
            return true;
        }

        // 只允许工作区可视裁剪框内的滚动控件接收点击，避免滚出边界的控件被误点
        List<AbstractWidget> hiddenOut = new ArrayList<>();
        for (WidgetPlacement p : currentTabPlacements) {
            if (p.widget.visible && !inside(mx, my, rightX + 4, modContentStartY, rightW - 8, visibleContentHeight())) {
                p.widget.visible = false;
                hiddenOut.add(p.widget);
            }
        }
        try {
            return super.mouseClicked(mx, my, button);
        } finally {
            for (AbstractWidget w : hiddenOut) {
                w.visible = true;
            }
        }
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (button == 0) {
            isDraggingScroll = false;
            draggingDropdownScroll = false;
        }
        if (configDropdownOpen && configSearchBox != null) {
            configSearchBox.mouseReleased(mx, my, button);
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (configDropdownOpen) {
            if (draggingDropdownScroll && dropdownMaxScroll > 0) {
                int thumbH = EditorLayout.thumbHeight(dropListH, dropdownMaxScroll);
                double track = Math.max(1, dropListH - thumbH);
                dropdownScroll = Mth.clamp(
                        dropdownDragStartScroll + (int) ((my - dropdownDragStartY) / track * dropdownMaxScroll),
                        0, dropdownMaxScroll);
                return true;
            }
            if (configSearchBox != null && configSearchBox.isFocused()) {
                configSearchBox.mouseDragged(mx, my, button, dx, dy);
            }
            return true;
        }
        if (isDraggingScroll && maxScroll() > 0) {
            double track = Math.max(1, rightSbH - EditorLayout.thumbHeight(rightSbH, maxScroll()));
            scrollOffset = Mth.clamp(
                    dragStartScroll + (int) ((my - dragStartY) / track * maxScroll()), 0, maxScroll());
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (configDropdownOpen) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                closeConfigDropdown();
                return true;
            }
            if (configSearchBox != null && configSearchBox.isFocused()) {
                configSearchBox.keyPressed(keyCode, scanCode, modifiers);
                return true;
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (configDropdownOpen) {
            if (configSearchBox != null && configSearchBox.isFocused()) {
                return configSearchBox.charTyped(codePoint, modifiers);
            }
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    // ── Rendering ───────────────────────────────────────────────────

    @Override
    public void renderBackground(GuiGraphics g, int i, int j, float f) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        AreasWorldComponent areaComp = SREClient.areaComponent;
        String curMapName = areaComp == null ? null : areaComp.mapName;
        Object curSettings = areaComp == null ? null : areaComp.areasSettings;
        if (!Objects.equals(curMapName, lastObservedMapName) || curSettings != lastObservedSettings) {
            lastObservedMapName = curMapName;
            lastObservedSettings = curSettings;
            pendingRebuild = true;
        }

        if (pendingRebuild) {
            pendingRebuild = false;
            pendingModuleRefresh = false;
            init(minecraft, width, height);
        } else if (pendingModuleRefresh) {
            pendingModuleRefresh = false;
            rebuildActiveModule();
        }

        // 轻度全屏压暗底 + 全屏黄铜 HUD 主面板
        g.fill(0, 0, width, height, SRETheme.withAlpha(SRETheme.BLACK, 0x78));
        UiSurface.panel(g, panelX, panelY, panelW, panelH);

        drawTopHeader(g);
        if (dualColumn) {
            drawSidebarCards(g);
        } else {
            drawCompactHeaderCards(g);
        }

        // 右侧主工作区底板
        UiSurface.card(g, rightX, rightY, rightW, rightH, SRETheme.SURFACE_BOTTOM_ALT, SRETheme.CARD_BORDER);

        // 1. 固定控件（若浮层展开，压暗鼠标悬停感知避免底层误高亮）
        int effMx = configDropdownOpen ? -9999 : mouseX;
        int effMy = configDropdownOpen ? -9999 : mouseY;
        for (AbstractWidget w : fixedWidgets) {
            w.render(g, effMx, effMy, partial);
        }

        // 活跃侧边栏页签左侧 2px 黄铜指示条
        for (AbstractWidget w : sidebarTabButtons) {
            g.fill(w.getX() + 1, w.getY() + 2, w.getX() + 3, w.getY() + w.getHeight() - 2, SRETheme.GOLD);
        }

        // 2. 右侧模块内容（裁剪）
        for (WidgetPlacement p : currentTabPlacements) {
            p.widget.setY(modContentStartY + p.relativeY - scrollOffset);
        }
        g.enableScissor(rightX + 4, modContentStartY, rightSbX - 2, modContentEndY);
        TabModule backgroundModule = modules.get(activeTab);
        if (backgroundModule != null) {
            backgroundModule.renderContentBackground(g, scrollOffset);
        }
        for (WidgetPlacement p : currentTabPlacements) {
            p.widget.render(g, effMx, effMy, partial);
        }
        g.disableScissor();

        TabModule mod = modules.get(activeTab);
        if (mod != null) {
            mod.renderOverlay(g, effMx, effMy, partial);
        }
        drawRightScrollbar(g, effMx, effMy);
        drawFooter(g);

        // 3. 顶层配置文件下拉浮层（最顶层绘制，不被底层控件遮挡）
        if (configDropdownOpen) {
            drawConfigDropdown(g, mouseX, mouseY, partial);
        }
    }

    private void drawTopHeader(GuiGraphics g) {
        // Row 1：标题 + 当前配置徽标
        int titleX = panelX + PAD;
        int titleY = row1Y + 7;
        Component titleComp = Component.translatable("sre.map_helper.title").copy()
                .withStyle(s -> s.withColor(SRETheme.TITLE).withBold(true));
        int titleW = UiText.draw(g, font, titleComp, titleX, titleY, SRETheme.TITLE);

        String mapName = currentMapName();
        boolean hasMap = !mapName.isEmpty();
        Component badgeComp = hasMap ? Component.literal(mapName) : Component.literal(SreI18n.tr("sre.auto.7f0425a8a61e"));
        int badgeX = titleX + titleW + 8;
        int maxBadgeW = Math.max(40, saveBtnX - 8 - badgeX);
        if (maxBadgeW >= 40) {
            int badgeW = Math.min(maxBadgeW, font.width(badgeComp) + 12);
            UiSurface.card(g, badgeX, row1Y + 3, badgeW, 18,
                    SRETheme.CARD_BG, hasMap ? SRETheme.GOLD : SRETheme.CARD_BORDER, UiSurface.RADIUS_CHIP);
            String shown = MapUiGraphics.clip(font, badgeComp.getString(), badgeW - 8);
            UiText.drawCentered(g, font, Component.literal(shown), badgeX + badgeW / 2, row1Y + 8,
                    hasMap ? SRETheme.TITLE : SRETheme.MUTED);
        }
        UiSurface.divider(g, panelX + 1, row1Y + ROW1_H + 1, panelW - 2);

        // Row 2：配置文件标签 + 若无任何缓存且正在同步时显示同步提示
        UiText.draw(g, font, Component.translatable("sre.map_helper.config_list.label"),
                configLabelX, row2Y + 8, SRETheme.MUTED);
        if (visibleConfigCount == 0 && configStripEnd - configStripX > 40) {
            Component hint = MapIntroClientCache.isRefreshPending()
                    ? Component.translatable("sre.map_helper.config_list.loading")
                    : Component.translatable("sre.map_helper.config_list.empty");
            String shown = MapUiGraphics.clip(font, hint.getString(), configStripEnd - configStripX);
            UiText.draw(g, font, Component.literal(shown), configStripX + 4, row2Y + 8, SRETheme.MUTED);
        }
        UiSurface.divider(g, panelX + 1, row2Y + ROW2_H + 1, panelW - 2);
    }

    private void drawSidebarCards(GuiGraphics g) {
        // 卡片 1：功能页签
        UiSurface.card(g, sideX, navCardY, sideW, navCardH, SRETheme.CARD_BG, SRETheme.CARD_BORDER);
        UiText.draw(g, font, Component.translatable("sre.map_helper.section.nav"),
                sideX + 6, navCardY + 5, SRETheme.GOLD);

        // 卡片 2：坐标与偏移
        UiSurface.card(g, sideX, coordsCardY, sideW, coordsCardH, SRETheme.CARD_BG, SRETheme.CARD_BORDER);
        UiText.draw(g, font, Component.translatable("sre.map_helper.section.coords"),
                sideX + 6, coordsCardY + 5, SRETheme.GOLD);

        int maxLineW = sideW - 12;
        String srcStr = Component.translatable("sre.map_helper.source_pos",
                position.getX(), position.getY(), position.getZ()).getString();
        UiText.draw(g, font, Component.literal(MapUiGraphics.clip(font, srcStr, maxLineW)),
                sideX + 6, coordTextY, SRETheme.MUTED);

        boolean hasOffset = offsetX != 0 || offsetY != 0 || offsetZ != 0;
        if (coordsCardH >= 60) {
            String appStr = Component.translatable("sre.map_helper.applied_pos",
                    fmtDouble(ax()), fmtDouble(ay()), fmtDouble(az())).getString();
            UiText.draw(g, font, Component.literal(MapUiGraphics.clip(font, appStr, maxLineW)),
                    sideX + 6, coordTextY + 10, hasOffset ? SRETheme.GREEN : SRETheme.MUTED);
        }

        int innerX = sideX + 6;
        int groupW = coordLabelW + 2 + coordFieldW;
        int groupGap = 4;
        UiText.draw(g, font, Component.translatable("sre.map_helper.dx"), innerX, coordLabelY, SRETheme.BODY);
        UiText.draw(g, font, Component.translatable("sre.map_helper.dy"), innerX + groupW + groupGap, coordLabelY,
                SRETheme.BODY);
        UiText.draw(g, font, Component.translatable("sre.map_helper.dz"), innerX + (groupW + groupGap) * 2,
                coordLabelY, SRETheme.BODY);

        // 卡片 3：快速传送
        UiSurface.card(g, sideX, tpCardY, sideW, tpCardH, SRETheme.CARD_BG, SRETheme.CARD_BORDER);
        UiText.draw(g, font, Component.translatable("sre.map_helper.tp.section"),
                sideX + 6, tpCardY + 5, SRETheme.GOLD);
    }

    private void drawCompactHeaderCards(GuiGraphics g) {
        UiSurface.card(g, sideX, sideY, sideW, sideH, SRETheme.CARD_BG, SRETheme.CARD_BORDER);
        int innerX = sideX + 4;
        int innerW = sideW - 8;
        int fieldW = Mth.clamp((innerW - 46 - 48) / 3, 28, 56);
        int y1 = sideY + 8;
        int x = innerX;
        UiText.draw(g, font, Component.translatable("sre.map_helper.dx"), x, y1, SRETheme.BODY);
        x += 14 + fieldW;
        UiText.draw(g, font, Component.translatable("sre.map_helper.dy"), x, y1, SRETheme.BODY);
        x += 14 + fieldW;
        UiText.draw(g, font, Component.translatable("sre.map_helper.dz"), x, y1, SRETheme.BODY);
    }

    private void drawRightScrollbar(GuiGraphics g, int mouseX, int mouseY) {
        int max = maxScroll();
        if (max <= 0) {
            return;
        }
        int thumbH = EditorLayout.thumbHeight(rightSbH, max);
        int thumbY = EditorLayout.thumbY(rightSbTop, rightSbH, thumbH, scrollOffset, max);
        boolean hover = isDraggingScroll || inside(mouseX, mouseY, rightSbX - 1, rightSbTop,
                EditorLayout.SCROLL_W + 2, rightSbH);
        UiSurface.scrollbar(g, rightSbX, rightSbTop, rightSbH, thumbY, thumbH, hover);
    }

    private void drawFooter(GuiGraphics g) {
        UiSurface.divider(g, panelX + 1, footerY, panelW - 2);
        Component leftMsg = statusMessage;
        if (leftMsg == null || leftMsg.getString().isEmpty()) {
            TabModule mod = modules.get(activeTab);
            leftMsg = mod == null ? Component.empty() : mod.getTabFullTitle();
        }
        String escText = SreI18n.tr("sre.auto.74d3c3ec6485");
        int escW = font.width(escText);
        int maxLeftW = Math.max(40, panelW - PAD * 2 - escW - 12);
        String shown = MapUiGraphics.clip(font, leftMsg.getString(), maxLeftW);
        UiText.draw(g, font, Component.literal(shown), panelX + PAD, footerY + 5,
                statusMessage != null && !statusMessage.getString().isEmpty() ? statusColor : SRETheme.MUTED);
        UiText.drawRight(g, font, Component.literal(escText), panelX + panelW - PAD, footerY + 5, SRETheme.MUTED);
    }

    private void drawConfigDropdown(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // 轻微背板阴影感（1px 深边）+ 黄铜边框浮层
        UiSurface.card(g, dropX - 1, dropY - 1, dropW + 2, dropH + 2, SRETheme.SCREEN_BOTTOM, SRETheme.BRASS);
        UiSurface.card(g, dropX, dropY, dropW, dropH, SRETheme.SURFACE_TOP, SRETheme.BORDER);
        if (configSearchBox != null) {
            configSearchBox.render(g, mouseX, mouseY, partial);
        }

        recalcDropdownScroll();
        List<String> items = filteredDropdownMapIds();
        String curName = currentMapName();

        g.enableScissor(dropListX, dropListY, dropListX + dropListW, dropListY + dropListH);
        boolean inList = inside(mouseX, mouseY, dropListX, dropListY, dropListW, dropListH);
        if (items.isEmpty()) {
            Component emptyText = MapIntroClientCache.isRefreshPending()
                    ? Component.translatable("sre.map_helper.config_list.loading")
                    : Component.translatable("sre.map_helper.config_list.empty");
            UiText.drawCentered(g, font, emptyText, dropListX + dropListW / 2, dropListY + dropListH / 2 - 4,
                    SRETheme.MUTED);
        } else {
            for (int i = 0; i < items.size(); i++) {
                int itemY = dropListY + i * (DROP_ROW_H + DROP_ROW_GAP) - dropdownScroll;
                if (itemY + DROP_ROW_H <= dropListY || itemY >= dropListY + dropListH) {
                    continue;
                }
                String id = items.get(i);
                boolean selected = id.equals(curName);
                boolean rowHover = inList && mouseY >= itemY && mouseY < itemY + DROP_ROW_H;
                UiSurface.rowHighlight(g, dropListX, itemY, dropListW, DROP_ROW_H, selected, rowHover);

                int tpW = 32;
                int tpX = dropListX + dropListW - tpW - 2;
                int tpY = itemY + 2;
                boolean tpHover = rowHover && mouseX >= tpX && mouseX <= tpX + tpW;
                UiSurface.buttonCard(g, tpX, tpY, tpW, DROP_ROW_H - 4,
                        tpHover ? SRETheme.CARD_BG_HOVER : SRETheme.CARD_BG,
                        tpHover ? SRETheme.GOLD : SRETheme.BORDER,
                        tpHover ? 1.0F : 0.0F, true);
                UiText.drawCentered(g, font, Component.translatable("sre.map_helper.tp.btn"),
                        tpX + tpW / 2, tpY + 4, tpHover ? SRETheme.TITLE : SRETheme.GOLD);

                int textMaxW = Math.max(20, tpX - dropListX - 10);
                String shown = MapUiGraphics.clip(font, id, textMaxW);
                int nameColor = selected ? SRETheme.TITLE : (rowHover ? SRETheme.BRASS_BRIGHT : SRETheme.BODY);
                UiText.draw(g, font, Component.literal(shown), dropListX + 6, itemY + (DROP_ROW_H - 8) / 2, nameColor);
            }
        }
        g.disableScissor();

        if (dropdownMaxScroll > 0) {
            int sbX = dropListX + dropListW + 4;
            int thumbH = EditorLayout.thumbHeight(dropListH, dropdownMaxScroll);
            int thumbY = EditorLayout.thumbY(dropListY, dropListH, thumbH, dropdownScroll, dropdownMaxScroll);
            boolean sbHover = draggingDropdownScroll || inside(mouseX, mouseY, sbX - 1, dropListY,
                    UiSurface.SCROLL_WIDTH + 2, dropListH);
            UiSurface.scrollbar(g, sbX, dropListY, dropListH, thumbY, thumbH, sbHover);
        }
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        for (Runnable event : onCloseEvents) {
            if (event != null) {
                event.run();
            }
        }
        onCloseEvents.clear();
        SceneAssetClient.closeEditor();
        super.onClose();
    }
}
