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

package io.wifi.starrailexpress.mapsystem.client;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.api.InvNoMoveScreen;
import io.wifi.starrailexpress.client.gui.SREPanelStyle;
import io.wifi.starrailexpress.client.gui.screen.EditorLayout;
import io.wifi.starrailexpress.client.gui.screen.map_dev.MapBuildHelperScreen;
import io.wifi.starrailexpress.client.gui.widget.SreButton;
import io.wifi.starrailexpress.client.gui.widget.SreSwitchButton;
import io.wifi.starrailexpress.client.gui.widget.SreTabButton;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.mapsystem.MapPackageManifest;
import io.wifi.starrailexpress.mapsystem.MapPackageRepository;
import io.wifi.starrailexpress.mapsystem.editor.MapEditorNetwork;
import io.wifi.starrailexpress.mapsystem.editor.MapEditorNetwork.ActionType;
import io.wifi.starrailexpress.mapsystem.editor.MapEditorNetwork.MapEditorActionC2SPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 全屏复合型地图工作台：集成地图库、多区域直达传送、对局切图、3D 场景大纲、方块批处理与包管理。
 */
@Environment(EnvType.CLIENT)
public class MapEditorWorkbenchScreen extends Screen implements InvNoMoveScreen {
    private static final int MARGIN = 8;
    private static final int PAD = 6;
    private static final int GAP = 6;
    private static final int HEADER_H = 28;
    private static final int FOOTER_H = 20;
    private static final int ROW_H = 20;
    private static final int SCROLL_GUTTER = UiSurface.SCROLL_WIDTH + 4;

    private static boolean backdropTranslucent = false;

    private enum LeftTab {
        PACKAGES("地图库"),
        OUTLINER("场景大纲"),
        BLOCKS("方块选区");

        final String title;
        LeftTab(String title) { this.title = title; }
    }

    private LeftTab leftTab = MapEditorClient.isActive() ? LeftTab.OUTLINER : LeftTab.PACKAGES;
    private int pkgFilter = 0;
    private int outlinerFilter = 0;
    private String searchQuery = "";
    private boolean pendingRebuild = false;
    private boolean pendingLeftRebuild = false;

    private int panelX, panelY, panelW, panelH;
    private int headerY, bodyTop, bodyH, footerY;
    private int leftX, leftW;
    private ScrollPane leftPane, centerPane, rightPane;
    private int savedLeftScroll, savedCenterScroll, savedRightScroll;

    private String selectedMapPackageId = MapEditorClient.isActive() ? MapEditorClient.state().mapId() : "";
    private boolean creatingPackage = false;
    private String draftTarget, awaitingEditId;
    private String voteDraftKey;
    private long waitingUntil;
    private boolean packageRequestPending;
    private boolean importIdAuto = true;

    private EditBox searchBox;
    private EditBox originXBox, originYBox, originZBox, mapIdInputBox, importFileBox, importTargetIdBox;
    private EditBox fillBlockBox, replaceFromBox, replaceToBox;
    private EditBox inspX, inspY, inspZ, inspX2, inspY2, inspZ2, inspYaw, inspPitch, inspLabelBox;
    private EditBox voteNameBox, voteDescBox, voteMinBox, voteMaxBox, roomCountBox;
    private boolean voteCanSelect = true;
    private int inspTaskType = 1;

    private record ScrollEntry(AbstractWidget widget, int relY) {}
    private record TextLine(FormattedCharSequence seq, int x, int relY, int color) {}
    private record CardBox(int x, int relY, int w, int h) {}

    public MapEditorWorkbenchScreen() {
        super(Component.translatable("sre.map_editor.workbench.title"));
    }

    public void onDataUpdated() {
        packageRequestPending = false;
        waitingUntil = 0;
        if (awaitingEditId != null && MapEditorClient.isActive()
                && awaitingEditId.equals(MapEditorClient.state().mapId())) {
            leftTab = LeftTab.OUTLINER;
            selectedMapPackageId = awaitingEditId;
            creatingPackage = false;
            awaitingEditId = null;
            onClose();
            return;
        }
        pendingRebuild = true;
    }

    private void requestRebuild() {
        if (!isUiBusy()) pendingRebuild = true;
    }

    private boolean isUiBusy() {
        if (MapEditorClient.operationBusy()) return true;
        if (packageRequestPending && System.currentTimeMillis() >= waitingUntil) {
            packageRequestPending = false;
            waitingUntil = 0;
            MapEditorClient.showBanner("等待服务端反馈超时；请先确认操作结果，再重试。");
            pendingRebuild = true;
        }
        return packageRequestPending;
    }

    private void sendPackage(MapEditorActionC2SPayload action) {
        if (isUiBusy()) return;
        MapEditorClient.send(action);
        packageRequestPending = true;
        waitingUntil = System.currentTimeMillis() + 30000L;
        MapEditorClient.showBanner("请求已发送，正在等待服务端处理…");
    }

    @Override
    protected void init() {
        saveScrollPositions();
        clearWidgets();

        panelX = MARGIN;
        panelY = MARGIN;
        panelW = Math.max(280, width - MARGIN * 2);
        panelH = Math.max(200, height - MARGIN * 2);

        boolean active = MapEditorClient.isActive();
        if (!active && leftTab != LeftTab.PACKAGES) {
            leftTab = LeftTab.PACKAGES;
        }

        headerY = panelY + PAD;
        bodyTop = panelY + HEADER_H + 6;
        footerY = panelY + panelH - FOOTER_H;
        bodyH = Math.max(80, footerY - bodyTop - 4);

        int innerX = panelX + PAD;
        int innerW = Math.max(120, panelW - PAD * 2);
        leftX = innerX;
        leftW = Mth.clamp((int) (innerW * 0.25F), 156, 246);

        buildTopHeader(innerX, headerY, innerW, active);
        int leftPaneTop = buildLeftChrome(leftX, bodyTop, leftW, active);
        leftPane = new ScrollPane(leftX, leftPaneTop, leftW, Math.max(40, bodyTop + bodyH - leftPaneTop));

        int restX = leftX + leftW + GAP;
        int restW = Math.max(120, innerX + innerW - restX);
        boolean splitThreeCols = restW >= 360;
        if (splitThreeCols) {
            int centerW = (restW - GAP) / 2;
            int rightX = restX + centerW + GAP;
            int rightW = restW - centerW - GAP;
            centerPane = new ScrollPane(restX, bodyTop, centerW, bodyH);
            rightPane = new ScrollPane(rightX, bodyTop, rightW, bodyH);
        } else {
            centerPane = new ScrollPane(restX, bodyTop, restW, bodyH);
            rightPane = null;
        }

        buildLeftContent();
        buildCenterAndRightContent(active);

        leftPane.scroll = savedLeftScroll;
        centerPane.scroll = savedCenterScroll;
        leftPane.layout();
        centerPane.layout();
        if (rightPane != null) {
            rightPane.scroll = savedRightScroll;
            rightPane.layout();
        }
    }

    private void saveScrollPositions() {
        if (leftPane != null) savedLeftScroll = leftPane.scroll;
        if (centerPane != null) savedCenterScroll = centerPane.scroll;
        if (rightPane != null) savedRightScroll = rightPane.scroll;
    }

    // ======================== Top Command Bar ========================

    private void buildTopHeader(int x, int y, int w, boolean active) {
        List<AbstractWidget> rightButtons = new ArrayList<>();
        rightButtons.add(SreButton.create(Component.literal("编辑杖"), b ->
                MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.GIVE_EDITOR_WAND)))
                .size(50, 20).build());
        rightButtons.add(SreButton.create(Component.literal(backdropTranslucent ? "透视:开" : "透视:关"), b -> {
            backdropTranslucent = !backdropTranslucent;
            requestRebuild();
        }).size(54, 20).build());
        rightButtons.add(SreButton.create(Component.literal("全局规则"), b ->
                Minecraft.getInstance().setScreen(new MapBuildHelperScreen(playerBlockPos(), 3)))
                .size(60, 20).build());
        if (active) {
            rightButtons.add(SreButton.create(Component.literal("保存"), b -> saveAction("")).size(42, 20).build());
            rightButtons.add(SreButton.create(Component.literal("退出"), b ->
                    sendPackage(new MapEditorActionC2SPayload(ActionType.STOP_EDIT, "", "", "",
                            0, 0, 0, 0, 0, 0, 0f, 0f, 1)))
                    .size(42, 20).build());
        }
        rightButtons.add(SreButton.create(Component.literal("×"), b -> onClose()).size(20, 20).build());

        int bx = x + w;
        for (int i = rightButtons.size() - 1; i >= 0; i--) {
            AbstractWidget btn = rightButtons.get(i);
            bx -= btn.getWidth();
            btn.setPosition(bx, y);
            addRenderableWidget(btn);
            bx -= 4;
        }
    }

    // ======================== Left Column Chrome & Tabs ========================

    private int buildLeftChrome(int x, int y, int w, boolean active) {
        List<LeftTab> tabs = new ArrayList<>();
        tabs.add(LeftTab.PACKAGES);
        if (active) {
            tabs.add(LeftTab.OUTLINER);
            tabs.add(LeftTab.BLOCKS);
        }
        int tx = x;
        int tabGap = 3;
        int availW = w - tabGap * Math.max(0, tabs.size() - 1);
        for (int i = 0; i < tabs.size(); i++) {
            LeftTab tab = tabs.get(i);
            int tw = (i == tabs.size() - 1) ? (x + w - tx) : Math.max(44, availW / tabs.size());
            addRenderableWidget(new SreTabButton(font, tx, y, tw, Component.literal(tab.title),
                    leftTab == tab, () -> {
                        if (leftTab != tab) {
                            leftTab = tab;
                            savedLeftScroll = 0;
                            savedCenterScroll = 0;
                            savedRightScroll = 0;
                            requestRebuild();
                        }
                    }));
            tx += tw + tabGap;
        }
        y += EditorLayout.TAB_H + 4;

        if (leftTab != LeftTab.BLOCKS) {
            String hint = leftTab == LeftTab.PACKAGES ? "搜索地图 ID / 显示名…" : "搜索区域 / 房间 / 任务 / 标点…";
            searchBox = new EditBox(font, x, y, w, 18, Component.empty());
            searchBox.setMaxLength(64);
            searchBox.setValue(searchQuery);
            searchBox.setHint(SREPanelStyle.hint(Component.literal(hint)));
            searchBox.setResponder(v -> {
                if (!v.equals(searchQuery)) {
                    searchQuery = v;
                    pendingLeftRebuild = true;
                }
            });
            addRenderableWidget(searchBox);
            y += 22;

            if (leftTab == LeftTab.PACKAGES) {
                y = buildFilterRow(x, y, w, new String[]{"全部", "地图包", "旧图"}, pkgFilter, idx -> {
                    pkgFilter = idx;
                    savedLeftScroll = 0;
                    pendingLeftRebuild = true;
                });
            } else {
                y = buildFilterRow(x, y, w, new String[]{"全部", "区点", "房间", "任务", "标点"}, outlinerFilter, idx -> {
                    outlinerFilter = idx;
                    savedLeftScroll = 0;
                    pendingLeftRebuild = true;
                });
            }
        }
        return y;
    }

    private int buildFilterRow(int x, int y, int w, String[] labels, int current, java.util.function.IntConsumer onPick) {
        int gap = 3;
        int n = labels.length;
        int bw = Math.max(22, (w - gap * (n - 1)) / n);
        int cx = x;
        for (int i = 0; i < n; i++) {
            final int idx = i;
            int actualW = (i == n - 1) ? (x + w - cx) : bw;
            String lbl = (current == i ? "●" : "") + labels[i];
            addRenderableWidget(SreButton.create(Component.literal(lbl), b -> {
                if (current != idx) onPick.accept(idx);
            }).bounds(cx, y, actualW, 18).build());
            cx += actualW + gap;
        }
        return y + 22;
    }

    private void rebuildLeftOnly() {
        if (leftPane == null) return;
        leftPane.clearFromScreen(this::removeWidget);
        buildLeftContent();
        leftPane.scroll = 0;
        leftPane.layout();
    }

    private void buildLeftContent() {
        switch (leftTab) {
            case PACKAGES -> buildPackagesLeft();
            case OUTLINER -> buildOutlinerLeft();
            case BLOCKS -> buildBlockToolsLeft();
        }
    }

    private void buildPackagesLeft() {
        paneButton(leftPane, (creatingPackage ? "● " : "") + "+ 新建 / 导入地图",
                "创建空白地图草稿或导入外部 .sremap/.json 文件", () -> selectPackage(""));
        leftPane.divider();

        String activeEditId = MapEditorClient.isActive() ? MapEditorClient.state().mapId() : "";
        String liveMapId = activeWorldMapId();
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);

        for (MapPackageRepository.MapSummary s : MapEditorClient.mapList()) {
            if (pkgFilter == 1 && s.source() == MapPackageRepository.MapSource.LEGACY_JSON) continue;
            if (pkgFilter == 2 && s.source() != MapPackageRepository.MapSource.LEGACY_JSON) continue;
            if (!q.isEmpty() && !s.id().toLowerCase(Locale.ROOT).contains(q)
                    && !s.displayName().toLowerCase(Locale.ROOT).contains(q)) {
                continue;
            }
            String badge = switch (s.source()) {
                case WORLD_PACKAGE -> "[包]";
                case GLOBAL_PACKAGE -> "[共享]";
                case LEGACY_JSON -> "[旧图]";
            };
            String prefix = (s.id().equals(activeEditId) ? "★" : "")
                    + (s.id().equals(liveMapId) ? "◆" : "")
                    + (!creatingPackage && s.id().equals(selectedMapPackageId) ? "● " : "");
            if (!prefix.isEmpty() && !prefix.endsWith(" ")) prefix += " ";
            String tip = String.format(Locale.ROOT, "%s (%s)\n原点: (%d, %d, %d)  尺寸: %dx%dx%d  %s",
                    s.displayName(), s.id(), s.originX(), s.originY(), s.originZ(),
                    s.sizeX(), s.sizeY(), s.sizeZ(), formatBytes(s.fileSize()));
            paneButton(leftPane, prefix + badge + " " + s.id(), tip, () -> selectPackage(s.id()));
        }
    }

    private void buildOutlinerLeft() {
        MapPackageManifest m = MapEditorClient.manifest();
        if (m == null) return;
        String sel = MapEditorClient.selectedId();
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);

        if (outlinerFilter == 0 || outlinerFilter == 1) {
            addFilteredOutliner("area:playArea", "[区域] 游玩区 playArea", sel, q);
            addFilteredOutliner("area:resetPasteArea", "[区域] 打包/还原区", sel, q);
            addFilteredOutliner("area:resetTemplateArea", "[区域] 模板区 resetTemplateArea", sel, q);
            addFilteredOutliner("area:sceneArea", "[区域] 移动场景区", sel, q);
            addFilteredOutliner("area:meetingChairScanBox", "[区域] 会议座椅范围", sel, q);
            addFilteredOutliner("point:spectatorSpawn", "[点位] 旁观者出生点", sel, q);
            addFilteredOutliner("point:meeting", "[点位] 会议集合点", sel, q);
            addFilteredOutliner("point:halloweenNpc", "[点位] 活动 NPC 点", sel, q);
        }

        if (outlinerFilter == 0 || outlinerFilter == 2) {
            if (q.isEmpty()) {
                paneButton(leftPane, "+ 在当前位置添加房间", null, () -> {
                    Vec3 p = playerPos();
                    MapEditorClient.send(new MapEditorActionC2SPayload(
                            ActionType.ADD_ROOM, "", "", "", p.x, p.y, p.z, 0, 0, 0, 0f, 0f, 0));
                });
            }
            for (Integer rid : m.roomPositions.keySet()) {
                addFilteredOutliner("room:" + rid, "[房间] Room #" + rid, sel, q);
            }
        }

        if (outlinerFilter == 0 || outlinerFilter == 3) {
            if (q.isEmpty()) {
                paneButton(leftPane, "+ 添加任务点 (脚下)", null, () ->
                        MapEditorClient.sendAddTask(playerBlockPos(), MapEditorClient.brushTaskType(), ""));
                paneButton(leftPane, "↻ 重新扫描方块任务", null, () ->
                        MapEditorClient.send(new MapEditorActionC2SPayload(
                                ActionType.RESCAN_TASKS, "", "", "", 0, 0, 0, 0, 0, 0, 0f, 0f, 1)));
            }
            for (int i = 0; i < m.taskPoints.size(); i++) {
                var tp = m.taskPoints.get(i);
                String lbl = "[任务] " + MapEditorClient.taskMeta(tp.taskType).name() + (tp.custom ? "*" : "")
                        + (tp.label != null && !tp.label.isBlank() ? " " + tp.label : "") + " #" + i;
                addFilteredOutliner("task:" + i, lbl, sel, q);
            }
        }

        if (outlinerFilter == 0 || outlinerFilter == 4) {
            if (q.isEmpty()) {
                paneButton(leftPane, "+ 添加地图路径点", null, () -> {
                    BlockPos bp = playerBlockPos();
                    MapEditorClient.send(new MapEditorActionC2SPayload(
                            ActionType.ADD_WAYPOINT, "", "标点" + (m.waypoints.size() + 1), "",
                            bp.getX(), bp.getY(), bp.getZ(), 0, 0, 0, 0f, 0f, 0xFFD4AF37));
                });
            }
            for (int i = 0; i < m.waypoints.size(); i++) {
                var wp = m.waypoints.get(i);
                addFilteredOutliner("waypoint:" + i, "[标点] " + wp.name, sel, q);
            }
        }
    }

    private void addFilteredOutliner(String id, String label, String sel, String q) {
        if (!q.isEmpty() && !label.toLowerCase(Locale.ROOT).contains(q) && !id.toLowerCase(Locale.ROOT).contains(q)) {
            return;
        }
        String text = id.equals(sel) ? ("● " + label) : label;
        paneButton(leftPane, text, null, () ->
                MapEditorClient.send(MapEditorActionC2SPayload.target(ActionType.SELECT, id)));
    }

    private void buildBlockToolsLeft() {
        paneButton(leftPane, "设选区 Pos1 (脚下)", null, () -> MapEditorClient.sendBlockSelection(1, playerBlockPos()));
        paneButton(leftPane, "设选区 Pos2 (脚下)", null, () -> MapEditorClient.sendBlockSelection(2, playerBlockPos()));
        paneButton(leftPane, "切换为方块选区工具", null, () -> {
            MapEditorClient.setToolMode(MapEditorClient.ToolMode.BLOCK_SELECT);
            onClose();
        });
        paneButton(leftPane, "自由建造方块模式", null, () -> {
            MapEditorClient.setToolMode(MapEditorClient.ToolMode.FREE_BUILD);
            onClose();
        });
        leftPane.divider();
        paneButton(leftPane, "复制选区到剪贴板", null, () ->
                MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.BLOCK_COPY)));
        paneButton(leftPane, "粘贴剪贴板到脚下", null, () -> {
            BlockPos bp = playerBlockPos();
            MapEditorClient.send(new MapEditorActionC2SPayload(
                    ActionType.BLOCK_PASTE, "", "", "", bp.getX(), bp.getY(), bp.getZ(), 0, 0, 0, 0f, 0f, 0));
        });
        paneButton(leftPane, "清空选区 (空气)", null, () -> confirm("将当前选区内的方块替换为空气？", () ->
                MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.BLOCK_CLEAR))));
        leftPane.divider();
        paneButton(leftPane, "将选区设为打包/游玩范围", null, () ->
                MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.EXPAND_PASTE_BOUNDS)));
        paneButton(leftPane, "从 .sremap 还原方块", null, () -> confirm(
                "从已保存的 .sremap 还原地形方块？未保存的方块修改将丢失。",
                () -> MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.REVERT_BLOCKS))));
    }

    private void selectPackage(String id) {
        selectedMapPackageId = id;
        creatingPackage = id == null || id.isBlank();
        draftTarget = null;
        savedCenterScroll = 0;
        savedRightScroll = 0;
        requestRebuild();
    }

    // ======================== Center & Right Composite Builders ========================

    private void buildCenterAndRightContent(boolean active) {
        ScrollPane secondary = rightPane != null ? rightPane : centerPane;
        if (MapEditorClient.pendingConflict() != null) {
            buildConflictCenter(centerPane, MapEditorClient.pendingConflict());
            if (rightPane != null) {
                rightPane.beginCard("重叠处理说明", SRETheme.GOLD);
                rightPane.text("检测到投放范围与世界中已登记的地图区域存在重叠。", SRETheme.BODY);
                rightPane.text("建议选择「① 保存并清除旧地图」或「③ 改放到安全坐标」，避免误覆盖未打包地形。", SRETheme.AMBER);
                rightPane.endCard();
            }
            return;
        }
        switch (leftTab) {
            case PACKAGES -> buildPackagesComposite(centerPane, secondary, active);
            case OUTLINER -> buildOutlinerComposite(centerPane, secondary);
            case BLOCKS -> buildBlocksComposite(centerPane, secondary);
        }
    }

    private void buildConflictCenter(ScrollPane p, MapEditorNetwork.MapOverlapConflictS2CPayload c) {
        String oldMaps = String.join(", ", c.conflictingMapIds());
        p.beginCard("⚠ 地图重叠防护", SRETheme.RED);
        p.text("目标：" + c.requestedMapId() + " @ (" + c.requestedOrigin().toShortString() + ")", SRETheme.BODY);
        p.text("重叠旧地图：" + oldMaps, SRETheme.RED);
        p.gap(4);
        paneButton(p, "① 保存旧地图到 .sremap 并清除方块后继续 (推荐)", null, () ->
                confirm("保存并清除这些地图的世界方块？ " + oldMaps, () -> resolveConflict(c, "SAVE_AND_CLEAR", c.requestedOrigin())));
        paneButton(p, "② 直接清除旧地图方块（不保存）后继续", null, () ->
                confirm("不保存，直接清除这些地图的世界方块？ " + oldMaps, () -> resolveConflict(c, "CLEAR_NO_SAVE", c.requestedOrigin())));
        paneButton(p, String.format(Locale.ROOT, "③ 避开重叠：改放到安全坐标 (%d, %d, %d)",
                c.suggestedSafeOrigin().getX(), c.suggestedSafeOrigin().getY(), c.suggestedSafeOrigin().getZ()), null, () ->
                resolveConflict(c, "USE_SAFE_ORIGIN", c.suggestedSafeOrigin()));
        paneButtonPair(p,
                "④ 强制覆盖放置", () -> confirm("覆盖重叠地图的方块？ " + oldMaps, () -> resolveConflict(c, "FORCE", c.requestedOrigin())),
                "取消操作", () -> {
                    MapEditorClient.clearPendingConflict();
                    awaitingEditId = null;
                    requestRebuild();
                });
        p.endCard();
    }

    private void resolveConflict(MapEditorNetwork.MapOverlapConflictS2CPayload c, String policy, BlockPos origin) {
        if (MapEditorClient.pendingConflict() != c || isUiBusy()) return;
        savedCenterScroll = 0;
        MapEditorClient.clearPendingConflict();
        sendPackage(new MapEditorActionC2SPayload(ActionType.RESOLVE_CONFLICT, c.requestedMapId(), policy, "",
                origin.getX(), origin.getY(), origin.getZ(), 0, 0, 0, 0f, 0f, c.forEditMode() ? 1 : 0));
        leftTab = c.forEditMode() ? LeftTab.OUTLINER : LeftTab.PACKAGES;
        awaitingEditId = c.forEditMode() ? c.requestedMapId() : null;
        if (!c.forEditMode()) requestRebuild();
    }

    // ------------------------ Mode 1: Map Library ------------------------

    private void buildPackagesComposite(ScrollPane center, ScrollPane right, boolean active) {
        String activeId = active ? MapEditorClient.state().mapId() : "";
        List<MapPackageRepository.MapSummary> maps = MapEditorClient.mapList();
        MapPackageRepository.MapSummary summary = selectedMapPackageId.isBlank() ? null : maps.stream()
                .filter(map -> map.id().equals(selectedMapPackageId)).findFirst().orElse(null);

        if (creatingPackage || (selectedMapPackageId.isBlank() && !active)) {
            buildCreateAndImportComposite(center, right, active, activeId);
            return;
        }
        if (summary != null) {
            buildExistingMapComposite(center, right, summary, active, activeId);
            return;
        }
        if (active) {
            buildActiveSessionOnlyFallback(center, right, activeId);
            return;
        }
        center.beginCard("未找到地图包", SRETheme.RED);
        center.text("列表中没有：" + selectedMapPackageId + "（可能已删除或尚未刷新）", SRETheme.BODY);
        paneButtonPair(center,
                "↻ 刷新列表", () -> sendPackage(MapEditorActionC2SPayload.simple(ActionType.REQUEST_MAP_LIST)),
                "+ 新建 / 导入地图", () -> selectPackage(""));
        center.endCard();
    }

    private void buildExistingMapComposite(ScrollPane center, ScrollPane right,
            MapPackageRepository.MapSummary summary, boolean active, String activeId) {
        String id = summary.id();
        boolean editingThis = active && id.equals(activeId);
        boolean blockedByOther = active && !editingThis;
        String liveId = activeWorldMapId();

        center.beginCard("地图概览 · " + summary.displayName(), SRETheme.TITLE);
        String source = switch (summary.source()) {
            case WORLD_PACKAGE -> "本世界 .sremap 地图包";
            case GLOBAL_PACKAGE -> "全局共享 .sremap 地图包";
            case LEGACY_JSON -> "旧版 JSON 配置";
        };
        center.text("ID：" + id + (id.equals(liveId) ? "  [当前对局地图]" : "") + (editingThis ? "  [正在编辑]" : ""), SRETheme.GOLD);
        center.text("来源：" + source + "  ·  " + formatBytes(summary.fileSize()), SRETheme.BODY);
        center.text("地形：" + (summary.hasBlocks() ? "含方块地形" : "仅配置/旧图")
                + "  ·  尺寸：" + (summary.sizeX() > 0 ? summary.sizeX() + "×" + summary.sizeY() + "×" + summary.sizeZ() : "未知")
                + "  ·  原点：(" + summary.originX() + ", " + summary.originY() + ", " + summary.originZ() + ")", SRETheme.BODY);
        center.endCard();

        center.beginCard("直达传送台（不切换当前地图、不放方块）", SRETheme.GOLD);
        center.text("点击立即传送至对应区域（按住 Shift 点击可保持工作台不关闭）。", SRETheme.MUTED);
        paneButtonPair(center,
                "TP 模板区", () -> tpMapRegion(id, "template"),
                "TP 游玩区", () -> tpMapRegion(id, "play"));
        paneButtonPair(center,
                "TP 旁观点", () -> tpMapRegion(id, "spectator"),
                "智能安全 TP", () -> tpMapRegion(id, "auto"));
        center.endCard();

        center.beginCard("对局切图", SRETheme.BLUE);
        paneButtonPair(center,
                "✓ 设为当前对局地图", () -> sendPackage(MapEditorActionC2SPayload.target(ActionType.SWITCH_ACTIVE_MAP, id)),
                "🎲 随机切换对局地图", () -> sendPackage(new MapEditorActionC2SPayload(
                        ActionType.SWITCH_ACTIVE_MAP, "", "random", "", 0, 0, 0, 0, 0, 0, 0f, 0f, 0)));
        center.endCard();

        if (editingThis) {
            buildActiveEditControlsCard(center, activeId);
        } else {
            center.beginCard("3D 地图编辑", SRETheme.GOLD);
            if (blockedByOther) {
                center.text("当前正在编辑 " + activeId + "，请先退出当前会话再切换。", SRETheme.RED);
            } else {
                center.text("直接传送到目标位置并原位编辑，绝不在原地覆盖世界方块。", SRETheme.AMBER);
            }
            paneButton(center, "▶ 传送到目标位置并原位编辑", null, () -> {
                if (blockedByOther) {
                    MapEditorClient.showBanner("当前正在编辑 " + activeId + "，请先退出当前会话。");
                    return;
                }
                awaitingEditId = id;
                leftTab = LeftTab.OUTLINER;
                sendPackage(new MapEditorActionC2SPayload(ActionType.START_EDIT, id, "", "",
                        0, 0, 0, 0, 0, 0, 0f, 0f, 0));
            });
            center.endCard();
        }

        // Right Pane: Package maintenance + World block placement
        right.beginCard("包管理与规则", SRETheme.GOLD);
        if (summary.source() == MapPackageRepository.MapSource.LEGACY_JSON) {
            paneButtonPair(right,
                    "打包迁移为 .sremap", () -> sendPackage(MapEditorActionC2SPayload.target(ActionType.MIGRATE_LEGACY, id)),
                    "清理旧版 JSON/缓存", () -> confirm(
                            "删除 " + id + " 的旧版 JSON 及缓存？请先确认完整地图包可以正常应用。",
                            () -> sendPackage(MapEditorActionC2SPayload.target(ActionType.CLEANUP_LEGACY_DATA, id))));
        } else {
            paneButtonPair(right,
                    "导出到全局共享", () -> confirm(
                            "导出地图 " + id + " 到全局共享目录并允许覆盖同名文件？",
                            () -> sendPackage(new MapEditorActionC2SPayload(ActionType.EXPORT_MAP, id, "", "force",
                                    0, 0, 0, 0, 0, 0, 0f, 0f, 1))),
                    "↻ 刷新地图列表", () -> sendPackage(MapEditorActionC2SPayload.simple(ActionType.REQUEST_MAP_LIST)));
        }
        paneButton(right, "打开全部地图规则 (AreasSettings)", null, () ->
                Minecraft.getInstance().setScreen(new MapBuildHelperScreen(playerBlockPos(), 3)));
        right.endCard();

        String ctxKey = "pkg:" + id;
        boolean sameDraft = ctxKey.equals(draftTarget);
        String oldX = sameDraft && originXBox != null ? originXBox.getValue() : String.valueOf(summary.originX());
        String oldY = sameDraft && originYBox != null ? originYBox.getValue() : String.valueOf(summary.originY());
        String oldZ = sameDraft && originZBox != null ? originZBox.getValue() : String.valueOf(summary.originZ());
        draftTarget = ctxKey;

        right.beginCard("世界方块投放与维护", SRETheme.AMBER);
        right.text("仅在需要搬移/清除世界方块时使用下方坐标：", SRETheme.MUTED);
        paneButtonPair(right,
                "坐标填当前脚下", () -> setOriginBoxes(playerBlockPos()),
                "坐标填包原点", () -> setOriginBoxes(new BlockPos(summary.originX(), summary.originY(), summary.originZ())));
        originXBox = makeBox(right.boxX(), 0, 10, 20, 16, oldX, "X");
        originYBox = makeBox(right.boxX(), 0, 10, 20, 16, oldY, "Y");
        originZBox = makeBox(right.boxX(), 0, 10, 20, 16, oldZ, "Z");
        paneTripleBoxes(right, originXBox, originYBox, originZBox);
        paneButtonPair(right,
                ui("apply_default"), () -> confirm("按包原点还原方块并应用 " + id + "？",
                        () -> sendPackage(MapEditorActionC2SPayload.target(ActionType.LOAD_MAP_AT, id))),
                "投放到上方坐标", () -> sendAt(ActionType.LOAD_MAP_AT, id));
        paneButtonPair(right,
                "保存世界方块到包", () -> sendPackage(MapEditorActionC2SPayload.target(ActionType.SAVE_PLACED_MAP, id)),
                "清除世界方块", () -> confirm("清除地图 " + id + " 占用的世界方块？此操作不可撤销。",
                        () -> sendPackage(new MapEditorActionC2SPayload(ActionType.CLEAR_PLACED_MAP, id, "", "",
                                0, 0, 0, 0, 0, 0, 0f, 0f, 0))));
        right.endCard();
    }

    private void buildActiveSessionOnlyFallback(ScrollPane center, ScrollPane right, String activeId) {
        buildActiveEditControlsCard(center, activeId);
        right.beginCard("提示", SRETheme.GOLD);
        right.text("可从左侧选择任意地图查看详情、直达传送或切图。", SRETheme.BODY);
        right.endCard();
    }

    private void buildActiveEditControlsCard(ScrollPane p, String activeId) {
        var st = MapEditorClient.state();
        boolean dirty = st.dirtyMeta() || st.dirtyBlocks();
        p.beginCard("当前编辑会话 · " + activeId, dirty ? SRETheme.AMBER : SRETheme.GREEN);
        p.text(String.format(Locale.ROOT, "原点 (%d, %d, %d)  ·  撤回 %d / 重做 %d%s",
                st.origin().getX(), st.origin().getY(), st.origin().getZ(),
                st.undoCount(), st.redoCount(),
                st.dirtyBlocks() ? "  ·  待打包方块 +" + st.dirtyBlockCount() : ""), SRETheme.BODY);
        paneButtonPair(p,
                ui("save_apply"), () -> saveAction("apply"),
                ui("save_exit"), () -> saveAction("exit"));
        paneButtonPair(p,
                "暂存退出（留草稿）", () -> sendPackage(new MapEditorActionC2SPayload(
                        ActionType.STOP_EDIT, "", "", "", 0, 0, 0, 0, 0, 0, 0f, 0f, 1)),
                "传送回地图中心", () -> {
                    MapEditorClient.send(MapEditorActionC2SPayload.target(ActionType.TELEPORT_TO, "session:home"));
                    if (!hasShiftDown()) onClose();
                });
        paneButtonPair(p,
                "放弃草稿并还原", () -> confirm("放弃未保存修改并还原到已保存版本？此操作不可撤销。",
                        () -> sendPackage(new MapEditorActionC2SPayload(ActionType.DISCARD_DRAFT, "", "", "",
                                0, 0, 0, 0, 0, 0, 0f, 0f, 1))),
                "保存并清除世界方块", () -> confirm("保存编辑地图并清除其世界方块？此操作不可撤销。",
                        () -> sendPackage(new MapEditorActionC2SPayload(ActionType.STOP_EDIT_AND_CLEAR, "", "", "",
                                0, 0, 0, 0, 0, 0, 0f, 0f, 1))));
        p.endCard();
    }

    private void buildCreateAndImportComposite(ScrollPane center, ScrollPane right, boolean active, String activeId) {
        String ctxKey = "new";
        boolean sameDraft = ctxKey.equals(draftTarget);
        BlockPos playerPos = playerBlockPos();
        String oldId = sameDraft && mapIdInputBox != null ? mapIdInputBox.getValue() : "new_map";
        String oldX = sameDraft && originXBox != null ? originXBox.getValue() : String.valueOf(playerPos.getX());
        String oldY = sameDraft && originYBox != null ? originYBox.getValue() : String.valueOf(playerPos.getY());
        String oldZ = sameDraft && originZBox != null ? originZBox.getValue() : String.valueOf(playerPos.getZ());
        draftTarget = ctxKey;

        center.beginCard("新建空白地图", SRETheme.GOLD);
        if (active) {
            center.text("当前正在编辑 " + activeId + "；新建前请先退出当前会话。", SRETheme.RED);
            paneButton(center, "↩ 返回管理当前编辑：" + activeId, null, () -> selectPackage(activeId));
        }
        center.text("新地图 ID", SRETheme.TEXT);
        mapIdInputBox = makeBox(center.boxX(), 0, center.boxW(), 20, 128, oldId, "地图 ID（如 my_train）");
        center.addWidget(mapIdInputBox, center.boxX(), center.cursorY);
        center.cursorY += 24;

        center.text("目标坐标 (X / Y / Z)", SRETheme.TEXT);
        originXBox = makeBox(center.boxX(), 0, 10, 20, 16, oldX, "X");
        originYBox = makeBox(center.boxX(), 0, 10, 20, 16, oldY, "Y");
        originZBox = makeBox(center.boxX(), 0, 10, 20, 16, oldZ, "Z");
        paneTripleBoxes(center, originXBox, originYBox, originZBox);
        paneButtonPair(center,
                "坐标填当前位置", () -> setOriginBoxes(playerBlockPos()),
                "+ 传送新建并编辑", () -> {
                    if (active) {
                        MapEditorClient.showBanner("当前正在编辑 " + activeId + "，请先退出当前会话。");
                        return;
                    }
                    String id = mapIdInputBox.getValue().trim();
                    if (id.isEmpty() || packageExists(id)) {
                        MapEditorClient.showBanner("新地图 ID 不能为空且不能与现有地图重名。");
                        return;
                    }
                    awaitingEditId = id;
                    sendAt(ActionType.CREATE_NEW_MAP, id);
                });
        center.endCard();

        center.beginCard("对局快捷控制", SRETheme.BLUE);
        paneButtonPair(center,
                "🎲 随机切换对局地图", () -> sendPackage(new MapEditorActionC2SPayload(
                        ActionType.SWITCH_ACTIVE_MAP, "", "random", "", 0, 0, 0, 0, 0, 0, 0f, 0f, 0)),
                "↻ 刷新地图列表", () -> sendPackage(MapEditorActionC2SPayload.simple(ActionType.REQUEST_MAP_LIST)));
        center.endCard();

        // Right Pane: Import external package
        String prevFile = importFileBox != null ? importFileBox.getValue() : "";
        String prevTargetId = importTargetIdBox != null ? importTargetIdBox.getValue() : "";
        right.beginCard("导入外部地图文件", SRETheme.GOLD);
        right.text("待导入文件名（map_imports/ 或全局 sre_maps/）", SRETheme.TEXT);
        importFileBox = makeBox(right.boxX(), 0, right.boxW(), 20, 128, prevFile, "如 my_train.sremap");
        right.addWidget(importFileBox, right.boxX(), right.cursorY);
        right.cursorY += 24;

        right.text("导入后地图 ID", SRETheme.TEXT);
        importTargetIdBox = makeBox(right.boxX(), 0, right.boxW(), 20, 128, prevTargetId, "留空则自动取文件名");
        importTargetIdBox.setResponder(v -> importIdAuto = v.isBlank());
        importFileBox.setResponder(v -> {
            if (importIdAuto && importTargetIdBox != null) {
                importTargetIdBox.setValue(stripMapExtension(v));
            }
        });
        right.addWidget(importTargetIdBox, right.boxX(), right.cursorY);
        right.cursorY += 24;

        paneButton(right, "预览待导入文件信息", null, () -> {
            String filename = importFileBox.getValue().trim();
            if (!filename.isEmpty()) sendPackage(new MapEditorActionC2SPayload(ActionType.PREVIEW_IMPORT,
                    "", filename, "", 0, 0, 0, 0, 0, 0, 0f, 0f, 0));
        });
        paneButtonPair(right,
                "导入（不覆盖）", () -> importPackage(false),
                "覆盖导入…", () -> {
                    String targetId = resolveImportTargetId();
                    if (!targetId.isEmpty()) {
                        confirm("明确覆盖 ID 为 " + targetId + " 的现有地图包？", () -> importPackage(true));
                    }
                });
        right.endCard();

        right.beginCard("全局地图规则", SRETheme.MUTED);
        paneButton(right, "打开全部地图规则 (AreasSettings)", null, () ->
                Minecraft.getInstance().setScreen(new MapBuildHelperScreen(playerBlockPos(), 3)));
        right.endCard();
    }

    // ------------------------ Mode 2: 3D Scene Outliner ------------------------

    private void buildOutlinerComposite(ScrollPane center, ScrollPane right) {
        MapPackageManifest m = MapEditorClient.manifest();
        var st = MapEditorClient.state();
        if (m == null || st == null) return;
        String sel = MapEditorClient.selectedId();

        center.beginCard("3D 视口工具与历史", SRETheme.GOLD);
        MapEditorClient.ToolMode[] tools = MapEditorClient.ToolMode.values();
        for (int i = 0; i < tools.length; i += 3) {
            final MapEditorClient.ToolMode t0 = tools[i];
            final MapEditorClient.ToolMode t1 = i + 1 < tools.length ? tools[i + 1] : null;
            final MapEditorClient.ToolMode t2 = i + 2 < tools.length ? tools[i + 2] : null;
            paneButtonTriple(center,
                    (MapEditorClient.toolMode() == t0 ? "▶ " : "") + t0.fallbackName, () -> { MapEditorClient.setToolMode(t0); requestRebuild(); },
                    t1 == null ? "" : (MapEditorClient.toolMode() == t1 ? "▶ " : "") + t1.fallbackName, t1 == null ? null : () -> { MapEditorClient.setToolMode(t1); requestRebuild(); },
                    t2 == null ? "" : (MapEditorClient.toolMode() == t2 ? "▶ " : "") + t2.fallbackName, t2 == null ? null : () -> { MapEditorClient.setToolMode(t2); requestRebuild(); });
        }
        paneButtonPair(center,
                "轴向: " + MapEditorClient.axisLock().label, () -> { MapEditorClient.setAxisLock(MapEditorClient.axisLock().next()); requestRebuild(); },
                "吸附: " + MapEditorClient.snapStep(), () -> { MapEditorClient.cycleSnapStep(); requestRebuild(); });
        paneButtonPair(center,
                "撤回 (" + st.undoCount() + ")", () -> MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.UNDO)),
                "重做 (" + st.redoCount() + ")", () -> MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.REDO)));
        center.endCard();

        center.beginCard("快速操作", SRETheme.BLUE);
        paneButtonTriple(center,
                "+房间", () -> {
                    Vec3 p = playerPos();
                    MapEditorClient.send(new MapEditorActionC2SPayload(
                            ActionType.ADD_ROOM, "", "", "", p.x, p.y, p.z, 0, 0, 0, 0f, 0f, 0));
                },
                "+任务点", () -> MapEditorClient.sendAddTask(playerBlockPos(), MapEditorClient.brushTaskType(), ""),
                "+标点", () -> {
                    BlockPos bp = playerBlockPos();
                    MapEditorClient.send(new MapEditorActionC2SPayload(
                            ActionType.ADD_WAYPOINT, "", "标点" + (m.waypoints.size() + 1), "",
                            bp.getX(), bp.getY(), bp.getZ(), 0, 0, 0, 0f, 0f, 0xFFD4AF37));
                });
        paneButtonTriple(center,
                "↻重扫任务", () -> MapEditorClient.send(new MapEditorActionC2SPayload(
                        ActionType.RESCAN_TASKS, "", "", "", 0, 0, 0, 0, 0, 0, 0f, 0f, 1)),
                "回地图中心", () -> {
                    MapEditorClient.send(MapEditorActionC2SPayload.target(ActionType.TELEPORT_TO, "session:home"));
                    if (!hasShiftDown()) onClose();
                },
                "自由建造", () -> {
                    MapEditorClient.setToolMode(MapEditorClient.ToolMode.FREE_BUILD);
                    onClose();
                });
        center.endCard();

        buildSelectedObjectCard(center, m, st, sel);

        // Right Pane: Vote metadata, roomCount, origin shift, save
        String activeId = st.mapId();
        boolean sameVote = activeId.equals(voteDraftKey);
        String oldVName = sameVote && voteNameBox != null ? voteNameBox.getValue() : m.vote.displayName;
        String oldVDesc = sameVote && voteDescBox != null ? voteDescBox.getValue() : m.vote.description;
        String oldVMin = sameVote && voteMinBox != null ? voteMinBox.getValue() : String.valueOf(m.vote.minCount);
        String oldVMax = sameVote && voteMaxBox != null ? voteMaxBox.getValue() : String.valueOf(m.vote.maxCount);
        String oldRoomCount = sameVote && roomCountBox != null ? roomCountBox.getValue() : String.valueOf(m.roomCount);
        if (!sameVote) {
            voteCanSelect = m.vote.canSelect;
            voteDraftKey = activeId;
        }

        right.beginCard("地图展示与投票配置", SRETheme.GOLD);
        right.text("展示名称", SRETheme.TEXT);
        voteNameBox = makeBox(right.boxX(), 0, right.boxW(), 20, 64, oldVName, "投票界面显示名");
        right.addWidget(voteNameBox, right.boxX(), right.cursorY);
        right.cursorY += 23;

        right.text("地图简介", SRETheme.TEXT);
        voteDescBox = makeBox(right.boxX(), 0, right.boxW(), 20, 256, oldVDesc, "投票介绍描述");
        right.addWidget(voteDescBox, right.boxX(), right.cursorY);
        right.cursorY += 23;

        right.text("人数范围 (最少 / 最多)", SRETheme.TEXT);
        voteMinBox = makeBox(right.boxX(), 0, 10, 20, 8, oldVMin, "最少");
        voteMaxBox = makeBox(right.boxX(), 0, 10, 20, 8, oldVMax, "最多");
        panePairBoxes(right, voteMinBox, voteMaxBox);

        SreSwitchButton voteToggle = SreSwitchButton.toggle(font, Component.literal("允许参与投票"),
                voteCanSelect, sw -> Component.literal(sw.isOn() ? "开启" : "关闭"), v -> voteCanSelect = v)
                .at(right.boxX(), 0, right.boxW(), ROW_H);
        right.addWidget(voteToggle, right.boxX(), right.cursorY);
        right.cursorY += ROW_H + 4;

        paneButton(right, "保存展示与投票信息", null, () -> {
            int minC = Math.max(1, (int) Math.round(parseD(voteMinBox, m.vote.minCount)));
            int maxC = Math.max(minC, (int) Math.round(parseD(voteMaxBox, m.vote.maxCount)));
            MapEditorClient.send(new MapEditorActionC2SPayload(
                    ActionType.UPDATE_VOTE_META, "", voteNameBox.getValue().trim(), voteDescBox.getValue().trim(),
                    minC, maxC, 0, 0, 0, 0, 0f, 0f, voteCanSelect ? 1 : 0));
        });
        right.endCard();

        right.beginCard("房间容量与地图原点", SRETheme.AMBER);
        right.text("当前原点：(" + st.origin().getX() + ", " + st.origin().getY() + ", " + st.origin().getZ() + ")", SRETheme.BODY);
        right.text("房间总数量 (roomCount)", SRETheme.TEXT);
        roomCountBox = makeBox(right.boxX(), 0, 10, 20, 8, oldRoomCount, "房间数");
        int half = (right.boxW() - 4) / 2;
        roomCountBox.setWidth(half);
        right.addWidget(roomCountBox, right.boxX(), right.cursorY);
        SreButton rcBtn = SreButton.create(Component.literal("更新房间数"), b -> {
            int rc = Math.max(1, (int) Math.round(parseD(roomCountBox, m.roomCount)));
            MapEditorClient.send(new MapEditorActionC2SPayload(
                    ActionType.SET_ROOM_COUNT, "", "", "", 0, 0, 0, 0, 0, 0, 0f, 0f, rc));
        }).bounds(right.boxX() + half + 4, 0, right.boxW() - half - 4, 20).build();
        right.addWidget(rcBtn, right.boxX() + half + 4, right.cursorY);
        right.cursorY += 24;

        paneButtonPair(right,
                "设脚下为新锚点(不移点位)", () -> {
                    BlockPos bp = playerBlockPos();
                    confirm("将地图锚点原点更新为 " + bp.toShortString() + "（不移动现有点位坐标）？", () ->
                            MapEditorClient.send(new MapEditorActionC2SPayload(
                                    ActionType.SET_ORIGIN, "", "", "", bp.getX(), bp.getY(), bp.getZ(),
                                    0, 0, 0, 0f, 0f, 0)));
                },
                "整体平移点位到脚下", () -> {
                    BlockPos bp = playerBlockPos();
                    confirm("将所有区域与点位整体平移到新原点 " + bp.toShortString() + "？", () ->
                            MapEditorClient.send(new MapEditorActionC2SPayload(
                                    ActionType.SET_ORIGIN, "", "", "", bp.getX(), bp.getY(), bp.getZ(),
                                    0, 0, 0, 0f, 0f, 1)));
                });
        right.endCard();

        right.beginCard("会话保存与全部规则", SRETheme.GREEN);
        paneButtonPair(right,
                ui("save_apply"), () -> saveAction("apply"),
                ui("save_exit"), () -> saveAction("exit"));
        paneButton(right, "打开全部地图规则 (AreasSettings)", null, () ->
                Minecraft.getInstance().setScreen(new MapBuildHelperScreen(playerBlockPos(), 3)));
        right.endCard();
    }

    private void buildSelectedObjectCard(ScrollPane p, MapPackageManifest m,
            MapEditorNetwork.MapEditorStateS2CPayload st, String sel) {
        p.beginCard("选中对象 · " + MapEditorClient.friendlyObjectName(sel), SRETheme.TITLE);
        if (sel == null || sel.isBlank()) {
            p.text("请从左侧场景大纲选择一个区域或点位。", SRETheme.MUTED);
            p.endCard();
            return;
        }

        if (sel.startsWith("area:")) {
            AABB box = MapEditorClient.getAreaBox(m, sel);
            if (box == null) box = new AABB(0, 0, 0, 10, 10, 10);
            p.text("Min (X / Y / Z)", SRETheme.MUTED);
            inspX = makeBox(p.boxX(), 0, 10, 20, 20, fmt(box.minX), "Min X");
            inspY = makeBox(p.boxX(), 0, 10, 20, 20, fmt(box.minY), "Min Y");
            inspZ = makeBox(p.boxX(), 0, 10, 20, 20, fmt(box.minZ), "Min Z");
            paneTripleBoxes(p, inspX, inspY, inspZ);

            p.text("Max (X / Y / Z)", SRETheme.MUTED);
            inspX2 = makeBox(p.boxX(), 0, 10, 20, 20, fmt(box.maxX), "Max X");
            inspY2 = makeBox(p.boxX(), 0, 10, 20, 20, fmt(box.maxY), "Max Y");
            inspZ2 = makeBox(p.boxX(), 0, 10, 20, 20, fmt(box.maxZ), "Max Z");
            paneTripleBoxes(p, inspX2, inspY2, inspZ2);

            AABB finalBox = box;
            paneButtonPair(p,
                    "应用区域范围", () -> MapEditorClient.send(new MapEditorActionC2SPayload(
                            ActionType.SET_AREA, sel, "", "",
                            parseD(inspX, finalBox.minX), parseD(inspY, finalBox.minY), parseD(inspZ, finalBox.minZ),
                            parseD(inspX2, finalBox.maxX), parseD(inspY2, finalBox.maxY), parseD(inspZ2, finalBox.maxZ),
                            0f, 0f, 0)),
                    "3D 视口缩放", () -> {
                        MapEditorClient.setToolMode(MapEditorClient.ToolMode.GIZMO_RESIZE);
                        onClose();
                    });
            paneButtonPair(p,
                    "用方块选区 Pos1~Pos2 填入", () -> applyBlockSelectionToArea(sel, st),
                    "TP 到区域中心", () -> teleportToSelectedObject(m, sel));
        } else {
            Vec3 anchor = MapEditorClient.getObjectAnchor(m, sel);
            if (anchor == null) anchor = playerPos();
            p.text("坐标 (X / Y / Z)", SRETheme.MUTED);
            inspX = makeBox(p.boxX(), 0, 10, 20, 20, fmt(anchor.x), "X");
            inspY = makeBox(p.boxX(), 0, 10, 20, 20, fmt(anchor.y), "Y");
            inspZ = makeBox(p.boxX(), 0, 10, 20, 20, fmt(anchor.z), "Z");
            paneTripleBoxes(p, inspX, inspY, inspZ);

            if ("point:spectatorSpawn".equals(sel)) {
                p.text("朝向 (Yaw / Pitch)", SRETheme.MUTED);
                inspYaw = makeBox(p.boxX(), 0, 10, 20, 16, fmt(m.spectatorSpawnPos.yaw), "Yaw");
                inspPitch = makeBox(p.boxX(), 0, 10, 20, 16, fmt(m.spectatorSpawnPos.pitch), "Pitch");
                panePairBoxes(p, inspYaw, inspPitch);
            }
            if (sel.startsWith("task:")) {
                int idx = parseIdx(sel, "task:");
                if (idx >= 0 && idx < m.taskPoints.size()) {
                    var tp = m.taskPoints.get(idx);
                    inspTaskType = tp.taskType;
                    var meta = MapEditorClient.taskMeta(inspTaskType);
                    paneButton(p, "任务类型: " + meta.name() + " (" + inspTaskType + ") ▸", null, () -> {
                        int nextType = nextTaskType(inspTaskType);
                        MapEditorClient.setBrushTaskType(nextType);
                        MapEditorClient.send(new MapEditorActionC2SPayload(
                                ActionType.UPDATE_TASK, sel, tp.label, tp.minigameId,
                                tp.x, tp.y, tp.z, 0, 0, 0, 0f, 0f, nextType));
                    });
                    inspLabelBox = makeBox(p.boxX(), 0, p.boxW(), 20, 64, tp.label, "自定义任务备注名");
                    p.addWidget(inspLabelBox, p.boxX(), p.cursorY);
                    p.cursorY += 23;
                }
            }

            Vec3 finalAnchor = anchor;
            paneButtonPair(p,
                    "应用坐标", () -> {
                        double nx = parseD(inspX, finalAnchor.x);
                        double ny = parseD(inspY, finalAnchor.y);
                        double nz = parseD(inspZ, finalAnchor.z);
                        if ("point:spectatorSpawn".equals(sel) && inspYaw != null && inspPitch != null) {
                            MapEditorClient.send(new MapEditorActionC2SPayload(
                                    ActionType.SET_ORIENTED_POINT, sel, "", "",
                                    nx, ny, nz, 0, 0, 0, (float) parseD(inspYaw, 0), (float) parseD(inspPitch, 0), 0));
                        } else if (sel.startsWith("task:")) {
                            String lbl = inspLabelBox != null ? inspLabelBox.getValue().trim() : "";
                            MapEditorClient.send(new MapEditorActionC2SPayload(
                                    ActionType.UPDATE_TASK, sel, lbl, "", nx, ny, nz, 0, 0, 0, 0f, 0f, inspTaskType));
                        } else {
                            MapEditorClient.send(new MapEditorActionC2SPayload(
                                    ActionType.MOVE_POINT, sel, "", "", nx, ny, nz, 0, 0, 0, 0f, 0f, 0));
                        }
                    },
                    "3D 视口抓取", () -> {
                        onClose();
                        MapEditorClient.setToolMode(MapEditorClient.ToolMode.GIZMO_MOVE);
                        MapEditorClient.beginGrab(sel, MapEditorClient.GizmoHandle.NONE);
                    });

            if ("point:spectatorSpawn".equals(sel)) {
                paneButton(p, "对齐到当前玩家视角 (位置+朝向)", null, () -> {
                    var pl = Minecraft.getInstance().player;
                    if (pl != null) {
                        MapEditorClient.send(new MapEditorActionC2SPayload(
                                ActionType.SET_ORIENTED_POINT, sel, "", "",
                                pl.getX(), pl.getY(), pl.getZ(), 0, 0, 0, pl.getYRot(), pl.getXRot(), 0));
                    }
                });
            }
        }

        double step = MapEditorClient.snapStep();
        paneNudgeRow(p, step);
        paneButtonPair(p,
                "传送至此对象", () -> teleportToSelectedObject(m, sel),
                "移到玩家当前位置", () -> {
                    Vec3 pos = playerPos();
                    if (sel.startsWith("area:")) {
                        Vec3 c = MapEditorClient.getObjectAnchor(m, sel);
                        if (c != null) MapEditorClient.nudgeSelected(pos.x - c.x, pos.y - c.y, pos.z - c.z);
                    } else {
                        MapEditorClient.send(new MapEditorActionC2SPayload(
                                ActionType.MOVE_POINT, sel, "", "", pos.x, pos.y, pos.z, 0, 0, 0, 0f, 0f, 0));
                    }
                });
        if (sel.startsWith("room:") || sel.startsWith("task:") || sel.startsWith("waypoint:")) {
            paneButton(p, "删除此对象", null, () -> deleteSelectedObject(sel));
        }
        p.endCard();
    }

    // ------------------------ Mode 3: Block Selection & Batch Tools ------------------------

    private void buildBlocksComposite(ScrollPane center, ScrollPane right) {
        var st = MapEditorClient.state();
        var m = MapEditorClient.manifest();
        if (st == null || m == null) return;

        center.beginCard("选区与剪贴板仪表", SRETheme.GOLD);
        BlockPos p1 = st.selPos1(), p2 = st.selPos2();
        center.text("Pos1：" + (p1 == null ? "未设置" : p1.toShortString()), p1 == null ? SRETheme.MUTED : SRETheme.TEXT);
        center.text("Pos2：" + (p2 == null ? "未设置" : p2.toShortString()), p2 == null ? SRETheme.MUTED : SRETheme.TEXT);
        if (p1 != null && p2 != null) {
            int sx = Math.abs(p1.getX() - p2.getX()) + 1;
            int sy = Math.abs(p1.getY() - p2.getY()) + 1;
            int sz = Math.abs(p1.getZ() - p2.getZ()) + 1;
            long vol = (long) sx * sy * sz;
            center.text(String.format(Locale.ROOT, "选区尺寸：%d × %d × %d  （共 %d 格）", sx, sy, sz, vol),
                    vol > 65536 ? SRETheme.RED : SRETheme.GREEN);
        }
        center.text("地形原点：(" + st.origin().getX() + ", " + st.origin().getY() + ", " + st.origin().getZ()
                + ")  ·  包尺寸：" + m.blockSize.x + "×" + m.blockSize.y + "×" + m.blockSize.z, SRETheme.BODY);
        center.text("剪贴板：" + (st.hasClipboard()
                ? st.clipX() + "×" + st.clipY() + "×" + st.clipZ() : "空"), SRETheme.BLUE);
        center.endCard();

        center.beginCard("选区范围操作", SRETheme.BLUE);
        paneButtonPair(center,
                "设 Pos1 (脚下)", () -> MapEditorClient.sendBlockSelection(1, playerBlockPos()),
                "设 Pos2 (脚下)", () -> MapEditorClient.sendBlockSelection(2, playerBlockPos()));
        paneButtonPair(center,
                "复制选区到剪贴板", () -> MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.BLOCK_COPY)),
                "粘贴剪贴板到脚下", () -> {
                    BlockPos bp = playerBlockPos();
                    MapEditorClient.send(new MapEditorActionC2SPayload(
                            ActionType.BLOCK_PASTE, "", "", "", bp.getX(), bp.getY(), bp.getZ(), 0, 0, 0, 0f, 0f, 0));
                });
        paneButtonPair(center,
                "将选区设为打包/游玩范围", () -> MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.EXPAND_PASTE_BOUNDS)),
                "从 .sremap 还原方块", () -> confirm("从已保存的 .sremap 还原地形方块？未保存的方块修改将丢失。",
                        () -> MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.REVERT_BLOCKS))));
        center.endCard();

        // Right Pane: Fill, replace, pack
        String oldFill = fillBlockBox != null && !fillBlockBox.getValue().isBlank() ? fillBlockBox.getValue() : "minecraft:stone";
        String oldFrom = replaceFromBox != null && !replaceFromBox.getValue().isBlank() ? replaceFromBox.getValue() : "minecraft:stone";
        String oldTo = replaceToBox != null && !replaceToBox.getValue().isBlank() ? replaceToBox.getValue() : "minecraft:deepslate";

        right.beginCard("批量填充与预设", SRETheme.GOLD);
        fillBlockBox = makeBox(right.boxX(), 0, right.boxW(), 20, 128, oldFill, "填充方块 ID");
        right.addWidget(fillBlockBox, right.boxX(), right.cursorY);
        right.cursorY += 23;
        paneButtonQuad(right,
                "石头", () -> fillBlockBox.setValue("minecraft:stone"),
                "深板岩", () -> fillBlockBox.setValue("minecraft:deepslate"),
                "屏障", () -> fillBlockBox.setValue("minecraft:barrier"),
                "光源", () -> fillBlockBox.setValue("minecraft:light"));
        paneButtonPair(right,
                "填充选区 (可撤回)", () -> {
                    String spec = fillBlockBox.getValue().trim();
                    if (!spec.isEmpty()) MapEditorClient.send(new MapEditorActionC2SPayload(
                            ActionType.BLOCK_FILL, "", spec, "", 0, 0, 0, 0, 0, 0, 0f, 0f, 0));
                },
                "清空选区 (空气)", () -> confirm("将当前选区内的方块替换为空气？", () ->
                        MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.BLOCK_CLEAR))));
        right.endCard();

        right.beginCard("条件替换选区方块", SRETheme.AMBER);
        replaceFromBox = makeBox(right.boxX(), 0, 10, 20, 128, oldFrom, "源方块 ID");
        replaceToBox = makeBox(right.boxX(), 0, 10, 20, 128, oldTo, "替换为方块 ID");
        panePairBoxes(right, replaceFromBox, replaceToBox);
        paneButton(right, "替换选区方块 (支持撤回)", null, () -> {
            String from = replaceFromBox.getValue().trim();
            String to = replaceToBox.getValue().trim();
            if (!from.isEmpty() && !to.isEmpty()) MapEditorClient.send(new MapEditorActionC2SPayload(
                    ActionType.BLOCK_REPLACE, "", from, to, 0, 0, 0, 0, 0, 0, 0f, 0f, 0));
        });
        right.endCard();

        right.beginCard("保存打包输出", SRETheme.GREEN);
        paneButtonPair(right,
                "保存到本世界 .sremap", () -> saveAction(""),
                "保存并同步全局共享", () -> MapEditorClient.send(new MapEditorActionC2SPayload(
                        ActionType.SAVE_AND_PACK, st.mapId(), "", "", 0, 0, 0, 0, 0, 0, 0f, 0f, 1)));
        right.endCard();
    }

    // ======================== Actions & Helpers ========================

    private void tpMapRegion(String mapId, String regionKind) {
        sendPackage(new MapEditorActionC2SPayload(ActionType.TP_MAP_REGION, mapId, regionKind, "",
                0, 0, 0, 0, 0, 0, 0f, 0f, 0));
        if (!hasShiftDown()) {
            onClose();
        }
    }

    private void teleportToSelectedObject(MapPackageManifest m, String sel) {
        Vec3 target = MapEditorClient.getObjectAnchor(m, sel);
        if (target != null) {
            MapEditorClient.send(new MapEditorActionC2SPayload(
                    ActionType.TELEPORT_TO, sel, "", "", target.x, target.y + 1.0, target.z, 0, 0, 0, 0f, 0f, 0));
            if (!hasShiftDown()) onClose();
        }
    }

    private void applyBlockSelectionToArea(String sel, MapEditorNetwork.MapEditorStateS2CPayload st) {
        if (st.selPos1() == null || st.selPos2() == null) {
            MapEditorClient.showBanner("请先设置方块选区 Pos1 与 Pos2");
            return;
        }
        BlockPos p1 = st.selPos1(), p2 = st.selPos2();
        double minX = Math.min(p1.getX(), p2.getX());
        double minY = Math.min(p1.getY(), p2.getY());
        double minZ = Math.min(p1.getZ(), p2.getZ());
        double maxX = Math.max(p1.getX(), p2.getX());
        double maxY = Math.max(p1.getY(), p2.getY());
        double maxZ = Math.max(p1.getZ(), p2.getZ());
        MapEditorClient.send(new MapEditorActionC2SPayload(
                ActionType.SET_AREA, sel, "", "", minX, minY, minZ, maxX, maxY, maxZ, 0f, 0f, 0));
    }

    private void deleteSelectedObject(String sel) {
        if (sel.startsWith("room:")) {
            MapEditorClient.send(new MapEditorActionC2SPayload(
                    ActionType.REMOVE_ROOM, sel, "", "", 0, 0, 0, 0, 0, 0, 0f, 0f, parseIdx(sel, "room:")));
        } else if (sel.startsWith("task:")) {
            MapEditorClient.send(MapEditorActionC2SPayload.target(ActionType.REMOVE_TASK, sel));
        } else if (sel.startsWith("waypoint:")) {
            MapEditorClient.send(MapEditorActionC2SPayload.target(ActionType.REMOVE_WAYPOINT, sel));
        }
    }

    private void setOriginBoxes(BlockPos p) {
        if (originXBox != null) originXBox.setValue(String.valueOf(p.getX()));
        if (originYBox != null) originYBox.setValue(String.valueOf(p.getY()));
        if (originZBox != null) originZBox.setValue(String.valueOf(p.getZ()));
    }

    private static String ui(String key) {
        return Component.translatable("sre.map_editor.workbench." + key).getString();
    }

    private void saveAction(String action) {
        sendPackage(new MapEditorActionC2SPayload(ActionType.SAVE_AND_PACK, "", action, "", 0, 0, 0, 0, 0, 0, 0f, 0f, 0));
    }

    private void sendAt(ActionType action, String id) {
        final BlockPos origin;
        try {
            origin = new BlockPos(Integer.parseInt(originXBox.getValue().trim()),
                    Integer.parseInt(originYBox.getValue().trim()), Integer.parseInt(originZBox.getValue().trim()));
        } catch (NumberFormatException e) {
            MapEditorClient.showBanner(ui("invalid_coordinates"));
            return;
        }
        Runnable send = () -> sendPackage(new MapEditorActionC2SPayload(action, id, "paste", "",
                origin.getX(), origin.getY(), origin.getZ(), 0, 0, 0, 0f, 0f, 1));
        if (action == ActionType.LOAD_MAP_AT) confirm("在 " + origin.toShortString() + " 还原并应用 " + id + "？目标区域方块将被替换。", send);
        else send.run();
    }

    private String resolveImportTargetId() {
        String target = importTargetIdBox != null ? importTargetIdBox.getValue().trim() : "";
        if (!target.isEmpty()) return target;
        String file = importFileBox != null ? importFileBox.getValue().trim() : "";
        return stripMapExtension(file);
    }

    private static String stripMapExtension(String name) {
        String s = name == null ? "" : name.trim().replace('\\', '/');
        int slash = s.lastIndexOf('/');
        if (slash >= 0) s = s.substring(slash + 1);
        if (s.toLowerCase(Locale.ROOT).endsWith(".sremap")) return s.substring(0, s.length() - 7);
        if (s.toLowerCase(Locale.ROOT).endsWith(".json")) return s.substring(0, s.length() - 5);
        return s;
    }

    private void importPackage(boolean overwrite) {
        String file = importFileBox != null ? importFileBox.getValue().trim() : "";
        String id = resolveImportTargetId();
        if (file.isEmpty() || id.isEmpty()) {
            MapEditorClient.showBanner("请填写待导入文件名与目标地图 ID");
            return;
        }
        sendPackage(new MapEditorActionC2SPayload(ActionType.IMPORT_MAP, id, file, overwrite ? "force" : "",
                0, 0, 0, 0, 0, 0, 0f, 0f, 0));
    }

    private boolean packageExists(String id) {
        return MapEditorClient.mapList().stream().anyMatch(map -> map.id().equals(id))
                || MapEditorClient.isActive() && MapEditorClient.state().mapId().equals(id);
    }

    private void confirm(String message, Runnable confirmed) {
        Screen parent = this;
        Minecraft.getInstance().setScreen(new ConfirmScreen(accepted -> {
            Minecraft.getInstance().setScreen(parent);
            if (accepted && !isUiBusy()) confirmed.run();
        }, Component.literal("请确认"), Component.literal(message),
                Component.literal("确认"), Component.translatable("gui.cancel")));
    }

    private static String activeWorldMapId() {
        AreasWorldComponent areas = SREClient.areaComponent;
        return areas != null && areas.mapName != null ? areas.mapName : "";
    }

    // ======================== Pane Widget Helpers ========================

    private void paneButton(ScrollPane p, String label, String tooltip, Runnable action) {
        SreButton btn = SreButton.create(Component.literal(label), b -> action.run())
                .bounds(p.boxX(), 0, p.boxW(), ROW_H).build();
        if (tooltip != null && !tooltip.isEmpty()) btn.setTooltipText(Component.literal(tooltip));
        p.addWidget(btn, p.boxX(), p.cursorY);
        p.cursorY += ROW_H + 3;
    }

    private void paneButtonPair(ScrollPane p, String l1, Runnable a1, String l2, Runnable a2) {
        int bw = Math.max(1, (p.boxW() - 4) / 2);
        SreButton b1 = SreButton.create(Component.literal(l1), b -> a1.run())
                .bounds(p.boxX(), 0, bw, ROW_H).build();
        SreButton b2 = SreButton.create(Component.literal(l2), b -> a2.run())
                .bounds(p.boxX() + bw + 4, 0, p.boxW() - bw - 4, ROW_H).build();
        p.addWidget(b1, p.boxX(), p.cursorY);
        p.addWidget(b2, p.boxX() + bw + 4, p.cursorY);
        p.cursorY += ROW_H + 3;
    }

    private void paneButtonTriple(ScrollPane p, String l1, Runnable a1, String l2, Runnable a2, String l3, Runnable a3) {
        int gap = 3;
        int bw = Math.max(1, (p.boxW() - gap * 2) / 3);
        SreButton b1 = SreButton.create(Component.literal(l1), b -> a1.run())
                .bounds(p.boxX(), 0, bw, ROW_H).build();
        p.addWidget(b1, p.boxX(), p.cursorY);
        if (a2 != null) {
            SreButton b2 = SreButton.create(Component.literal(l2), b -> a2.run())
                    .bounds(p.boxX() + bw + gap, 0, bw, ROW_H).build();
            p.addWidget(b2, p.boxX() + bw + gap, p.cursorY);
        }
        if (a3 != null) {
            SreButton b3 = SreButton.create(Component.literal(l3), b -> a3.run())
                    .bounds(p.boxX() + (bw + gap) * 2, 0, p.boxW() - (bw + gap) * 2, ROW_H).build();
            p.addWidget(b3, p.boxX() + (bw + gap) * 2, p.cursorY);
        }
        p.cursorY += ROW_H + 3;
    }

    private void paneButtonQuad(ScrollPane p, String l1, Runnable a1, String l2, Runnable a2,
            String l3, Runnable a3, String l4, Runnable a4) {
        int gap = 3;
        int bw = Math.max(1, (p.boxW() - gap * 3) / 4);
        String[] labels = {l1, l2, l3, l4};
        Runnable[] actions = {a1, a2, a3, a4};
        int cx = p.boxX();
        for (int i = 0; i < 4; i++) {
            int aw = (i == 3) ? (p.boxX() + p.boxW() - cx) : bw;
            final Runnable act = actions[i];
            SreButton btn = SreButton.create(Component.literal(labels[i]), b -> act.run())
                    .bounds(cx, 0, aw, 18).build();
            p.addWidget(btn, cx, p.cursorY);
            cx += aw + gap;
        }
        p.cursorY += 21;
    }

    private void panePairBoxes(ScrollPane p, EditBox b1, EditBox b2) {
        int bw = Math.max(1, (p.boxW() - 4) / 2);
        b1.setWidth(bw);
        b2.setWidth(p.boxW() - bw - 4);
        p.addWidget(b1, p.boxX(), p.cursorY);
        p.addWidget(b2, p.boxX() + bw + 4, p.cursorY);
        p.cursorY += 23;
    }

    private void paneTripleBoxes(ScrollPane p, EditBox b1, EditBox b2, EditBox b3) {
        int bw = Math.max(1, (p.boxW() - 8) / 3);
        b1.setWidth(bw);
        b2.setWidth(bw);
        b3.setWidth(Math.max(1, p.boxW() - (bw + 4) * 2));
        p.addWidget(b1, p.boxX(), p.cursorY);
        p.addWidget(b2, p.boxX() + bw + 4, p.cursorY);
        p.addWidget(b3, p.boxX() + (bw + 4) * 2, p.cursorY);
        p.cursorY += 23;
    }

    private void paneNudgeRow(ScrollPane p, double step) {
        int gap = 2;
        int sw = Math.max(1, (p.boxW() - gap * 5) / 6);
        String[] labels = {"-X", "+X", "-Y", "+Y", "-Z", "+Z"};
        double[][] deltas = {
                {-step, 0, 0}, {step, 0, 0},
                {0, -step, 0}, {0, step, 0},
                {0, 0, -step}, {0, 0, step}
        };
        int cx = p.boxX();
        for (int i = 0; i < 6; i++) {
            int aw = (i == 5) ? (p.boxX() + p.boxW() - cx) : sw;
            double[] d = deltas[i];
            SreButton btn = SreButton.create(Component.literal(labels[i]),
                    b -> MapEditorClient.nudgeSelected(d[0], d[1], d[2])).bounds(cx, 0, aw, 18).build();
            p.addWidget(btn, cx, p.cursorY);
            cx += aw + gap;
        }
        p.cursorY += 21;
    }

    // ======================== Rendering, Input & Shortcuts ========================

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        if (pendingRebuild) {
            pendingRebuild = false;
            pendingLeftRebuild = false;
            init(minecraft, width, height);
        } else if (pendingLeftRebuild) {
            pendingLeftRebuild = false;
            rebuildLeftOnly();
        }

        int maskAlpha = backdropTranslucent ? 0x55 : 0xD8;
        g.fill(0, 0, width, height, SRETheme.withAlpha(SRETheme.BLACK, maskAlpha));
        int panelAlpha = backdropTranslucent ? 0xA8 : 0xF2;
        UiSurface.card(g, panelX, panelY, panelW, panelH,
                SRETheme.withAlpha(SRETheme.SURFACE_TOP, panelAlpha), SRETheme.BORDER, UiSurface.RADIUS_CARD);

        // 顶部指挥栏文字与状态徽标
        int tx = panelX + PAD;
        int ty = headerY + 6;
        g.drawString(font, "✦ 地图工作台", tx, ty, SRETheme.TITLE, false);
        tx += font.width("✦ 地图工作台") + 10;

        String liveId = activeWorldMapId();
        String liveBadge = "对局:" + (liveId.isEmpty() ? "未加载" : liveId);
        g.drawString(font, liveBadge, tx, ty, liveId.isEmpty() ? SRETheme.MUTED : SRETheme.BLUE, false);
        tx += font.width(liveBadge) + 10;

        if (MapEditorClient.isActive()) {
            var st = MapEditorClient.state();
            boolean dirty = st.dirtyMeta() || st.dirtyBlocks();
            String editBadge = "编辑:" + st.mapId() + (dirty ? " ●未保存" : " ✓");
            int maxAvail = Math.max(0, (panelX + panelW - 290) - tx);
            if (maxAvail > 24) {
                g.drawString(font, font.plainSubstrByWidth(editBadge, maxAvail), tx, ty,
                        dirty ? SRETheme.AMBER : SRETheme.GREEN, false);
            }
        }
        UiSurface.divider(g, panelX + PAD, bodyTop - 3, panelW - PAD * 2);

        // 非滚动固定控件（顶栏、页签、搜索框、筛选按钮）
        for (var child : children()) {
            if (child instanceof AbstractWidget widget && !isPaneWidget(widget)) {
                widget.render(g, mouseX, mouseY, partial);
            }
        }

        if (leftPane != null) leftPane.render(g, mouseX, mouseY, partial);
        if (centerPane != null) centerPane.render(g, mouseX, mouseY, partial);
        if (rightPane != null) rightPane.render(g, mouseX, mouseY, partial);

        // 底部状态栏与快捷键提示
        UiSurface.divider(g, panelX + PAD, footerY - 2, panelW - PAD * 2);
        BlockPos bp = playerBlockPos();
        String rightHint = String.format(Locale.ROOT, "位置(%d,%d,%d)  Ctrl+S保存 · F传送 · Del删 · Shift+点保持开启",
                bp.getX(), bp.getY(), bp.getZ());
        int hintW = font.width(rightHint);
        int hintX = panelX + panelW - PAD - hintW;
        if (hintX > panelX + panelW / 2 - 40) {
            g.drawString(font, rightHint, hintX, footerY + 5, SRETheme.MUTED, false);
        }

        String banner = MapEditorClient.statusBanner();
        String stateStatus = MapEditorClient.state() != null ? MapEditorClient.state().statusMessage() : "";
        String visibleStatus = isUiBusy() ? "处理中… " + (stateStatus.isBlank() ? banner : stateStatus)
                : (!banner.isBlank() ? banner : stateStatus);
        if (!visibleStatus.isBlank()) {
            int maxStatusW = Math.max(40, hintX - (panelX + PAD) - 10);
            g.drawString(font, font.plainSubstrByWidth(visibleStatus, maxStatusW),
                    panelX + PAD, footerY + 5, isUiBusy() ? SRETheme.AMBER : SRETheme.GOLD, false);
        }
    }

    private boolean isPaneWidget(AbstractWidget widget) {
        return (leftPane != null && leftPane.owns(widget))
                || (centerPane != null && centerPane.owns(widget))
                || (rightPane != null && rightPane.owns(widget));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double hx, double vy) {
        if (leftPane != null && leftPane.onMouseScrolled(mx, my, vy)) return true;
        if (centerPane != null && centerPane.onMouseScrolled(mx, my, vy)) return true;
        if (rightPane != null && rightPane.onMouseScrolled(mx, my, vy)) return true;
        return super.mouseScrolled(mx, my, hx, vy);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (leftPane != null && leftPane.onMouseClicked(mx, my)) return true;
        if (centerPane != null && centerPane.onMouseClicked(mx, my)) return true;
        if (rightPane != null && rightPane.onMouseClicked(mx, my)) return true;

        if (leftPane != null && leftPane.blocksWidgetAt(mx, my)) return false;
        if (centerPane != null && centerPane.blocksWidgetAt(mx, my)) return false;
        if (rightPane != null && rightPane.blocksWidgetAt(mx, my)) return false;
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (button == 0) {
            if (leftPane != null && leftPane.onMouseDragged(my)) return true;
            if (centerPane != null && centerPane.onMouseDragged(my)) return true;
            if (rightPane != null && rightPane.onMouseDragged(my)) return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (leftPane != null) leftPane.dragging = false;
        if (centerPane != null) centerPane.dragging = false;
        if (rightPane != null) rightPane.dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean ctrl = hasControlDown();
        if (ctrl && keyCode == GLFW.GLFW_KEY_S) {
            if (MapEditorClient.isActive()) {
                saveAction("");
                return true;
            }
        }
        if (getFocused() instanceof EditBox) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                setFocused(null);
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (ctrl && keyCode == GLFW.GLFW_KEY_Z) {
            if (MapEditorClient.isActive()) {
                MapEditorClient.send(MapEditorActionC2SPayload.simple(hasShiftDown() ? ActionType.REDO : ActionType.UNDO));
                return true;
            }
        }
        if (ctrl && keyCode == GLFW.GLFW_KEY_Y) {
            if (MapEditorClient.isActive()) {
                MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.REDO));
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_F) {
            if (leftTab == LeftTab.OUTLINER && MapEditorClient.isActive() && MapEditorClient.manifest() != null) {
                teleportToSelectedObject(MapEditorClient.manifest(), MapEditorClient.selectedId());
                return true;
            }
            if (leftTab == LeftTab.PACKAGES && !creatingPackage && !selectedMapPackageId.isBlank()) {
                tpMapRegion(selectedMapPackageId, "auto");
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_DELETE && leftTab == LeftTab.OUTLINER && MapEditorClient.isActive()) {
            String sel = MapEditorClient.selectedId();
            if (sel != null && (sel.startsWith("room:") || sel.startsWith("task:") || sel.startsWith("waypoint:"))) {
                deleteSelectedObject(sel);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ======================== ScrollPane Container ========================

    private final class ScrollPane {
        final int x, y, w, h;
        final int contentX, contentW, sbX, sbY, sbH;
        int scroll = 0;
        int cursorY = 6;
        int contentH = 0;
        boolean dragging = false;
        int dragOffset = 0;

        private boolean inCard = false;
        private int cardStartY = -1;

        final List<ScrollEntry> widgets = new ArrayList<>();
        final List<TextLine> lines = new ArrayList<>();
        final List<CardBox> cards = new ArrayList<>();
        final List<Integer> dividers = new ArrayList<>();

        ScrollPane(int x, int y, int w, int h) {
            this.x = x;
            this.y = y;
            this.w = Math.max(40, w);
            this.h = Math.max(40, h);
            this.contentX = x + 6;
            this.contentW = Math.max(20, this.w - 10 - SCROLL_GUTTER);
            this.sbX = x + this.w - UiSurface.SCROLL_WIDTH - 4;
            this.sbY = y + 4;
            this.sbH = Math.max(20, this.h - 8);
        }

        int boxX() { return inCard ? contentX + 6 : contentX; }
        int boxW() { return inCard ? Math.max(16, contentW - 12) : contentW; }

        void beginCard(String title, int titleColor) {
            if (inCard) endCard();
            inCard = true;
            cardStartY = cursorY;
            cursorY += 6;
            if (title != null && !title.isEmpty()) {
                text(title, titleColor);
                cursorY += 2;
            }
        }

        void endCard() {
            if (!inCard) return;
            inCard = false;
            cursorY += 4;
            cards.add(new CardBox(contentX, cardStartY, contentW, cursorY - cardStartY));
            cardStartY = -1;
            cursorY += 6;
        }

        void text(String s, int color) {
            for (FormattedCharSequence seq : font.split(Component.literal(s), Math.max(16, boxW()))) {
                lines.add(new TextLine(seq, boxX(), cursorY, color));
                cursorY += font.lineHeight + 1;
            }
            cursorY += 1;
        }

        void divider() {
            dividers.add(cursorY + 2);
            cursorY += 6;
        }

        void gap(int px) {
            cursorY += px;
        }

        void addWidget(AbstractWidget widget, int absX, int relY) {
            widget.setX(absX);
            widgets.add(new ScrollEntry(widget, relY));
            addRenderableWidget(widget);
        }

        void clearFromScreen(java.util.function.Consumer<AbstractWidget> remover) {
            for (ScrollEntry e : widgets) {
                remover.accept(e.widget);
            }
            widgets.clear();
            lines.clear();
            cards.clear();
            dividers.clear();
            cursorY = 6;
            inCard = false;
            cardStartY = -1;
        }

        boolean owns(AbstractWidget widget) {
            for (ScrollEntry e : widgets) {
                if (e.widget == widget) return true;
            }
            return false;
        }

        int maxScroll() {
            return EditorLayout.maxScroll(contentH, h);
        }

        void layout() {
            contentH = Math.max(0, cursorY + 4);
            scroll = Mth.clamp(scroll, 0, maxScroll());
            for (ScrollEntry entry : widgets) {
                entry.widget.setY(y + entry.relY - scroll);
            }
        }

        boolean contains(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }

        boolean blocksWidgetAt(double mx, double my) {
            if (contains(mx, my)) return false;
            for (ScrollEntry entry : widgets) {
                if (entry.widget.isMouseOver(mx, my)) return true;
            }
            return false;
        }

        boolean onMouseScrolled(double mx, double my, double vy) {
            if (!contains(mx, my) || maxScroll() <= 0) return false;
            scroll = Mth.clamp(scroll - (int) (vy * 24), 0, maxScroll());
            layout();
            return true;
        }

        boolean onMouseClicked(double mx, double my) {
            int max = maxScroll();
            if (max > 0 && mx >= sbX - 2 && mx <= sbX + UiSurface.SCROLL_WIDTH + 2 && my >= sbY && my <= sbY + sbH) {
                int th = EditorLayout.thumbHeight(sbH, max);
                int ty = EditorLayout.thumbY(sbY, sbH, th, scroll, max);
                if (my >= ty && my <= ty + th) {
                    dragging = true;
                    dragOffset = (int) my - ty;
                } else {
                    float ratio = (float) (my - sbY - th / 2.0) / Math.max(1, sbH - th);
                    scroll = Mth.clamp(Math.round(ratio * max), 0, max);
                    layout();
                    dragging = true;
                    dragOffset = th / 2;
                }
                return true;
            }
            return false;
        }

        boolean onMouseDragged(double my) {
            if (!dragging) return false;
            int max = maxScroll();
            int th = EditorLayout.thumbHeight(sbH, max);
            int track = Math.max(1, sbH - th);
            float ratio = (float) (my - dragOffset - sbY) / track;
            scroll = Mth.clamp(Math.round(ratio * max), 0, max);
            layout();
            return true;
        }

        void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            int paneAlpha = backdropTranslucent ? 0x88 : 0xFF;
            int cardAlpha = backdropTranslucent ? 0xA8 : 0xFF;
            UiSurface.card(g, x, y, w, h,
                    SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM_ALT, paneAlpha), SRETheme.CARD_BORDER, UiSurface.RADIUS_CARD);

            g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
            for (CardBox c : cards) {
                int cy = y + c.relY - scroll;
                if (cy + c.h > y && cy < y + h) {
                    UiSurface.card(g, c.x, cy, c.w, c.h,
                            SRETheme.withAlpha(SRETheme.CARD_BG, cardAlpha), SRETheme.COPPER_DIM, UiSurface.RADIUS_ROW);
                }
            }
            for (int divRelY : dividers) {
                int dy = y + divRelY - scroll;
                if (dy >= y && dy <= y + h) {
                    UiSurface.divider(g, contentX + 4, dy, contentW - 8);
                }
            }
            for (TextLine line : lines) {
                int ly = y + line.relY - scroll;
                if (ly + font.lineHeight > y + 1 && ly < y + h - 1) {
                    g.drawString(font, line.seq, line.x, ly, line.color, false);
                }
            }
            for (ScrollEntry entry : widgets) {
                if (entry.widget.getY() + entry.widget.getHeight() > y + 1 && entry.widget.getY() < y + h - 1) {
                    entry.widget.render(g, mouseX, mouseY, partial);
                }
            }
            g.disableScissor();

            int max = maxScroll();
            if (max > 0) {
                int th = EditorLayout.thumbHeight(sbH, max);
                int ty = EditorLayout.thumbY(sbY, sbH, th, scroll, max);
                boolean hoverSb = mouseX >= sbX - 2 && mouseX <= sbX + UiSurface.SCROLL_WIDTH + 2
                        && mouseY >= sbY && mouseY <= sbY + sbH;
                UiSurface.scrollbar(g, sbX, sbY, sbH, ty, th, hoverSb || dragging);
            }
        }
    }

    // ======================== Small Utilities ========================

    private EditBox makeBox(int x, int y, int w, int h, int maxLen, String value, String hint) {
        EditBox box = new EditBox(font, x, y, Math.max(16, w), h, Component.empty());
        box.setMaxLength(maxLen);
        box.setValue(value == null ? "" : value);
        box.setHint(SREPanelStyle.hint(Component.literal(hint)));
        return box;
    }

    private static double parseD(EditBox box, double fallback) {
        if (box == null) return fallback;
        try {
            return Double.parseDouble(box.getValue().trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static int parseIdx(String id, String prefix) {
        try {
            return Integer.parseInt(id.substring(prefix.length()));
        } catch (Exception ignored) {
            return -1;
        }
    }

    private static int nextTaskType(int current) {
        var list = MapEditorClient.TASK_TYPES;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id() == current) {
                return list.get((i + 1) % list.size()).id();
            }
        }
        return list.getFirst().id();
    }

    private static String fmt(double v) {
        if (v == Math.floor(v) && Math.abs(v) < 1e9) return String.valueOf((long) v);
        return String.format(Locale.ROOT, "%.2f", v);
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.ROOT, "%.2f MB", bytes / (1024.0 * 1024.0));
    }

    private static Vec3 playerPos() {
        var p = Minecraft.getInstance().player;
        return p != null ? p.position() : Vec3.ZERO;
    }

    private static BlockPos playerBlockPos() {
        var p = Minecraft.getInstance().player;
        return p != null ? p.blockPosition() : BlockPos.ZERO;
    }
}
