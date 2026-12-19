package io.wifi.starrailexpress.client.gui.vscode;
import io.wifi.utils.SreI18n;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.client.network.ContentSyncClient;
import io.wifi.starrailexpress.client.render.item.CustomItemRenderer;
import io.wifi.starrailexpress.customcontent.DatapackCustomContentScanner;
import io.wifi.starrailexpress.customitem.*;
import io.wifi.starrailexpress.customrole.*;
import io.wifi.starrailexpress.synccontent.ContentChannel;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.*;
import java.util.function.BiConsumer;

/**
 * StarRailExpress 自定义物品与自定义职业 VSCode Dark+ 集成工作台：支持远程 OP 保存、实时搜索、JSON/Split/命令板视图及联动 Function Editer。
 */
@Environment(EnvType.CLIENT)
public class SreVsCodeWorkbenchScreen extends Screen implements SreVisualInspectorBuilder.HostCallbacks {

    public enum Domain { ITEM, ROLE }
    public enum ViewMode { INSPECTOR, SPLIT, JSON, STORY, COMMAND_PAD }

    private record UiBtn(int x, int y, int w, int h, String label, int bg, boolean active, Runnable action) {
        boolean hit(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private record CommandSlot(String label, List<String> lines) {}

    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final int TITLE_H = 24;
    private static final int STATUS_H = 18;
    private static final int ACTIVITY_W = 44;
    private static final int SIDEBAR_W = 166;
    private static final int MODE_TAB_H = 22;

    private Domain domain;
    private ViewMode viewMode = ViewMode.SPLIT;

    private final List<CustomItemData> items = new ArrayList<>();
    private final List<CustomRoleData> roles = new ArrayList<>();
    private final Set<String> editedItemIds = new HashSet<>();
    private final Set<String> editedRoleIds = new HashSet<>();
    private int selectedItemIdx = -1;
    private int selectedRoleIdx = -1;
    private int sidebarScroll = 0;
    /** 左栏列表拖动滚动（按住鼠标中键/滚轮拖动）状态。 */
    private boolean draggingSidebarList = false;
    private double sidebarDragStartY = 0;
    private int sidebarDragStartScroll = 0;

    private EditBox sidebarFilterBox;
    private EditBox inspectorSearchBox;
    private EditBox inspectorInlineBox;

    private SreVisualInspectorBuilder inspector;
    private SreCodeEditorPane codePane;

    private List<CommandSlot> commandSlots = List.of();
    private int activeCommandSlotIdx = 0;
    private List<String> externalBackingCmdList;
    private String externalBackingCmdLabel = "";

    private final List<UiBtn> frameButtons = new ArrayList<>();
    private String statusText = SreI18n.tr("sre.auto.c0d2181d579c");
    private boolean statusError = false;
    private boolean dirty = false;

    public SreVsCodeWorkbenchScreen(Domain initialDomain) {
        super(Component.translatable("sre.vscode_workbench.title"));
        this.domain = initialDomain == null ? Domain.ITEM : initialDomain;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        super.init();
        if (inspector == null) {
            inspector = new SreVisualInspectorBuilder(this.font, this);
        }
        if (codePane == null) {
            codePane = new SreCodeEditorPane(this.font);
            codePane.setOnModified(() -> {
                dirty = true;
                if (viewMode == ViewMode.COMMAND_PAD) {
                    flushCommandPadToModel();
                } else if (viewMode == ViewMode.STORY) {
                    flushStoryPaneToModel();
                }
            });
        }

        sidebarFilterBox = new EditBox(this.font, ACTIVITY_W + 6, TITLE_H + 22, SIDEBAR_W - 12, 16, Component.literal("Filter"));
        sidebarFilterBox.setMaxLength(128);
        sidebarFilterBox.setHint(Component.literal(SreI18n.tr("sre.auto.54946072508b")));
        sidebarFilterBox.setResponder(q -> {
            sidebarScroll = 0;
            clampSidebarScroll();
        });
        inspectorSearchBox = new EditBox(this.font, 0, 0, 200, 16, Component.literal("Search Props"));
        inspectorSearchBox.setMaxLength(128);
        inspectorSearchBox.setHint(Component.literal(SreI18n.tr("sre.auto.c9def52dde1b")));
        inspectorSearchBox.setResponder(q -> inspector.setSearchQuery(q));

        inspectorInlineBox = new EditBox(this.font, 0, 0, 140, 18, Component.literal("Edit"));
        inspectorInlineBox.setMaxLength(1024);
        inspectorInlineBox.setResponder(v -> inspector.onBoxEdited(v));
        inspector.attachEditBox(inspectorInlineBox);

        addWidget(sidebarFilterBox);
        addWidget(inspectorSearchBox);
        addWidget(inspectorInlineBox);

        if (items.isEmpty() && roles.isEmpty()) {
            loadFromLiveSource();
        } else {
            bindSelection();
        }
    }

    private void loadFromLiveSource() {
        Minecraft mc = Minecraft.getInstance();
        var spServer = mc.getSingleplayerServer();

        CustomItemConfig itemCfg = null;
        if (spServer == null) {
            String syncedItems = ContentSyncClient.appliedJson(ContentChannel.CUSTOM_ITEM);
            if (syncedItems != null && !syncedItems.isBlank()) {
                try {
                    itemCfg = PRETTY_GSON.fromJson(syncedItems, CustomItemConfig.class);
                } catch (Exception ignored) {}
            }
        }
        if (itemCfg == null) {
            itemCfg = spServer != null
                    ? DatapackCustomContentScanner.loadEffectiveItems(spServer)
                    : CustomItemConfig.loadPreferWorldPath(null);
        }
        items.clear();
        editedItemIds.clear();
        if (itemCfg != null && itemCfg.items != null) {
            for (CustomItemData d : itemCfg.items) {
                if (d != null) items.add(d.copy());
            }
        }

        CustomRoleConfig roleCfg = null;
        if (spServer == null) {
            String syncedRoles = ContentSyncClient.appliedJson(ContentChannel.CUSTOM_ROLE);
            if (syncedRoles != null && !syncedRoles.isBlank()) {
                try {
                    roleCfg = PRETTY_GSON.fromJson(syncedRoles, CustomRoleConfig.class);
                } catch (Exception ignored) {}
            }
        }
        if (roleCfg == null) {
            roleCfg = spServer != null
                    ? DatapackCustomContentScanner.loadEffectiveRoles(spServer)
                    : CustomRoleConfig.loadPreferWorldPath(null);
        }
        roles.clear();
        editedRoleIds.clear();
        if (roleCfg != null && roleCfg.roles != null) {
            for (CustomRoleData r : roleCfg.roles) {
                if (r != null) {
                    roles.add(r.copy());
                }
            }
        }

        selectedItemIdx = items.isEmpty() ? -1 : 0;
        selectedRoleIdx = roles.isEmpty() ? -1 : 0;
        dirty = false;
        bindSelection();
        setStatus(SreI18n.tr("sre.auto.fff23a7513af") + items.size() + SreI18n.tr("sre.auto.abcec44c4626") + roles.size() + SreI18n.tr("sre.auto.3463aeb9c763"), false);
    }

    private CustomItemData currentItem() {
        return (domain == Domain.ITEM && selectedItemIdx >= 0 && selectedItemIdx < items.size())
                ? items.get(selectedItemIdx) : null;
    }

    private CustomRoleData currentRole() {
        return (domain == Domain.ROLE && selectedRoleIdx >= 0 && selectedRoleIdx < roles.size())
                ? roles.get(selectedRoleIdx) : null;
    }

    private void bindSelection() {
        if (domain == Domain.ITEM) {
            CustomItemData item = currentItem();
            inspector.bindItem(item);
            if (item != null) {
                commandSlots = buildItemCommandSlots(item);
                if (activeCommandSlotIdx >= commandSlots.size()) activeCommandSlotIdx = 0;
                refreshCodePaneFromModel();
            } else {
                commandSlots = List.of();
                codePane.setText("{}", true);
            }
        } else {
            CustomRoleData role = currentRole();
            inspector.bindRole(role);
            if (role != null) {
                commandSlots = buildRoleCommandSlots(role);
                if (activeCommandSlotIdx >= commandSlots.size()) activeCommandSlotIdx = 0;
                refreshCodePaneFromModel();
            } else {
                commandSlots = List.of();
                codePane.setText("{}", true);
            }
        }
        syncSearchBarVisibility();
        ensureSidebarSelectionVisible();
    }

    private void syncSearchBarVisibility() {
        boolean showPropSearch = (viewMode == ViewMode.INSPECTOR || viewMode == ViewMode.SPLIT)
                && (currentItem() != null || currentRole() != null);
        inspectorSearchBox.visible = showPropSearch;
        inspectorSearchBox.active = showPropSearch;
    }

    private void refreshCodePaneFromModel() {
        if (viewMode == ViewMode.STORY) {
            codePane.setLanguage(SreCodeEditorPane.Language.MCFUNCTION);
            CustomRoleData role = currentRole();
            codePane.setText(role != null && role.story != null ? role.story : "", true);
            return;
        }
        if (viewMode == ViewMode.COMMAND_PAD) {
            codePane.setLanguage(SreCodeEditorPane.Language.MCFUNCTION);
            List<String> lines = activeCommandLines();
            codePane.setText(String.join("\n", lines), true);
            return;
        }
        codePane.setLanguage(SreCodeEditorPane.Language.JSON);
        if (domain == Domain.ITEM && currentItem() != null) {
            codePane.setText(PRETTY_GSON.toJson(currentItem()), true);
        } else if (domain == Domain.ROLE && currentRole() != null) {
            codePane.setText(PRETTY_GSON.toJson(currentRole()), true);
        }
    }

    private void flushStoryPaneToModel() {
        CustomRoleData role = currentRole();
        if (role != null) {
            role.story = codePane.getText();
            editedRoleIds.add(role.englishId);
        }
    }

    private List<String> activeCommandLines() {
        if (externalBackingCmdList != null) {
            return externalBackingCmdList;
        }
        if (commandSlots.isEmpty()) return List.of();
        int idx = Mth.clamp(activeCommandSlotIdx, 0, commandSlots.size() - 1);
        return commandSlots.get(idx).lines();
    }

    private String activeCommandSlotName() {
        if (externalBackingCmdList != null && !externalBackingCmdLabel.isEmpty()) {
            return externalBackingCmdLabel;
        }
        if (commandSlots.isEmpty()) return "commands";
        int idx = Mth.clamp(activeCommandSlotIdx, 0, commandSlots.size() - 1);
        return commandSlots.get(idx).label();
    }

    private void flushCommandPadToModel() {
        List<String> target = activeCommandLines();
        if (!(target instanceof ArrayList<String>) && target.isEmpty()) {
            return;
        }
        try {
            target.clear();
            for (String line : codePane.getText().split("\n", -1)) {
                if (!line.isBlank()) {
                    target.add(line);
                }
            }
        } catch (UnsupportedOperationException ignored) {
        }
    }

    private boolean applyJsonPaneToModel() {
        if (viewMode != ViewMode.JSON && viewMode != ViewMode.SPLIT) {
            return true;
        }
        try {
            if (domain == Domain.ITEM && currentItem() != null) {
                CustomItemData parsed = PRETTY_GSON.fromJson(codePane.getText(), CustomItemData.class);
                if (parsed == null) return false;
                parsed.sanitize();
                items.set(selectedItemIdx, parsed);
                editedItemIds.add(parsed.id);
                inspector.bindItem(parsed);
            } else if (domain == Domain.ROLE && currentRole() != null) {
                CustomRoleData parsed = PRETTY_GSON.fromJson(codePane.getText(), CustomRoleData.class);
                if (parsed == null) return false;
                parsed.sanitize();
                roles.set(selectedRoleIdx, parsed);
                editedRoleIds.add(parsed.englishId);
                inspector.bindRole(parsed);
            }
            return true;
        } catch (Exception e) {
            setStatus(SreVisualInspectorBuilder.translate("status.json_error", "JSON error: %s", e.getMessage()), true);
            return false;
        }
    }

    private static List<CommandSlot> buildItemCommandSlots(CustomItemData d) {
        List<CommandSlot> out = new ArrayList<>();
        out.add(new CommandSlot("commands", d.commands));
        out.add(new CommandSlot("sneakCommands", d.sneakCommands));
        out.add(new CommandSlot("entityInteractCommands", d.entityInteractCommands));
        out.add(new CommandSlot("holdTickCommands", d.holdTickCommands));
        out.add(new CommandSlot("selfCommands", d.selfCommands));
        out.add(new CommandSlot("targetCommands", d.targetCommands));
        out.add(new CommandSlot("shootCommands", d.shootCommands));
        out.add(new CommandSlot("hitCommands", d.hitCommands));
        out.add(new CommandSlot("eatCommands", d.eatCommands));
        return out;
    }

    /** 左侧列表（物品 / 职业）当前筛选后的条目数。 */
    private int sidebarEntryCount() {
        String filter = sidebarFilterBox == null ? "" : sidebarFilterBox.getValue().trim().toLowerCase(Locale.ROOT);
        int count = 0;
        if (domain == Domain.ITEM) {
            for (CustomItemData item : items) {
                if (item == null) continue;
                if (!filter.isEmpty() && !(String.valueOf(item.id) + " " + String.valueOf(item.displayName))
                        .toLowerCase(Locale.ROOT).contains(filter)) continue;
                count++;
            }
        } else {
            for (CustomRoleData role : roles) {
                if (role == null) continue;
                if (!filter.isEmpty() && !(String.valueOf(role.englishId) + " " + String.valueOf(role.displayName))
                        .toLowerCase(Locale.ROOT).contains(filter)) continue;
                count++;
            }
        }
        return count;
    }

    private int sidebarListTop() {
        return TITLE_H + 62;
    }

    private int sidebarListViewH() {
        return Math.max(1, (height - STATUS_H - 2) - sidebarListTop());
    }

    private int sidebarMaxScroll() {
        return Math.max(0, sidebarEntryCount() * 18 - sidebarListViewH());
    }

    private void clampSidebarScroll() {
        sidebarScroll = Mth.clamp(sidebarScroll, 0, sidebarMaxScroll());
    }

    /** 选中项滚出可视区时把它拉回视野（筛选/切换/新建/删除后调用）。 */
    private void ensureSidebarSelectionVisible() {
        clampSidebarScroll();
        String filter = sidebarFilterBox == null ? "" : sidebarFilterBox.getValue().trim().toLowerCase(Locale.ROOT);
        int row = -1;
        int cur = 0;
        if (domain == Domain.ITEM) {
            for (int i = 0; i < items.size(); i++) {
                CustomItemData item = items.get(i);
                if (filter.isEmpty() || (String.valueOf(item.id) + " " + String.valueOf(item.displayName))
                        .toLowerCase(Locale.ROOT).contains(filter)) {
                    if (i == selectedItemIdx) { row = cur; break; }
                    cur++;
                }
            }
        } else {
            for (int i = 0; i < roles.size(); i++) {
                CustomRoleData role = roles.get(i);
                if (filter.isEmpty() || (String.valueOf(role.englishId) + " " + String.valueOf(role.displayName))
                        .toLowerCase(Locale.ROOT).contains(filter)) {
                    if (i == selectedRoleIdx) { row = cur; break; }
                    cur++;
                }
            }
        }
        if (row < 0) return;
        int top = row * 18;
        int viewH = sidebarListViewH();
        if (top < sidebarScroll) {
            sidebarScroll = top;
        } else if (top + 18 > sidebarScroll + viewH) {
            sidebarScroll = top + 18 - viewH;
        }
        clampSidebarScroll();
    }

    private static List<CommandSlot> buildRoleCommandSlots(CustomRoleData r) {
        List<CommandSlot> out = new ArrayList<>();
        out.add(new CommandSlot("abilitySkillCommands", r.abilitySkillCommands));
        out.add(new CommandSlot("abilityDelayedCommands", r.abilityDelayedCommands));
        out.add(new CommandSlot("abilityToggleOffCommands", r.abilityToggleOffCommands));
        // 切换技能：每个技能模块各有自己的命令列表
        if (r.enableSkillSwitch) {
            for (int i = 0; i < r.skillModules.size(); i++) {
                CustomRoleData.SkillData sd = r.skillModules.get(i);
                String p = "skill" + (i + 1) + ".";
                out.add(new CommandSlot(p + "commands", sd.commands));
                out.add(new CommandSlot(p + "delayedCommands", sd.delayedCommands));
                out.add(new CommandSlot(p + "toggleOffCommands", sd.toggleOffCommands));
                out.add(new CommandSlot(p + "gameEndCommands", sd.gameEndCommands));
            }
        }
        out.add(new CommandSlot("onStartCommands", r.onStartCommands));
        out.add(new CommandSlot("onKillCommands", r.onKillCommands));
        out.add(new CommandSlot("onDeathCommands", r.onDeathCommands));
        out.add(new CommandSlot("onDeathPreventedCommands", r.onDeathPreventedCommands));
        out.add(new CommandSlot("onShieldBrokenCommands", r.onShieldBrokenCommands));
        out.add(new CommandSlot("onPsychoStartCommands", r.onPsychoStartCommands));
        out.add(new CommandSlot("onPsychoOverCommands", r.onPsychoOverCommands));
        out.add(new CommandSlot("onGunHitCommands", r.onGunHitCommands));
        out.add(new CommandSlot("onKnifeHitCommands", r.onKnifeHitCommands));
        out.add(new CommandSlot("onTaskFinishCommands", r.onTaskFinishCommands));
        out.add(new CommandSlot("passiveTickCommands", r.passiveTickCommands));
        out.add(new CommandSlot("rightClickPlayerCommands", r.rightClickPlayerCommands));
        out.add(new CommandSlot("leftClickPlayerCommands", r.leftClickPlayerCommands));
        out.add(new CommandSlot("roundEventStartCommands", r.roundEventStartCommands));
        out.add(new CommandSlot("roundEventEndCommands", r.roundEventEndCommands));
        out.add(new CommandSlot("gameEndCommands", r.gameEndCommands));
        return out;
    }

    private void createNewEntry() {
        inspector.commitActiveEdit();
        if (domain == Domain.ITEM) {
            CustomItemData item = new CustomItemData();
            item.id = "custom_item_" + (items.size() + 1);
            item.displayName = SreVisualInspectorBuilder.translate("item.new_name", "New Item %s", items.size() + 1);
            items.add(item);
            selectedItemIdx = items.size() - 1;
        } else {
            CustomRoleData role = new CustomRoleData();
            role.englishId = "custom_role_" + (roles.size() + 1);
            role.displayName = SreVisualInspectorBuilder.translate("role.new_name", "New Role %s", roles.size() + 1);
            role.sourcePack = "world";
            roles.add(role);
            selectedRoleIdx = roles.size() - 1;
            editedRoleIds.add(role.englishId);
        }
        if (domain == Domain.ITEM) {
            CustomItemData created = currentItem();
            if (created != null) {
                created.sourcePack = "world";
                editedItemIds.add(created.id);
            }
        }
        dirty = true;
        bindSelection();
        setStatus(domain == Domain.ITEM
                ? SreVisualInspectorBuilder.translate("status.created_item", "Created new item")
                : SreVisualInspectorBuilder.translate("status.created_role", "Created new role"), false);
    }

    private void duplicateEntry() {
        inspector.commitActiveEdit();
        if (domain == Domain.ITEM && currentItem() != null) {
            CustomItemData dup = currentItem().copy();
            dup.id = dup.id + "_copy";
            dup.sourcePack = "world";
            items.add(dup);
            editedItemIds.add(dup.id);
            selectedItemIdx = items.size() - 1;
            dirty = true;
            bindSelection();
        } else if (domain == Domain.ROLE && currentRole() != null) {
            CustomRoleData dup = currentRole().copy();
            dup.englishId = dup.englishId + "_copy";
            dup.sourcePack = "world";
            roles.add(dup);
            editedRoleIds.add(dup.englishId);
            selectedRoleIdx = roles.size() - 1;
            dirty = true;
            bindSelection();
        }
    }

    private void deleteEntry() {
        inspector.commitActiveEdit();
        if (domain == Domain.ITEM && selectedItemIdx >= 0 && selectedItemIdx < items.size()) {
            items.remove(selectedItemIdx);
            selectedItemIdx = items.isEmpty() ? -1 : Math.min(selectedItemIdx, items.size() - 1);
            dirty = true;
            bindSelection();
        } else if (domain == Domain.ROLE && selectedRoleIdx >= 0 && selectedRoleIdx < roles.size()) {
            roles.remove(selectedRoleIdx);
            selectedRoleIdx = roles.isEmpty() ? -1 : Math.min(selectedRoleIdx, roles.size() - 1);
            dirty = true;
            bindSelection();
        }
    }

    private void saveAllToServer() {
        inspector.commitActiveEdit();
        if (viewMode == ViewMode.COMMAND_PAD) {
            flushCommandPadToModel();
        } else if (viewMode == ViewMode.STORY) {
            flushStoryPaneToModel();
        } else if (viewMode == ViewMode.JSON) {
            if (!applyJsonPaneToModel()) return;
        }

        if (domain == Domain.ITEM) {
            for (CustomItemData item : items) {
                if (item.id == null || item.id.isBlank()) continue;
                item.sanitize();
                if (item.sourcePack.startsWith("datapack:") && !editedItemIds.contains(item.id)) continue;
                String error = item.activeUseError();
                if (!error.isEmpty()) { setStatus(item.id + ": " + error, true); return; }
            }
            CustomItemConfig cfg = CustomItemConfig.getInstance();
            cfg.items.clear();
            for (CustomItemData d : items) {
                if (d.id != null && !d.id.isBlank()) {
                    // 未修改的数据包条目不主动覆盖进 world 配置，保留数据包原生来源
                    boolean isUntouchedDp = d.sourcePack.startsWith("datapack:") && !editedItemIds.contains(d.id);
                    if (!isUntouchedDp) {
                        if (d.sourcePack.startsWith("datapack:")) {
                            d.sourcePack = "world";
                        }
                        cfg.items.add(d.copy());
                    }
                }
            }
            cfg.saveToDefaultPath();
            CustomItemLoader.reloadClient();
            CustomItemRenderer.clearCache();
            try {
                io.wifi.starrailexpress.client.model.CustomItemModelPlugin.rebakeIfNeeded();
            } catch (Exception ignored) {}

            setStatus(SreVisualInspectorBuilder.translate("status.saving_items", "Saving custom items to server..."), false);
            ContentSyncClient.submitSave(ContentChannel.CUSTOM_ITEM, cfg.toJson(), (ok, msg) ->
                    Minecraft.getInstance().execute(() -> {
                        dirty = !ok;
                        showSaveResult(ok, msg);
                    }));
        } else {
            for (CustomRoleData role : roles) {
                if (role.englishId == null || role.englishId.isBlank()) continue;
                role.sanitize();
                if (role.sourcePack.startsWith("datapack:") && !editedRoleIds.contains(role.englishId)) continue;
                String error = io.wifi.starrailexpress.customrole.CustomRoleModules.validate(role);
                if (error != null) { setStatus(role.englishId + ": " + error, true); return; }
            }
            CustomRoleConfig cfg = CustomRoleConfig.getInstance();
            cfg.roles.clear();
            for (CustomRoleData r : roles) {
                if (r.englishId != null && !r.englishId.isBlank()) {
                    boolean isUntouchedDp = r.sourcePack.startsWith("datapack:") && !editedRoleIds.contains(r.englishId);
                    if (!isUntouchedDp) {
                        if (r.sourcePack.startsWith("datapack:")) {
                            r.sourcePack = "world";
                        }
                        cfg.roles.add(r.copy());
                    }
                }
            }
            cfg.saveToDefaultPath();
            CustomRoleLoader.reloadClient();

            setStatus(SreVisualInspectorBuilder.translate("status.saving_roles", "Saving custom roles to server..."), false);
            ContentSyncClient.submitSave(ContentChannel.CUSTOM_ROLE, cfg.toJson(), (ok, msg) ->
                    Minecraft.getInstance().execute(() -> {
                        dirty = !ok;
                        showSaveResult(ok, msg);
                    }));
        }
    }

    private void showSaveResult(boolean ok, String message) {
        setStatus(ok ? SreVisualInspectorBuilder.translate("status.saved", "Saved: %s", message)
                : SreVisualInspectorBuilder.translate("status.save_failed", "Save failed: %s", message), !ok);
    }

    @SuppressWarnings("unchecked")
    private void exportToFunctionEditer() {
        Object handler = FabricLoader.getInstance().getObjectShare().get("function_editer:create_and_open_mcfunction");
        if (!(handler instanceof BiConsumer<?, ?> raw)) {
            setStatus(SreVisualInspectorBuilder.translate("status.editor_missing", "Function-Editer mod is not loaded"), true);
            return;
        }
        String entryId = domain == Domain.ITEM
                ? (currentItem() == null ? "item" : currentItem().id)
                : (currentRole() == null ? "role" : currentRole().englishId);
        String slot = activeCommandSlotName().replaceAll("[^a-zA-Z0-9_]+", "_").toLowerCase(Locale.ROOT);
        String safeEntry = (entryId == null || entryId.isBlank() ? "custom" : entryId)
                .replaceAll("[^a-z0-9_]+", "_").toLowerCase(Locale.ROOT);
        String targetPath = "sre_scripts/data/sre_custom/function/" + safeEntry + "_" + slot + ".mcfunction";
        String body = "# Exported from SRE Workbench: " + safeEntry + "." + activeCommandSlotName() + "\n"
                + String.join("\n", activeCommandLines()) + "\n";
        var consumer = (BiConsumer<String, String>) raw;
        consumer.accept(targetPath, body);
    }

    private static boolean hasFunctionEditer() {
        return FabricLoader.getInstance().isModLoaded("function-editer");
    }

    @Override
    public void onDataChanged() {
        dirty = true;
        if (domain == Domain.ITEM && currentItem() != null) {
            editedItemIds.add(currentItem().id);
        } else if (domain == Domain.ROLE && currentRole() != null) {
            editedRoleIds.add(currentRole().englishId);
            // 技能模块增删 / 切换开关后，命令面板的可选列表也要跟着变
            if (viewMode != ViewMode.COMMAND_PAD) {
                commandSlots = buildRoleCommandSlots(currentRole());
                if (activeCommandSlotIdx >= commandSlots.size()) {
                    activeCommandSlotIdx = 0;
                }
            }
        }
        if (viewMode == ViewMode.SPLIT || viewMode == ViewMode.JSON) {
            refreshCodePaneFromModel();
        }
    }

    @Override
    public void openCommandSlot(String label, List<String> backingList) {
        externalBackingCmdList = backingList;
        externalBackingCmdLabel = label;
        viewMode = ViewMode.COMMAND_PAD;
        syncSearchBarVisibility();
        refreshCodePaneFromModel();
    }

    @Override
    public void openRoleStoryEditor() {
        if (domain != Domain.ROLE) return;
        externalBackingCmdList = null;
        viewMode = ViewMode.STORY;
        syncSearchBarVisibility();
        refreshCodePaneFromModel();
    }

    @Override
    public void openClassicItemForm(CustomItemData item) {
        Minecraft.getInstance().setScreen(new CustomItemScreen(item));
    }

    @Override
    public void openClassicRoleForm(CustomRoleData role) {
        Minecraft.getInstance().setScreen(new CustomRoleScreen(role));
    }

    // 覆盖为空防止 MC 1.21.1 Screen.render 触发背景重绘覆盖已绘制内容
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        frameButtons.clear();
        g.fill(0, 0, width, height, 0xFF1E1E1E);

        renderTitleBar(g, mouseX, mouseY);
        renderActivityBar(g, mouseX, mouseY);
        renderSidebar(g, mouseX, mouseY, partialTick);
        renderMainArea(g, mouseX, mouseY, partialTick);
        renderStatusBar(g, mouseX, mouseY);
    }

    private void renderTitleBar(GuiGraphics g, int mouseX, int mouseY) {
        g.fill(0, 0, width, TITLE_H, 0xFF3C3C3C);
        g.fill(0, TITLE_H - 1, width, TITLE_H, 0xFF454545);
        String conn = Minecraft.getInstance().getSingleplayerServer() != null ? SreI18n.tr("sre.auto.8478ffc24f5a") : SreI18n.tr("sre.auto.edcc1d2ef0e9");
        String idLbl = domain == Domain.ITEM
                ? (currentItem() != null ? currentItem().id : SreI18n.tr("sre.auto.64ace489c3c0"))
                : (currentRole() != null ? currentRole().englishId : SreI18n.tr("sre.auto.64ace489c3c0"));
        String title = SreI18n.tr("sre.auto.68be498453b9") + conn + " > " + (domain == Domain.ITEM ? SreI18n.tr("sre.auto.1a96c7061fe4") : SreI18n.tr("sre.auto.7379c919057d")) + ": " + idLbl;

        int rx = width - 6;
        rx = addRightBtn(g, rx, 3, dirty ? SreI18n.tr("sre.auto.0e1c50c78afe") : SreI18n.tr("sre.auto.09047250dc76"), dirty ? 0xFF007ACC : 0xFF2E6B3E, false,
                mouseX, mouseY, this::saveAllToServer);
        rx = addRightBtn(g, rx, 3, SreI18n.tr("sre.auto.64ca9bab920a"), 0xFF3C3C3C, false, mouseX, mouseY, this::loadFromLiveSource);
        if (viewMode == ViewMode.JSON || viewMode == ViewMode.SPLIT) {
            rx = addRightBtn(g, rx, 3, SreI18n.tr("sre.auto.9c5b4afa0e64"), 0xFF3C3C3C, false, mouseX, mouseY, () -> codePane.formatJson(true));
            rx = addRightBtn(g, rx, 3, SreI18n.tr("sre.auto.5ecb90ee5b98"), 0xFF0E639C, false, mouseX, mouseY, () -> {
                if (applyJsonPaneToModel()) {
                    setStatus(SreI18n.tr("sre.auto.90828bb01ede"), false);
                }
            });
        }
        g.drawString(font, font.plainSubstrByWidth(title, Math.max(40, rx - 14)), 8, 8, 0xFFD4D4D4, false);
    }

    private void renderActivityBar(GuiGraphics g, int mouseX, int mouseY) {
        int top = TITLE_H;
        int bot = height - STATUS_H;
        g.fill(0, top, ACTIVITY_W, bot, 0xFF333333);
        g.fill(ACTIVITY_W - 1, top, ACTIVITY_W, bot, 0xFF454545);

        addBtn(g, 2, top + 6, ACTIVITY_W - 4, 24, SreI18n.tr("sre.auto.1a96c7061fe4"),
                domain == Domain.ITEM ? 0xFF252526 : 0xFF333333, domain == Domain.ITEM, mouseX, mouseY, () -> {
                    inspector.commitActiveEdit();
                    if (viewMode == ViewMode.STORY) {
                        flushStoryPaneToModel();
                        viewMode = ViewMode.SPLIT;
                    }
                    domain = Domain.ITEM;
                    externalBackingCmdList = null;
                    sidebarScroll = 0;
                    bindSelection();
                });
        addBtn(g, 2, top + 34, ACTIVITY_W - 4, 24, SreI18n.tr("sre.auto.7379c919057d"),
                domain == Domain.ROLE ? 0xFF252526 : 0xFF333333, domain == Domain.ROLE, mouseX, mouseY, () -> {
                    inspector.commitActiveEdit();
                    domain = Domain.ROLE;
                    externalBackingCmdList = null;
                    sidebarScroll = 0;
                    bindSelection();
                });
        if (hasFunctionEditer()) {
            addBtn(g, 2, bot - 30, ACTIVITY_W - 4, 24, SreI18n.tr("sre.auto.1d5e0d0cfa28"), 0xFF0E639C, false, mouseX, mouseY, () -> {
                Object fn = FabricLoader.getInstance().getObjectShare().get("function_editer:open_editor");
                if (fn instanceof Runnable r) r.run();
            });
        }
    }

    private void renderSidebar(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int sx = ACTIVITY_W;
        int top = TITLE_H;
        int bot = height - STATUS_H;
        g.fill(sx, top, sx + SIDEBAR_W, bot, 0xFF252526);
        g.fill(sx + SIDEBAR_W - 1, top, sx + SIDEBAR_W, bot, 0xFF454545);
        g.drawString(font, domain == Domain.ITEM ? SreI18n.tr("sre.auto.c0a5989a1cd0") : SreI18n.tr("sre.auto.8fe063c1c43f"), sx + 8, top + 6, 0xFF858585, false);
        sidebarFilterBox.setX(sx + 6);
        sidebarFilterBox.setY(top + 22);
        sidebarFilterBox.setWidth(SIDEBAR_W - 12);
        sidebarFilterBox.render(g, mouseX, mouseY, partialTick);

        int tbY = top + 42;
        int bx = sx + 6;
        bx = addBtn(g, bx, tbY, 44, 16, SreI18n.tr("sre.auto.4818f00cd1ad"), 0xFF007ACC, false, mouseX, mouseY, this::createNewEntry) + 3;
        bx = addBtn(g, bx, tbY, 42, 16, SreI18n.tr("sre.auto.79d3abe929f6"), 0xFF3C3C3C, false, mouseX, mouseY, this::duplicateEntry) + 3;
        addBtn(g, bx, tbY, 42, 16, SreI18n.tr("sre.auto.2f4aaddde33c"), 0xFF7A2D2D, false, mouseX, mouseY, this::deleteEntry);

        int ly = tbY + 20;
        String filter = sidebarFilterBox.getValue().trim().toLowerCase(Locale.ROOT);
        int rowH = 18;
        // 左栏滚动范围随筛选/条目数变化：每次渲染先收紧，避免滚动越界或切换后停在旧位置
        clampSidebarScroll();
        int listBot = bot - 2;
        int totalH = sidebarEntryCount() * rowH;
        int viewH = Math.max(1, listBot - ly);
        int maxScroll = Math.max(0, totalH - viewH);
        g.enableScissor(sx + 1, ly, sx + SIDEBAR_W - 1, listBot);
        if (domain == Domain.ITEM) {
            int drawIdx = 0;
            for (int i = 0; i < items.size(); i++) {
                CustomItemData item = items.get(i);
                if (!filter.isEmpty() && !(item.id + " " + item.displayName).toLowerCase(Locale.ROOT).contains(filter)) continue;
                int ry = ly + drawIdx * rowH - sidebarScroll;
                if (ry + rowH >= ly && ry <= bot) {
                    boolean sel = i == selectedItemIdx;
                    g.fill(sx + 1, ry, sx + SIDEBAR_W - 1, ry + rowH, sel ? 0xFF04395E : 0xFF252526);
                    String dp = (item.sourcePack != null && item.sourcePack.startsWith("datapack:")) ? "[DP] " : "";
                    String shown = SreI18n.trOrDefault("sre.custom_item.name." + item.id, item.displayName);
                    String txt = dp + item.id + (shown == null || shown.isEmpty() ? "" : " - " + shown);
                    g.drawString(font, font.plainSubstrByWidth(txt, SIDEBAR_W - 12), sx + 6, ry + 5, 0xFFD4D4D4, false);
                }
                drawIdx++;
            }
        } else {
            int drawIdx = 0;
            for (int i = 0; i < roles.size(); i++) {
                CustomRoleData role = roles.get(i);
                if (!filter.isEmpty() && !(role.englishId + " " + role.displayName).toLowerCase(Locale.ROOT).contains(filter)) continue;
                int ry = ly + drawIdx * rowH - sidebarScroll;
                if (ry + rowH >= ly && ry <= bot) {
                    boolean sel = i == selectedRoleIdx;
                    g.fill(sx + 1, ry, sx + SIDEBAR_W - 1, ry + rowH, sel ? 0xFF04395E : 0xFF252526);
                    int col = 0xFF000000 | ((role.colorR & 0xFF) << 16) | ((role.colorG & 0xFF) << 8) | (role.colorB & 0xFF);
                    g.fill(sx + 6, ry + 5, sx + 12, ry + 13, col);
                    String dp = (role.sourcePack != null && role.sourcePack.startsWith("datapack:")) ? "[DP] " : "";
                    String txt = dp + role.englishId + (role.displayName.isEmpty() ? "" : " - " + role.displayName);
                    g.drawString(font, font.plainSubstrByWidth(txt, SIDEBAR_W - 20), sx + 16, ry + 5, 0xFFD4D4D4, false);
                }
                drawIdx++;
            }
        }
        g.disableScissor();
        // 滚动条：仅在内容超出可视高度时显示
        if (maxScroll > 0) {
            int trackX = sx + SIDEBAR_W - 6;
            int thumbH = Math.max(16, (int) ((long) viewH * viewH / Math.max(1, totalH)));
            if (thumbH > viewH) thumbH = viewH;
            int thumbY = ly + (int) ((long) (viewH - thumbH) * sidebarScroll / maxScroll);
            g.fill(trackX, ly, trackX + 4, listBot, 0x33FFFFFF);
            g.fill(trackX, thumbY, trackX + 4, thumbY + thumbH,
                    draggingSidebarList ? 0xCCDDDDDD : 0x88BBBBBB);
        }
    }

    private void renderMainArea(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int ex = ACTIVITY_W + SIDEBAR_W;
        int ew = Math.max(80, width - ex);
        int top = TITLE_H;
        int bot = height - STATUS_H;

        g.fill(ex, top, ex + ew, top + MODE_TAB_H, 0xFF252526);
        g.fill(ex, top + MODE_TAB_H - 1, ex + ew, top + MODE_TAB_H, 0xFF454545);
        int tx = ex + 6;
        tx = addModeTab(g, tx, top + 2, SreI18n.tr("sre.auto.3bed6d80558d"), ViewMode.INSPECTOR, mouseX, mouseY) + 4;
        tx = addModeTab(g, tx, top + 2, SreI18n.tr("sre.auto.1bea02867077"), ViewMode.SPLIT, mouseX, mouseY) + 4;
        tx = addModeTab(g, tx, top + 2, SreI18n.tr("sre.auto.036994519638"), ViewMode.JSON, mouseX, mouseY) + 4;
        if (domain == Domain.ROLE) {
            tx = addModeTab(g, tx, top + 2, SreI18n.tr("sre.auto.a3f21499e710"), ViewMode.STORY, mouseX, mouseY) + 4;
        }
        addModeTab(g, tx, top + 2, SreI18n.tr("sre.auto.93e40c8484f0"), ViewMode.COMMAND_PAD, mouseX, mouseY);

        int contentY = top + MODE_TAB_H;
        int contentH = Math.max(40, bot - contentY);
        if ((domain == Domain.ITEM && currentItem() == null) || (domain == Domain.ROLE && currentRole() == null)) {
            g.drawCenteredString(font, SreI18n.tr("sre.auto.1fcdaebd8f07"), ex + ew / 2, contentY + contentH / 2, 0xFF858585);
            return;
        }

        if (viewMode == ViewMode.INSPECTOR) {
            layoutInspectorSearch(ex, contentY, ew);
            inspectorSearchBox.render(g, mouseX, mouseY, partialTick);
            inspector.setBounds(ex, contentY + 22, ew, contentH - 22);
            inspector.render(g, mouseX, mouseY, width, height);
        } else if (viewMode == ViewMode.SPLIT) {
            int leftW = ew / 2;
            layoutInspectorSearch(ex, contentY, leftW);
            inspectorSearchBox.render(g, mouseX, mouseY, partialTick);
            inspector.setBounds(ex, contentY + 22, leftW, contentH - 22);
            inspector.render(g, mouseX, mouseY, width, height);
            g.fill(ex + leftW, contentY, ex + leftW + 1, bot, 0xFF454545);
            codePane.setBounds(ex + leftW + 1, contentY, ew - leftW - 1, contentH);
            codePane.render(g, mouseX, mouseY, width, height);
        } else if (viewMode == ViewMode.JSON || viewMode == ViewMode.STORY) {
            codePane.setBounds(ex, contentY, ew, contentH);
            codePane.render(g, mouseX, mouseY, width, height);
        } else if (viewMode == ViewMode.COMMAND_PAD) {
            g.fill(ex, contentY, ex + ew, contentY + 24, 0xFF252526);
            int px = ex + 6;
            for (int i = 0; i < commandSlots.size(); i++) {
                CommandSlot slot = commandSlots.get(i);
                String label = domain == Domain.ROLE
                        ? SreVisualInspectorBuilder.roleFieldLabel(slot.label(), slot.label()) : slot.label();
                int sw = font.width(label) + 10;
                if (px + sw > ex + ew - 140) break;
                final int idx = i;
                boolean sel = externalBackingCmdList == null && i == activeCommandSlotIdx;
                px = addBtn(g, px, contentY + 4, sw, 16, label,
                        sel ? 0xFF007ACC : 0xFF3C3C3C, sel, mouseX, mouseY, () -> {
                            flushCommandPadToModel();
                            externalBackingCmdList = null;
                            activeCommandSlotIdx = idx;
                            refreshCodePaneFromModel();
                        }) + 3;
            }
            if (hasFunctionEditer()) {
                addRightBtn(g, ex + ew - 6, contentY + 3, SreI18n.tr("sre.auto.0d9659a42f32"), 0xFF2E6B3E, false,
                        mouseX, mouseY, this::exportToFunctionEditer);
            }
            codePane.setBounds(ex, contentY + 24, ew, contentH - 24);
            codePane.render(g, mouseX, mouseY, width, height);
        }
    }

    private void layoutInspectorSearch(int ex, int topY, int w) {
        inspectorSearchBox.setX(ex + 6);
        inspectorSearchBox.setY(topY + 3);
        inspectorSearchBox.setWidth(Math.max(80, w - 12));
    }

    private int addModeTab(GuiGraphics g, int x, int y, String label, ViewMode mode, int mx, int my) {
        int w = font.width(label) + 14;
        boolean act = viewMode == mode;
        return addBtn(g, x, y, w, 18, label, act ? 0xFF1E1E1E : 0xFF2D2D2D, act, mx, my, () -> {
            inspector.commitActiveEdit();
            if (viewMode == ViewMode.COMMAND_PAD) flushCommandPadToModel();
            if (viewMode == ViewMode.STORY) flushStoryPaneToModel();
            if (viewMode == ViewMode.JSON) applyJsonPaneToModel();
            externalBackingCmdList = null;
            viewMode = mode;
            syncSearchBarVisibility();
            refreshCodePaneFromModel();
        });
    }

    private void renderStatusBar(GuiGraphics g, int mouseX, int mouseY) {
        int sy = height - STATUS_H;
        g.fill(0, sy, width, height, statusError ? 0xFFCA5100 : 0xFF007ACC);
        g.drawString(font, font.plainSubstrByWidth(statusText, width - 160), 8, sy + 5, 0xFFFFFFFF, false);
        String right = SreI18n.tr("sre.auto.4d1c5c81072b") + (codePane.cursorLine() + 1) + SreI18n.tr("sre.auto.53a62647deb8") + (codePane.cursorCol() + 1) + SreI18n.tr("sre.auto.74128877562d");
        g.drawString(font, right, width - font.width(right) - 8, sy + 5, 0xFFFFFFFF, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (int i = frameButtons.size() - 1; i >= 0; i--) {
            UiBtn btn = frameButtons.get(i);
            if (btn.hit(mouseX, mouseY) && button == 0) {
                btn.action().run();
                return true;
            }
        }
        int sx = ACTIVITY_W;
        int ly = TITLE_H + 62;
        if (button == 2 && mouseX >= sx && mouseX < sx + SIDEBAR_W && mouseY >= ly && mouseY < height - STATUS_H) {
            // 按住滚轮（中键）上下拖动左侧列表
            draggingSidebarList = true;
            sidebarDragStartY = mouseY;
            sidebarDragStartScroll = sidebarScroll;
            return true;
        }
        if (mouseX >= sx && mouseX < sx + SIDEBAR_W && mouseY >= ly && mouseY < height - STATUS_H && button == 0) {
            inspector.commitActiveEdit();
            clampSidebarScroll();
            String filter = sidebarFilterBox.getValue().trim().toLowerCase(Locale.ROOT);
            int targetIdx = (int) ((mouseY - ly + sidebarScroll) / 18);
            int cur = 0;
            if (domain == Domain.ITEM) {
                for (int i = 0; i < items.size(); i++) {
                    CustomItemData it = items.get(i);
                    if (!filter.isEmpty() && !(it.id + " " + it.displayName).toLowerCase(Locale.ROOT).contains(filter)) continue;
                    if (cur == targetIdx) { selectedItemIdx = i; bindSelection(); return true; }
                    cur++;
                }
            } else {
                for (int i = 0; i < roles.size(); i++) {
                    CustomRoleData rl = roles.get(i);
                    if (!filter.isEmpty() && !(rl.englishId + " " + rl.displayName).toLowerCase(Locale.ROOT).contains(filter)) continue;
                    if (cur == targetIdx) { selectedRoleIdx = i; bindSelection(); return true; }
                    cur++;
                }
            }
        }
        if ((viewMode == ViewMode.INSPECTOR || viewMode == ViewMode.SPLIT)
                && inspector.mouseClicked(mouseX, mouseY, button, this)) {
            return true;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (viewMode != ViewMode.INSPECTOR && codePane.mouseClicked(mouseX, mouseY, button)) {
            setFocused(null);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingSidebarList) {
            sidebarScroll = Mth.clamp(sidebarDragStartScroll - (int) Math.round(mouseY - sidebarDragStartY),
                    0, sidebarMaxScroll());
            return true;
        }
        if (viewMode != ViewMode.INSPECTOR && codePane.mouseDragged(mouseX, mouseY, button)) return true;
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (draggingSidebarList) {
            draggingSidebarList = false;
            return true;
        }
        if (viewMode != ViewMode.INSPECTOR && codePane.mouseReleased(button)) return true;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= ACTIVITY_W && mouseX < ACTIVITY_W + SIDEBAR_W && mouseY >= TITLE_H && mouseY < height - STATUS_H) {
            // 滚轮上下滑动左栏列表（上滑减小滚动量、下滑增大），并夹在有效范围内
            sidebarScroll -= (int) (scrollY * 24);
            clampSidebarScroll();
            return true;
        }
        if ((viewMode == ViewMode.INSPECTOR || viewMode == ViewMode.SPLIT)
                && inspector.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        if (viewMode != ViewMode.INSPECTOR && codePane.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (Screen.hasControlDown() && keyCode == GLFW.GLFW_KEY_S) {
            saveAllToServer();
            return true;
        }
        if ((viewMode == ViewMode.INSPECTOR || viewMode == ViewMode.SPLIT) && inspector.keyPressed(keyCode)) {
            return true;
        }
        if (sidebarFilterBox.isFocused() || inspectorSearchBox.isFocused() || inspector.isEditingText()) {
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (viewMode != ViewMode.INSPECTOR && codePane.keyPressed(keyCode)) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (sidebarFilterBox.isFocused() || inspectorSearchBox.isFocused() || inspector.isEditingText()) {
            return super.charTyped(codePoint, modifiers);
        }
        if (viewMode != ViewMode.INSPECTOR && codePane.charTyped(codePoint)) {
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    private int addBtn(GuiGraphics g, int x, int y, int w, int h, String label, int bg, boolean active,
                       int mx, int my, Runnable action) {
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, hov ? brighten(bg) : bg);
        g.renderOutline(x, y, w, h, active ? 0xFF007FD4 : 0xFF454545);
        String clipped = font.plainSubstrByWidth(label, Math.max(8, w - 4));
        g.drawCenteredString(font, clipped, x + w / 2, y + (h - 8) / 2, 0xFFFFFFFF);
        frameButtons.add(new UiBtn(x, y, w, h, label, bg, active, action));
        return x + w;
    }

    private int addRightBtn(GuiGraphics g, int rightX, int y, String label, int bg, boolean active,
                            int mx, int my, Runnable action) {
        int w = font.width(label) + 12;
        int x = rightX - w;
        addBtn(g, x, y, w, 18, label, bg, active, mx, my, action);
        return x - 4;
    }

    private static int brighten(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.min(255, ((argb >>> 16) & 0xFF) + 20);
        int gr = Math.min(255, ((argb >>> 8) & 0xFF) + 20);
        int b = Math.min(255, (argb & 0xFF) + 20);
        return (a << 24) | (r << 16) | (gr << 8) | b;
    }

    private void setStatus(String msg, boolean error) {
        this.statusText = msg == null ? "" : msg;
        this.statusError = error;
    }
}
