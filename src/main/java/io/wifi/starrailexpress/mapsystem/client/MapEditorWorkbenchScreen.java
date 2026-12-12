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

import io.wifi.starrailexpress.client.api.InvNoMoveScreen;
import io.wifi.starrailexpress.client.gui.SREPanelStyle;
import io.wifi.starrailexpress.client.gui.screen.map_dev.MapBuildHelperScreen;
import io.wifi.starrailexpress.client.gui.widget.SreButton;
import io.wifi.starrailexpress.client.gui.widget.SreTabButton;
import io.wifi.starrailexpress.client.ui.SRETheme;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Blender / Unity 风格地图编辑工作台界面：
 * <ul>
 *   <li>顶部工具栏：工具切换、轴向锁定、网格吸附、Undo/Redo、一键打包保存 {@code .sremap}、退出编辑；</li>
 *   <li>左侧大纲栏：场景对象树（区域 / 出生点 / 房间 / 任务点 / 路径点）、方块区域工具、地图包管理（支持指定坐标加载、导入/导出、旧图迁移）；</li>
 *   <li>右侧属性检查器：精确数值坐标编辑、步进微调、3D 视口直接抓取（Grab）、传送、增删以及一键直达全部地图规则（{@code AreasSettings}）。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public class MapEditorWorkbenchScreen extends Screen implements InvNoMoveScreen {
    private static final int PAD = 8;
    private static final int GAP = 6;
    private static final int ROW_H = 20;

    private enum LeftTab {
        OUTLINER("场景大纲"),
        BLOCKS("方块工具"),
        PACKAGES("地图包");

        final String title;
        LeftTab(String title) { this.title = title; }
    }

    private LeftTab leftTab = MapEditorClient.isActive() ? LeftTab.OUTLINER : LeftTab.PACKAGES;
    private boolean pendingRebuild = false;

    private int panelX, panelY, panelW, panelH;
    private int leftX, leftW, rightX, rightW, bodyTop, bodyH;

    private int leftScroll = 0;
    private int leftContentH = 0;
    private final List<ScrollEntry> leftEntries = new ArrayList<>();

    private String selectedMapPackageId = MapEditorClient.isActive() ? MapEditorClient.state().mapId() : "";
    private final List<ScrollEntry> inspectorEntries = new ArrayList<>();
    private final List<InspectorLine> inspectorLines = new ArrayList<>();
    private record InspectorLine(FormattedCharSequence text, int y, int color) {}
    private int inspectorScroll, inspectorEnd;
    private boolean scrollInspector;
    private String draftTarget, awaitingEditId;
    private BlockPos draftDefault;
    private long waitingUntil;
    private boolean packageRequestPending;
    private EditBox originXBox, originYBox, originZBox, mapIdInputBox, importFileBox;
    private EditBox fillBlockBox, replaceFromBox, replaceToBox;
    private EditBox inspX, inspY, inspZ, inspX2, inspY2, inspZ2, inspYaw, inspPitch, inspLabelBox;
    private int inspTaskType = 1;

    private record ScrollEntry(AbstractWidget widget, int relY) {
    }

    public MapEditorWorkbenchScreen() {
        super(Component.translatable("sre.map_editor.workbench.title"));
    }
    public void onDataUpdated() {
        packageRequestPending = false;
        waitingUntil = 0;
        if (awaitingEditId != null && MapEditorClient.isActive()
                && awaitingEditId.equals(MapEditorClient.state().mapId())) {
            leftTab = LeftTab.OUTLINER;
            awaitingEditId = null;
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
        clearWidgets();
        leftEntries.clear();
        inspectorEntries.clear();
        inspectorLines.clear();

        panelW = Math.min(Math.max(1, width), Mth.clamp((int) (width * 0.92F), 360, 740));
        panelH = Math.min(Math.max(1, height), Mth.clamp((int) (height * 0.86F), 250, 440));
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        boolean active = MapEditorClient.isActive();
        if (!active && leftTab != LeftTab.PACKAGES) {
            leftTab = LeftTab.PACKAGES;
        }

        int topBarY = panelY + 22;
        int toolbarBottom = topBarY;
        if (active) {
            buildTopToolbar(topBarY);
            toolbarBottom = topBarY + 46;
        }

        int tabY = toolbarBottom + 4;
        int tabX = panelX + PAD;
        for (LeftTab tab : LeftTab.values()) {
            if (!active && tab != LeftTab.PACKAGES) continue;
            int tw = Mth.clamp(font.width(tab.title) + 18, 56, 110);
            addRenderableWidget(new SreTabButton(font, tabX, tabY, tw, Component.literal(tab.title),
                    leftTab == tab, () -> {
                        if (leftTab != tab) {
                            leftTab = tab;
                            leftScroll = 0;
                            inspectorScroll = 0;
                            requestRebuild();
                        }
                    }));
            tabX += tw + 4;
        }

        bodyTop = tabY + 24;
        bodyH = Math.max(1, panelY + panelH - PAD - bodyTop);
        int innerWidth = Math.max(2, panelW - PAD * 2 - GAP);
        leftX = panelX + PAD;
        leftW = Mth.clamp((int) (innerWidth * 0.37F), 1, innerWidth - 1);
        rightX = leftX + leftW + GAP;
        rightW = Math.max(1, panelX + panelW - PAD - rightX);

        switch (leftTab) {
            case OUTLINER -> buildOutliner();
            case BLOCKS -> buildBlockToolsLeft();
            case PACKAGES -> buildPackagesLeft();
        }
        scrollInspector = leftTab == LeftTab.PACKAGES || MapEditorClient.pendingConflict() != null;
        int firstInspectorWidget = children().size();
        inspectorEnd = inspectorTop();
        buildInspectorRight();
        if (scrollInspector) {
            for (var child : children().subList(firstInspectorWidget, children().size())) {
                if (child instanceof AbstractWidget widget) {
                    inspectorEntries.add(new ScrollEntry(widget, widget.getY() - inspectorTop()));
                    inspectorEnd = Math.max(inspectorEnd, widget.getY() + widget.getHeight());
                }
            }
            layoutInspector();
        }
        clampLeftScroll();
    }

    private void buildTopToolbar(int y) {
        int x = panelX + PAD;
        int availW = panelW - PAD * 2;

        // Row 1: 6 工具切换
        MapEditorClient.ToolMode[] tools = MapEditorClient.ToolMode.values();
        int toolW = Math.max(1, (availW - (tools.length - 1) * 3) / tools.length);
        for (MapEditorClient.ToolMode mode : tools) {
            String lbl = (MapEditorClient.toolMode() == mode ? "▶ " : "") + mode.fallbackName;
            addRenderableWidget(SreButton.create(Component.literal(lbl), b -> {
                MapEditorClient.setToolMode(mode);
                requestRebuild();
            }).bounds(x, y, toolW, 20).build());
            x += toolW + 3;
        }

        // Row 2: 轴向 / 吸附 / 撤回 / 重做 / 保存打包 / 退出
        int y2 = y + 23;
        int bx = panelX + PAD;
        var st = MapEditorClient.state();
        int bw6 = Math.max(1, (availW - 5 * 3) / 6);
        addRenderableWidget(SreButton.create(Component.literal("轴:" + MapEditorClient.axisLock().label), b -> {
            MapEditorClient.setAxisLock(MapEditorClient.axisLock().next());
            requestRebuild();
        }).bounds(bx, y2, bw6, 20).build());
        bx += bw6 + 3;

        addRenderableWidget(SreButton.create(Component.literal("吸附:" + MapEditorClient.snapStep()), b -> {
            MapEditorClient.cycleSnapStep();
            requestRebuild();
        }).bounds(bx, y2, bw6, 20).build());
        bx += bw6 + 3;

        addRenderableWidget(SreButton.create(Component.literal("撤回(" + (st != null ? st.undoCount() : 0) + ")"), b ->
                MapEditorClient.send(MapEditorNetwork.MapEditorActionC2SPayload.simple(MapEditorNetwork.ActionType.UNDO)))
                .bounds(bx, y2, bw6, 20).build());
        bx += bw6 + 3;

        addRenderableWidget(SreButton.create(Component.literal("重做(" + (st != null ? st.redoCount() : 0) + ")"), b ->
                MapEditorClient.send(MapEditorNetwork.MapEditorActionC2SPayload.simple(MapEditorNetwork.ActionType.REDO)))
                .bounds(bx, y2, bw6, 20).build());
        bx += bw6 + 3;

        addRenderableWidget(SreButton.create(Component.literal("保存打包"), b ->
                MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                        MapEditorNetwork.ActionType.SAVE_AND_PACK, st != null ? st.mapId() : "", "", "",
                        0, 0, 0, 0, 0, 0, 0f, 0f, 0)))
                .bounds(bx, y2, bw6, 20).build());
        bx += bw6 + 3;

        addRenderableWidget(SreButton.create(Component.literal("退出编辑"), b ->
                MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                        MapEditorNetwork.ActionType.STOP_EDIT, "", "", "",
                        0, 0, 0, 0, 0, 0, 0f, 0f, 1)))
                .bounds(bx, y2, panelX + panelW - PAD - bx, 20).build());
    }

    // ======================== Left Pane: Outliner ========================

    private void buildOutliner() {
        MapPackageManifest m = MapEditorClient.manifest();
        if (m == null) return;
        int y = 0;
        int w = leftW - 10;
        String sel = MapEditorClient.selectedId();

        y = addOutlinerItem(y, w, "area:playArea", "[区域] 游玩区 playArea", sel);
        y = addOutlinerItem(y, w, "area:resetPasteArea", "[区域] 打包/还原区", sel);
        y = addOutlinerItem(y, w, "area:sceneArea", "[区域] 移动场景区", sel);
        y = addOutlinerItem(y, w, "area:meetingChairScanBox", "[区域] 会议座椅范围", sel);

        y += 4;
        y = addOutlinerItem(y, w, "point:spectatorSpawn", "[点位] 旁观者出生点", sel);
        y = addOutlinerItem(y, w, "point:meeting", "[点位] 会议集合点", sel);
        y = addOutlinerItem(y, w, "point:halloweenNpc", "[点位] 活动 NPC 点", sel);

        y += 4;
        y = addLeftButton(y, w, "+ 在当前位置添加房间", () -> {
            Vec3 p = playerPos();
            MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                    MapEditorNetwork.ActionType.ADD_ROOM, "", "", "", p.x, p.y, p.z, 0, 0, 0, 0f, 0f, 0));
        });
        for (Integer rid : m.roomPositions.keySet()) {
            y = addOutlinerItem(y, w, "room:" + rid, "[房间] Room #" + rid, sel);
        }

        y += 4;
        y = addLeftButton(y, w, "+ 添加任务点 (脚下)", () -> {
            BlockPos bp = playerBlockPos();
            MapEditorClient.sendAddTask(bp, MapEditorClient.brushTaskType(), "");
        });
        y = addLeftButton(y, w, "↻ 重新扫描方块任务", () ->
                MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                        MapEditorNetwork.ActionType.RESCAN_TASKS, "", "", "", 0, 0, 0, 0, 0, 0, 0f, 0f, 1)));
        int maxShownTasks = Math.min(m.taskPoints.size(), 60);
        for (int i = 0; i < maxShownTasks; i++) {
            var tp = m.taskPoints.get(i);
            String label = "[任务] " + MapEditorClient.taskMeta(tp.taskType).name() + (tp.custom ? "*" : "") + " #" + i;
            y = addOutlinerItem(y, w, "task:" + i, label, sel);
        }

        y += 4;
        y = addLeftButton(y, w, "+ 添加地图路径点", () -> {
            BlockPos bp = playerBlockPos();
            MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                    MapEditorNetwork.ActionType.ADD_WAYPOINT, "", "标点" + (m.waypoints.size() + 1), "",
                    bp.getX(), bp.getY(), bp.getZ(), 0, 0, 0, 0f, 0f, 0xFFD4AF37));
        });
        for (int i = 0; i < m.waypoints.size(); i++) {
            var wp = m.waypoints.get(i);
            y = addOutlinerItem(y, w, "waypoint:" + i, "[标点] " + wp.name, sel);
        }

        leftContentH = y + 4;
    }

    private int addOutlinerItem(int relY, int w, String id, String label, String selectedId) {
        String text = id.equals(selectedId) ? ("● " + label) : label;
        return addLeftButton(relY, w, text, () ->
                MapEditorClient.send(MapEditorNetwork.MapEditorActionC2SPayload.target(
                        MapEditorNetwork.ActionType.SELECT, id)));
    }

    private int addLeftButton(int relY, int w, String text, Runnable action) {
        SreButton btn = SreButton.create(Component.literal(text), b -> action.run())
                .bounds(leftX + 2, bodyTop + relY, w, ROW_H).build();
        leftEntries.add(new ScrollEntry(btn, relY));
        addRenderableWidget(btn);
        return relY + ROW_H + 3;
    }

    // ======================== Left Pane: Block Tools ========================

    private void buildBlockToolsLeft() {
        int y = 0;
        int w = leftW - 10;

        y = addLeftButton(y, w, "设选区 Pos1 (脚下)", () -> MapEditorClient.sendBlockSelection(1, playerBlockPos()));
        y = addLeftButton(y, w, "设选区 Pos2 (脚下)", () -> MapEditorClient.sendBlockSelection(2, playerBlockPos()));
        y = addLeftButton(y, w, "切换为方块选区工具", () -> {
            MapEditorClient.setToolMode(MapEditorClient.ToolMode.BLOCK_SELECT);
            onClose();
        });
        y = addLeftButton(y, w, "自由建造方块模式", () -> {
            MapEditorClient.setToolMode(MapEditorClient.ToolMode.FREE_BUILD);
            onClose();
        });
        y += 6;
        y = addLeftButton(y, w, "复制选区到剪贴板", () ->
                MapEditorClient.send(MapEditorNetwork.MapEditorActionC2SPayload.simple(MapEditorNetwork.ActionType.BLOCK_COPY)));
        y = addLeftButton(y, w, "粘贴剪贴板到脚下", () -> {
            BlockPos bp = playerBlockPos();
            MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                    MapEditorNetwork.ActionType.BLOCK_PASTE, "", "", "",
                    bp.getX(), bp.getY(), bp.getZ(), 0, 0, 0, 0f, 0f, 0));
        });
        y = addLeftButton(y, w, "清空选区 (空气)", () -> confirm("将当前选区内的方块替换为空气？", () ->
                MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.BLOCK_CLEAR))));
        y += 6;
        y = addLeftButton(y, w, "将选区设为打包/游玩范围", () ->
                MapEditorClient.send(MapEditorNetwork.MapEditorActionC2SPayload.simple(MapEditorNetwork.ActionType.EXPAND_PASTE_BOUNDS)));
        y = addLeftButton(y, w, "从 .sremap 还原方块", () ->
                MapEditorClient.send(MapEditorNetwork.MapEditorActionC2SPayload.simple(MapEditorNetwork.ActionType.REVERT_BLOCKS)));
        leftContentH = y + 4;
    }

    // ======================== Left Pane: Map Packages ========================

    private void buildPackagesLeft() {
        int y = 0;
        int w = leftW - 10;
        y = addLeftButton(y, w, "↻ 刷新地图列表", () ->
                sendPackage(MapEditorActionC2SPayload.simple(ActionType.REQUEST_MAP_LIST)));
        y = addLeftButton(y, w, "+ 新建地图 / 导入文件", () -> selectPackage(""));

        for (MapPackageRepository.MapSummary s : MapEditorClient.mapList()) {
            String badge = switch (s.source()) {
                case WORLD_PACKAGE -> "[包]";
                case GLOBAL_PACKAGE -> "[共享]";
                case LEGACY_JSON -> "[旧JSON]";
            };
            String prefix = s.id().equals(selectedMapPackageId) ? "● " : "";
            y = addLeftButton(y, w, prefix + badge + " " + s.id(), () -> selectPackage(s.id()));
        }
        leftContentH = y + 4;
    }

    private void selectPackage(String id) {
        selectedMapPackageId = id;
        inspectorScroll = 0;
        requestRebuild();
    }

    // ======================== Right Pane: Inspector ========================

    private void buildInspectorRight() {
        int x = rightX + 6;
        int y = inspectorTop();
        int w = Math.max(1, rightW - 12);

        if (MapEditorClient.pendingConflict() != null) {
            buildConflictInspector(x, y, w, MapEditorClient.pendingConflict());
            return;
        }
        if (leftTab == LeftTab.PACKAGES || !MapEditorClient.isActive()) {
            buildPackagesInspector(x, y, w);
            return;
        }
        if (leftTab == LeftTab.BLOCKS) {
            buildBlockInspector(x, y, w);
            return;
        }
        buildObjectInspector(x, y, w);
    }

    /** 检测到两张地图重叠时展示的交互式冲突处理面板（防止覆盖并允许保存/清除旧地图）。 */
    private void buildConflictInspector(int x, int y, int w,
                                        MapEditorNetwork.MapOverlapConflictS2CPayload c) {
        y = inspectorText(y, w, "目标：" + c.requestedMapId() + " @ " + c.requestedOrigin().toShortString(), SRETheme.TEXT);
        String oldMaps = String.join(", ", c.conflictingMapIds());
        y = inspectorText(y, w, "重叠地图：" + oldMaps, SREPanelStyle.RED) + 4;

        addRenderableWidget(SreButton.create(
                Component.literal("① 保存旧地图到 .sremap 并清除方块后继续 (推荐)"),
                b -> confirm("保存并清除这些地图的世界方块？ " + oldMaps,
                        () -> resolveConflict(c, "SAVE_AND_CLEAR", c.requestedOrigin())))
                .bounds(x, y, w, 24).build());
        y += 28;

        addRenderableWidget(SreButton.create(
                Component.literal("② 直接清除旧地图方块（不保存）后继续"),
                b -> confirm("不保存，直接清除这些地图的世界方块？ " + oldMaps,
                        () -> resolveConflict(c, "CLEAR_NO_SAVE", c.requestedOrigin())))
                .bounds(x, y, w, 24).build());
        y += 28;

        addRenderableWidget(SreButton.create(
                Component.literal(String.format(Locale.ROOT,
                        "③ 避开重叠：改放到安全坐标 (%d, %d, %d)",
                        c.suggestedSafeOrigin().getX(), c.suggestedSafeOrigin().getY(), c.suggestedSafeOrigin().getZ())),
                b -> resolveConflict(c, "USE_SAFE_ORIGIN", c.suggestedSafeOrigin()))
                .bounds(x, y, w, 24).build());
        y += 28;

        int half = (w - 4) / 2;
        addRenderableWidget(SreButton.create(
                Component.literal("④ 强制覆盖放置"),
                b -> confirm("覆盖重叠地图的方块？ " + oldMaps,
                        () -> resolveConflict(c, "FORCE", c.requestedOrigin())))
                .bounds(x, y, half, 22).build());

        addRenderableWidget(SreButton.create(
                Component.literal("取消操作"),
                b -> {
                    MapEditorClient.clearPendingConflict();
                    requestRebuild();
                })
                .bounds(x + half + 4, y, w - half - 4, 22).build());
    }

    private void resolveConflict(MapEditorNetwork.MapOverlapConflictS2CPayload c, String policy, BlockPos origin) {
        if (MapEditorClient.pendingConflict() != c || isUiBusy()) return;
        inspectorScroll = 0;
        MapEditorClient.clearPendingConflict();
        sendPackage(new MapEditorActionC2SPayload(ActionType.RESOLVE_CONFLICT, c.requestedMapId(), policy, "",
                origin.getX(), origin.getY(), origin.getZ(), 0, 0, 0, 0f, 0f, c.forEditMode() ? 1 : 0));
        leftTab = c.forEditMode() ? LeftTab.OUTLINER : LeftTab.PACKAGES;
        awaitingEditId = c.forEditMode() ? c.requestedMapId() : null;
        if (!c.forEditMode()) requestRebuild();
    }

    private void buildPackagesInspector(int x, int y, int w) {
        List<MapPackageRepository.MapSummary> maps = MapEditorClient.mapList();
        MapPackageRepository.MapSummary summary = maps.stream()
                .filter(map -> map.id().equals(selectedMapPackageId)).findFirst().orElse(null);
        String currentId = !selectedMapPackageId.isBlank() ? selectedMapPackageId
                : (MapEditorClient.isActive() ? MapEditorClient.state().mapId() : "new_map");
        BlockPos playerPos = playerBlockPos();
        BlockPos defaultOrigin = summary != null
                ? new BlockPos(summary.originX(), summary.originY(), summary.originZ()) : playerPos;
        boolean sameDraft = currentId.equals(draftTarget) && draftDefault != null;
        int ox = sameDraft ? draftDefault.getX() : defaultOrigin.getX();
        int oy = sameDraft ? draftDefault.getY() : defaultOrigin.getY();
        int oz = sameDraft ? draftDefault.getZ() : defaultOrigin.getZ();
        String oldId = sameDraft && mapIdInputBox != null ? mapIdInputBox.getValue() : currentId;
        String oldX = sameDraft && originXBox != null ? originXBox.getValue() : String.valueOf(ox);
        String oldY = sameDraft && originYBox != null ? originYBox.getValue() : String.valueOf(oy);
        String oldZ = sameDraft && originZBox != null ? originZBox.getValue() : String.valueOf(oz);
        draftTarget = currentId;
        draftDefault = defaultOrigin;

        y = inspectorText(y, w, MapEditorClient.isActive()
                ? "当前编辑：" + MapEditorClient.state().mapId() + "（现有地图）"
                : "操作模式：选择现有地图编辑，或明确新建空白地图。", SREPanelStyle.GOLD);
        if (summary != null) {
            String source = switch (summary.source()) {
                case WORLD_PACKAGE -> "本世界 .sremap 地图包";
                case GLOBAL_PACKAGE -> "全局共享 .sremap 地图包";
                case LEGACY_JSON -> "旧版 JSON 配置";
            };
            y = inspectorText(y, w, summary.displayName() + "  ·  " + summary.id(), SRETheme.TEXT);
            y = inspectorText(y, w, "来源：" + source, SRETheme.TEXT);
            y = inspectorText(y, w, "地形：" + (summary.hasBlocks() ? "包含方块地形" : "无地形，仅配置数据"), SRETheme.TEXT);
            y = inspectorText(y, w, "尺寸：" + (summary.sizeX() > 0 && summary.sizeY() > 0 && summary.sizeZ() > 0
                    ? summary.sizeX() + " × " + summary.sizeY() + " × " + summary.sizeZ() : "无地形尺寸"), SRETheme.TEXT);
            y = inspectorText(y, w, "文件：" + formatBytes(summary.fileSize()), SRETheme.TEXT);
            y = inspectorText(y, w, "包原点：(" + summary.originX() + ", " + summary.originY() + ", " + summary.originZ() + ")", SRETheme.TEXT);
            if (summary.source() == MapPackageRepository.MapSource.LEGACY_JSON) {
                y = inspectorText(y, w, "旧 JSON 只有配置；编辑、应用或导出会先读取原世界模板。", SREPanelStyle.RED);
            } else if (!summary.hasBlocks()) {
                y = inspectorText(y, w, "此文件仅含配置，不能还原地形。", 0xFFFFC66D);
            }
        } else {
            y = inspectorText(y, w, selectedMapPackageId.isBlank()
                    ? "未选中地图包：输入 ID 可编辑已有包，或新建空白地图。"
                    : "列表中没有该地图包；可用此 ID 新建地图。", SRETheme.TEXT);
        }
        y = inspectorText(y, w, "定点坐标默认使用包原点；只有定点操作会采用下面的坐标。", 0xFFFFC66D) + 3;

        mapIdInputBox = makeBox(x, y, w, 20, 128, oldId, "地图 ID（如 my_train）");
        addRenderableWidget(mapIdInputBox);
        y += 25;
        int third = Math.max(1, (w - 8) / 3);
        originXBox = makeBox(x, y, third, 20, 16, oldX, "目标 X");
        originYBox = makeBox(x + third + 4, y, third, 20, 16, oldY, "目标 Y");
        originZBox = makeBox(x + (third + 4) * 2, y, Math.max(1, w - (third + 4) * 2), 20, 16, oldZ, "目标 Z");
        addRenderableWidget(originXBox);
        addRenderableWidget(originYBox);
        addRenderableWidget(originZBox);
        y += 24;

        int half = Math.max(1, (w - 4) / 2);
        addInspectorButton(x, y, half, 22, "打开已有地图并编辑", () -> {
            String id = mapIdInputBox.getValue().trim();
            if (id.isEmpty()) return;
            awaitingEditId = id;
            leftTab = LeftTab.OUTLINER;
            sendPackage(new MapEditorActionC2SPayload(ActionType.START_EDIT, id, "", "",
                    0, 0, 0, 0, 0, 0, 0f, 0f, 0));
        });
        addInspectorButton(x + half + 4, y, w - half - 4, 22, "新建空白地图并编辑", () -> {
            String id = mapIdInputBox.getValue().trim();
            if (id.isEmpty() || packageExists(id)) {
                MapEditorClient.showBanner("新地图 ID 已存在；请使用新 ID，或打开现有地图编辑。");
                return;
            }
            sendAt(ActionType.CREATE_NEW_MAP, id);
        });
        y += 25;

        addInspectorButton(x, y, half, 22, ui("apply_default"), () -> {
            String id = mapIdInputBox.getValue().trim();
            if (!id.isEmpty()) confirm("按地图配置原点还原并应用 " + id + "？",
                    () -> sendPackage(MapEditorActionC2SPayload.target(ActionType.LOAD_MAP_AT, id)));
        });
        addInspectorButton(x + half + 4, y, w - half - 4, 22, ui("apply_at"), () -> {
            String id = mapIdInputBox.getValue().trim();
            if (!id.isEmpty()) sendAt(ActionType.LOAD_MAP_AT, id);
        });
        y += 25;

        addInspectorButton(x, y, half, 22, "保存旧地图数据 (.sremap)", () -> {
            String id = mapIdInputBox.getValue().trim();
            if (!id.isEmpty()) sendPackage(MapEditorActionC2SPayload.target(ActionType.SAVE_PLACED_MAP, id));
        });
        addInspectorButton(x + half + 4, y, w - half - 4, 22, "确认后清除世界方块", () -> {
            String id = mapIdInputBox.getValue().trim();
            if (!id.isEmpty()) confirm("清除地图 " + id + " 占用的世界方块？此操作不可撤销。",
                    () -> sendPackage(new MapEditorActionC2SPayload(ActionType.CLEAR_PLACED_MAP, id, "", "",
                            0, 0, 0, 0, 0, 0, 0f, 0f, 0)));
        });
        y += 25;

        addInspectorButton(x, y, half, 22, ui("export"), () -> {
            String id = mapIdInputBox.getValue().trim();
            if (!id.isEmpty()) confirm("导出地图 " + id + " 到全局共享目录并允许覆盖同名文件？编辑中的地图会先保存。",
                    () -> sendPackage(new MapEditorActionC2SPayload(ActionType.EXPORT_MAP, id, "", "force",
                            0, 0, 0, 0, 0, 0, 0f, 0f, 1)));
        });
        addInspectorButton(x + half + 4, y, w - half - 4, 22, "迁移旧版 / 清理缓存", () -> {
            String id = mapIdInputBox.getValue().trim();
            if (!id.isEmpty()) sendPackage(MapEditorActionC2SPayload.target(ActionType.MIGRATE_LEGACY, id));
        });
        y += 25;

        if (MapEditorClient.isActive()) {
            addInspectorButton(x, y, half, 22, ui("save_apply"), () -> saveAction("apply"));
            addInspectorButton(x + half + 4, y, w - half - 4, 22, ui("save_exit"), () -> saveAction("exit"));
            y += 25;
            addInspectorButton(x, y, half, 22, "确认后保存并清空退出", () -> confirm(
                    "保存编辑地图并清除其世界方块？此操作不可撤销。",
                    () -> sendPackage(new MapEditorActionC2SPayload(ActionType.STOP_EDIT_AND_CLEAR,
                            "", "", "", 0, 0, 0, 0, 0, 0, 0f, 0f, 1))));
        } else {
            addInspectorButton(x, y, half, 22, "保存并清空退出编辑", () ->
                    MapEditorClient.showBanner("当前没有进行中的地图编辑。"));
        }
        addInspectorButton(x + half + 4, y, w - half - 4, 22, "清理旧版 JSON / 缓存", () -> {
            String id = mapIdInputBox.getValue().trim();
            if (!id.isEmpty()) confirm("删除 " + id + " 的旧版 JSON 及缓存？请先确认完整地图包可以正常应用。",
                    () -> sendPackage(MapEditorActionC2SPayload.target(ActionType.CLEANUP_LEGACY_DATA, id)));
        });
        y += 25;

        String previousImport = importFileBox != null ? importFileBox.getValue() : "";
        importFileBox = makeBox(x, y, w, 20, 128, previousImport, "待导入文件名（map_imports/ 或全局 sre_maps/）");
        addRenderableWidget(importFileBox);
        y += 22;
        y = inspectorText(y, w, "普通导入不覆盖同 ID 地图；确认覆盖需再通过原版确认框。", 0xFFFFC66D);
        addInspectorButton(x, y, w, 22, "预览待导入文件", () -> {
            String filename = importFileBox.getValue().trim();
            if (!filename.isEmpty()) sendPackage(new MapEditorActionC2SPayload(ActionType.PREVIEW_IMPORT,
                    "", filename, "", 0, 0, 0, 0, 0, 0, 0f, 0f, 0));
        });
        y += 25;
        int importY = y;
        addInspectorButton(x, importY, half, 22, "导入（不覆盖）", () -> importPackage(false));
        addInspectorButton(x + half + 4, importY, w - half - 4, 22, "确认覆盖导入…", () -> confirm(
                "明确覆盖 ID 为 " + mapIdInputBox.getValue().trim() + " 的现有地图包？",
                () -> importPackage(true)));
        y = importY + 25;
        addInspectorButton(x, y, w, 22, "全部地图规则 (AreasSettings)", () ->
                Minecraft.getInstance().setScreen(new MapBuildHelperScreen(playerBlockPos(), 3)));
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

    private void importPackage(boolean overwrite) {
        String file = importFileBox.getValue().trim();
        String id = mapIdInputBox.getValue().trim();
        if (file.isEmpty() || id.isEmpty()) return;
        sendPackage(new MapEditorActionC2SPayload(ActionType.IMPORT_MAP, id, file, overwrite ? "force" : "",
                0, 0, 0, 0, 0, 0, 0f, 0f, 0));
    }

    private boolean packageExists(String id) {
        return MapEditorClient.mapList().stream().anyMatch(map -> map.id().equals(id))
                || MapEditorClient.isActive() && MapEditorClient.state().mapId().equals(id);
    }

    private void addInspectorButton(int x, int y, int w, int h, String label, Runnable action) {
        addRenderableWidget(SreButton.create(Component.literal(label), button -> {
            if (leftTab == LeftTab.PACKAGES && isUiBusy()) return;
            action.run();
        }).bounds(x, y, Math.max(1, w), h).build());
    }

    private int inspectorText(int y, int w, String text, int color) {
        for (FormattedCharSequence line : font.split(Component.literal(text), Math.max(1, w))) {
            inspectorLines.add(new InspectorLine(line, y, color));
            y += font.lineHeight;
        }
        return y + 1;
    }

    private int inspectorTop() {
        return bodyTop + 18;
    }

    private void layoutInspector() {
        int contentHeight = Math.max(0, inspectorEnd - inspectorTop());
        inspectorScroll = Mth.clamp(inspectorScroll, 0, Math.max(0, contentHeight - Math.max(1, bodyH - 24)));
        for (ScrollEntry entry : inspectorEntries) {
            entry.widget.setY(inspectorTop() + entry.relY - inspectorScroll);
        }
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.ROOT, "%.2f MB", bytes / (1024.0 * 1024.0));
    }

    private void confirm(String message, Runnable confirmed) {
        Screen parent = this;
        Minecraft.getInstance().setScreen(new ConfirmScreen(accepted -> {
            Minecraft.getInstance().setScreen(parent);
            if (accepted && !isUiBusy()) confirmed.run();
        }, Component.literal("请确认"), Component.literal(message),
                Component.literal("确认"), Component.translatable("gui.cancel")));
    }


    private void buildBlockInspector(int x, int y, int w) {
        fillBlockBox = makeBox(x, y, w, 20, 128, "minecraft:stone", "填充方块 ID");
        addRenderableWidget(fillBlockBox);
        y += 24;
        addRenderableWidget(SreButton.create(Component.literal("填充选区 (支持撤回)"), b -> {
            String spec = fillBlockBox.getValue().trim();
            if (!spec.isEmpty()) {
                MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                        MapEditorNetwork.ActionType.BLOCK_FILL, "", spec, "", 0, 0, 0, 0, 0, 0, 0f, 0f, 0));
            }
        }).bounds(x, y, w, 22).build());
        y += 30;

        int half = (w - 4) / 2;
        replaceFromBox = makeBox(x, y, half, 20, 128, "minecraft:stone", "源方块 ID");
        replaceToBox = makeBox(x + half + 4, y, w - half - 4, 20, 128, "minecraft:deepslate", "替换为方块 ID");
        addRenderableWidget(replaceFromBox);
        addRenderableWidget(replaceToBox);
        y += 24;
        addRenderableWidget(SreButton.create(Component.literal("替换选区方块 (支持撤回)"), b -> {
            String from = replaceFromBox.getValue().trim();
            String to = replaceToBox.getValue().trim();
            if (!from.isEmpty() && !to.isEmpty()) {
                MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                        MapEditorNetwork.ActionType.BLOCK_REPLACE, "", from, to, 0, 0, 0, 0, 0, 0, 0f, 0f, 0));
            }
        }).bounds(x, y, w, 22).build());
        y += 32;

        addRenderableWidget(SreButton.create(Component.literal("保存当前方块与配置到 .sremap (含全局)"), b -> {
            String id = MapEditorClient.isActive() ? MapEditorClient.state().mapId() : "";
            MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                    MapEditorNetwork.ActionType.SAVE_AND_PACK, id, "", "", 0, 0, 0, 0, 0, 0, 0f, 0f, 1));
        }).bounds(x, y, w, 22).build());
    }

    private void buildObjectInspector(int x, int y, int w) {
        MapPackageManifest m = MapEditorClient.manifest();
        String sel = MapEditorClient.selectedId();
        if (m == null || sel == null || sel.isBlank()) return;

        int third = (w - 8) / 3;
        int half = (w - 4) / 2;

        if (sel.startsWith("area:")) {
            AABB box = MapEditorClient.getAreaBox(m, sel);
            if (box == null) box = new AABB(0, 0, 0, 10, 10, 10);
            inspX = makeBox(x, y, third, 20, 20, fmt(box.minX), "Min X");
            inspY = makeBox(x + third + 4, y, third, 20, 20, fmt(box.minY), "Min Y");
            inspZ = makeBox(x + (third + 4) * 2, y, w - (third + 4) * 2, 20, 20, fmt(box.minZ), "Min Z");
            addRenderableWidget(inspX); addRenderableWidget(inspY); addRenderableWidget(inspZ);
            y += 24;

            inspX2 = makeBox(x, y, third, 20, 20, fmt(box.maxX), "Max X");
            inspY2 = makeBox(x + third + 4, y, third, 20, 20, fmt(box.maxY), "Max Y");
            inspZ2 = makeBox(x + (third + 4) * 2, y, w - (third + 4) * 2, 20, 20, fmt(box.maxZ), "Max Z");
            addRenderableWidget(inspX2); addRenderableWidget(inspY2); addRenderableWidget(inspZ2);
            y += 26;

            AABB finalBox = box;
            addRenderableWidget(SreButton.create(Component.literal("应用区域范围"), b ->
                    MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                            MapEditorNetwork.ActionType.SET_AREA, sel, "", "",
                            parseD(inspX, finalBox.minX), parseD(inspY, finalBox.minY), parseD(inspZ, finalBox.minZ),
                            parseD(inspX2, finalBox.maxX), parseD(inspY2, finalBox.maxY), parseD(inspZ2, finalBox.maxZ),
                            0f, 0f, 0))).bounds(x, y, half, 22).build());

            addRenderableWidget(SreButton.create(Component.literal("3D 视口缩放/抓取"), b -> {
                MapEditorClient.setToolMode(MapEditorClient.ToolMode.GIZMO_RESIZE);
                onClose();
            }).bounds(x + half + 4, y, w - half - 4, 22).build());
            y += 26;
        } else {
            Vec3 anchor = MapEditorClient.getObjectAnchor(m, sel);
            if (anchor == null) anchor = playerPos();
            inspX = makeBox(x, y, third, 20, 20, fmt(anchor.x), "X");
            inspY = makeBox(x + third + 4, y, third, 20, 20, fmt(anchor.y), "Y");
            inspZ = makeBox(x + (third + 4) * 2, y, w - (third + 4) * 2, 20, 20, fmt(anchor.z), "Z");
            addRenderableWidget(inspX); addRenderableWidget(inspY); addRenderableWidget(inspZ);
            y += 24;

            if ("point:spectatorSpawn".equals(sel)) {
                inspYaw = makeBox(x, y, half, 20, 16, fmt(m.spectatorSpawnPos.yaw), "Yaw");
                inspPitch = makeBox(x + half + 4, y, w - half - 4, 20, 16, fmt(m.spectatorSpawnPos.pitch), "Pitch");
                addRenderableWidget(inspYaw); addRenderableWidget(inspPitch);
                y += 24;
            }

            if (sel.startsWith("task:")) {
                int idx = parseIdx(sel, "task:");
                if (idx >= 0 && idx < m.taskPoints.size()) {
                    var tp = m.taskPoints.get(idx);
                    inspTaskType = tp.taskType;
                    var meta = MapEditorClient.taskMeta(inspTaskType);
                    addRenderableWidget(SreButton.create(Component.literal("任务类型: " + meta.name() + " (" + inspTaskType + ") ▸"), b -> {
                        int nextType = nextTaskType(inspTaskType);
                        MapEditorClient.setBrushTaskType(nextType);
                        MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                                MapEditorNetwork.ActionType.UPDATE_TASK, sel, tp.label, tp.minigameId,
                                tp.x, tp.y, tp.z, 0, 0, 0, 0f, 0f, nextType));
                    }).bounds(x, y, w, 20).build());
                    y += 24;
                    inspLabelBox = makeBox(x, y, w, 20, 64, tp.label, "自定义任务备注名");
                    addRenderableWidget(inspLabelBox);
                    y += 24;
                }
            }

            Vec3 finalAnchor = anchor;
            addRenderableWidget(SreButton.create(Component.literal("应用坐标"), b -> {
                double nx = parseD(inspX, finalAnchor.x);
                double ny = parseD(inspY, finalAnchor.y);
                double nz = parseD(inspZ, finalAnchor.z);
                if ("point:spectatorSpawn".equals(sel) && inspYaw != null && inspPitch != null) {
                    MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                            MapEditorNetwork.ActionType.SET_ORIENTED_POINT, sel, "", "",
                            nx, ny, nz, 0, 0, 0, (float) parseD(inspYaw, 0), (float) parseD(inspPitch, 0), 0));
                } else if (sel.startsWith("task:")) {
                    String lbl = inspLabelBox != null ? inspLabelBox.getValue().trim() : "";
                    MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                            MapEditorNetwork.ActionType.UPDATE_TASK, sel, lbl, "",
                            nx, ny, nz, 0, 0, 0, 0f, 0f, inspTaskType));
                } else {
                    MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                            MapEditorNetwork.ActionType.MOVE_POINT, sel, "", "",
                            nx, ny, nz, 0, 0, 0, 0f, 0f, 0));
                }
            }).bounds(x, y, half, 22).build());

            addRenderableWidget(SreButton.create(Component.literal("在 3D 视口抓取 (Grab)"), b -> {
                onClose();
                MapEditorClient.setToolMode(MapEditorClient.ToolMode.GIZMO_MOVE);
                MapEditorClient.beginGrab(sel, MapEditorClient.GizmoHandle.NONE);
            }).bounds(x + half + 4, y, w - half - 4, 22).build());
            y += 26;
        }

        // 轴向步进微调行 (-X/+X/-Y/+Y/-Z/+Z)
        double step = MapEditorClient.snapStep();
        int sw = (w - 5 * 2) / 6;
        addRenderableWidget(SreButton.create(Component.literal("-X"), b -> MapEditorClient.nudgeSelected(-step, 0, 0)).bounds(x, y, sw, 20).build());
        addRenderableWidget(SreButton.create(Component.literal("+X"), b -> MapEditorClient.nudgeSelected(step, 0, 0)).bounds(x + (sw + 2), y, sw, 20).build());
        addRenderableWidget(SreButton.create(Component.literal("-Y"), b -> MapEditorClient.nudgeSelected(0, -step, 0)).bounds(x + (sw + 2) * 2, y, sw, 20).build());
        addRenderableWidget(SreButton.create(Component.literal("+Y"), b -> MapEditorClient.nudgeSelected(0, step, 0)).bounds(x + (sw + 2) * 3, y, sw, 20).build());
        addRenderableWidget(SreButton.create(Component.literal("-Z"), b -> MapEditorClient.nudgeSelected(0, 0, -step)).bounds(x + (sw + 2) * 4, y, sw, 20).build());
        addRenderableWidget(SreButton.create(Component.literal("+Z"), b -> MapEditorClient.nudgeSelected(0, 0, step)).bounds(x + (sw + 2) * 5, y, w - (sw + 2) * 5, 20).build());
        y += 24;

        // 传送 / 吸附到玩家位置
        addRenderableWidget(SreButton.create(Component.literal("传送至此对象"), b -> {
            Vec3 target = MapEditorClient.getObjectAnchor(m, sel);
            if (target != null) {
                MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                        MapEditorNetwork.ActionType.TELEPORT_TO, sel, "", "",
                        target.x, target.y + 1.0, target.z, 0, 0, 0, 0f, 0f, 0));
            }
        }).bounds(x, y, half, 22).build());

        addRenderableWidget(SreButton.create(Component.literal("移到玩家当前位置"), b -> {
            Vec3 p = playerPos();
            if (sel.startsWith("area:")) {
                Vec3 c = MapEditorClient.getObjectAnchor(m, sel);
                if (c != null) MapEditorClient.nudgeSelected(p.x - c.x, p.y - c.y, p.z - c.z);
            } else {
                MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                        MapEditorNetwork.ActionType.MOVE_POINT, sel, "", "",
                        p.x, p.y, p.z, 0, 0, 0, 0f, 0f, 0));
            }
        }).bounds(x + half + 4, y, w - half - 4, 22).build());
        y += 26;

        // 删除（房间/任务/路径点）+ 打开全部地图规则
        if (sel.startsWith("room:") || sel.startsWith("task:") || sel.startsWith("waypoint:")) {
            addRenderableWidget(SreButton.create(Component.literal("删除此对象"), b -> {
                if (sel.startsWith("room:")) {
                    MapEditorClient.send(new MapEditorNetwork.MapEditorActionC2SPayload(
                            MapEditorNetwork.ActionType.REMOVE_ROOM, sel, "", "", 0, 0, 0, 0, 0, 0, 0f, 0f, parseIdx(sel, "room:")));
                } else if (sel.startsWith("task:")) {
                    MapEditorClient.send(MapEditorNetwork.MapEditorActionC2SPayload.target(
                            MapEditorNetwork.ActionType.REMOVE_TASK, sel));
                } else {
                    MapEditorClient.send(MapEditorNetwork.MapEditorActionC2SPayload.target(
                            MapEditorNetwork.ActionType.REMOVE_WAYPOINT, sel));
                }
            }).bounds(x, y, half, 22).build());
            addRenderableWidget(SreButton.create(Component.literal("全部地图规则 (AreasSettings)"), b ->
                    Minecraft.getInstance().setScreen(new MapBuildHelperScreen(playerBlockPos(), 3)))
                    .bounds(x + half + 4, y, w - half - 4, 22).build());
        } else {
            addRenderableWidget(SreButton.create(Component.literal("打开全部地图规则 (AreasSettings)"), b ->
                    Minecraft.getInstance().setScreen(new MapBuildHelperScreen(playerBlockPos(), 3)))
                    .bounds(x, y, w, 22).build());
        }
    }

    // ======================== Rendering & Scrolling ========================

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        if (pendingRebuild) {
            pendingRebuild = false;
            init(minecraft, width, height);
        }

        // 复古列车面板三步绘制
        SREPanelStyle.drawPanel(g, panelX, panelY, panelW, panelH,
                SRETheme.withAlpha(SRETheme.SCREEN_TOP, 0xEC),
                SRETheme.withAlpha(SRETheme.SCREEN_BOTTOM, 0xEC));

        String titleText = MapEditorClient.isActive()
                ? ("地图编辑工作台 · " + MapEditorClient.state().mapId()
                + (MapEditorClient.state().dirtyMeta() || MapEditorClient.state().dirtyBlocks() ? " ● 未保存" : " ✓"))
                : "地图包与编辑工作台";
        g.drawString(font, titleText, panelX + PAD, panelY + 7, SREPanelStyle.GOLD, false);

        // 左右分栏底框
        g.fill(leftX, bodyTop, leftX + leftW, bodyTop + bodyH, 0x55120A04);
        g.renderOutline(leftX, bodyTop, leftW, bodyH, SREPanelStyle.CARD_BORDER);
        g.fill(rightX, bodyTop, rightX + rightW, bodyTop + bodyH, 0x55120A04);
        g.renderOutline(rightX, bodyTop, rightW, bodyH, SREPanelStyle.CARD_BORDER);

        String inspTitle = MapEditorClient.pendingConflict() != null
                ? "⚠ 地图重叠防护 — 请选择旧地图处理方式"
                : switch (leftTab) {
                    case PACKAGES -> "地图包投放 / 旧地图保存与清除";
                    case BLOCKS -> "选区方块批量编辑 (支持撤回)";
                    case OUTLINER -> "属性检查器 — " + MapEditorClient.friendlyObjectName(MapEditorClient.selectedId());
                };
        g.drawString(font, inspTitle, rightX + 6, bodyTop + 5,
                MapEditorClient.pendingConflict() != null ? SREPanelStyle.RED : SREPanelStyle.GOLD, false);

        if (MapEditorClient.pendingConflict() != null) {
            var c = MapEditorClient.pendingConflict();
            String line1 = "目标地图: " + c.requestedMapId() + " @ (" + c.requestedOrigin().toShortString() + ")";
            String line2 = "与已投放旧地图重叠: " + String.join(", ", c.conflictingMapIds());
            g.drawString(font, line1, rightX + 6, bodyTop + 19, SRETheme.TEXT, false);
            g.drawString(font, line2, rightX + 6, bodyTop + 31, 0xFFFF8866, false);
        }

        // 更新左侧滚动项 Y 坐标并分别渲染非滚动控件与裁剪滚动控件
        for (ScrollEntry entry : leftEntries) {
            entry.widget.setY(bodyTop + 4 + entry.relY - leftScroll);
        }

        for (var child : children()) {
            if (child instanceof AbstractWidget widget && !isLeftEntry(widget) && !isInspectorEntry(widget)) {
                widget.render(g, mouseX, mouseY, partial);
            }
        }
        g.enableScissor(leftX + 1, bodyTop + 1, leftX + leftW - 1, bodyTop + bodyH - 1);
        for (ScrollEntry entry : leftEntries) {
            if (entry.widget.getY() + entry.widget.getHeight() > bodyTop
                    && entry.widget.getY() < bodyTop + bodyH) {
                entry.widget.render(g, mouseX, mouseY, partial);
            }
        }
        g.disableScissor();

        String banner = MapEditorClient.statusBanner();
        String stateStatus = MapEditorClient.state() != null ? MapEditorClient.state().statusMessage() : "";
        String visibleStatus = isUiBusy() ? "处理中… " + (stateStatus.isBlank() ? banner : stateStatus)
                : (!banner.isBlank() ? banner : stateStatus);
        if (!visibleStatus.isBlank()) {
            g.drawString(font, font.plainSubstrByWidth(visibleStatus, Math.max(1, rightW - 12)),
                    rightX + 6, bodyTop + bodyH - 13, isUiBusy() ? 0xFFFFC66D : 0xFFFFB870, false);
        }
        if (scrollInspector) {
            g.enableScissor(rightX + 1, bodyTop + 1, rightX + rightW - 1, bodyTop + bodyH - 1);
            for (InspectorLine line : inspectorLines) {
                int lineY = line.y() - inspectorScroll;
                if (lineY >= bodyTop + 17 && lineY < bodyTop + bodyH - 12) {
                    g.drawString(font, line.text(), rightX + 6, lineY, line.color(), false);
                }
            }
            for (ScrollEntry entry : inspectorEntries) {
                if (entry.widget.getY() + entry.widget.getHeight() > bodyTop
                        && entry.widget.getY() < bodyTop + bodyH) {
                    entry.widget.render(g, mouseX, mouseY, partial);
                }
            }
            g.disableScissor();
        }
    }

    private boolean isLeftEntry(AbstractWidget widget) {
        for (ScrollEntry entry : leftEntries) {
            if (entry.widget == widget) return true;
        }
        return false;
    }

    private boolean isInspectorEntry(AbstractWidget widget) {
        for (ScrollEntry entry : inspectorEntries) {
            if (entry.widget == widget) return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double hx, double vy) {
        if (scrollInspector && mx >= rightX && mx <= rightX + rightW && my >= bodyTop && my <= bodyTop + bodyH) {
            int max = Math.max(0, inspectorEnd - inspectorTop() - Math.max(1, bodyH - 24));
            inspectorScroll = Mth.clamp(inspectorScroll - (int) (vy * 22), 0, max);
            layoutInspector();
            return true;
        }
        if (mx >= leftX && mx <= leftX + leftW && my >= bodyTop && my <= bodyTop + bodyH) {
            int max = Math.max(0, leftContentH - (bodyH - 8));
            leftScroll = Mth.clamp(leftScroll - (int) (vy * 22), 0, max);
            return true;
        }
        return super.mouseScrolled(mx, my, hx, vy);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (ScrollEntry entry : leftEntries) {
            if (entry.widget.isMouseOver(mx, my)
                    && (mx < leftX || mx > leftX + leftW || my < bodyTop || my > bodyTop + bodyH)) return false;
        }
        for (ScrollEntry entry : inspectorEntries) {
            if (entry.widget.isMouseOver(mx, my)
                    && (mx < rightX || mx > rightX + rightW || my < bodyTop || my > bodyTop + bodyH)) return false;
        }
        return super.mouseClicked(mx, my, button);
    }

    private void clampLeftScroll() {
        int max = Math.max(0, leftContentH - Math.max(1, bodyH - 8));
        leftScroll = Mth.clamp(leftScroll, 0, max);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ======================== Helpers ========================

    private EditBox makeBox(int x, int y, int w, int h, int maxLen, String value, String hint) {
        EditBox box = new EditBox(font, x, y, w, h, Component.empty());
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

    private static Vec3 playerPos() {
        var p = Minecraft.getInstance().player;
        return p != null ? p.position() : Vec3.ZERO;
    }

    private static BlockPos playerBlockPos() {
        var p = Minecraft.getInstance().player;
        return p != null ? p.blockPosition() : BlockPos.ZERO;
    }
}
