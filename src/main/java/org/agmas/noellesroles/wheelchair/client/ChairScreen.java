package org.agmas.noellesroles.wheelchair.client;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.gui.widget.SreTabButton;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.ui.UiText;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.wheelchair.ChairData.*;
import org.agmas.noellesroles.wheelchair.ChairGuide;
import org.agmas.noellesroles.wheelchair.ChairFrame;
import org.agmas.noellesroles.wheelchair.ChairManagement;
import org.agmas.noellesroles.wheelchair.ModuleInteractionCondition;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.*;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

final class ChairScreen extends Screen {
    private enum Tab {
        GUNSMITH("chair.gunsmith.tab.gunsmith"),
        TUNING("chair.gunsmith.tab.tuning"),
        MOUNTS("chair.gunsmith.tab.mounts");

        final String key;
        Tab(String key) { this.key = key; }
    }

    private enum Category {
        ALL("chair.gunsmith.cat.all"),
        SEAT("chair.gunsmith.cat.seat"),
        BEARING("chair.gunsmith.cat.bearing"),
        GEAR("chair.gunsmith.cat.gear"),
        POWER("chair.gunsmith.cat.power"),
        WEAPON("chair.gunsmith.cat.weapon"),
        EXT("chair.gunsmith.cat.ext");

        final String key;
        Category(String key) { this.key = key; }

        boolean matches(String behavior) {
            return switch (this) {
                case ALL -> true;
                case SEAT -> "seat".equals(behavior);
                case BEARING -> behavior.endsWith("_bearing");
                case GEAR -> "wheel".equals(behavior) || "track".equals(behavior);
                case POWER -> "battery".equals(behavior) || "motor".equals(behavior) || "lamp".equals(behavior);
                case WEAPON -> "cannon".equals(behavior) || "grapple".equals(behavior) || "shock_gun".equals(behavior);
                case EXT -> "dock".equals(behavior) || "cargo".equals(behavior) || "body".equals(behavior);
            };
        }
    }

    private record DockItem(
            boolean isRemove,
            String moduleId,
            ItemStack icon,
            Component label,
            int weight,
            int invIndex,
            boolean owned,
            boolean compatible,
            boolean freeOverride,
            @Nullable JsonObject invJson
    ) {}

    private static final String[] TAG_CHIPS = {
            "#seat", "#bearing", "#wheel", "#running_gear", "#power", "#light", "#wepon", "#accessory", "#storage", "#vehicle_body", "*"
    };

    final int entity;
    private final @Nullable Screen parentScreen;
    private final ChairPreview preview = new ChairPreview();
    private ChairManagement.View view;
    private JsonObject slots, catalog, draft;
    private JsonArray inventoryModules = new JsonArray();
    private Set<String> ownedTools = Set.of();
    private @Nullable JsonObject activeWork;
    private boolean creativeMode;
    private String lockLabel = "";
    private boolean fromInventory;

    private String selected = "";
    private Tab activeTab = Tab.GUNSMITH;
    private boolean mountRulesSubpage;
    private Category activeCategory = Category.ALL;
    private String searchQuery = "";
    private boolean freeMix;
    private boolean showAllCatalog;
    private int dockScroll;

    private boolean awaiting;
    private int ticks;
    private int base;
    private int slotLimit;
    private String pendingSlot;

    // 3D 视口交互状态
    private boolean dragging;
    private int dragButton = -1;
    private float previewRotOverride;
    private boolean hasRotOverride;

    // 布局缓存
    private int left, top, panelW, panelH;
    private int stageX, stageY, stageW, stageH;
    private int viewX, viewY, viewW, viewH;
    private int dockX, dockY, dockW, dockH;
    private int rightX, rightY, rightW, rightH;
    private int statsBottomY;
    private int freeMixX, freeMixY, freeMixW, freeMixH;
    private boolean hasFreeMixSwitch;

    // 控件引用
    private final Map<String, EditBox> fields = new LinkedHashMap<>();
    private final Map<String, Float> tuningValues = new LinkedHashMap<>();
    private @Nullable EditBox searchBox;
    private @Nullable EditBox limitBox;
    private @Nullable GunsmithSlider mountPosXSlider, mountPosYSlider, mountPosZSlider, mountYawSlider, mountSizeSlider;

    // 创造物品栏单模块属性 / 子挂点编辑模式
    private @Nullable Screen inventoryScreen;
    private ItemStack original = ItemStack.EMPTY;
    private boolean catalogDefault;
    private int inventorySlot;
    private boolean propertiesMode;
    private boolean mountEditor;
    private String mountOwner;
    private JsonObject vehicleSlots;
    private JsonObject propertyValues;
    private ItemStack propertyIcon = ItemStack.EMPTY;
    private Component feedback = Component.empty();

    private final List<DockItem> dockItems = new ArrayList<>();
    private final List<int[]> dockCardBounds = new ArrayList<>();
    private final List<int[]> catChipBounds = new ArrayList<>();
    private final List<Category> catChipValues = new ArrayList<>();
    private final List<int[]> tagChipBounds = new ArrayList<>();
    private final List<String> tagChipValues = new ArrayList<>();

    ChairScreen(ChairManagement.View view) {
        this(null, view);
    }

    ChairScreen(@Nullable Screen parentScreen, ChairManagement.View view) {
        super(tr("gunsmith.title"));
        this.parentScreen = parentScreen;
        this.entity = view.entity();
        update(view);
    }

    ChairScreen(Screen parent, ItemStack stack, boolean catalogDefault, int inventorySlot) {
        super(stack.getHoverName());
        this.parentScreen = parent;
        this.entity = -1;
        this.inventoryScreen = parent;
        this.original = stack.copy();
        this.catalogDefault = catalogDefault;
        this.inventorySlot = inventorySlot;
        var module = stack.get(ModDataComponentTypes.CHAIR_MODULE);
        var def = module == null ? null : ChairGuide.client.modules().get(module.type());
        this.propertyIcon = original;
        this.propertyValues = new JsonObject();
        if (def != null && module != null) {
            module.properties(def).forEach((k, v) -> {
                propertyValues.addProperty(k, v);
                tuningValues.put(k, v);
            });
        }
        this.propertiesMode = true;
        this.creativeMode = true;
    }

    @Nullable Screen parentScreen() {
        return inventoryScreen != null ? inventoryScreen : parentScreen;
    }

    private boolean editable() {
        return inventoryScreen != null || (view != null && view.editable());
    }

    private boolean isCreativeEditable() {
        return editable() && creativeMode;
    }

    private static net.minecraft.network.chat.MutableComponent tr(String key, Object... args) {
        return Component.translatable("chair." + key, args);
    }

    void update(ChairManagement.View next) {
        if (mountEditor) return;
        boolean firstOpen = view == null;
        boolean modeChanged = view == null || next.editable() != view.editable();
        var json = JsonParser.parseString(next.json()).getAsJsonObject();
        slotLimit = json.get("slotLimit").getAsInt();
        preview.frame = json.has("frame") ? ChairFrame.parse(json.get("frame").getAsString()) : ChairFrame.STANDARD;
        creativeMode = json.has("creative") && json.get("creative").getAsBoolean();
        fromInventory = json.has("fromInventory") && json.get("fromInventory").getAsBoolean();
        String oldLock = lockLabel;
        lockLabel = json.has("lock") ? json.get("lock").getAsString() : "";
        slots = json.getAsJsonObject("slots");
        catalog = json.getAsJsonObject("catalog");
        inventoryModules = json.has("inventoryModules") ? json.getAsJsonArray("inventoryModules") : new JsonArray();
        var nextWork = json.has("work") && json.get("work").isJsonObject() ? json.getAsJsonObject("work") : null;
        boolean workStateChanged = (activeWork == null) != (nextWork == null);
        activeWork = nextWork;

        Set<String> tools = new HashSet<>();
        if (json.has("ownedTools")) {
            for (var el : json.getAsJsonArray("ownedTools")) tools.add(el.getAsString());
        }
        ownedTools = Set.copyOf(tools);

        boolean revChanged = view != null && next.revision() != base;
        view = next;

        if (json.has("selectedModule")) {
            selected = json.get("selectedModule").getAsString();
            if (creativeMode && next.editable()) {
                activeTab = Tab.TUNING;
            }
        }
        if (pendingSlot != null && slots.has(pendingSlot)) {
            selected = pendingSlot;
            pendingSlot = null;
            revChanged = true;
        }
        if (!slots.has(selected)) {
            selected = slots.keySet().stream().findFirst().orElse("");
            revChanged = true;
        }
        if (!creativeMode && activeTab != Tab.GUNSMITH) {
            activeTab = Tab.GUNSMITH;
        }

        boolean shouldReset = firstOpen || modeChanged || !oldLock.equals(lockLabel) || awaiting || workStateChanged
                || (activeTab != Tab.MOUNTS && activeTab != Tab.TUNING && revChanged);
        if (firstOpen && slots.has(selected)) {
            preview.focusSlot(slots.getAsJsonObject(selected).getAsJsonObject("spec"));
        }
        if (shouldReset) {
            awaiting = false;
            hasRotOverride = false;
            loadDraft();
            if (minecraft != null) rebuildWidgets();
        } else {
            base = view.revision();
            rebuildDockItems();
        }
    }

    private void loadDraft() {
        if (view != null) base = view.revision();
        draft = slots != null && slots.has(selected)
                ? slots.getAsJsonObject(selected).getAsJsonObject("spec").deepCopy()
                : JsonParser.parseString("{\"name\":\"slot\",\"position\":[0,0.5,0.48],\"yaw\":0,\"size\":0.34,\"load\":8,\"allow\":[],\"install\":{\"ticks\":40},\"remove\":{\"ticks\":60}}").getAsJsonObject();
        if (!draft.has("size_range")) draft.add("size_range", new JsonObject());
        if (!draft.has("deny")) draft.add("deny", new JsonArray());

        tuningValues.clear();
        if (inventoryScreen == null && slots != null && slots.has(selected)) {
            var entry = slots.getAsJsonObject(selected);
            if (entry.has("properties")) {
                for (var e : entry.getAsJsonObject("properties").entrySet()) {
                    tuningValues.put(e.getKey(), e.getValue().getAsFloat());
                }
            }
        }
        dockScroll = 0;
        rebuildDockItems();
    }

    private String installed() {
        if (slots == null) return "";
        var entry = slots.getAsJsonObject(selected);
        return entry != null && entry.has("module") ? entry.get("module").getAsString() : "";
    }

    private void select(String id) {
        if (id.equals(selected)) return;
        selected = id;
        hasRotOverride = false;
        feedback = Component.empty();
        loadDraft();
        if (slots != null && slots.has(selected)) {
            preview.focusSlot(slots.getAsJsonObject(selected).getAsJsonObject("spec"));
        }
        rebuildWidgets();
    }

    private void send(String action, String id, String data) {
        if (!editable() || awaiting || id.length() > 48 || data.length() > 4096) return;
        if (mountEditor) {
            try {
                changeMount(id, "delete".equals(action) ? null : JsonParser.parseString(data).getAsJsonObject());
            } catch (RuntimeException invalid) {
                feedback = tr("invalid");
            }
            return;
        }
        awaiting = true;
        ClientPlayNetworking.send(new ChairManagement.Request(entity, base, action, id, data));
    }

    private void rebuildDockItems() {
        dockItems.clear();
        if (inventoryScreen != null || slots == null || catalog == null || !slots.has(selected)) return;

        String currentMod = installed();
        SlotSpec spec = SlotSpec.CODEC.parse(JsonOps.INSTANCE, draft).result().orElse(null);
        if (spec == null) return;

        if (!currentMod.isEmpty() && editable()) {
            dockItems.add(new DockItem(true, "", ItemStack.EMPTY, tr("remove"), 0, -1, true, true, false, null));
        }

        String q = searchQuery.trim().toLowerCase(Locale.ROOT);

        if (creativeMode) {
            List<String> ids = new ArrayList<>(catalog.keySet());
            Collections.sort(ids);
            for (String id : ids) {
                var defObj = catalog.getAsJsonObject(id);
                String behavior = defObj.has("behavior") ? defObj.get("behavior").getAsString() : "";
                if (!activeCategory.matches(behavior)) continue;
                var def = ModuleDefinition.CODEC.parse(JsonOps.INSTANCE, defObj).result().orElse(null);
                if (def == null) continue;
                boolean compat = spec.accepts(ResourceLocation.parse(id), def);
                if (!freeMix && !compat) continue;
                Component label = Component.translatableWithFallback("chair.module." + id.replace(':', '.'), id);
                if (!q.isEmpty() && !label.getString().toLowerCase(Locale.ROOT).contains(q) && !id.toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
                var icon = new ItemStack(BuiltInRegistries.ITEM.get(def.icon()));
                dockItems.add(new DockItem(false, id, icon, label, def.weight(), -1, true, compat, !compat && freeMix, null));
            }
            for (var el : inventoryModules) {
                var invObj = el.getAsJsonObject();
                if (!invObj.has("hasTree") || !invObj.get("hasTree").getAsBoolean()) continue;
                String id = invObj.get("module").getAsString();
                if (!catalog.has(id)) continue;
                var defObj = catalog.getAsJsonObject(id);
                var def = ModuleDefinition.CODEC.parse(JsonOps.INSTANCE, defObj).result().orElse(null);
                if (def == null || !activeCategory.matches(def.behavior())) continue;
                boolean compat = spec.accepts(ResourceLocation.parse(id), def);
                if (!freeMix && !compat) continue;
                Component label = Component.translatableWithFallback("chair.module." + id.replace(':', '.'), id);
                if (!q.isEmpty() && !label.getString().toLowerCase(Locale.ROOT).contains(q) && !id.toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
                var icon = new ItemStack(BuiltInRegistries.ITEM.get(def.icon()));
                dockItems.add(new DockItem(false, id, icon, label, def.weight(),
                        invObj.get("invIndex").getAsInt(), true, compat, !compat && freeMix, invObj));
            }
        } else {
            Map<String, JsonObject> ownedByType = new LinkedHashMap<>();
            for (var el : inventoryModules) {
                var invObj = el.getAsJsonObject();
                String id = invObj.get("module").getAsString();
                ownedByType.putIfAbsent(id, invObj);
            }
            if (!showAllCatalog && editable()) {
                for (var el : inventoryModules) {
                    var invObj = el.getAsJsonObject();
                    String id = invObj.get("module").getAsString();
                    if (!catalog.has(id)) continue;
                    var defObj = catalog.getAsJsonObject(id);
                    var def = ModuleDefinition.CODEC.parse(JsonOps.INSTANCE, defObj).result().orElse(null);
                    if (def == null || !activeCategory.matches(def.behavior())) continue;
                    if (!spec.accepts(ResourceLocation.parse(id), def)) continue;
                    Component label = Component.translatableWithFallback("chair.module." + id.replace(':', '.'), id);
                    if (!q.isEmpty() && !label.getString().toLowerCase(Locale.ROOT).contains(q) && !id.toLowerCase(Locale.ROOT).contains(q)) {
                        continue;
                    }
                    var icon = new ItemStack(BuiltInRegistries.ITEM.get(def.icon()));
                    dockItems.add(new DockItem(false, id, icon, label, def.weight(),
                            invObj.get("invIndex").getAsInt(), true, true, false, invObj));
                }
            } else {
                List<String> ids = new ArrayList<>(catalog.keySet());
                Collections.sort(ids);
                for (String id : ids) {
                    var defObj = catalog.getAsJsonObject(id);
                    var def = ModuleDefinition.CODEC.parse(JsonOps.INSTANCE, defObj).result().orElse(null);
                    if (def == null || !activeCategory.matches(def.behavior())) continue;
                    if (!spec.accepts(ResourceLocation.parse(id), def)) continue;
                    Component label = Component.translatableWithFallback("chair.module." + id.replace(':', '.'), id);
                    if (!q.isEmpty() && !label.getString().toLowerCase(Locale.ROOT).contains(q) && !id.toLowerCase(Locale.ROOT).contains(q)) {
                        continue;
                    }
                    var invObj = ownedByType.get(id);
                    boolean owned = invObj != null && editable();
                    int invIdx = owned ? invObj.get("invIndex").getAsInt() : -1;
                    var icon = new ItemStack(BuiltInRegistries.ITEM.get(def.icon()));
                    dockItems.add(new DockItem(false, id, icon, label, def.weight(), invIdx, owned, true, false, invObj));
                }
            }
        }
        int maxScroll = Math.max(0, dockItems.size() - visibleDockCols());
        dockScroll = Mth.clamp(dockScroll, 0, maxScroll);
    }

    private int visibleDockCols() {
        int innerW = Math.max(80, dockW - 36);
        return Math.max(1, innerW / 76);
    }

    private EditBox box(int x, int y, int w, String text, int max) {
        var widget = new EditBox(font, x, y, w, 16, Component.empty());
        widget.setMaxLength(max);
        widget.setValue(text);
        widget.setEditable(editable());
        return addRenderableWidget(widget);
    }

    private BrassActionButton actionBtn(int x, int y, int w, int h, Component label, boolean active, boolean primary, Runnable click) {
        var btn = new BrassActionButton(x, y, w, h, label, primary, b -> click.run());
        btn.active = active;
        return addRenderableWidget(btn);
    }

    @Override
    protected void init() {
        panelW = Math.min(width - 12, 760);
        panelH = Math.min(height - 12, 420);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;

        int headerH = 28;
        int pad = 6;
        int gap = 8;
        rightW = Mth.clamp((int) (panelW * 0.34f), 165, 224);
        stageX = left + pad;
        stageY = top + headerH + 4;
        stageW = panelW - pad * 2 - rightW - gap;
        rightX = stageX + stageW + gap;
        rightY = stageY;
        rightH = panelH - headerH - 10;

        boolean showDock = inventoryScreen == null && !mountEditor && !propertiesMode && activeTab == Tab.GUNSMITH;
        dockH = showDock ? 70 : 0;
        stageH = showDock ? (rightH - dockH - 4) : rightH;
        dockX = stageX;
        dockY = stageY + stageH + 4;
        dockW = stageW;

        boolean hasCamBar = !propertiesMode || mountEditor;
        int camBarH = hasCamBar ? 20 : 0;
        int workBarH = activeWork != null ? 30 : showDock ? 24 : 0;
        viewX = stageX + 2;
        viewY = stageY + camBarH + 1;
        viewW = stageW - 4;
        viewH = Math.max(1, stageH - camBarH - workBarH - 2);

        fields.clear();
        searchBox = null;
        limitBox = null;
        mountPosXSlider = mountPosYSlider = mountPosZSlider = mountYawSlider = mountSizeSlider = null;
        hasFreeMixSwitch = false;

        actionBtn(left + panelW - 22, top + 5, 16, 16, Component.literal("×"), true, false, this::onClose);

        // 视角预设栏位于 3D 视口区域之外的顶部工具条，避免与 3D 深度缓冲遮挡。
        if (hasCamBar) {
            int camBtnY = stageY + 3;
            int camBtnX = stageX + stageW - 4;
            actionBtn(camBtnX - 24, camBtnY, 24, 15, tr("gunsmith.cam.reset"), true, false, preview::resetView);
            actionBtn(camBtnX - 48, camBtnY, 22, 15, tr("gunsmith.cam.top"), true, false, () -> preview.setCameraPreset(0f, 74f, 1.0f));
            actionBtn(camBtnX - 72, camBtnY, 22, 15, tr("gunsmith.cam.side"), true, false, () -> preview.setCameraPreset(-90f, 12f, 1.05f));
            actionBtn(camBtnX - 96, camBtnY, 22, 15, tr("gunsmith.cam.front"), true, false, () -> preview.setCameraPreset(18f, 14f, 1.05f));
        }

        if (propertiesMode) {
            initSingleModuleProperties();
            return;
        }

        if (isCreativeEditable() && !mountEditor) {
            int tabX = left + Math.min(200, Math.max(130, panelW / 3));
            int tabY = top + 5;
            for (Tab tab : Tab.values()) {
                Component label = tr(tab.key.substring("chair.".length()));
                int tw = Mth.clamp(font.width(label) + 14, 48, 84);
                addRenderableWidget(new SreTabButton(font, tabX, tabY, tw, label, activeTab == tab, () -> {
                    if (activeTab != tab) {
                        activeTab = tab;
                        feedback = Component.empty();
                        if (tab == Tab.TUNING || tab == Tab.MOUNTS) loadDraft();
                        rebuildWidgets();
                    }
                }));
                tabX += tw + 4;
            }
            if (activeTab == Tab.GUNSMITH) {
                hasFreeMixSwitch = true;
                freeMixW = 24;
                freeMixH = UiSurface.SWITCH_H;
                freeMixX = left + panelW - 54;
                freeMixY = top + 9;
            }
        }

        if (activeWork != null) {
            actionBtn(stageX + stageW - 52, stageY + stageH - 24, 46, 18,
                    tr("gunsmith.cancel"), true, false, () -> send("cancel_work", "", ""));
        }

        if (mountEditor) {
            initMountStudio(true);
            return;
        }

        switch (activeTab) {
            case GUNSMITH -> initGunsmithRightAndDock();
            case TUNING -> initTuningRight();
            case MOUNTS -> initMountStudio(false);
        }
    }

    private void initSingleModuleProperties() {
        actionBtn(stageX + 6, stageY + stageH - 24, stageW - 12, 18, tr("child_mounts"), true, false, this::openMountEditor);
        int curY = rightY + 26;
        var def = resolveSelectedDef();
        for (var entry : propertyValues.entrySet()) {
            String key = entry.getKey();
            float val = tuningValues.getOrDefault(key, entry.getValue().getAsFloat());
            addTuningControl(key, val, 0, def, curY);
            curY += 24;
        }
        if (!propertyValues.isEmpty()) {
            actionBtn(rightX + 6, rightY + rightH - 24, rightW - 12, 18, tr("apply_properties"), true, true, this::saveProperties);
        }
    }

    private void initGunsmithRightAndDock() {
        int searchW = Math.min(110, Math.max(54, dockW / 4));
        searchBox = new EditBox(font, dockX + dockW - searchW - 2, dockY + 2, searchW, 15, Component.empty());
        searchBox.setMaxLength(40);
        searchBox.setValue(searchQuery);
        searchBox.setHint(tr("gunsmith.search").withStyle(s -> s.withColor(SRETheme.HINT)));
        searchBox.setResponder(v -> {
            if (!v.equals(searchQuery)) {
                searchQuery = v;
                dockScroll = 0;
                rebuildDockItems();
            }
        });
        addRenderableWidget(searchBox);

        if (!creativeMode && editable()) {
            Component modeLabel = tr(showAllCatalog ? "gunsmith.filter.all_catalog" : "gunsmith.filter.owned", inventoryModules.size());
            int bw = Math.min(92, font.width(modeLabel) + 10);
            actionBtn(dockX + dockW - searchW - bw - 6, dockY + 2, bw, 15, modeLabel, true, showAllCatalog, () -> {
                showAllCatalog = !showAllCatalog;
                dockScroll = 0;
                rebuildDockItems();
                rebuildWidgets();
            });
        }

        int stripY = dockY + 22;
        int stripH = dockH - 24;
        actionBtn(dockX + 2, stripY + 4, 14, stripH - 8, Component.literal("<"), true, false, () -> {
            dockScroll = Math.max(0, dockScroll - 1);
        });
        actionBtn(dockX + dockW - 16, stripY + 4, 14, stripH - 8, Component.literal(">"), true, false, () -> {
            int max = Math.max(0, dockItems.size() - visibleDockCols());
            dockScroll = Math.min(max, dockScroll + 1);
        });
        rebuildDockItems();

        statsBottomY = rightY + 125;
        if (activeWork == null) {
            int y = stageY + stageH - 21;
            boolean pack = !fromInventory && editable();
            int packWidth = pack ? Math.min(stageW / 3, font.width(tr("pack_vehicle")) + 14) : 0;
            boolean bind = lockLabel.isEmpty();
            var label = bind ? tr(editable() ? "lock.bind" : "lock.unbound")
                    : tr(isCreativeEditable() ? "lock.clear" : "lock.bound", lockLabel);
            actionBtn(stageX + 4, y, stageW - 8 - (pack ? packWidth + 4 : 0), 18, label,
                    editable() && (bind || creativeMode), false,
                    () -> send(bind ? "lock_bind" : "lock_clear", "", ""));
            if (pack) actionBtn(stageX + stageW - packWidth - 4, y, packWidth, 18,
                    tr("pack_vehicle"), true, false, () -> send("pack", "", ""));
        }
        if (slots == null || !slots.has(selected)) return;

        var entry = slots.getAsJsonObject(selected);
        boolean occupied = entry.has("module");
        int btnY = rightY + rightH - 24;
        int rx = rightX + 6;
        int rw = rightW - 12;

        if (occupied && editable()) {
            float currentRot = hasRotOverride ? previewRotOverride
                    : (entry.has("rotation") ? entry.get("rotation").getAsFloat() : 0f);
            int rotSliderY = btnY - 24;
            var rotSlider = new GunsmithSlider(rx, rotSliderY, rw, 18, "chair.property.rotation",
                    -180f, 180f, 0f, currentRot, 1f,
                    v -> String.format(Locale.ROOT, "%+.0f°", v),
                    v -> {
                        previewRotOverride = (float) v;
                        hasRotOverride = true;
                    },
                    () -> {
                        if (hasRotOverride) {
                            send("rotate_slot", selected, Float.toString((float) Math.round(previewRotOverride)));
                        }
                    });
            addRenderableWidget(rotSlider);

            if (creativeMode) {
                int third = (rw - 8) / 3;
                actionBtn(rx, btnY, third, 18, tr("remove"), true, false, () -> send("remove", selected, ""));
                actionBtn(rx + third + 4, btnY, third, 18, tr("gunsmith.extract"), true, false, () -> send("extract", selected, ""));
                actionBtn(rx + (third + 4) * 2, btnY, rw - (third + 4) * 2, 18, tr("gunsmith.tune_btn"), true, true, () -> {
                    activeTab = Tab.TUNING;
                    loadDraft();
                    rebuildWidgets();
                });
            } else {
                boolean busy = activeWork != null;
                boolean hasChild = hasChildSlots(selected);
                actionBtn(rx, btnY, rw, 18, tr("remove"), !busy && !hasChild, false, () -> send("remove", selected, ""));
            }
        }
    }

    private void initTuningRight() {
        if (slots == null || !slots.has(selected)) return;
        var entry = slots.getAsJsonObject(selected);
        if (!entry.has("module")) {
            actionBtn(rightX + 6, rightY + 64, rightW - 12, 18, tr("gunsmith.back_to_gunsmith"), true, false, () -> {
                activeTab = Tab.GUNSMITH;
                rebuildWidgets();
            });
            return;
        }
        var def = resolveSelectedDef();
        int cargoCount = entry.has("cargo") ? entry.get("cargo").getAsInt() : 0;
        int curY = rightY + 34;
        for (var e : tuningValues.entrySet()) {
            addTuningControl(e.getKey(), e.getValue(), cargoCount, def, curY);
            curY += 24;
        }
        int btnY = rightY + rightH - 24;
        int rx = rightX + 6;
        int rw = rightW - 12;
        if (isCreativeEditable()) {
            int half = (rw - 4) / 2;
            actionBtn(rx, btnY - 22, rw, 18, tr("child_mounts"), true, false, this::openMountEditor);
            actionBtn(rx, btnY, half, 18, tr("gunsmith.reset_prop"), true, false, () -> {
                hasRotOverride = false;
                loadDraft();
                rebuildWidgets();
            });
            actionBtn(rx + half + 4, btnY, rw - half - 4, 18, tr("apply_properties"), !tuningValues.isEmpty(), true, this::saveProperties);
        }
    }

    private void addTuningControl(String key, float current, int cargoCount, @Nullable ModuleDefinition def, int y) {
        int rx = rightX + 6;
        int rw = rightW - 12;
        if ("enabled".equals(key)) {
            boolean on = current >= 0.5f;
            actionBtn(rx, y, rw, 18,
                    Component.translatable("chair.property.enabled").append(": ").append(tr(on ? "gunsmith.on" : "gunsmith.off")),
                    true, on, () -> {
                        float next = on ? 0f : 1f;
                        tuningValues.put("enabled", next);
                        if (propertiesMode && propertyValues != null) propertyValues.addProperty("enabled", next);
                        rebuildWidgets();
                    });
            return;
        }
        float min = 0f, max = 4f, defVal = 1f, step = 0.05f;
        DoubleFunction<String> fmt = v -> String.format(Locale.ROOT, "%.2f", v);
        switch (key) {
            case "grip" -> {
                min = 0f; max = 4f;
                defVal = def != null ? def.grip() : 1f;
                step = 0.05f;
                fmt = v -> String.format(Locale.ROOT, "%.2f", v);
            }
            case "power" -> {
                min = 0f; max = 4f; defVal = def == null ? .65f : def.power(); step = 0.05f;
                fmt = v -> String.format(Locale.ROOT, "%.2f", v);
            }
            case "charge" -> {
                min = 0f;
                max = def != null && "shock_gun".equals(def.behavior()) ? 100f : (def != null ? Math.max(1f, def.capacity()) : 300f);
                defVal = max; step = 1f;
                fmt = v -> String.format(Locale.ROOT, "%.0f", v);
            }
            case "capacity" -> {
                min = cargoCount; max = 54f;
                defVal = def != null ? Math.min(54f, def.capacity()) : 27f;
                step = 1f;
                fmt = v -> String.format(Locale.ROOT, "%.0f", v);
            }
            case "steering_limit" -> {
                min = 0f; max = def == null ? 180f : ModuleDefinition.turnLimit(def.behavior()); defVal = 35f; step = 1f;
                fmt = v -> String.format(Locale.ROOT, "%.0f°", v);
            }
            case "steering_rate" -> {
                min = 0f; max = 180f; step = 0.5f;
                var module = propertyIcon.get(ModDataComponentTypes.CHAIR_MODULE);
                defVal = propertiesMode && module != null ? ModuleInstance.defaultRate(module.type())
                        : installed().isEmpty() ? 4f : ModuleInstance.defaultRate(ResourceLocation.parse(installed()));
                fmt = v -> String.format(Locale.ROOT, "%.1f°/t", v);
            }
            case "rotation" -> {
                min = -180f; max = 180f; defVal = 0f; step = 1f;
                fmt = v -> String.format(Locale.ROOT, "%+.0f°", v);
            }
        }
        addRenderableWidget(new GunsmithSlider(rx, y, rw, 18, "chair.property." + key,
                min, max, defVal, current, step, fmt,
                v -> {
                    tuningValues.put(key, (float) v);
                    if (propertiesMode && propertyValues != null) {
                        propertyValues.addProperty(key, (float) v);
                    } else if ("rotation".equals(key)) {
                        previewRotOverride = (float) v;
                        hasRotOverride = true;
                    }
                }, null));
    }

    private void initMountStudio(boolean childMode) {
        int rx = rightX + 6;
        int rw = rightW - 12;
        int curY = rightY + 6;

        if (childMode) {
            actionBtn(rx, curY, rw, 18, tr("module_properties"), true, false, () -> {
                leaveMountEditor();
                rebuildWidgets();
            });
            curY += 22;
        }

        String slotDisplayName = draft != null && draft.has("name") ? ChairGuide.name(draft.get("name").getAsString()).getString() : "-";
        actionBtn(rx, curY, rw, 18, Component.literal(slotDisplayName + " ▸"), slots != null && !slots.isEmpty(), false, () -> {
            var ids = new ArrayList<>(slots.keySet());
            if (!ids.isEmpty()) {
                select(ids.get((ids.indexOf(selected) + 1) % ids.size()));
            }
        });
        curY += 22;

        int third = (rw - 4) / 3;
        actionBtn(rx, curY, third, 17, tr("new_mount"), editable(), false, this::createMount);
        boolean canChild = !childMode && !installed().isEmpty() && editable();
        actionBtn(rx + third + 2, curY, third, 17, tr("gunsmith.new_child_mount"), canChild, false, this::createChildMount);
        boolean canDel = installed().isEmpty() && slots != null && slots.has(selected) && editable();
        actionBtn(rx + (third + 2) * 2, curY, rw - (third + 2) * 2, 17, tr("delete"), canDel, false, () -> send("delete", selected, ""));
        curY += 21;

        int half = (rw - 4) / 2;
        actionBtn(rx, curY, half, 16, tr("gunsmith.mount.geo"), true, !mountRulesSubpage, () -> {
            mountRulesSubpage = false;
            rebuildWidgets();
        });
        actionBtn(rx + half + 4, curY, rw - half - 4, 16, tr("gunsmith.mount.rules"), true, mountRulesSubpage, () -> {
            if (!remember()) return;
            mountRulesSubpage = true;
            rebuildWidgets();
        });
        curY += 20;

        if (!mountRulesSubpage) {
            String curName = draft.has("name") ? draft.get("name").getAsString() : "";
            fields.put("name", box(rx, curY + 10, rw, curName, 64));
            curY += 30;

            var pos = draft.getAsJsonArray("position");
            double px = pos.get(0).getAsDouble();
            double py = pos.get(1).getAsDouble();
            double pz = pos.get(2).getAsDouble();
            float yawVal = draft.get("yaw").getAsFloat();
            float sizeVal = draft.get("size").getAsFloat();
            int loadVal = draft.get("load").getAsInt();

            int rowStep = rightH < 270 ? 17 : 20;
            int sh = rightH < 270 ? 15 : 17;
            mountPosXSlider = addRenderableWidget(new GunsmithSlider(rx, curY, rw, sh, "chair.gunsmith.axis_x",
                    -2.0f, 2.0f, 0f, (float) px, 0.02f, v -> String.format(Locale.ROOT, "%+.2f", v),
                    v -> updateDraftCoord(0, v), null));
            curY += rowStep;
            mountPosYSlider = addRenderableWidget(new GunsmithSlider(rx, curY, rw, sh, "chair.gunsmith.axis_y",
                    -1.0f, 2.5f, 0.45f, (float) py, 0.02f, v -> String.format(Locale.ROOT, "%+.2f", v),
                    v -> updateDraftCoord(1, v), null));
            curY += rowStep;
            mountPosZSlider = addRenderableWidget(new GunsmithSlider(rx, curY, rw, sh, "chair.gunsmith.axis_z",
                    -2.0f, 2.0f, 0f, (float) pz, 0.02f, v -> String.format(Locale.ROOT, "%+.2f", v),
                    v -> updateDraftCoord(2, v), null));
            curY += rowStep;
            mountYawSlider = addRenderableWidget(new GunsmithSlider(rx, curY, rw, sh, "chair.field.yaw",
                    -180f, 180f, 0f, Mth.wrapDegrees(yawVal), 1f, v -> String.format(Locale.ROOT, "%+.0f°", v),
                    v -> draft.addProperty("yaw", Math.round(v)), null));
            curY += rowStep;
            mountSizeSlider = addRenderableWidget(new GunsmithSlider(rx, curY, rw, sh, "chair.field.size",
                    0.12f, 1.0f, 0.34f, sizeVal, 0.02f, v -> String.format(Locale.ROOT, "%.2f", v),
                    v -> draft.addProperty("size", Math.round(v * 100.0) / 100.0), null));
            curY += rowStep;
            int inputWidth = Math.min(72, rw / 2);
            var load = box(rx + rw - inputWidth, curY, inputWidth, Integer.toString(loadVal), 10);
            load.setFilter(value -> value.matches("[0-9]{0,10}"));
            fields.put("load", load);
        } else {
            int chipArea = rightH < 280 ? 38 : 54;
            int ruleStep = rightH < 280 ? 25 : 28;
            curY += chipArea;
            int col = (rw - 4) / 2;
            String[] ruleFields = { "allow", "deny", "install", "remove", "size_range" };
            for (int i = 0; i < ruleFields.length; i++) {
                String f = ruleFields[i];
                int fx = (i == 4) ? rx : rx + (i % 2) * (col + 4);
                int fw = (i == 4) ? rw : col;
                int fy = curY + (i / 2) * ruleStep + 9;
                fields.put(f, box(fx, fy, fw, draft.get(f).toString(), 2048));
            }
            if (!childMode) {
                int limitY = rightY + rightH - 44;
                int boxW = Math.min(64, rw / 2 - 4);
                limitBox = box(rx, limitY, boxW, Integer.toString(slotLimit), 7);
                actionBtn(rx + boxW + 4, limitY, rw - boxW - 4, 16, tr("gunsmith.apply_limit"), true, false,
                        () -> send("slot_limit", "", limitBox.getValue()));
            }
        }

        if (editable()) {
            actionBtn(rx, rightY + rightH - 22, rw, 18, tr("apply_mount"), true, true, () -> {
                if (remember()) send("slot", selected, draft.toString());
            });
        }
    }

    private void updateDraftCoord(int axis, double v) {
        var arr = draft.getAsJsonArray("position");
        arr.set(axis, new JsonPrimitive(Math.round(v * 1000.0) / 1000.0));
    }

    private void createMount() {
        createMountWithPrefix("");
    }

    private void createChildMount() {
        if (installed().isEmpty()) return;
        createMountWithPrefix(selected + "/");
    }

    private void createMountWithPrefix(String prefix) {
        int n = 1;
        while (slots.has(prefix + "mount_" + n)) n++;
        pendingSlot = prefix + "mount_" + n;
        JsonObject fresh = draft.deepCopy();
        fresh.addProperty("name", "mount_" + n);
        var pos = fresh.getAsJsonArray("position");
        double y = pos.get(1).getAsDouble();
        pos.set(1, new JsonPrimitive(Math.round((y > 1.8 ? y - 0.18 : y + 0.18) * 100.0) / 100.0));
        send("slot", pendingSlot, fresh.toString());
    }

    private @Nullable ModuleDefinition resolveSelectedDef() {
        if (inventoryScreen != null) {
            var module = original.get(ModDataComponentTypes.CHAIR_MODULE);
            return module == null ? null : ChairGuide.client.modules().get(module.type());
        }
        String modId = installed();
        if (modId.isEmpty() || catalog == null || !catalog.has(modId)) return null;
        return ModuleDefinition.CODEC.parse(JsonOps.INSTANCE, catalog.get(modId)).result().orElse(null);
    }

    private void openMountEditor() {
        mountOwner = selected;
        vehicleSlots = slots;
        slots = new JsonObject();
        if (inventoryScreen != null) {
            catalog = new JsonObject();
            var module = original.get(ModDataComponentTypes.CHAIR_MODULE);
            var def = ChairGuide.client.modules().get(module.type());
            if (def != null) module.layout(def).slots().forEach(this::addMount);
        } else {
            var owner = vehicleSlots.getAsJsonObject(mountOwner);
            String ownerMod = owner.has("module") ? owner.get("module").getAsString() : "";
            propertyIcon = (!ownerMod.isEmpty() && catalog != null && catalog.has(ownerMod))
                    ? new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(
                            catalog.getAsJsonObject(ownerMod).get("icon").getAsString())))
                    : new ItemStack(ModItems.CHAIR_MODULE_ITEM);
            SlotSpec baseSpec = SlotSpec.CODEC.parse(JsonOps.INSTANCE, owner.get("spec")).getOrThrow();
            float yaw = Mth.wrapDegrees(baseSpec.yaw() + owner.get("rotation").getAsFloat());
            SlotSpec from = new SlotSpec("", baseSpec.position(), yaw, baseSpec.size(), baseSpec.load(),
                    baseSpec.allow(), baseSpec.deny(), baseSpec.install(), baseSpec.remove());
            SlotSpec to = new SlotSpec("", net.minecraft.world.phys.Vec3.ZERO, 0, baseSpec.size(), baseSpec.load(),
                    baseSpec.allow(), baseSpec.deny(), baseSpec.install(), baseSpec.remove());
            String prefix = mountOwner + "/";
            for (String path : vehicleSlots.keySet()) {
                if (!path.startsWith(prefix)) continue;
                String key = path.substring(prefix.length());
                if (key.contains("/")) continue;
                var spec = SlotSpec.CODEC.parse(JsonOps.INSTANCE, vehicleSlots.getAsJsonObject(path).get("spec")).getOrThrow();
                addMount(key, org.agmas.noellesroles.wheelchair.ModularWheelchairEntity.transform(spec, from, to, false));
            }
        }
        preview.moduleRoot = propertyIcon;
        mountEditor = true;
        propertiesMode = false;
        mountRulesSubpage = false;
        selected = slots.keySet().stream().findFirst().orElse("");
        loadDraft();
        rebuildWidgets();
    }

    private void addMount(String key, SlotSpec spec) {
        var entry = new JsonObject();
        entry.add("spec", SlotSpec.CODEC.encodeStart(JsonOps.INSTANCE, spec).getOrThrow());
        slots.add(key, entry);
    }

    private void leaveMountEditor() {
        mountEditor = false;
        preview.moduleRoot = null;
        slots = vehicleSlots;
        selected = mountOwner;
        pendingSlot = null;
        if (inventoryScreen != null) {
            propertiesMode = true;
        } else {
            activeTab = Tab.TUNING;
        }
        loadDraft();
    }

    private void changeMount(String key, @Nullable JsonObject json) {
        if (!key.matches("[a-z0-9_-]{1,48}")) throw new IllegalArgumentException();
        var spec = json == null ? null : SlotSpec.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        var change = new JsonObject();
        change.addProperty("key", key);
        change.add("before", slots.has(key) ? slots.getAsJsonObject(key).get("spec") : JsonNull.INSTANCE);
        if (spec != null) {
            if (!(spec.position().lengthSqr() <= 16) || spec.name().length() > 64
                    || ModuleInteractionCondition.Registry.find(spec.install().condition()) == null
                    || ModuleInteractionCondition.Registry.find(spec.remove().condition()) == null) {
                throw new IllegalArgumentException();
            }
            change.add("spec", SlotSpec.CODEC.encodeStart(JsonOps.INSTANCE, spec).getOrThrow());
        }
        if (inventoryScreen == null) {
            String path = mountOwner + "/" + key;
            if (path.length() > 48 || change.toString().length() > 4096) throw new IllegalArgumentException();
            leaveMountEditor();
            rebuildWidgets();
            if (spec == null) send("delete", path, "");
            else send("child_mount", mountOwner, change.toString());
            return;
        }
        if (!minecraft.player.isCreative()) return;
        var component = ModDataComponentTypes.CHAIR_MODULE;
        var module = original.get(component);
        if (catalogDefault) {
            var request = new JsonObject();
            request.addProperty("item", BuiltInRegistries.ITEM.getKey(original.getItem()).toString());
            request.add("mount", change);
            if (request.toString().length() > 4096) throw new IllegalArgumentException();
            ClientPlayNetworking.send(new ChairManagement.Request(-1, 0, "catalog_default", "", request.toString()));
            onClose();
            return;
        }
        var slot = minecraft.player.inventoryMenu.getSlot(inventorySlot);
        if (!ItemStack.matches(original, slot.getItem())) {
            feedback = tr("stale");
            return;
        }
        var tree = original.get(ModDataComponentTypes.CHAIR_ASSEMBLY);
        if (tree != null && tree.modules().containsKey(key)) {
            var child = tree.modules().get(key);
            long weight = tree.modules().entrySet().stream()
                    .filter(e -> e.getKey().equals(key) || e.getKey().startsWith(key + "/"))
                    .map(e -> ChairGuide.client.modules().get(e.getValue().type()))
                    .mapToLong(def -> def == null ? Integer.MAX_VALUE : def.weight()).sum();
            if (spec == null || weight > spec.load() || !spec.accepts(child.type(), ChairGuide.client.modules().get(child.type()))) {
                throw new IllegalArgumentException();
            }
        }
        var mounts = new TreeMap<>(module.layout(ChairGuide.client.modules().get(module.type())).slots());
        if (spec == null) mounts.remove(key);
        else mounts.put(key, spec);
        var stack = original.copy();
        stack.set(component, module.withMounts(mounts));
        slot.set(stack);
        minecraft.gameMode.handleCreativeModeItemAdd(stack, inventorySlot);
        original = stack.copy();
        if (spec == null) slots.remove(key);
        else addMount(key, spec);
        selected = spec == null ? slots.keySet().stream().findFirst().orElse("") : key;
        loadDraft();
        rebuildWidgets();
    }

    private void saveProperties() {
        try {
            if (inventoryScreen == null) {
                var values = new LinkedHashMap<String, Float>(tuningValues);
                send("properties", selected, new Gson().toJson(values));
                return;
            }
            if (!minecraft.player.isCreative()) return;
            var values = new LinkedHashMap<String, Float>();
            for (var entry : propertyValues.entrySet()) {
                values.put(entry.getKey(), tuningValues.getOrDefault(entry.getKey(), entry.getValue().getAsFloat()));
            }
            var component = ModDataComponentTypes.CHAIR_MODULE;
            var module = original.get(component);
            var edited = module.editProperties(ChairGuide.client.modules().get(module.type()), values);
            if (catalogDefault) {
                var request = new JsonObject();
                request.addProperty("item", BuiltInRegistries.ITEM.getKey(original.getItem()).toString());
                request.add("original", propertyValues);
                request.add("properties", new Gson().toJsonTree(values));
                ClientPlayNetworking.send(new ChairManagement.Request(-1, 0, "catalog_default", "", request.toString()));
            } else {
                var slot = minecraft.player.inventoryMenu.getSlot(inventorySlot);
                if (!ItemStack.matches(original, slot.getItem())) {
                    feedback = tr("stale");
                    return;
                }
                var stack = original.copy();
                stack.set(component, edited);
                slot.set(stack);
                minecraft.gameMode.handleCreativeModeItemAdd(stack, inventorySlot);
            }
            onClose();
        } catch (RuntimeException invalid) {
            feedback = tr("invalid");
        }
    }

    private @Nullable JsonObject parsedDraft() {
        if (!mountEditor && activeTab != Tab.MOUNTS) return draft;
        JsonObject candidate = draft.deepCopy();
        for (var entry : fields.entrySet()) {
            String text = entry.getValue().getValue();
            if ("name".equals(entry.getKey())) candidate.addProperty("name", text);
            else if ("load".equals(entry.getKey())) candidate.addProperty("load", Integer.parseInt(text));
            else candidate.add(entry.getKey(), JsonParser.parseString(text));
        }
        return SlotSpec.CODEC.parse(JsonOps.INSTANCE, candidate).result().isPresent() ? candidate : null;
    }

    private boolean remember() {
        try {
            var valid = parsedDraft();
            if (valid != null) {
                draft = valid;
                return true;
            }
        } catch (RuntimeException ignored) {}
        feedback = tr("invalid");
        return false;
    }

    private boolean hasChildSlots(String slotId) {
        if (slots == null) return false;
        String prefix = slotId + "/";
        for (String key : slots.keySet()) {
            if (key.startsWith(prefix) && slots.getAsJsonObject(key).has("module")) return true;
        }
        return false;
    }

    private boolean hasTool(JsonObject gateObj) {
        if (creativeMode || !gateObj.has("tool")) return true;
        return ownedTools.contains(gateObj.get("tool").getAsString());
    }

    private int hoveredDockIndex(double mx, double my) {
        for (int i = 0; i < dockCardBounds.size(); i++) {
            int[] b = dockCardBounds.get(i);
            if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) return i;
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (hasFreeMixSwitch && button == 0
                && mx >= freeMixX - 4 && mx <= freeMixX + freeMixW + 52
                && my >= freeMixY - 4 && my <= freeMixY + freeMixH + 4) {
            freeMix = !freeMix;
            playClick();
            rebuildDockItems();
            return true;
        }

        if (super.mouseClicked(mx, my, button)) return true;

        if (activeTab == Tab.GUNSMITH && !propertiesMode && !mountEditor && button == 0) {
            for (int i = 0; i < catChipBounds.size(); i++) {
                int[] b = catChipBounds.get(i);
                if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) {
                    activeCategory = catChipValues.get(i);
                    dockScroll = 0;
                    playClick();
                    rebuildDockItems();
                    return true;
                }
            }
        }

        if ((activeTab == Tab.MOUNTS || mountEditor) && mountRulesSubpage && button == 0 && editable()) {
            for (int i = 0; i < tagChipBounds.size(); i++) {
                int[] b = tagChipBounds.get(i);
                if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) {
                    toggleAllowTag(tagChipValues.get(i));
                    playClick();
                    return true;
                }
            }
        }

        int dockIdx = hoveredDockIndex(mx, my);
        if (button == 0 && dockIdx >= 0 && dockIdx < dockItems.size() && editable() && slots != null && slots.has(selected)) {
            DockItem item = dockItems.get(dockIdx);
            if (item.isRemove) {
                playClick();
                send("remove", selected, "");
                return true;
            }
            if (creativeMode) {
                if (item.invIndex >= 0) {
                    playClick();
                    send("install_inv", selected, item.invIndex + (freeMix ? ":free" : ""));
                } else if (!item.moduleId.equals(installed())) {
                    playClick();
                    send(item.freeOverride ? "free_install" : "install", selected, item.moduleId);
                }
                return true;
            }
            if (activeWork != null) return true;
            if (!installed().isEmpty()) {
                feedback = tr("gunsmith.remove_first");
                return true;
            }
            if (item.owned && item.invIndex >= 0) {
                playClick();
                send("install_inv", selected, Integer.toString(item.invIndex));
            } else {
                feedback = tr("gunsmith.not_owned");
            }
            return true;
        }

        if (!propertiesMode && (button == 0 || button == 1)
                && mx >= viewX && mx < viewX + viewW && my >= viewY && my < viewY + viewH) {
            String hit = preview.pick(mx, my);
            if (hit != null && !hit.equals(selected)) {
                playClick();
                select(hit);
            }
            boolean mountDrag = (activeTab == Tab.MOUNTS || mountEditor) && editable() && hit != null && !mountRulesSubpage;
            dragButton = mountDrag ? button : -1;
            dragging = true;
            return true;
        }
        return false;
    }

    private void toggleAllowTag(String tag) {
        remember();
        var allow = draft.getAsJsonArray("allow");
        int found = -1;
        for (int i = 0; i < allow.size(); i++) {
            if (allow.get(i).getAsString().equals(tag)) {
                found = i;
                break;
            }
        }
        if (found >= 0) allow.remove(found);
        else allow.add(tag);
        var box = fields.get("allow");
        if (box != null) box.setValue(allow.toString());
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging && dragButton == button && (activeTab == Tab.MOUNTS || mountEditor)) {
            if (button == 1) {
                float nextYaw = Mth.wrapDegrees(draft.get("yaw").getAsFloat() + (float) dx);
                draft.addProperty("yaw", Math.round(nextYaw));
                if (mountYawSlider != null) mountYawSlider.syncFromExternal(nextYaw);
            } else {
                var pos = draft.getAsJsonArray("position");
                var move = preview.displacement(dx, dy);
                double nx = Mth.clamp(pos.get(0).getAsDouble() + move.x, -2.0, 2.0);
                double ny = Mth.clamp(pos.get(1).getAsDouble() + move.y, -1.0, 2.5);
                double nz = Mth.clamp(pos.get(2).getAsDouble() + move.z, -2.0, 2.0);
                pos.set(0, new JsonPrimitive(Math.round(nx * 1000.0) / 1000.0));
                pos.set(1, new JsonPrimitive(Math.round(ny * 1000.0) / 1000.0));
                pos.set(2, new JsonPrimitive(Math.round(nz * 1000.0) / 1000.0));
                if (mountPosXSlider != null) mountPosXSlider.syncFromExternal((float) nx);
                if (mountPosYSlider != null) mountPosYSlider.syncFromExternal((float) ny);
                if (mountPosZSlider != null) mountPosZSlider.syncFromExternal((float) nz);
            }
            return true;
        }
        if (dragging && button == 0) {
            if (hasShiftDown()) preview.addPan(dx, dy);
            else preview.addOrbit(dx, dy);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        dragButton = -1;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (activeTab == Tab.GUNSMITH && !propertiesMode && !mountEditor
                && mx >= dockX && mx < dockX + dockW && my >= dockY && my < dockY + dockH) {
            int max = Math.max(0, dockItems.size() - visibleDockCols());
            dockScroll = Mth.clamp(dockScroll - (int) Math.signum(vertical), 0, max);
            return true;
        }
        if (!propertiesMode && mx >= viewX && mx < viewX + viewW && my >= viewY && my < viewY + viewH) {
            preview.addZoom(vertical);
            return true;
        }
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        if ((propertiesMode || activeTab == Tab.TUNING) && (code == GLFW.GLFW_KEY_ENTER || code == GLFW.GLFW_KEY_KP_ENTER)) {
            saveProperties();
            return true;
        }
        if (getFocused() instanceof EditBox && minecraft != null && minecraft.options.keyInventory.matches(code, scan)) {
            return false;
        }
        return super.keyPressed(code, scan, mods);
    }

    @Override
    public void tick() {
        if (inventoryScreen == null && !mountEditor && !propertiesMode && activeTab == Tab.GUNSMITH
                && ++ticks % (slots != null && slots.size() > 128 ? 40 : 10) == 0 && !awaiting) {
            ClientPlayNetworking.send(new ChairManagement.Request(entity, base, "refresh", "", ""));
        }
    }

    @Override
    public void onClose() {
        if (inventoryScreen != null) {
            minecraft.setScreen(inventoryScreen);
            return;
        }
        ClientPlayNetworking.send(new ChairManagement.Request(entity, base, "close", "", ""));
        if (parentScreen != null) {
            minecraft.setScreen(parentScreen);
        } else {
            super.onClose();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void playClick() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        super.renderBackground(g, mx, my, delta);
        UiSurface.panel(g, left, top, panelW, panelH);
        g.fill(left + 1, top + 28, left + panelW - 1, top + 29, SRETheme.BORDER);
        UiSurface.card(g, stageX, stageY, stageW, stageH, 0xCC120E0B, SRETheme.CARD_BORDER, UiSurface.RADIUS_CARD);
        UiSurface.card(g, rightX, rightY, rightW, rightH, SRETheme.SURFACE_BOTTOM_ALT, SRETheme.CARD_BORDER, UiSurface.RADIUS_CARD);
        if (dockH > 0) {
            UiSurface.card(g, dockX, dockY, dockW, dockH, SRETheme.SURFACE_BOTTOM_ALT, SRETheme.CARD_BORDER, UiSurface.RADIUS_CARD);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        renderHeader(g, mx, my);

        if (propertiesMode) {
            renderSingleModuleProperties(g);
            return;
        }

        int hoveredDock = dockH > 0 ? hoveredDockIndex(mx, my) : -1;
        DockItem hoverItem = hoveredDock >= 0 && hoveredDock < dockItems.size() ? dockItems.get(hoveredDock) : null;
        String previewMod = hoverItem != null && !hoverItem.isRemove ? hoverItem.moduleId : null;

        JsonObject geometry = draft;
        if (activeTab == Tab.MOUNTS || mountEditor) {
            try {
                var valid = parsedDraft();
                if (valid != null) geometry = valid;
            } catch (RuntimeException ignored) {}
        }

        preview.render(g, viewX, viewY, viewW, viewH,
                slots, catalog, selected, geometry, previewMod,
                previewRotOverride, hasRotOverride,
                activeTab == Tab.MOUNTS || mountEditor, mx, my);

        // 视口顶部工具条左侧提示与底部手势提示
        UiText.draw(g, font, tr(mountEditor ? "mount_gesture" : "preview.gesture"),
                stageX + 6, stageY + 6, SRETheme.MUTED);

        if (activeWork != null) {
            renderWorkFooter(g);
        }

        if (!feedback.getString().isEmpty()) {
            UiText.draw(g, font, feedback, viewX + 4, viewY + viewH - 12, SRETheme.RED);
        }

        if (dockH > 0) {
            renderDock(g, mx, my, hoveredDock);
        }

        if (mountEditor) {
            renderMountRightLabels(g, mx, my);
            return;
        }
        switch (activeTab) {
            case GUNSMITH -> renderGunsmithRight(g, hoverItem);
            case TUNING -> renderTuningRight(g);
            case MOUNTS -> renderMountRightLabels(g, mx, my);
        }
        if (hoverItem != null) {
            renderDockTooltip(g, mx, my, hoverItem);
        }
    }

    private void renderDockTooltip(GuiGraphics g, int mx, int my, DockItem item) {
        List<Component> lines = new ArrayList<>();
        lines.add(item.label.copy().withStyle(s -> s.withColor(SRETheme.TITLE)));
        if (!item.isRemove) {
            lines.add(tr("gunsmith.tip_weight", item.weight).withStyle(s -> s.withColor(SRETheme.MUTED)));
            var definition = catalog.getAsJsonObject(item.moduleId);
            if (definition != null && "wheel".equals(definition.get("behavior").getAsString())) {
                boolean connected = item.invJson == null ? ModuleInstance.factoryConnected(ResourceLocation.parse(item.moduleId))
                    : item.invJson.has("connected") && item.invJson.get("connected").getAsBoolean();
                lines.add(connected ? tr("tip.connected", Component.translatable("item.noellesroles.chair_transmission"))
                    : tr("tip.passive"));
            }
            if (item.freeOverride) {
                lines.add(tr("gunsmith.tip_free_mix").withStyle(s -> s.withColor(SRETheme.AMBER)));
            }
            if (!creativeMode) {
                if (!item.owned) {
                    lines.add(tr("gunsmith.not_owned").withStyle(s -> s.withColor(SRETheme.RED)));
                } else if (!installed().isEmpty()) {
                    lines.add(tr("gunsmith.remove_first").withStyle(s -> s.withColor(SRETheme.AMBER)));
                }
            }
        }
        g.renderComponentTooltip(font, lines, mx, my);
    }

    private void renderHeader(GuiGraphics g, int mx, int my) {
        if (propertiesMode) {
            g.renderItem(propertyIcon, left + 6, top + 6);
            UiText.draw(g, font, tr(catalogDefault ? "catalog_properties" : "module_properties"),
                    left + 26, top + 10, SRETheme.TITLE);
            return;
        }
        ItemStack iconStack = new ItemStack(preview.frame.item());
        g.renderItem(iconStack, left + 6, top + 6);
        Component titleText = mountEditor ? tr("child_mounts") : tr("gunsmith.title");
        int titleW = UiText.draw(g, font, titleText, left + 26, top + 10, SRETheme.TITLE);

        if (!isCreativeEditable() || mountEditor) {
            Component modeTag = tr(!editable() ? "gunsmith.mode.readonly"
                    : (creativeMode ? "gunsmith.mode.creative" : "gunsmith.mode.survival"));
            int badgeColor = !editable() ? SRETheme.MUTED : (creativeMode ? SRETheme.BRASS_BRIGHT : SRETheme.GREEN);
            UiText.draw(g, font, modeTag, left + 34 + titleW, top + 10, badgeColor);
        }

        if (hasFreeMixSwitch) {
            boolean hover = mx >= freeMixX - 4 && mx <= freeMixX + freeMixW + 52
                    && my >= freeMixY - 4 && my <= freeMixY + freeMixH + 4;
            UiText.drawRight(g, font, tr("gunsmith.free_mix"), freeMixX - 4, top + 10,
                    freeMix ? SRETheme.AMBER : SRETheme.MUTED);
            UiSurface.switchTrack(g, freeMixX, freeMixY, freeMixW, freeMixH, freeMix, freeMix ? 1f : 0f, hover);
        }
    }

    private void renderSingleModuleProperties(GuiGraphics g) {
        g.pose().pushPose();
        int scale = Math.max(2, Math.min(5, (stageW - 24) / 24));
        g.pose().translate(stageX + stageW / 2f - 8f * scale, stageY + stageH / 2f - 8f * scale, 100);
        g.pose().scale(scale, scale, 1);
        g.renderItem(propertyIcon, 0, 0);
        g.pose().popPose();

        UiText.draw(g, font, propertyIcon.getHoverName(), stageX + 10, stageY + 10, SRETheme.TITLE);
        UiText.draw(g, font, tr("gunsmith.tune_header"), rightX + 8, rightY + 8, SRETheme.BRASS);
        if (!feedback.getString().isEmpty()) {
            UiText.draw(g, font, feedback, stageX + 8, stageY + stageH - 40, SRETheme.RED);
        }
    }

    private void renderWorkFooter(GuiGraphics g) {
        int fy = stageY + stageH - 28;
        g.fill(stageX + 2, fy, stageX + stageW - 2, fy + 1, SRETheme.BORDER);
        boolean installing = activeWork.get("installing").getAsBoolean();
        String modId = activeWork.get("module").getAsString();
        int elapsed = activeWork.get("elapsed").getAsInt();
        int total = Math.max(1, activeWork.get("total").getAsInt());
        float progress = Mth.clamp((float) elapsed / total, 0f, 1f);
        String modName = Component.translatableWithFallback("chair.module." + modId.replace(':', '.'), modId).getString();
        String sec = String.format(Locale.ROOT, "%.1fs", Math.max(0f, (total - elapsed) / 20f));
        Component line = tr(installing ? "gunsmith.working_install" : "gunsmith.working_remove", modName, sec);
        int textMaxW = Math.max(60, stageW - 64);
        UiText.draw(g, font, Component.literal(MapUiGraphics.clip(font, line.getString(), textMaxW)),
                stageX + 8, fy + 4, SRETheme.TITLE);

        int barW = Math.max(40, stageW - 68);
        UiSurface.roundRect(g, stageX + 8, fy + 16, stageX + 8 + barW, fy + 22, 2, SRETheme.SURFACE_TOP);
        int fillW = Math.round(barW * progress);
        if (fillW > 2) {
            UiSurface.roundRect(g, stageX + 8, fy + 16, stageX + 8 + fillW, fy + 22, 2, SRETheme.GREEN);
        }
    }

    private void renderDock(GuiGraphics g, int mx, int my, int hoveredDock) {
        catChipBounds.clear();
        catChipValues.clear();
        int cx = dockX + 4;
        int cy = dockY + 2;
        int maxCatX = dockX + dockW - (creativeMode ? 120 : 210);
        for (Category cat : Category.values()) {
            Component label = tr(cat.key.substring("chair.".length()));
            int cw = font.width(label) + 8;
            if (cx + cw > maxCatX) break;
            boolean sel = activeCategory == cat;
            boolean hov = mx >= cx && mx < cx + cw && my >= cy && my < cy + 15;
            UiSurface.card(g, cx, cy, cw, 15,
                    sel ? SRETheme.SELECTED_TOP : (hov ? SRETheme.CARD_BG_HOVER : SRETheme.SURFACE_TOP),
                    sel ? SRETheme.BRASS : SRETheme.CARD_BORDER, UiSurface.RADIUS_CHIP);
            UiText.drawCentered(g, font, label, cx + cw / 2, cy + 4, sel ? SRETheme.TITLE : SRETheme.MUTED);
            catChipBounds.add(new int[]{ cx, cy, cw, 15 });
            catChipValues.add(cat);
            cx += cw + 3;
        }

        dockCardBounds.clear();
        int stripX = dockX + 18;
        int stripW = Math.max(40, dockW - 36);
        int stripY = dockY + 20;
        int cardW = 72;
        int cardH = 46;
        int step = 76;
        int visible = visibleDockCols();
        String currentMod = installed();

        g.enableScissor(stripX, stripY, stripX + stripW, stripY + cardH);
        for (int i = 0; i < dockItems.size(); i++) {
            int col = i - dockScroll;
            if (col < 0 || col >= visible) {
                dockCardBounds.add(new int[]{ -9999, -9999, 0, 0 });
                continue;
            }
            int x = stripX + col * step;
            int y = stripY;
            dockCardBounds.add(new int[]{ x, y, cardW, cardH });
            DockItem item = dockItems.get(i);
            boolean active = !item.isRemove && item.moduleId.equals(currentMod) && item.invIndex < 0;
            boolean hov = i == hoveredDock;

            int bg = item.isRemove ? (hov ? 0xFF3E1C1C : 0xFF2B1515)
                    : (active ? SRETheme.SELECTED_TOP : (hov ? SRETheme.CARD_BG_HOVER : SRETheme.SURFACE_TOP));
            int border = item.isRemove ? (hov ? SRETheme.RED : 0xFF703232)
                    : (active ? SRETheme.BRASS_BRIGHT : (hov ? SRETheme.BRASS : (item.freeOverride ? SRETheme.AMBER : SRETheme.CARD_BORDER)));
            UiSurface.card(g, x, y, cardW, cardH, bg, border, UiSurface.RADIUS_ROW);

            if (item.isRemove) {
                UiText.drawCentered(g, font, Component.literal("✕"), x + cardW / 2, y + 10, SRETheme.RED);
                UiText.drawCentered(g, font, item.label, x + cardW / 2, y + 28, SRETheme.BODY);
                continue;
            }

            if (!item.owned && !creativeMode) {
                g.fill(x + 1, y + 1, x + cardW - 1, y + cardH - 1, 0x66000000);
            }

            g.renderItem(item.icon, x + (cardW - 16) / 2, y + 5);
            String clipped = MapUiGraphics.clip(font, item.label.getString(), cardW - 6);
            UiText.drawCentered(g, font, Component.literal(clipped), x + cardW / 2, y + 25,
                    active ? SRETheme.TITLE : (item.owned || creativeMode ? SRETheme.TEXT : SRETheme.MUTED));

            String meta = "⚖" + item.weight;
            if (item.freeOverride) meta = "⚡" + meta;
            else if (item.invIndex >= 0 && item.invJson != null && item.invJson.has("hasTree") && item.invJson.get("hasTree").getAsBoolean()) {
                meta = "❖" + meta;
            }
            UiText.draw(g, font, Component.literal(meta), x + 3, y + 36, item.freeOverride ? SRETheme.AMBER : SRETheme.MUTED);

            if (active) {
                UiText.drawRight(g, font, Component.literal("✓"), x + cardW - 3, y + 36, SRETheme.GREEN);
            } else if (!item.owned && !creativeMode) {
                UiText.drawRight(g, font, Component.literal("🔒"), x + cardW - 3, y + 36, SRETheme.MUTED);
            }
        }
        g.disableScissor();

        if (dockItems.isEmpty()) {
            UiText.drawCentered(g, font, tr("gunsmith.no_match"), dockX + dockW / 2, stripY + 18, SRETheme.MUTED);
        }
    }

    private void renderGunsmithRight(GuiGraphics g, @Nullable DockItem hoverItem) {
        int rx = rightX + 6;
        int rw = rightW - 12;
        int y = rightY + 6;

        UiText.draw(g, font, tr("gunsmith.stats_header"), rx, y, SRETheme.BRASS);
        y += 12;

        String simModule = hoverItem == null ? null : (hoverItem.isRemove ? "" : hoverItem.moduleId);
        var baseStats = ChairStats.compute(slots, catalog, null, null, null);
        var simStats = simModule != null
                ? ChairStats.compute(slots, catalog, selected, simModule, hoverItem.invJson)
                : baseStats;

        y = drawStatBar(g, rx, y, rw, tr("gunsmith.stat.speed"),
                baseStats.speed() / 2.5f, simStats.speed() / 2.5f,
                String.format(Locale.ROOT, "%.2fx", simStats.speed()),
                simStats.speed() - baseStats.speed(), "%.2f");
        y = drawStatBar(g, rx, y, rw, tr("gunsmith.stat.handling"),
                baseStats.handling() / 1.4f, simStats.handling() / 1.4f,
                Math.round(simStats.handling() * 100) + "%",
                (simStats.handling() - baseStats.handling()) * 100f, "%.0f%%");
        y = drawStatBar(g, rx, y, rw, tr("gunsmith.stat.step"),
                baseStats.stepHeight() / 2.6f, simStats.stepHeight() / 2.6f,
                String.format(Locale.ROOT, "%.1f", simStats.stepHeight()),
                simStats.stepHeight() - baseStats.stepHeight(), "%.1f");

        float basePowerRatio = baseStats.infinitePower() ? 1f : (baseStats.maxCharge() > 0 ? (float) baseStats.charge() / baseStats.maxCharge() : 0f);
        float simPowerRatio = simStats.infinitePower() ? 1f : (simStats.maxCharge() > 0 ? (float) simStats.charge() / simStats.maxCharge() : 0f);
        String powerVal = simStats.infinitePower() ? "∞" : (simStats.charge() + "/" + simStats.maxCharge());
        y = drawStatBar(g, rx, y, rw, tr("gunsmith.stat.power"),
                basePowerRatio, simPowerRatio, powerVal,
                simStats.charge() - baseStats.charge(), "%.0f");

        String capVal = simStats.seats() + "S / " + simStats.cargoMax();
        y = drawStatBar(g, rx, y, rw, tr("gunsmith.stat.utility"),
                (baseStats.seats() * 12f + baseStats.cargoMax()) / 64f,
                (simStats.seats() * 12f + simStats.cargoMax()) / 64f,
                capVal,
                (simStats.seats() - baseStats.seats()), "%.0f");

        String weightVal = "⚖" + simStats.totalWeight() + (simStats.weapons() > 0 ? " ⚔" + simStats.weapons() : "");
        y = drawStatBar(g, rx, y, rw, tr("gunsmith.stat.weight"),
                baseStats.totalWeight() / 40f, simStats.totalWeight() / 40f,
                weightVal,
                (float) (simStats.totalWeight() - baseStats.totalWeight()), "%.0f");

        if (simStats.unpoweredMotors()) {
            UiText.draw(g, font, tr("gunsmith.no_battery_hint"), rx, y, SRETheme.AMBER);
        }

        UiSurface.divider(g, rx, statsBottomY, rw);
        int iy = statsBottomY + 6;
        if (slots == null || !slots.has(selected)) return;

        var entry = slots.getAsJsonObject(selected);
        var spec = entry.getAsJsonObject("spec");
        Component slotTitle = ChairGuide.name(spec.get("name").getAsString());
        UiText.draw(g, font, slotTitle, rx, iy, SRETheme.TITLE);
        long weight = entry.has("weight") ? entry.get("weight").getAsLong() : 0L;
        int load = spec.get("load").getAsInt();
        int loadColor = weight > load ? SRETheme.RED : (weight == load ? SRETheme.AMBER : SRETheme.MUTED);
        UiText.drawRight(g, font, tr("mount_weight", weight, load), rx + rw, iy, loadColor);
        iy += 11;

        UiText.draw(g, font, Component.literal(selected), rx, iy, SRETheme.MUTED);
        iy += 11;

        if (!creativeMode && editable()) {
            boolean occupied = entry.has("module");
            var gate = spec.getAsJsonObject(occupied ? "remove" : "install");
            int gateTicks = gate.get("ticks").getAsInt();
            boolean toolOk = hasTool(gate);
            String toolText = gate.has("tool")
                    ? BuiltInRegistries.ITEM.get(ResourceLocation.parse(gate.get("tool").getAsString())).getDescription().getString()
                    : tr("gunsmith.no_tool").getString();
            String gateStr = String.format(Locale.ROOT, "%.1fs · %s %s", gateTicks / 20f, toolText, toolOk ? "✓" : "✗");
            UiText.draw(g, font, Component.literal(MapUiGraphics.clip(font, gateStr, rw)), rx, iy,
                    toolOk ? SRETheme.MUTED : SRETheme.RED);
            iy += 12;
        }

        String modId = installed();
        if (!modId.isEmpty() && catalog != null && catalog.has(modId)) {
            var def = catalog.getAsJsonObject(modId);
            var icon = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(def.get("icon").getAsString())));
            g.renderItem(icon, rx, iy + 2);
            Component modName = Component.translatableWithFallback("chair.module." + modId.replace(':', '.'), modId);
            UiText.draw(g, font, Component.literal(MapUiGraphics.clip(font, modName.getString(), rw - 20)),
                    rx + 20, iy + 3, SRETheme.TEXT);
            int charge = entry.has("charge") ? entry.get("charge").getAsInt() : 0;
            int cargo = entry.has("cargo") ? entry.get("cargo").getAsInt() : 0;
            if (charge > 0 || cargo > 0) {
                UiText.draw(g, font, tr("gunsmith.inst_state", charge, cargo), rx + 20, iy + 13, SRETheme.MUTED);
            }
        } else {
            UiText.drawWrapped(g, font, tr("gunsmith.empty_hint"), rx, iy + 4, rw, 10, SRETheme.MUTED);
        }
    }

    private int drawStatBar(GuiGraphics g, int x, int y, int w, Component label,
                            float baseNorm, float simNorm, String valueText,
                            float rawDelta, String deltaFmt) {
        UiText.draw(g, font, label, x, y, SRETheme.TEXT);
        String rightStr = valueText;
        int valColor = SRETheme.BODY;
        if (Math.abs(rawDelta) > 0.005f) {
            String sign = rawDelta > 0 ? "+" : "";
            rightStr = valueText + " (" + sign + String.format(Locale.ROOT, deltaFmt, rawDelta) + ")";
            valColor = rawDelta > 0 ? SRETheme.GREEN : SRETheme.RED;
        }
        UiText.drawRight(g, font, Component.literal(rightStr), x + w, y, valColor);

        int barY = y + 10;
        int barH = 4;
        UiSurface.roundRect(g, x, barY, x + w, barY + barH, 1, SRETheme.SURFACE_TOP);
        float b = Mth.clamp(baseNorm, 0f, 1f);
        float s = Mth.clamp(simNorm, 0f, 1f);
        int bw = Math.round(w * Math.min(b, s));
        if (bw > 0) {
            g.fill(x, barY, x + bw, barY + barH, SRETheme.BRASS);
        }
        if (s > b) {
            int sw = Math.round(w * s);
            if (sw > bw) g.fill(x + bw, barY, x + sw, barY + barH, SRETheme.GREEN);
        } else if (b > s) {
            int obw = Math.round(w * b);
            if (obw > bw) g.fill(x + bw, barY, x + obw, barY + barH, SRETheme.RED);
        }
        return y + 16;
    }

    private void renderTuningRight(GuiGraphics g) {
        int rx = rightX + 6;
        int rw = rightW - 12;
        if (slots == null || !slots.has(selected)) return;
        var entry = slots.getAsJsonObject(selected);
        if (!entry.has("module")) {
            UiText.drawWrapped(g, font, tr("gunsmith.select_installed_hint"), rx, rightY + 24, rw, 11, SRETheme.MUTED);
            return;
        }
        String modId = installed();
        if (catalog != null && catalog.has(modId)) {
            var icon = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(
                    catalog.getAsJsonObject(modId).get("icon").getAsString())));
            g.renderItem(icon, rx, rightY + 8);
            Component modName = Component.translatableWithFallback("chair.module." + modId.replace(':', '.'), modId);
            UiText.draw(g, font, Component.literal(MapUiGraphics.clip(font, modName.getString(), rw - 22)),
                    rx + 22, rightY + 12, SRETheme.TITLE);
        }
    }

    private void renderMountRightLabels(GuiGraphics g, int mx, int my) {
        int rx = rightX + 6;
        int rw = rightW - 12;
        if (!mountRulesSubpage) {
            int nameLabelY = rightY + (mountEditor ? 90 : 68);
            UiText.draw(g, font, tr("field.name"), rx, nameLabelY, SRETheme.MUTED);
            var load = fields.get("load");
            if (load != null) UiText.draw(g, font, tr("field.load"), rx, load.getY() + 4, SRETheme.MUTED);
            return;
        }

        tagChipBounds.clear();
        tagChipValues.clear();
        var allow = draft.getAsJsonArray("allow");
        Set<String> activeTags = new HashSet<>();
        for (var el : allow) activeTags.add(el.getAsString());

        int tx = rx;
        int ty = rightY + (mountEditor ? 92 : 70);
        int maxTy = ty + (rightH < 280 ? 34 : 48);
        for (String tag : TAG_CHIPS) {
            Component chipLabel = tr("gunsmith.tag." + (tag.equals("*") ? "any" : tag.substring(1)));
            int cw = font.width(chipLabel) + 8;
            if (tx + cw > rx + rw) {
                tx = rx;
                ty += 16;
            }
            if (ty + 14 > maxTy) break;
            boolean on = activeTags.contains(tag);
            boolean hov = mx >= tx && mx < tx + cw && my >= ty && my < ty + 14;
            UiSurface.card(g, tx, ty, cw, 14,
                    on ? SRETheme.SELECTED_TOP : (hov ? SRETheme.CARD_BG_HOVER : SRETheme.SURFACE_TOP),
                    on ? SRETheme.BRASS : SRETheme.CARD_BORDER, UiSurface.RADIUS_CHIP);
            UiText.drawCentered(g, font, chipLabel, tx + cw / 2, ty + 3, on ? SRETheme.TITLE : SRETheme.MUTED);
            tagChipBounds.add(new int[]{ tx, ty, cw, 14 });
            tagChipValues.add(tag);
            tx += cw + 3;
        }

        int chipArea = rightH < 280 ? 38 : 54;
        int ruleStep = rightH < 280 ? 25 : 28;
        int baseFieldY = rightY + (mountEditor ? 91 : 69) + chipArea;
        String[] ruleLabels = { "allow", "deny", "install", "remove", "size_range" };
        int col = (rw - 4) / 2;
        for (int i = 0; i < ruleLabels.length; i++) {
            int fx = (i == 4) ? rx : rx + (i % 2) * (col + 4);
            int fw = (i == 4) ? rw : col;
            int fy = baseFieldY + (i / 2) * ruleStep;
            UiText.draw(g, font, Component.literal(MapUiGraphics.clip(font, tr("field." + ruleLabels[i]).getString(), fw)),
                    fx, fy, SRETheme.MUTED);
        }
        if (!mountEditor) {
            UiText.draw(g, font, tr("slot_limit", slots.size()), rx, rightY + rightH - 54, SRETheme.MUTED);
        }
    }

    private static final class BrassActionButton extends Button {
        private final boolean primary;

        BrassActionButton(int x, int y, int w, int h, Component message, boolean primary, OnPress onPress) {
            super(x, y, w, h, message, onPress, DEFAULT_NARRATION);
            this.primary = primary;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            int bg = !active ? SRETheme.SURFACE_TOP
                    : (primary ? SRETheme.SELECTED_TOP : (isHoveredOrFocused() ? SRETheme.CARD_BG_HOVER : SRETheme.CARD_BG));
            int border = !active ? SRETheme.CARD_BORDER
                    : (primary ? SRETheme.BRASS_BRIGHT : (isHoveredOrFocused() ? SRETheme.BRASS : SRETheme.BORDER));
            int textColor = !active ? SRETheme.MUTED
                    : (primary ? SRETheme.TITLE : (isHoveredOrFocused() ? SRETheme.BRASS_BRIGHT : SRETheme.TEXT));
            UiSurface.card(g, getX(), getY(), getWidth(), getHeight(), bg, border, UiSurface.RADIUS_ROW);
            Font f = Minecraft.getInstance().font;
            String shown = MapUiGraphics.clip(f, getMessage().getString(), Math.max(8, getWidth() - 6));
            UiText.drawCentered(g, f, Component.literal(shown), getX() + getWidth() / 2, getY() + (getHeight() - 8) / 2, textColor);
        }
    }

    private static final class GunsmithSlider extends AbstractSliderButton {
        private final String labelKey;
        private final float min;
        private final float max;
        private final float defaultValue;
        private final float step;
        private final DoubleFunction<String> formatter;
        private final DoubleConsumer onChange;
        private final @Nullable Runnable onCommit;

        GunsmithSlider(int x, int y, int w, int h, String labelKey,
                       float min, float max, float defaultValue, float current, float step,
                       DoubleFunction<String> formatter, DoubleConsumer onChange, @Nullable Runnable onCommit) {
            super(x, y, w, h, Component.empty(), normalize(current, min, max));
            this.labelKey = labelKey;
            this.min = min;
            this.max = max;
            this.defaultValue = defaultValue;
            this.step = step;
            this.formatter = formatter;
            this.onChange = onChange;
            this.onCommit = onCommit;
            updateMessage();
        }

        private static double normalize(float current, float min, float max) {
            if (max <= min) return 0.0;
            return Mth.clamp((current - min) / (double) (max - min), 0.0, 1.0);
        }

        private double actualValue() {
            double raw = min + value * (max - min);
            if (step > 0) {
                raw = Math.round(raw / step) * (double) step;
            }
            return Mth.clamp(raw, min, max);
        }

        void syncFromExternal(float current) {
            this.value = normalize(current, min, max);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            String val = formatter.apply(actualValue());
            setMessage(Component.translatable(labelKey).append(": ").append(val));
        }

        @Override
        protected void applyValue() {
            onChange.accept(actualValue());
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && isMouseOver(mx, my)) {
                this.value = normalize(defaultValue, min, max);
                applyValue();
                updateMessage();
                if (onCommit != null) onCommit.run();
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                return true;
            }
            return super.mouseClicked(mx, my, button);
        }

        @Override
        public void onRelease(double mx, double my) {
            super.onRelease(mx, my);
            if (onCommit != null) onCommit.run();
        }

        @Override
        public void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            int border = isHoveredOrFocused() ? SRETheme.BRASS : SRETheme.CARD_BORDER;
            UiSurface.card(g, x, y, w, h, SRETheme.SURFACE_TOP, border, UiSurface.RADIUS_CHIP);

            int fillW = (int) Math.round((w - 2) * this.value);
            if (fillW > 0) {
                g.fill(x + 1, y + 1, x + 1 + fillW, y + h - 1, SRETheme.withAlpha(SRETheme.GOLD_DIM, 0x55));
            }
            int knobX = x + 1 + Mth.clamp((int) Math.round((w - 5) * this.value), 0, Math.max(0, w - 5));
            g.fill(knobX, y + 1, knobX + 3, y + h - 1, isHoveredOrFocused() ? SRETheme.BRASS_BRIGHT : SRETheme.BRASS);

            Font f = Minecraft.getInstance().font;
            String shown = MapUiGraphics.clip(f, getMessage().getString(), Math.max(8, w - 6));
            UiText.drawCentered(g, f, Component.literal(shown), x + w / 2, y + (h - 8) / 2, SRETheme.BODY);
        }

        @Override
        public void updateWidgetNarration(NarrationElementOutput output) {
            super.updateWidgetNarration(output);
        }
    }
}
