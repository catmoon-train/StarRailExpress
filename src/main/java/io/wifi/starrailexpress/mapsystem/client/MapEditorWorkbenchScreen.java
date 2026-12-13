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
import io.wifi.utils.SreI18n;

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
        PACKAGES(SreI18n.tr("sre.auto.d16e49329ad5")),
        OUTLINER(SreI18n.tr("sre.auto.b8e674843b57")),
        BLOCKS(SreI18n.tr("sre.auto.ac99cbc6165b"));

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
            MapEditorClient.showBanner(SreI18n.tr("sre.auto.81084f9286df"));
            pendingRebuild = true;
        }
        return packageRequestPending;
    }

    private void sendPackage(MapEditorActionC2SPayload action) {
        if (isUiBusy()) return;
        MapEditorClient.send(action);
        packageRequestPending = true;
        waitingUntil = System.currentTimeMillis() + 30000L;
        MapEditorClient.showBanner(SreI18n.tr("sre.auto.046ead94abe4"));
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
        rightButtons.add(SreButton.create(Component.literal(SreI18n.tr("sre.auto.6f1f0b5ce6e0")), b ->
                MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.GIVE_EDITOR_WAND)))
                .size(50, 20).build());
        rightButtons.add(SreButton.create(Component.literal(backdropTranslucent ? SreI18n.tr("sre.auto.ce86591f390e") : SreI18n.tr("sre.auto.d8b068812c43")), b -> {
            backdropTranslucent = !backdropTranslucent;
            requestRebuild();
        }).size(54, 20).build());
        rightButtons.add(SreButton.create(Component.literal(SreI18n.tr("sre.auto.24efcae1ca09")), b ->
                Minecraft.getInstance().setScreen(new MapBuildHelperScreen(playerBlockPos(), 3)))
                .size(60, 20).build());
        if (active) {
            rightButtons.add(SreButton.create(Component.literal(SreI18n.tr("sre.auto.be5fbbe34ce9")), b -> saveAction("")).size(42, 20).build());
            rightButtons.add(SreButton.create(Component.literal(SreI18n.tr("sre.auto.c3992269b4bc")), b ->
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
            String hint = leftTab == LeftTab.PACKAGES ? SreI18n.tr("sre.auto.d5a38f14283e") : SreI18n.tr("sre.auto.c1ffc71adb90");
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
                y = buildFilterRow(x, y, w, new String[]{SreI18n.tr("sre.auto.a8b0c2041685"), SreI18n.tr("sre.auto.d95ae81e3133"), SreI18n.tr("sre.auto.5f77796cc6e8")}, pkgFilter, idx -> {
                    pkgFilter = idx;
                    savedLeftScroll = 0;
                    pendingLeftRebuild = true;
                });
            } else {
                y = buildFilterRow(x, y, w, new String[]{SreI18n.tr("sre.auto.a8b0c2041685"), SreI18n.tr("sre.auto.cfa69d4b6178"), SreI18n.tr("sre.auto.9bdfe95fda10"), SreI18n.tr("sre.auto.0e46d8d6b7a0"), SreI18n.tr("sre.auto.33a83cbac913")}, outlinerFilter, idx -> {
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
        paneButton(leftPane, (creatingPackage ? "● " : "") + SreI18n.tr("sre.auto.b5b4720472e2"),
                SreI18n.tr("sre.auto.7d833927857c"), () -> selectPackage(""));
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
                case WORLD_PACKAGE -> SreI18n.tr("sre.auto.acc7980aab85");
                case GLOBAL_PACKAGE -> SreI18n.tr("sre.auto.cda7043a1e38");
                case LEGACY_JSON -> SreI18n.tr("sre.auto.d42b449cbf6e");
            };
            String prefix = (s.id().equals(activeEditId) ? "★" : "")
                    + (s.id().equals(liveMapId) ? "◆" : "")
                    + (!creatingPackage && s.id().equals(selectedMapPackageId) ? "● " : "");
            if (!prefix.isEmpty() && !prefix.endsWith(" ")) prefix += " ";
            String tip = String.format(Locale.ROOT, SreI18n.tr("sre.auto.f36b971c6ab2"),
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
            addFilteredOutliner("area:playArea", SreI18n.tr("sre.auto.8149bfdcd545"), sel, q);
            addFilteredOutliner("area:resetPasteArea", SreI18n.tr("sre.auto.9692204f7f35"), sel, q);
            addFilteredOutliner("area:resetTemplateArea", SreI18n.tr("sre.auto.b9c1b310551e"), sel, q);
            addFilteredOutliner("area:sceneArea", SreI18n.tr("sre.auto.3f880332afd5"), sel, q);
            addFilteredOutliner("area:meetingChairScanBox", SreI18n.tr("sre.auto.9459863067d2"), sel, q);
            addFilteredOutliner("point:spectatorSpawn", SreI18n.tr("sre.auto.ec0f69fbf9e9"), sel, q);
            addFilteredOutliner("point:meeting", SreI18n.tr("sre.auto.3b08548c782c"), sel, q);
            addFilteredOutliner("point:halloweenNpc", SreI18n.tr("sre.auto.0db7feec39ec"), sel, q);
        }

        if (outlinerFilter == 0 || outlinerFilter == 2) {
            if (q.isEmpty()) {
                paneButton(leftPane, SreI18n.tr("sre.auto.d8159a7b7f8f"), null, () -> {
                    Vec3 p = playerPos();
                    MapEditorClient.send(new MapEditorActionC2SPayload(
                            ActionType.ADD_ROOM, "", "", "", p.x, p.y, p.z, 0, 0, 0, 0f, 0f, 0));
                });
            }
            for (Integer rid : m.roomPositions.keySet()) {
                addFilteredOutliner("room:" + rid, SreI18n.tr("sre.auto.4de0b86b0aab") + rid, sel, q);
            }
        }

        if (outlinerFilter == 0 || outlinerFilter == 3) {
            if (q.isEmpty()) {
                paneButton(leftPane, SreI18n.tr("sre.auto.51aee1444a2d"), null, () ->
                        MapEditorClient.sendAddTask(playerBlockPos(), MapEditorClient.brushTaskType(), ""));
                paneButton(leftPane, SreI18n.tr("sre.auto.b1817c49e5bc"), null, () ->
                        MapEditorClient.send(new MapEditorActionC2SPayload(
                                ActionType.RESCAN_TASKS, "", "", "", 0, 0, 0, 0, 0, 0, 0f, 0f, 1)));
            }
            for (int i = 0; i < m.taskPoints.size(); i++) {
                var tp = m.taskPoints.get(i);
                String lbl = SreI18n.tr("sre.auto.b0b34d14c27c") + MapEditorClient.taskMeta(tp.taskType).name() + (tp.custom ? "*" : "")
                        + (tp.label != null && !tp.label.isBlank() ? " " + tp.label : "") + " #" + i;
                addFilteredOutliner("task:" + i, lbl, sel, q);
            }
        }

        if (outlinerFilter == 0 || outlinerFilter == 4) {
            if (q.isEmpty()) {
                paneButton(leftPane, SreI18n.tr("sre.auto.0125a3de0cd5"), null, () -> {
                    BlockPos bp = playerBlockPos();
                    MapEditorClient.send(new MapEditorActionC2SPayload(
                            ActionType.ADD_WAYPOINT, "", SreI18n.tr("sre.auto.33a83cbac913") + (m.waypoints.size() + 1), "",
                            bp.getX(), bp.getY(), bp.getZ(), 0, 0, 0, 0f, 0f, 0xFFD4AF37));
                });
            }
            for (int i = 0; i < m.waypoints.size(); i++) {
                var wp = m.waypoints.get(i);
                addFilteredOutliner("waypoint:" + i, SreI18n.tr("sre.auto.623d0a94ad41") + wp.name, sel, q);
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
        paneButton(leftPane, SreI18n.tr("sre.auto.527f4180863a"), null, () -> MapEditorClient.sendBlockSelection(1, playerBlockPos()));
        paneButton(leftPane, SreI18n.tr("sre.auto.e69d288334ac"), null, () -> MapEditorClient.sendBlockSelection(2, playerBlockPos()));
        paneButton(leftPane, SreI18n.tr("sre.auto.1e828fc7a30f"), null, () -> {
            MapEditorClient.setToolMode(MapEditorClient.ToolMode.BLOCK_SELECT);
            onClose();
        });
        paneButton(leftPane, SreI18n.tr("sre.auto.58b6903dc4ed"), null, () -> {
            MapEditorClient.setToolMode(MapEditorClient.ToolMode.FREE_BUILD);
            onClose();
        });
        leftPane.divider();
        paneButton(leftPane, SreI18n.tr("sre.auto.006f79f8ef1f"), null, () ->
                MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.BLOCK_COPY)));
        paneButton(leftPane, SreI18n.tr("sre.auto.6e8611cc9ab2"), null, () -> {
            BlockPos bp = playerBlockPos();
            MapEditorClient.send(new MapEditorActionC2SPayload(
                    ActionType.BLOCK_PASTE, "", "", "", bp.getX(), bp.getY(), bp.getZ(), 0, 0, 0, 0f, 0f, 0));
        });
        paneButton(leftPane, SreI18n.tr("sre.auto.417a66fb8e31"), null, () -> confirm(SreI18n.tr("sre.auto.4de4de908209"), () ->
                MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.BLOCK_CLEAR))));
        leftPane.divider();
        paneButton(leftPane, SreI18n.tr("sre.auto.3acf9f76dbc6"), null, () ->
                MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.EXPAND_PASTE_BOUNDS)));
        paneButton(leftPane, SreI18n.tr("sre.auto.7b0c6dcf6138"), null, () -> confirm(
                SreI18n.tr("sre.auto.b4ea2d96a944"),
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
                rightPane.beginCard(SreI18n.tr("sre.auto.861f24626fc1"), SRETheme.GOLD);
                rightPane.text(SreI18n.tr("sre.auto.5298e099eedc"), SRETheme.BODY);
                rightPane.text(SreI18n.tr("sre.auto.b974230fa31c"), SRETheme.AMBER);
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
        p.beginCard(SreI18n.tr("sre.auto.b82de1923519"), SRETheme.RED);
        p.text(SreI18n.tr("sre.auto.994153066de3") + c.requestedMapId() + " @ (" + c.requestedOrigin().toShortString() + ")", SRETheme.BODY);
        p.text(SreI18n.tr("sre.auto.c17cce45b6aa") + oldMaps, SRETheme.RED);
        p.gap(4);
        paneButton(p, SreI18n.tr("sre.auto.c29ff686894c"), null, () ->
                confirm(SreI18n.tr("sre.auto.a0913ee90659") + oldMaps, () -> resolveConflict(c, "SAVE_AND_CLEAR", c.requestedOrigin())));
        paneButton(p, SreI18n.tr("sre.auto.e202c4dd1d34"), null, () ->
                confirm(SreI18n.tr("sre.auto.f156dd1ee0d4") + oldMaps, () -> resolveConflict(c, "CLEAR_NO_SAVE", c.requestedOrigin())));
        paneButton(p, String.format(Locale.ROOT, SreI18n.tr("sre.auto.406030ca75b1"),
                c.suggestedSafeOrigin().getX(), c.suggestedSafeOrigin().getY(), c.suggestedSafeOrigin().getZ()), null, () ->
                resolveConflict(c, "USE_SAFE_ORIGIN", c.suggestedSafeOrigin()));
        paneButtonPair(p,
                SreI18n.tr("sre.auto.fb7ef281f990"), () -> confirm(SreI18n.tr("sre.auto.8723f8def629") + oldMaps, () -> resolveConflict(c, "FORCE", c.requestedOrigin())),
                SreI18n.tr("sre.auto.17093362c0ea"), () -> {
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
        center.beginCard(SreI18n.tr("sre.auto.c9c8e39c7cec"), SRETheme.RED);
        center.text(SreI18n.tr("sre.auto.9e8e37ea7b17") + selectedMapPackageId + SreI18n.tr("sre.auto.f6c400f8a8f5"), SRETheme.BODY);
        paneButtonPair(center,
                SreI18n.tr("sre.auto.c28ce9a847a5"), () -> sendPackage(MapEditorActionC2SPayload.simple(ActionType.REQUEST_MAP_LIST)),
                SreI18n.tr("sre.auto.b5b4720472e2"), () -> selectPackage(""));
        center.endCard();
    }

    private void buildExistingMapComposite(ScrollPane center, ScrollPane right,
            MapPackageRepository.MapSummary summary, boolean active, String activeId) {
        String id = summary.id();
        boolean editingThis = active && id.equals(activeId);
        boolean blockedByOther = active && !editingThis;
        String liveId = activeWorldMapId();

        center.beginCard(SreI18n.tr("sre.auto.1b36aedd0f37") + summary.displayName(), SRETheme.TITLE);
        String source = switch (summary.source()) {
            case WORLD_PACKAGE -> SreI18n.tr("sre.auto.8f889407bb2b");
            case GLOBAL_PACKAGE -> SreI18n.tr("sre.auto.69694fc03d17");
            case LEGACY_JSON -> SreI18n.tr("sre.auto.704fa855cdf5");
        };
        center.text("ID：" + id + (id.equals(liveId) ? SreI18n.tr("sre.auto.cf87d89594b0") : "") + (editingThis ? SreI18n.tr("sre.auto.4b02ebf68beb") : ""), SRETheme.GOLD);
        center.text(SreI18n.tr("sre.auto.eb8939e202fb") + source + "  ·  " + formatBytes(summary.fileSize()), SRETheme.BODY);
        center.text(SreI18n.tr("sre.auto.3c767991759f") + (summary.hasBlocks() ? SreI18n.tr("sre.auto.08b86726f24a") : SreI18n.tr("sre.auto.6a4ae7073984"))
                + SreI18n.tr("sre.auto.ac841478f600") + (summary.sizeX() > 0 ? summary.sizeX() + "×" + summary.sizeY() + "×" + summary.sizeZ() : SreI18n.tr("sre.auto.1622dc9b6b57"))
                + SreI18n.tr("sre.auto.4dde5f9a5180") + summary.originX() + ", " + summary.originY() + ", " + summary.originZ() + ")", SRETheme.BODY);
        center.endCard();

        center.beginCard(SreI18n.tr("sre.auto.5cbf223fdcc9"), SRETheme.GOLD);
        center.text(SreI18n.tr("sre.auto.36bbef0178a3"), SRETheme.MUTED);
        paneButtonPair(center,
                SreI18n.tr("sre.auto.bcdba6edc24f"), () -> tpMapRegion(id, "template"),
                SreI18n.tr("sre.auto.cb3a5948d71b"), () -> tpMapRegion(id, "play"));
        paneButtonPair(center,
                SreI18n.tr("sre.auto.d953be2f7f7c"), () -> tpMapRegion(id, "spectator"),
                SreI18n.tr("sre.auto.1a7f625d46f9"), () -> tpMapRegion(id, "auto"));
        center.endCard();

        center.beginCard(SreI18n.tr("sre.auto.e885567fbc5d"), SRETheme.BLUE);
        paneButtonPair(center,
                SreI18n.tr("sre.auto.fafc272842eb"), () -> sendPackage(MapEditorActionC2SPayload.target(ActionType.SWITCH_ACTIVE_MAP, id)),
                SreI18n.tr("sre.auto.227cdf74ec17"), () -> sendPackage(new MapEditorActionC2SPayload(
                        ActionType.SWITCH_ACTIVE_MAP, "", "random", "", 0, 0, 0, 0, 0, 0, 0f, 0f, 0)));
        center.endCard();

        if (editingThis) {
            buildActiveEditControlsCard(center, activeId);
        } else {
            center.beginCard(SreI18n.tr("sre.auto.ea84b4f08d85"), SRETheme.GOLD);
            if (blockedByOther) {
                center.text(SreI18n.tr("sre.auto.e794551a8c78") + activeId + SreI18n.tr("sre.auto.cfcdf54cb923"), SRETheme.RED);
            } else {
                center.text(SreI18n.tr("sre.auto.dc5142b69237"), SRETheme.AMBER);
            }
            paneButton(center, SreI18n.tr("sre.auto.71707df562b8"), null, () -> {
                if (blockedByOther) {
                    MapEditorClient.showBanner(SreI18n.tr("sre.auto.e794551a8c78") + activeId + SreI18n.tr("sre.auto.0703389967b9"));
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
        right.beginCard(SreI18n.tr("sre.auto.be6df344dcd3"), SRETheme.GOLD);
        if (summary.source() == MapPackageRepository.MapSource.LEGACY_JSON) {
            paneButtonPair(right,
                    SreI18n.tr("sre.auto.a991869b2c17"), () -> sendPackage(MapEditorActionC2SPayload.target(ActionType.MIGRATE_LEGACY, id)),
                    SreI18n.tr("sre.auto.83c7d9b270a3"), () -> confirm(
                            SreI18n.tr("sre.auto.b8674cac2ca5") + id + SreI18n.tr("sre.auto.29c684eacada"),
                            () -> sendPackage(MapEditorActionC2SPayload.target(ActionType.CLEANUP_LEGACY_DATA, id))));
        } else {
            paneButtonPair(right,
                    SreI18n.tr("sre.auto.7da0745a5e91"), () -> confirm(
                            SreI18n.tr("sre.auto.9b2912fe5e0a") + id + SreI18n.tr("sre.auto.a30e591c1915"),
                            () -> sendPackage(new MapEditorActionC2SPayload(ActionType.EXPORT_MAP, id, "", "force",
                                    0, 0, 0, 0, 0, 0, 0f, 0f, 1))),
                    SreI18n.tr("sre.auto.595985a1f2a7"), () -> sendPackage(MapEditorActionC2SPayload.simple(ActionType.REQUEST_MAP_LIST)));
        }
        paneButton(right, SreI18n.tr("sre.auto.ca1a9131aaab"), null, () ->
                Minecraft.getInstance().setScreen(new MapBuildHelperScreen(playerBlockPos(), 3)));
        right.endCard();

        String ctxKey = "pkg:" + id;
        boolean sameDraft = ctxKey.equals(draftTarget);
        String oldX = sameDraft && originXBox != null ? originXBox.getValue() : String.valueOf(summary.originX());
        String oldY = sameDraft && originYBox != null ? originYBox.getValue() : String.valueOf(summary.originY());
        String oldZ = sameDraft && originZBox != null ? originZBox.getValue() : String.valueOf(summary.originZ());
        draftTarget = ctxKey;

        right.beginCard(SreI18n.tr("sre.auto.20f6480f7331"), SRETheme.AMBER);
        right.text(SreI18n.tr("sre.auto.e4624eae2b56"), SRETheme.MUTED);
        paneButtonPair(right,
                SreI18n.tr("sre.auto.61f2ec3da65c"), () -> setOriginBoxes(playerBlockPos()),
                SreI18n.tr("sre.auto.8411f9c09fac"), () -> setOriginBoxes(new BlockPos(summary.originX(), summary.originY(), summary.originZ())));
        originXBox = makeBox(right.boxX(), 0, 10, 20, 16, oldX, "X");
        originYBox = makeBox(right.boxX(), 0, 10, 20, 16, oldY, "Y");
        originZBox = makeBox(right.boxX(), 0, 10, 20, 16, oldZ, "Z");
        paneTripleBoxes(right, originXBox, originYBox, originZBox);
        paneButtonPair(right,
                ui("apply_default"), () -> confirm(SreI18n.tr("sre.auto.6d350ea5589e") + id + "？",
                        () -> sendPackage(MapEditorActionC2SPayload.target(ActionType.LOAD_MAP_AT, id))),
                SreI18n.tr("sre.auto.41ea7301fea4"), () -> sendAt(ActionType.LOAD_MAP_AT, id));
        paneButtonPair(right,
                SreI18n.tr("sre.auto.4d03701ecc33"), () -> sendPackage(MapEditorActionC2SPayload.target(ActionType.SAVE_PLACED_MAP, id)),
                SreI18n.tr("sre.auto.a76573ecc8a4"), () -> confirm(SreI18n.tr("sre.auto.1c61deb97730") + id + SreI18n.tr("sre.auto.3fb2b9dbc9e4"),
                        () -> sendPackage(new MapEditorActionC2SPayload(ActionType.CLEAR_PLACED_MAP, id, "", "",
                                0, 0, 0, 0, 0, 0, 0f, 0f, 0))));
        right.endCard();
    }

    private void buildActiveSessionOnlyFallback(ScrollPane center, ScrollPane right, String activeId) {
        buildActiveEditControlsCard(center, activeId);
        right.beginCard(SreI18n.tr("sre.auto.02d9819ddaaa"), SRETheme.GOLD);
        right.text(SreI18n.tr("sre.auto.0796394e3d70"), SRETheme.BODY);
        right.endCard();
    }

    private void buildActiveEditControlsCard(ScrollPane p, String activeId) {
        var st = MapEditorClient.state();
        boolean dirty = st.dirtyMeta() || st.dirtyBlocks();
        p.beginCard(SreI18n.tr("sre.auto.0fff4ccc3477") + activeId, dirty ? SRETheme.AMBER : SRETheme.GREEN);
        p.text(String.format(Locale.ROOT, SreI18n.tr("sre.auto.4da2c1bfcb81"),
                st.origin().getX(), st.origin().getY(), st.origin().getZ(),
                st.undoCount(), st.redoCount(),
                st.dirtyBlocks() ? SreI18n.tr("sre.auto.a15bcf07f026") + st.dirtyBlockCount() : ""), SRETheme.BODY);
        paneButtonPair(p,
                ui("save_apply"), () -> saveAction("apply"),
                ui("save_exit"), () -> saveAction("exit"));
        paneButtonPair(p,
                SreI18n.tr("sre.auto.749617b4e3db"), () -> sendPackage(new MapEditorActionC2SPayload(
                        ActionType.STOP_EDIT, "", "", "", 0, 0, 0, 0, 0, 0, 0f, 0f, 1)),
                SreI18n.tr("sre.auto.b70f86d29821"), () -> {
                    MapEditorClient.send(MapEditorActionC2SPayload.target(ActionType.TELEPORT_TO, "session:home"));
                    if (!hasShiftDown()) onClose();
                });
        paneButtonPair(p,
                SreI18n.tr("sre.auto.668cbbba10b9"), () -> confirm(SreI18n.tr("sre.auto.ec95bf43ad9a"),
                        () -> sendPackage(new MapEditorActionC2SPayload(ActionType.DISCARD_DRAFT, "", "", "",
                                0, 0, 0, 0, 0, 0, 0f, 0f, 1))),
                SreI18n.tr("sre.auto.a155a8a323b6"), () -> confirm(SreI18n.tr("sre.auto.5ea15f52bdfa"),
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

        center.beginCard(SreI18n.tr("sre.auto.7696d47abc4b"), SRETheme.GOLD);
        if (active) {
            center.text(SreI18n.tr("sre.auto.e794551a8c78") + activeId + SreI18n.tr("sre.auto.373d479eafa6"), SRETheme.RED);
            paneButton(center, SreI18n.tr("sre.auto.40175b303838") + activeId, null, () -> selectPackage(activeId));
        }
        center.text(SreI18n.tr("sre.auto.cc052e8f92ec"), SRETheme.TEXT);
        mapIdInputBox = makeBox(center.boxX(), 0, center.boxW(), 20, 128, oldId, SreI18n.tr("sre.auto.33e3e0c67869"));
        center.addWidget(mapIdInputBox, center.boxX(), center.cursorY);
        center.cursorY += 24;

        center.text(SreI18n.tr("sre.auto.47e6369eb796"), SRETheme.TEXT);
        originXBox = makeBox(center.boxX(), 0, 10, 20, 16, oldX, "X");
        originYBox = makeBox(center.boxX(), 0, 10, 20, 16, oldY, "Y");
        originZBox = makeBox(center.boxX(), 0, 10, 20, 16, oldZ, "Z");
        paneTripleBoxes(center, originXBox, originYBox, originZBox);
        paneButtonPair(center,
                SreI18n.tr("sre.auto.9196a01ba066"), () -> setOriginBoxes(playerBlockPos()),
                SreI18n.tr("sre.auto.dddff7120e54"), () -> {
                    if (active) {
                        MapEditorClient.showBanner(SreI18n.tr("sre.auto.e794551a8c78") + activeId + SreI18n.tr("sre.auto.0703389967b9"));
                        return;
                    }
                    String id = mapIdInputBox.getValue().trim();
                    if (id.isEmpty() || packageExists(id)) {
                        MapEditorClient.showBanner(SreI18n.tr("sre.auto.4851c1ce59f2"));
                        return;
                    }
                    awaitingEditId = id;
                    sendAt(ActionType.CREATE_NEW_MAP, id);
                });
        center.endCard();

        center.beginCard(SreI18n.tr("sre.auto.a0187affdb95"), SRETheme.BLUE);
        paneButtonPair(center,
                SreI18n.tr("sre.auto.227cdf74ec17"), () -> sendPackage(new MapEditorActionC2SPayload(
                        ActionType.SWITCH_ACTIVE_MAP, "", "random", "", 0, 0, 0, 0, 0, 0, 0f, 0f, 0)),
                SreI18n.tr("sre.auto.595985a1f2a7"), () -> sendPackage(MapEditorActionC2SPayload.simple(ActionType.REQUEST_MAP_LIST)));
        center.endCard();

        // Right Pane: Import external package
        String prevFile = importFileBox != null ? importFileBox.getValue() : "";
        String prevTargetId = importTargetIdBox != null ? importTargetIdBox.getValue() : "";
        right.beginCard(SreI18n.tr("sre.auto.adecb8803c8a"), SRETheme.GOLD);
        right.text(SreI18n.tr("sre.auto.b1d30c911f24"), SRETheme.TEXT);
        importFileBox = makeBox(right.boxX(), 0, right.boxW(), 20, 128, prevFile, SreI18n.tr("sre.auto.5a8df054765c"));
        right.addWidget(importFileBox, right.boxX(), right.cursorY);
        right.cursorY += 24;

        right.text(SreI18n.tr("sre.auto.cc737734de8c"), SRETheme.TEXT);
        importTargetIdBox = makeBox(right.boxX(), 0, right.boxW(), 20, 128, prevTargetId, SreI18n.tr("sre.auto.37a01859ced3"));
        importTargetIdBox.setResponder(v -> importIdAuto = v.isBlank());
        importFileBox.setResponder(v -> {
            if (importIdAuto && importTargetIdBox != null) {
                importTargetIdBox.setValue(stripMapExtension(v));
            }
        });
        right.addWidget(importTargetIdBox, right.boxX(), right.cursorY);
        right.cursorY += 24;

        paneButton(right, SreI18n.tr("sre.auto.359a5a954e08"), null, () -> {
            String filename = importFileBox.getValue().trim();
            if (!filename.isEmpty()) sendPackage(new MapEditorActionC2SPayload(ActionType.PREVIEW_IMPORT,
                    "", filename, "", 0, 0, 0, 0, 0, 0, 0f, 0f, 0));
        });
        paneButtonPair(right,
                SreI18n.tr("sre.auto.f0a46b699bf2"), () -> importPackage(false),
                SreI18n.tr("sre.auto.d035727f97b0"), () -> {
                    String targetId = resolveImportTargetId();
                    if (!targetId.isEmpty()) {
                        confirm(SreI18n.tr("sre.auto.a08ae948ce55") + targetId + SreI18n.tr("sre.auto.a1d5bcf44429"), () -> importPackage(true));
                    }
                });
        right.endCard();

        right.beginCard(SreI18n.tr("sre.auto.0a2ded770006"), SRETheme.MUTED);
        paneButton(right, SreI18n.tr("sre.auto.ca1a9131aaab"), null, () ->
                Minecraft.getInstance().setScreen(new MapBuildHelperScreen(playerBlockPos(), 3)));
        right.endCard();
    }

    // ------------------------ Mode 2: 3D Scene Outliner ------------------------

    private void buildOutlinerComposite(ScrollPane center, ScrollPane right) {
        MapPackageManifest m = MapEditorClient.manifest();
        var st = MapEditorClient.state();
        if (m == null || st == null) return;
        String sel = MapEditorClient.selectedId();

        center.beginCard(SreI18n.tr("sre.auto.e16cc03cb567"), SRETheme.GOLD);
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
                SreI18n.tr("sre.auto.31dfe0af640d") + MapEditorClient.axisLock().label, () -> { MapEditorClient.setAxisLock(MapEditorClient.axisLock().next()); requestRebuild(); },
                SreI18n.tr("sre.auto.36d9e37fd0c8") + MapEditorClient.snapStep(), () -> { MapEditorClient.cycleSnapStep(); requestRebuild(); });
        paneButtonPair(center,
                SreI18n.tr("sre.auto.c20f5bfa3921") + st.undoCount() + ")", () -> MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.UNDO)),
                SreI18n.tr("sre.auto.027ba7c35e1c") + st.redoCount() + ")", () -> MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.REDO)));
        center.endCard();

        center.beginCard(SreI18n.tr("sre.auto.002df904d3fd"), SRETheme.BLUE);
        paneButtonTriple(center,
                SreI18n.tr("sre.auto.d762c8f38e6a"), () -> {
                    Vec3 p = playerPos();
                    MapEditorClient.send(new MapEditorActionC2SPayload(
                            ActionType.ADD_ROOM, "", "", "", p.x, p.y, p.z, 0, 0, 0, 0f, 0f, 0));
                },
                SreI18n.tr("sre.auto.a22ebead8b52"), () -> MapEditorClient.sendAddTask(playerBlockPos(), MapEditorClient.brushTaskType(), ""),
                SreI18n.tr("sre.auto.e0d3b0e2b3a6"), () -> {
                    BlockPos bp = playerBlockPos();
                    MapEditorClient.send(new MapEditorActionC2SPayload(
                            ActionType.ADD_WAYPOINT, "", SreI18n.tr("sre.auto.33a83cbac913") + (m.waypoints.size() + 1), "",
                            bp.getX(), bp.getY(), bp.getZ(), 0, 0, 0, 0f, 0f, 0xFFD4AF37));
                });
        paneButtonTriple(center,
                SreI18n.tr("sre.auto.51367eed578e"), () -> MapEditorClient.send(new MapEditorActionC2SPayload(
                        ActionType.RESCAN_TASKS, "", "", "", 0, 0, 0, 0, 0, 0, 0f, 0f, 1)),
                SreI18n.tr("sre.auto.655a7801dfcd"), () -> {
                    MapEditorClient.send(MapEditorActionC2SPayload.target(ActionType.TELEPORT_TO, "session:home"));
                    if (!hasShiftDown()) onClose();
                },
                SreI18n.tr("sre.auto.c41ba4f9527f"), () -> {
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

        right.beginCard(SreI18n.tr("sre.auto.ed468b0e0b0f"), SRETheme.GOLD);
        right.text(SreI18n.tr("sre.auto.879c241d83ef"), SRETheme.TEXT);
        voteNameBox = makeBox(right.boxX(), 0, right.boxW(), 20, 64, oldVName, SreI18n.tr("sre.auto.3705263fe24e"));
        right.addWidget(voteNameBox, right.boxX(), right.cursorY);
        right.cursorY += 23;

        right.text(SreI18n.tr("sre.auto.a3bf9ab8c62b"), SRETheme.TEXT);
        voteDescBox = makeBox(right.boxX(), 0, right.boxW(), 20, 256, oldVDesc, SreI18n.tr("sre.auto.3fe7fa3cd03f"));
        right.addWidget(voteDescBox, right.boxX(), right.cursorY);
        right.cursorY += 23;

        right.text(SreI18n.tr("sre.auto.7fa944ff91d7"), SRETheme.TEXT);
        voteMinBox = makeBox(right.boxX(), 0, 10, 20, 8, oldVMin, SreI18n.tr("sre.auto.4c29823712d5"));
        voteMaxBox = makeBox(right.boxX(), 0, 10, 20, 8, oldVMax, SreI18n.tr("sre.auto.758ec92504ea"));
        panePairBoxes(right, voteMinBox, voteMaxBox);

        SreSwitchButton voteToggle = SreSwitchButton.toggle(font, Component.literal(SreI18n.tr("sre.auto.3e57507f44ad")),
                voteCanSelect, sw -> Component.literal(sw.isOn() ? SreI18n.tr("sre.auto.cc42dd3170fd") : SreI18n.tr("sre.auto.b15d91274e9f")), v -> voteCanSelect = v)
                .at(right.boxX(), 0, right.boxW(), ROW_H);
        right.addWidget(voteToggle, right.boxX(), right.cursorY);
        right.cursorY += ROW_H + 4;

        paneButton(right, SreI18n.tr("sre.auto.795bd825b57e"), null, () -> {
            int minC = Math.max(1, (int) Math.round(parseD(voteMinBox, m.vote.minCount)));
            int maxC = Math.max(minC, (int) Math.round(parseD(voteMaxBox, m.vote.maxCount)));
            MapEditorClient.send(new MapEditorActionC2SPayload(
                    ActionType.UPDATE_VOTE_META, "", voteNameBox.getValue().trim(), voteDescBox.getValue().trim(),
                    minC, maxC, 0, 0, 0, 0, 0f, 0f, voteCanSelect ? 1 : 0));
        });
        right.endCard();

        right.beginCard(SreI18n.tr("sre.auto.d576549e0e78"), SRETheme.AMBER);
        right.text(SreI18n.tr("sre.auto.e904ba1686ca") + st.origin().getX() + ", " + st.origin().getY() + ", " + st.origin().getZ() + ")", SRETheme.BODY);
        right.text(SreI18n.tr("sre.auto.6967a5f2948f"), SRETheme.TEXT);
        roomCountBox = makeBox(right.boxX(), 0, 10, 20, 8, oldRoomCount, SreI18n.tr("sre.auto.fc41a39729eb"));
        int half = (right.boxW() - 4) / 2;
        roomCountBox.setWidth(half);
        right.addWidget(roomCountBox, right.boxX(), right.cursorY);
        SreButton rcBtn = SreButton.create(Component.literal(SreI18n.tr("sre.auto.aea2b9ce55ff")), b -> {
            int rc = Math.max(1, (int) Math.round(parseD(roomCountBox, m.roomCount)));
            MapEditorClient.send(new MapEditorActionC2SPayload(
                    ActionType.SET_ROOM_COUNT, "", "", "", 0, 0, 0, 0, 0, 0, 0f, 0f, rc));
        }).bounds(right.boxX() + half + 4, 0, right.boxW() - half - 4, 20).build();
        right.addWidget(rcBtn, right.boxX() + half + 4, right.cursorY);
        right.cursorY += 24;

        paneButtonPair(right,
                SreI18n.tr("sre.auto.92ebab186434"), () -> {
                    BlockPos bp = playerBlockPos();
                    confirm(SreI18n.tr("sre.auto.12d8ecd99606") + bp.toShortString() + SreI18n.tr("sre.auto.283847f755d1"), () ->
                            MapEditorClient.send(new MapEditorActionC2SPayload(
                                    ActionType.SET_ORIGIN, "", "", "", bp.getX(), bp.getY(), bp.getZ(),
                                    0, 0, 0, 0f, 0f, 0)));
                },
                SreI18n.tr("sre.auto.465992e2b291"), () -> {
                    BlockPos bp = playerBlockPos();
                    confirm(SreI18n.tr("sre.auto.c63aade32812") + bp.toShortString() + "？", () ->
                            MapEditorClient.send(new MapEditorActionC2SPayload(
                                    ActionType.SET_ORIGIN, "", "", "", bp.getX(), bp.getY(), bp.getZ(),
                                    0, 0, 0, 0f, 0f, 1)));
                });
        right.endCard();

        right.beginCard(SreI18n.tr("sre.auto.1fac0fad4519"), SRETheme.GREEN);
        paneButtonPair(right,
                ui("save_apply"), () -> saveAction("apply"),
                ui("save_exit"), () -> saveAction("exit"));
        paneButton(right, SreI18n.tr("sre.auto.ca1a9131aaab"), null, () ->
                Minecraft.getInstance().setScreen(new MapBuildHelperScreen(playerBlockPos(), 3)));
        right.endCard();
    }

    private void buildSelectedObjectCard(ScrollPane p, MapPackageManifest m,
            MapEditorNetwork.MapEditorStateS2CPayload st, String sel) {
        p.beginCard(SreI18n.tr("sre.auto.c80367b3ab48") + MapEditorClient.friendlyObjectName(sel), SRETheme.TITLE);
        if (sel == null || sel.isBlank()) {
            p.text(SreI18n.tr("sre.auto.0ecccc884ed9"), SRETheme.MUTED);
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
                    SreI18n.tr("sre.auto.415caa6dbebf"), () -> MapEditorClient.send(new MapEditorActionC2SPayload(
                            ActionType.SET_AREA, sel, "", "",
                            parseD(inspX, finalBox.minX), parseD(inspY, finalBox.minY), parseD(inspZ, finalBox.minZ),
                            parseD(inspX2, finalBox.maxX), parseD(inspY2, finalBox.maxY), parseD(inspZ2, finalBox.maxZ),
                            0f, 0f, 0)),
                    SreI18n.tr("sre.auto.2214d901706a"), () -> {
                        MapEditorClient.setToolMode(MapEditorClient.ToolMode.GIZMO_RESIZE);
                        onClose();
                    });
            paneButtonPair(p,
                    SreI18n.tr("sre.auto.b9561f9cdff8"), () -> applyBlockSelectionToArea(sel, st),
                    SreI18n.tr("sre.auto.7e0abe1efb92"), () -> teleportToSelectedObject(m, sel));
        } else {
            Vec3 anchor = MapEditorClient.getObjectAnchor(m, sel);
            if (anchor == null) anchor = playerPos();
            p.text(SreI18n.tr("sre.auto.7facf3c65b70"), SRETheme.MUTED);
            inspX = makeBox(p.boxX(), 0, 10, 20, 20, fmt(anchor.x), "X");
            inspY = makeBox(p.boxX(), 0, 10, 20, 20, fmt(anchor.y), "Y");
            inspZ = makeBox(p.boxX(), 0, 10, 20, 20, fmt(anchor.z), "Z");
            paneTripleBoxes(p, inspX, inspY, inspZ);

            if ("point:spectatorSpawn".equals(sel)) {
                p.text(SreI18n.tr("sre.auto.93962e0360a3"), SRETheme.MUTED);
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
                    paneButton(p, SreI18n.tr("sre.auto.132680c52cf5") + meta.name() + " (" + inspTaskType + ") ▸", null, () -> {
                        int nextType = nextTaskType(inspTaskType);
                        MapEditorClient.setBrushTaskType(nextType);
                        MapEditorClient.send(new MapEditorActionC2SPayload(
                                ActionType.UPDATE_TASK, sel, tp.label, tp.minigameId,
                                tp.x, tp.y, tp.z, 0, 0, 0, 0f, 0f, nextType));
                    });
                    inspLabelBox = makeBox(p.boxX(), 0, p.boxW(), 20, 64, tp.label, SreI18n.tr("sre.auto.17f2c7bbcf9a"));
                    p.addWidget(inspLabelBox, p.boxX(), p.cursorY);
                    p.cursorY += 23;
                }
            }

            Vec3 finalAnchor = anchor;
            paneButtonPair(p,
                    SreI18n.tr("sre.auto.375a9ac9fd6a"), () -> {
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
                    SreI18n.tr("sre.auto.04f05befe7d8"), () -> {
                        onClose();
                        MapEditorClient.setToolMode(MapEditorClient.ToolMode.GIZMO_MOVE);
                        MapEditorClient.beginGrab(sel, MapEditorClient.GizmoHandle.NONE);
                    });

            if ("point:spectatorSpawn".equals(sel)) {
                paneButton(p, SreI18n.tr("sre.auto.e24e97077340"), null, () -> {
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
                SreI18n.tr("sre.auto.2162ca8cfa71"), () -> teleportToSelectedObject(m, sel),
                SreI18n.tr("sre.auto.77be8e9ffea9"), () -> {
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
            paneButton(p, SreI18n.tr("sre.auto.90c9c84fcb48"), null, () -> deleteSelectedObject(sel));
        }
        p.endCard();
    }

    // ------------------------ Mode 3: Block Selection & Batch Tools ------------------------

    private void buildBlocksComposite(ScrollPane center, ScrollPane right) {
        var st = MapEditorClient.state();
        var m = MapEditorClient.manifest();
        if (st == null || m == null) return;

        center.beginCard(SreI18n.tr("sre.auto.546a96690b12"), SRETheme.GOLD);
        BlockPos p1 = st.selPos1(), p2 = st.selPos2();
        center.text("Pos1：" + (p1 == null ? SreI18n.tr("sre.auto.fe2d26a257d6") : p1.toShortString()), p1 == null ? SRETheme.MUTED : SRETheme.TEXT);
        center.text("Pos2：" + (p2 == null ? SreI18n.tr("sre.auto.fe2d26a257d6") : p2.toShortString()), p2 == null ? SRETheme.MUTED : SRETheme.TEXT);
        if (p1 != null && p2 != null) {
            int sx = Math.abs(p1.getX() - p2.getX()) + 1;
            int sy = Math.abs(p1.getY() - p2.getY()) + 1;
            int sz = Math.abs(p1.getZ() - p2.getZ()) + 1;
            long vol = (long) sx * sy * sz;
            center.text(String.format(Locale.ROOT, SreI18n.tr("sre.auto.ee1ba758cb92"), sx, sy, sz, vol),
                    vol > 65536 ? SRETheme.RED : SRETheme.GREEN);
        }
        center.text(SreI18n.tr("sre.auto.b199715eafae") + st.origin().getX() + ", " + st.origin().getY() + ", " + st.origin().getZ()
                + SreI18n.tr("sre.auto.29760738b3e8") + m.blockSize.x + "×" + m.blockSize.y + "×" + m.blockSize.z, SRETheme.BODY);
        center.text(SreI18n.tr("sre.auto.664dafdebd7a") + (st.hasClipboard()
                ? st.clipX() + "×" + st.clipY() + "×" + st.clipZ() : SreI18n.tr("sre.auto.b7612b71c085")), SRETheme.BLUE);
        center.endCard();

        center.beginCard(SreI18n.tr("sre.auto.7f56efa68eb1"), SRETheme.BLUE);
        paneButtonPair(center,
                SreI18n.tr("sre.auto.085eaa6378bc"), () -> MapEditorClient.sendBlockSelection(1, playerBlockPos()),
                SreI18n.tr("sre.auto.f90a5e5c16cc"), () -> MapEditorClient.sendBlockSelection(2, playerBlockPos()));
        paneButtonPair(center,
                SreI18n.tr("sre.auto.006f79f8ef1f"), () -> MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.BLOCK_COPY)),
                SreI18n.tr("sre.auto.6e8611cc9ab2"), () -> {
                    BlockPos bp = playerBlockPos();
                    MapEditorClient.send(new MapEditorActionC2SPayload(
                            ActionType.BLOCK_PASTE, "", "", "", bp.getX(), bp.getY(), bp.getZ(), 0, 0, 0, 0f, 0f, 0));
                });
        paneButtonPair(center,
                SreI18n.tr("sre.auto.3acf9f76dbc6"), () -> MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.EXPAND_PASTE_BOUNDS)),
                SreI18n.tr("sre.auto.7b0c6dcf6138"), () -> confirm(SreI18n.tr("sre.auto.b4ea2d96a944"),
                        () -> MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.REVERT_BLOCKS))));
        center.endCard();

        // Right Pane: Fill, replace, pack
        String oldFill = fillBlockBox != null && !fillBlockBox.getValue().isBlank() ? fillBlockBox.getValue() : "minecraft:stone";
        String oldFrom = replaceFromBox != null && !replaceFromBox.getValue().isBlank() ? replaceFromBox.getValue() : "minecraft:stone";
        String oldTo = replaceToBox != null && !replaceToBox.getValue().isBlank() ? replaceToBox.getValue() : "minecraft:deepslate";

        right.beginCard(SreI18n.tr("sre.auto.d51c14cbef78"), SRETheme.GOLD);
        fillBlockBox = makeBox(right.boxX(), 0, right.boxW(), 20, 128, oldFill, SreI18n.tr("sre.auto.3f52ce5b8140"));
        right.addWidget(fillBlockBox, right.boxX(), right.cursorY);
        right.cursorY += 23;
        paneButtonQuad(right,
                SreI18n.tr("sre.auto.452d1576b0e0"), () -> fillBlockBox.setValue("minecraft:stone"),
                SreI18n.tr("sre.auto.e81cc60bbd25"), () -> fillBlockBox.setValue("minecraft:deepslate"),
                SreI18n.tr("sre.auto.321b963ed16a"), () -> fillBlockBox.setValue("minecraft:barrier"),
                SreI18n.tr("sre.auto.e81b845476f3"), () -> fillBlockBox.setValue("minecraft:light"));
        paneButtonPair(right,
                SreI18n.tr("sre.auto.006f2668f472"), () -> {
                    String spec = fillBlockBox.getValue().trim();
                    if (!spec.isEmpty()) MapEditorClient.send(new MapEditorActionC2SPayload(
                            ActionType.BLOCK_FILL, "", spec, "", 0, 0, 0, 0, 0, 0, 0f, 0f, 0));
                },
                SreI18n.tr("sre.auto.417a66fb8e31"), () -> confirm(SreI18n.tr("sre.auto.4de4de908209"), () ->
                        MapEditorClient.send(MapEditorActionC2SPayload.simple(ActionType.BLOCK_CLEAR))));
        right.endCard();

        right.beginCard(SreI18n.tr("sre.auto.fc949f3b4957"), SRETheme.AMBER);
        replaceFromBox = makeBox(right.boxX(), 0, 10, 20, 128, oldFrom, SreI18n.tr("sre.auto.7f383372dc13"));
        replaceToBox = makeBox(right.boxX(), 0, 10, 20, 128, oldTo, SreI18n.tr("sre.auto.5fd521e3fdb9"));
        panePairBoxes(right, replaceFromBox, replaceToBox);
        paneButton(right, SreI18n.tr("sre.auto.791627ad7bda"), null, () -> {
            String from = replaceFromBox.getValue().trim();
            String to = replaceToBox.getValue().trim();
            if (!from.isEmpty() && !to.isEmpty()) MapEditorClient.send(new MapEditorActionC2SPayload(
                    ActionType.BLOCK_REPLACE, "", from, to, 0, 0, 0, 0, 0, 0, 0f, 0f, 0));
        });
        right.endCard();

        right.beginCard(SreI18n.tr("sre.auto.6fe45af31820"), SRETheme.GREEN);
        paneButtonPair(right,
                SreI18n.tr("sre.auto.ab0f9bd20b01"), () -> saveAction(""),
                SreI18n.tr("sre.auto.1f2254c308c1"), () -> MapEditorClient.send(new MapEditorActionC2SPayload(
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
            MapEditorClient.showBanner(SreI18n.tr("sre.auto.3b7afc9c1741"));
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
        if (action == ActionType.LOAD_MAP_AT) confirm(SreI18n.tr("sre.auto.aa8dc87a9f9f") + origin.toShortString() + SreI18n.tr("sre.auto.2424667abcf7") + id + SreI18n.tr("sre.auto.5c5f78d324b3"), send);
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
            MapEditorClient.showBanner(SreI18n.tr("sre.auto.d1567e9d54f3"));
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
        }, Component.literal(SreI18n.tr("sre.auto.43d586cd6cf1")), Component.literal(message),
                Component.literal(SreI18n.tr("sre.auto.e83a256e4f5b")), Component.translatable("gui.cancel")));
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
        g.drawString(font, SreI18n.tr("sre.auto.255397934828"), tx, ty, SRETheme.TITLE, false);
        tx += font.width(SreI18n.tr("sre.auto.255397934828")) + 10;

        String liveId = activeWorldMapId();
        String liveBadge = SreI18n.tr("sre.auto.f3fad2f79551") + (liveId.isEmpty() ? SreI18n.tr("sre.auto.467b3e031441") : liveId);
        g.drawString(font, liveBadge, tx, ty, liveId.isEmpty() ? SRETheme.MUTED : SRETheme.BLUE, false);
        tx += font.width(liveBadge) + 10;

        if (MapEditorClient.isActive()) {
            var st = MapEditorClient.state();
            boolean dirty = st.dirtyMeta() || st.dirtyBlocks();
            String editBadge = SreI18n.tr("sre.auto.9cda6738c134") + st.mapId() + (dirty ? SreI18n.tr("sre.auto.e782288a215d") : " ✓");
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
        String rightHint = String.format(Locale.ROOT, SreI18n.tr("sre.auto.07e794a83c25"),
                bp.getX(), bp.getY(), bp.getZ());
        int hintW = font.width(rightHint);
        int hintX = panelX + panelW - PAD - hintW;
        if (hintX > panelX + panelW / 2 - 40) {
            g.drawString(font, rightHint, hintX, footerY + 5, SRETheme.MUTED, false);
        }

        String banner = MapEditorClient.statusBanner();
        String stateStatus = MapEditorClient.state() != null ? MapEditorClient.state().statusMessage() : "";
        String visibleStatus = isUiBusy() ? SreI18n.tr("sre.auto.6e722b9a565b") + (stateStatus.isBlank() ? banner : stateStatus)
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
