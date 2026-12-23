package io.wifi.starrailexpress.client.gui.vscode;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.client.render.item.CustomItemRenderer;
import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.customrole.CustomRoleData;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * VSCode Settings 风格可视化属性检查器：支持关键字过滤、可折叠分组、单激活输入框与上下文自动补全。
 */
@Environment(EnvType.CLIENT)
public final class SreVisualInspectorBuilder {

    public interface HostCallbacks {
        void onDataChanged();
        void openCommandSlot(String label, List<String> backingList);
        void openRoleStoryEditor();
        void openClassicItemForm(CustomItemData item);
        void openClassicRoleForm(CustomRoleData role);
    }

    private sealed interface Row permits SectionRow, BoolRow, TriBoolRow, TextRow, EnumRow, ListItemRow, ActionRow, PreviewRow {
        String searchText();
        int height();
    }

    private record SectionRow(String id, String title) implements Row {
        private SectionRow {
            if (id.startsWith("role_")) title = translate("section." + id, title);
            else if (id.startsWith("item_")) title = translate("section." + id, title);
        }
        @Override public String searchText() { return title; }
        @Override public int height() { return 22; }
    }

    private record BoolRow(String section, String label, String key, BooleanSupplier get, Consumer<Boolean> set) implements Row {
        private BoolRow { label = fieldLabel(section, key, label); }
        @Override public String searchText() { return section + " " + label + " " + key; }
        @Override public int height() { return 20; }
    }

    private record TriBoolRow(String section, String label, String key, Supplier<Boolean> get, Consumer<Boolean> set) implements Row {
        private TriBoolRow { label = fieldLabel(section, key, label); }
        @Override public String searchText() { return section + " " + label + " " + key; }
        @Override public int height() { return 20; }
    }

    private record TextRow(String section, String label, String key, Supplier<String> get, Consumer<String> set,
                           SreFieldAutocompleteOverlay.Kind acKind) implements Row {
        private TextRow { label = fieldLabel(section, key, label); }
        @Override public String searchText() { return section + " " + label + " " + key; }
        @Override public int height() { return 22; }
    }

    private record EnumRow(String section, String label, String key, Supplier<String> get, String[] options,
                           Consumer<String> set) implements Row {
        private EnumRow { label = fieldLabel(section, key, label); }
        @Override public String searchText() { return section + " " + label + " " + key; }
        @Override public int height() { return 20; }
    }

    private record ListItemRow(String section, String label, String key, Supplier<String> get, Consumer<String> set,
                               Runnable onRemove, SreFieldAutocompleteOverlay.Kind acKind) implements Row {
        @Override public String searchText() { return section + " " + label + " " + key; }
        @Override public int height() { return 20; }
    }

    private record ActionRow(String section, String label, String btnLabel, Runnable action, String key) implements Row {
        private ActionRow(String section, String label, String btnLabel, Runnable action) {
            this(section, label, btnLabel, action, "");
        }
        @Override public String searchText() { return section + " " + label + " " + btnLabel + " " + key; }
        @Override public int height() { return 22; }
    }

    private record PreviewRow(String section, CustomItemData item, CustomRoleData role) implements Row {
        @Override public String searchText() { return section + SreI18n.tr("sre.auto.9d13d17938d0"); }
        @Override public int height() { return 48; }
    }

    private final Font font;
    private final HostCallbacks host;
    /** 技能模块行的分组名：故意不以 {@code role_} 开头，这样字段名保留「技能 #N · 」前缀。 */
    private static final String SKILL_MODULE_SECTION = "skill_module";
    private final Set<String> collapsedSections = new HashSet<>();
    private final List<Row> rows = new ArrayList<>();
    private final SreFieldAutocompleteOverlay autocomplete = new SreFieldAutocompleteOverlay();

    private EditBox activeBox;
    private TextRow editingTextRow;
    private ListItemRow editingListRow;
    private Consumer<String> editingCommit;
    private SreFieldAutocompleteOverlay.Kind editingAcKind = SreFieldAutocompleteOverlay.Kind.COMMAND;

    private int x, y, width, height;
    private int scrollY = 0;
    private String searchQuery = "";

    private CustomItemData boundItem;
    private CustomRoleData boundRole;

    public SreVisualInspectorBuilder(Font font, HostCallbacks host) {
        this.font = font;
        this.host = host;
    }

    static String translate(String key, String fallback, Object... args) {
        return Component.translatableWithFallback("sre.vscode_workbench." + key, fallback, args).getString();
    }

    static String roleFieldLabel(String key, String fallback) {
        return translate("role.field." + key, fallback);
    }

    /** 自定义物品字段标签（{@code sre.vscode_workbench.item.field.*}）。 */
    static String itemFieldLabel(String key, String fallback) {
        return translate("item.field." + key, fallback);
    }

    private static String fieldLabel(String section, String key, String fallback) {
        if (section.startsWith("role_")) return roleFieldLabel(key, fallback);
        if (section.startsWith("item_")) return itemFieldLabel(key, fallback);
        return fallback;
    }

    public void attachEditBox(EditBox box) {
        this.activeBox = box;
        this.activeBox.setMaxLength(1024);
        this.activeBox.visible = false;
        this.activeBox.active = false;
    }

    public void setBounds(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = Math.max(120, width);
        this.height = Math.max(60, height);
    }

    public void setSearchQuery(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (!q.equals(this.searchQuery)) {
            this.searchQuery = q;
            this.scrollY = 0;
            rebuild();
        }
    }

    public void bindItem(CustomItemData item) {
        commitActiveEdit();
        this.boundItem = item;
        this.boundRole = null;
        this.scrollY = 0;
        rebuild();
    }

    public void bindRole(CustomRoleData role) {
        commitActiveEdit();
        this.boundRole = role;
        this.boundItem = null;
        this.scrollY = 0;
        rebuild();
    }

    public void rebuild() {
        rows.clear();
        List<Row> all = new ArrayList<>();
        if (boundItem != null) {
            buildItemRows(all, boundItem);
        } else if (boundRole != null) {
            buildRoleRows(all, boundRole);
        }

        if (searchQuery.isEmpty()) {
            String curSec = "";
            for (Row r : all) {
                if (r instanceof SectionRow sr) {
                    curSec = sr.id();
                    rows.add(sr);
                } else if (!collapsedSections.contains(curSec)) {
                    rows.add(r);
                }
            }
        } else {
            String lastSec = "";
            for (Row r : all) {
                if (r instanceof SectionRow sr) {
                    lastSec = sr.id();
                    continue;
                }
                if (r.searchText().toLowerCase(Locale.ROOT).contains(searchQuery)) {
                    final String secKey = lastSec;
                    if (rows.stream().noneMatch(x -> x instanceof SectionRow s && s.id().equals(secKey))) {
                        for (Row sCandidate : all) {
                            if (sCandidate instanceof SectionRow sr && sr.id().equals(secKey)) {
                                rows.add(sr);
                                break;
                            }
                        }
                    }
                    rows.add(r);
                }
            }
        }
        scrollY = Mth.clamp(scrollY, 0, maxScrollY());
    }

    private void buildItemRows(List<Row> out, CustomItemData d) {
        String s0 = "item_basic";
        out.add(new SectionRow(s0, SreI18n.tr("sre.auto.cb4fb1469562")));
        out.add(new PreviewRow(s0, d, null));
        out.add(new TextRow(s0, "ID (english)", "id", () -> d.id, v -> { d.id = v.trim().toLowerCase(Locale.ROOT); changed(); }, null));
        out.add(new TextRow(s0, "Display Name", "displayName", () -> d.displayName, v -> { d.displayName = v; changed(); }, null));
        out.add(new EnumRow(s0, "Item Kind", "kind", () -> d.kind, enumNames(CustomItemData.Kind.values()), v -> { d.kind = v; changed(); rebuild(); }));
        out.add(intRow(s0, "Max Stack Size (1-64)", "maxStackSize", () -> d.maxStackSize, v -> { d.maxStackSize = Mth.clamp(v, 1, 64); changed(); }));
        out.add(new BoolRow(s0, "Enchantment Glint", "enchantmentGlint", () -> d.enchantmentGlint, v -> { d.enchantmentGlint = v; changed(); }));
        out.add(new BoolRow(s0, "Glow On Drop", "glowOnDrop", () -> d.glowOnDrop, v -> { d.glowOnDrop = v; changed(); }));
        out.add(new BoolRow(s0, "Invisible In Hand", "invisibleInHand", () -> d.invisibleInHand, v -> { d.invisibleInHand = v; changed(); }));
        out.add(new BoolRow(s0, "Allow Left-Click Attack", "allowLeftClickAttack", () -> d.allowLeftClickAttack, v -> { d.allowLeftClickAttack = v; changed(); }));
        out.add(new BoolRow(s0, "Stealable By Thief", "stealable", () -> d.stealable, v -> { d.stealable = v; changed(); }));
        addStringList(out, s0, "Tooltip", "tooltip", d.tooltip, null);
        out.add(new ActionRow(s0, "Full Classic Form", "Open Legacy Form", () -> host.openClassicItemForm(d)));

        String s1 = "item_tex";
        out.add(new SectionRow(s1, SreI18n.tr("sre.auto.a8f1392c1591")));
        out.add(new EnumRow(s1, "Texture Mode", "textureMode", () -> d.textureMode, enumNames(CustomItemData.TextureMode.values()), v -> { d.textureMode = v; changed(); }));
        out.add(new TextRow(s1, "Pack Texture Path", "packTexturePath", () -> d.packTexturePath, v -> { d.packTexturePath = v; changed(); }, SreFieldAutocompleteOverlay.Kind.RESOURCE));
        out.add(new TextRow(s1, "Inherit Item Texture", "inheritItemTexture", () -> d.inheritItemTexture, v -> { d.inheritItemTexture = v; changed(); }, SreFieldAutocompleteOverlay.Kind.ITEM_ID));
        out.add(new TextRow(s1, "Model Path", "modelPath", () -> d.modelPath, v -> { d.modelPath = v; changed(); }, SreFieldAutocompleteOverlay.Kind.RESOURCE));
        out.add(intRow(s1, "Animated Frame Ticks", "animatedFrameTicks", () -> d.animatedFrameTicks, v -> { d.animatedFrameTicks = Math.max(1, v); changed(); }));
        addStringList(out, s1, "Anim Texture", "animatedTextures", d.animatedTextures, SreFieldAutocompleteOverlay.Kind.RESOURCE);
        addStringList(out, s1, "Anim Model", "animatedModels", d.animatedModels, SreFieldAutocompleteOverlay.Kind.RESOURCE);
        out.add(new EnumRow(s1, "Hold Orientation", "holdOrientation", () -> d.holdOrientation, enumNames(CustomItemData.HoldOrientation.values()), v -> { d.holdOrientation = v; changed(); }));
        out.add(doubleRow(s1, "Hold Offset X", "holdOffsetX", () -> d.holdOffsetX, v -> { d.holdOffsetX = v; changed(); }));
        out.add(doubleRow(s1, "Hold Offset Y", "holdOffsetY", () -> d.holdOffsetY, v -> { d.holdOffsetY = v; changed(); }));
        out.add(doubleRow(s1, "Hold Offset Z", "holdOffsetZ", () -> d.holdOffsetZ, v -> { d.holdOffsetZ = v; changed(); }));
        out.add(doubleRow(s1, "Hold Rotate X", "holdRotateX", () -> d.holdRotateX, v -> { d.holdRotateX = v; changed(); }));
        out.add(doubleRow(s1, "Hold Rotate Z", "holdRotateZ", () -> d.holdRotateZ, v -> { d.holdRotateZ = v; changed(); }));

        String s2 = "item_fx";
        out.add(new SectionRow(s2, SreI18n.tr("sre.auto.a0e8e7d41950")));
        out.add(new TextRow(s2, "Use Sound ID", "useSound", () -> d.useSound, v -> { d.useSound = v; changed(); }, SreFieldAutocompleteOverlay.Kind.SOUND_ID));
        out.add(floatRow(s2, "Use Sound Volume", "useSoundVolume", () -> d.useSoundVolume, v -> { d.useSoundVolume = v; changed(); }));
        out.add(floatRow(s2, "Use Sound Pitch", "useSoundPitch", () -> d.useSoundPitch, v -> { d.useSoundPitch = v; changed(); }));
        out.add(new TextRow(s2, "Use Particle ID", "useParticle", () -> d.useParticle, v -> { d.useParticle = v; changed(); }, SreFieldAutocompleteOverlay.Kind.PARTICLE_ID));
        out.add(intRow(s2, "Particle Count", "useParticleCount", () -> d.useParticleCount, v -> { d.useParticleCount = v; changed(); }));
        out.add(floatRow(s2, "Mood Delta (-1..1)", "moodDelta", () -> d.moodDelta, v -> { d.moodDelta = v; changed(); }));
        out.add(intRow(s2, "Require Min Coins", "requireCoins", () -> d.requireCoins, v -> { d.requireCoins = Math.max(0, v); changed(); }));
        out.add(intRow(s2, "Coin Delta (+/-)", "coinDelta", () -> d.coinDelta, v -> { d.coinDelta = v; changed(); }));

        String req = "item_require";
        out.add(new SectionRow(req, "Use requirements and costs"));
        out.add(new BoolRow(req, "Require game running", "requireGameRunning", () -> d.requireGameRunning, v -> { d.requireGameRunning = v; changed(); }));
        out.add(new BoolRow(req, "Require blackout", "requireBlackout", () -> d.requireBlackout, v -> { d.requireBlackout = v; changed(); }));
        out.add(new BoolRow(req, "Require on ground", "requireOnGround", () -> d.requireOnGround, v -> { d.requireOnGround = v; changed(); }));
        out.add(new BoolRow(req, "Require in water", "requireInWater", () -> d.requireInWater, v -> { d.requireInWater = v; changed(); }));
        out.add(new BoolRow(req, "Require sneaking", "requireSneaking", () -> d.requireSneaking, v -> { d.requireSneaking = v; changed(); }));
        out.add(new BoolRow(req, "Require empty offhand", "requireEmptyOffhand", () -> d.requireEmptyOffhand, v -> { d.requireEmptyOffhand = v; changed(); }));
        out.add(new BoolRow(req, "Require open sky", "requireOpenSky", () -> d.requireOpenSky, v -> { d.requireOpenSky = v; changed(); }));
        out.add(new BoolRow(req, "Require injured", "requireInjured", () -> d.requireInjured, v -> { d.requireInjured = v; changed(); }));
        out.add(new TextRow(req, "Require dimension", "requireDimension", () -> d.requireDimension, v -> { d.requireDimension = v; changed(); }, null));
        out.add(new TextRow(req, "Require block below", "requireBlockBelow", () -> d.requireBlockBelow, v -> { d.requireBlockBelow = v; changed(); }, null));
        out.add(new TextRow(req, "Require tag", "requireTag", () -> d.requireTag, v -> { d.requireTag = v; changed(); }, null));
        out.add(new TextRow(req, "Required target tag", "requireTargetTag", () -> d.requireTargetTag, v -> { d.requireTargetTag = v; changed(); }, null));
        out.add(new TextRow(req, "Blocked target tag", "forbidTargetTag", () -> d.forbidTargetTag, v -> { d.forbidTargetTag = v; changed(); }, null));
        out.add(new TextRow(req, "Forbid tag", "forbidTag", () -> d.forbidTag, v -> { d.forbidTag = v; changed(); }, null));
        out.add(new TextRow(req, "Require effect", "requireEffect", () -> d.requireEffect, v -> { d.requireEffect = v; changed(); }, SreFieldAutocompleteOverlay.Kind.EFFECT_ID));
        out.add(intRow(req, "Require nearby player", "requireNearbyPlayer", () -> d.requireNearbyPlayer, v -> { d.requireNearbyPlayer = v; changed(); }));
        out.add(new TextRow(req, "Cost item", "costItem", () -> d.costItem, v -> { d.costItem = v; changed(); }, SreFieldAutocompleteOverlay.Kind.ITEM_ID));
        out.add(intRow(req, "Cost item count", "costItemCount", () -> d.costItemCount, v -> { d.costItemCount = v; changed(); }));
        out.add(intRow(req, "Cost levels", "costLevels", () -> d.costLevels, v -> { d.costLevels = v; changed(); }));
        out.add(intRow(req, "Cost food", "costFood", () -> d.costFood, v -> { d.costFood = v; changed(); }));
        String use = "item_use";
        out.add(new SectionRow(use, "Use actions and GUI"));
        out.add(new TextRow(use, "Open gui", "openGui", () -> d.openGui, v -> { d.openGui = v; changed(); }, SreFieldAutocompleteOverlay.Kind.GUI_ID));
        out.add(intRow(use, "Heal health", "healHealth", () -> d.healHealth, v -> { d.healHealth = v; changed(); }));
        out.add(new BoolRow(use, "Extinguish", "extinguish", () -> d.extinguish, v -> { d.extinguish = v; changed(); }));
        out.add(new BoolRow(use, "Refill air", "refillAir", () -> d.refillAir, v -> { d.refillAir = v; changed(); }));
        out.add(new BoolRow(use, "Reset fall distance", "resetFallDistance", () -> d.resetFallDistance, v -> { d.resetFallDistance = v; changed(); }));
        out.add(new TextRow(use, "Remove effect", "removeEffect", () -> d.removeEffect, v -> { d.removeEffect = v; changed(); }, SreFieldAutocompleteOverlay.Kind.EFFECT_ID));
        out.add(new TextRow(use, "Add tag", "addTag", () -> d.addTag, v -> { d.addTag = v; changed(); }, null));
        out.add(new TextRow(use, "Remove tag", "removeTag", () -> d.removeTag, v -> { d.removeTag = v; changed(); }, null));
        out.add(new TextRow(use, "Use function", "useFunction", () -> d.useFunction, v -> { d.useFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        out.add(new TextRow(use, "Target function", "targetFunction", () -> d.targetFunction, v -> { d.targetFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        out.add(new TextRow(use, "Empty fire function", "emptyFireFunction", () -> d.emptyFireFunction, v -> { d.emptyFireFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        out.add(new TextRow(use, "Use message", "useMessage", () -> d.useMessage, v -> { d.useMessage = v; changed(); }, null));
        out.add(new TextRow(use, "Deny message", "denyMessage", () -> d.denyMessage, v -> { d.denyMessage = v; changed(); }, null));
        out.add(new TextRow(use, "Use title", "useTitle", () -> d.useTitle, v -> { d.useTitle = v; changed(); }, null));
        addEffectList(out, use, "Use effects", "useEffects", d.useEffects);
        addEffectList(out, use, "Target effects", "targetEffects", d.targetEffects);
        out.add(new TextRow(use, "Add target tag", "addTargetTag", () -> d.addTargetTag, v -> { d.addTargetTag = v; changed(); }, null));
        out.add(new TextRow(use, "Remove target tag", "removeTargetTag", () -> d.removeTargetTag, v -> { d.removeTargetTag = v; changed(); }, null));
        out.add(new TextRow(use, "Return item", "returnItem", () -> d.returnItem, v -> { d.returnItem = v; changed(); }, SreFieldAutocompleteOverlay.Kind.ITEM_ID));
        out.add(intRow(use, "Return count", "returnItemCount", () -> d.returnItemCount, v -> { d.returnItemCount = Math.clamp(v, 1, 64); changed(); }));

        String s3 = "item_passive";
        out.add(new SectionRow(s3, SreI18n.tr("sre.auto.e95e687be673")));
        out.add(intRow(s3, "Hold Tick Interval", "holdTickInterval", () -> d.holdTickInterval, v -> { d.holdTickInterval = Math.max(1, v); changed(); }));
        addCommandList(out, s3, "Hold Tick Cmd", "holdTickCommands", d.holdTickCommands);
        addEffectList(out, s3, "Hold Effect", "holdEffects", d.holdEffects);
        addEffectList(out, s3, "Inventory Effect", "inventoryEffects", d.inventoryEffects);
        out.add(new BoolRow(s3, "Enable Sneak+RightClick", "enableSneakUse", () -> d.enableSneakUse, v -> { d.enableSneakUse = v; changed(); }));
        out.add(intRow(s3, "Sneak Cooldown Ticks", "sneakCooldownTicks", () -> d.sneakCooldownTicks, v -> { d.sneakCooldownTicks = Math.max(0, v); changed(); }));
        out.add(new BoolRow(s3, "Sneak Consume Item", "sneakConsumeItem", () -> d.sneakConsumeItem, v -> { d.sneakConsumeItem = v; changed(); }));
        addCommandList(out, s3, "Sneak Cmd", "sneakCommands", d.sneakCommands);
        out.add(new BoolRow(s3, "Enable Player Interact", "enableEntityInteract", () -> d.enableEntityInteract, v -> { d.enableEntityInteract = v; changed(); }));
        out.add(intRow(s3, "Interact Cooldown Ticks", "entityInteractCooldownTicks", () -> d.entityInteractCooldownTicks, v -> { d.entityInteractCooldownTicks = Math.max(0, v); changed(); }));
        out.add(new BoolRow(s3, "Interact Consume Item", "entityInteractConsumeItem", () -> d.entityInteractConsumeItem, v -> { d.entityInteractConsumeItem = v; changed(); }));
        addCommandList(out, s3, "Interact Cmd", "entityInteractCommands", d.entityInteractCommands);

        String s4 = "item_limits";
        out.add(new SectionRow(s4, SreI18n.tr("sre.auto.b974ccf503ff")));
        out.add(new BoolRow(s4, "Can Drop Item", "canDropItem", () -> d.canDropItem, v -> { d.canDropItem = v; changed(); }));
        out.add(new TextRow(s4, "Drop Only Role", "dropOnlyRole", () -> d.dropOnlyRole, v -> { d.dropOnlyRole = v; changed(); }, SreFieldAutocompleteOverlay.Kind.ROLE_ID));
        out.add(new BoolRow(s4, "Drop On Death", "dropOnDeath", () -> d.dropOnDeath, v -> { d.dropOnDeath = v; changed(); }));
        out.add(new TextRow(s4, "Pass On Death Role", "passOnDeathRole", () -> d.passOnDeathRole, v -> { d.passOnDeathRole = v; changed(); }, SreFieldAutocompleteOverlay.Kind.ROLE_ID));
        out.add(new EnumRow(s4, "Pass On Death Team", "passOnDeathTeam", () -> d.passOnDeathTeam, enumNames(RoleTeam.values()), v -> { d.passOnDeathTeam = v; changed(); }));
        out.add(new TextRow(s4, "Use Only Roles (csv)", "useOnlyRoles", () -> d.useOnlyRoles, v -> { d.useOnlyRoles = v; changed(); }, SreFieldAutocompleteOverlay.Kind.ROLE_ID));
        out.add(new TextRow(s4, "Use Only Modifiers", "useOnlyModifiers", () -> d.useOnlyModifiers, v -> { d.useOnlyModifiers = v; changed(); }, SreFieldAutocompleteOverlay.Kind.MODIFIER_ID));

        String s5 = "item_kind";
        out.add(new SectionRow(s5, SreI18n.tr("sre.auto.0eca839722e8")));
        switch (d.kind()) {
            case BASIC -> {
                out.add(intRow(s5, "Cooldown Ticks", "cooldownTicks", () -> d.cooldownTicks, v -> { d.cooldownTicks = Math.max(0, v); changed(); }));
                out.add(new BoolRow(s5, "Consume Item", "consumeItem", () -> d.consumeItem, v -> { d.consumeItem = v; changed(); }));
                addCommandList(out, s5, "Right-Click Cmd", "commands", d.commands);
            }
            case CHARGE -> {
                out.add(new EnumRow(s5, "Charge Anim", "chargeAnim", () -> d.chargeAnim, enumNames(CustomItemData.ChargeAnim.values()), v -> { d.chargeAnim = v; changed(); }));
                out.add(new EnumRow(s5, "Third Person Pose", "chargeAnimThird", () -> d.chargeAnimThird, enumNames(CustomItemData.ThirdPose.values()), v -> { d.chargeAnimThird = v; changed(); }));
                out.add(new EnumRow(s5, "Release Mode", "chargeRelease", () -> d.chargeRelease, enumNames(CustomItemData.ChargeRelease.values()), v -> { d.chargeRelease = v; changed(); }));
                out.add(intRow(s5, "Charge Ticks", "chargeTicks", () -> d.chargeTicks, v -> { d.chargeTicks = Math.max(1, v); changed(); }));
                out.add(intRow(s5, "Cooldown Ticks", "cooldownTicks", () -> d.cooldownTicks, v -> { d.cooldownTicks = Math.max(0, v); changed(); }));
                out.add(new BoolRow(s5, "Consume Item", "consumeItem", () -> d.consumeItem, v -> { d.consumeItem = v; changed(); }));
                out.add(new BoolRow(s5, "Affect Others", "affectOthers", () -> d.affectOthers, v -> { d.affectOthers = v; changed(); }));
                out.add(new EnumRow(s5, "Target Mode", "targetMode", () -> d.targetMode, enumNames(CustomItemData.TargetMode.values()), v -> { d.targetMode = v; changed(); }));
                out.add(doubleRow(s5, "Range", "range", () -> d.range, v -> { d.range = v; changed(); }));
                out.add(doubleRow(s5, "Cone Angle", "coneAngle", () -> d.coneAngle, v -> { d.coneAngle = v; changed(); }));
                addCommandList(out, s5, "Self Cmd", "selfCommands", d.selfCommands);
                addCommandList(out, s5, "Target Cmd", "targetCommands", d.targetCommands);
            }
            case GUN -> {
                out.add(new TextRow(s5, "Fire Sound", "fireSound", () -> d.fireSound, v -> { d.fireSound = v; changed(); }, SreFieldAutocompleteOverlay.Kind.SOUND_ID));
                out.add(new EnumRow(s5, "Fire Button", "fireButton", () -> d.fireButton, enumNames(CustomItemData.FireButton.values()), v -> { d.fireButton = v; changed(); }));
                out.add(new EnumRow(s5, "Hold Pose", "holdPose", () -> d.holdPose, enumNames(CustomItemData.HoldPose.values()), v -> { d.holdPose = v; changed(); }));
                out.add(doubleRow(s5, "Gun Range", "gunRange", () -> d.gunRange, v -> { d.gunRange = v; changed(); }));
                out.add(doubleRow(s5, "Recoil", "recoil", () -> d.recoil, v -> { d.recoil = v; changed(); }));
                out.add(intRow(s5, "Shot Cooldown Ticks", "shotCooldownTicks", () -> d.shotCooldownTicks, v -> { d.shotCooldownTicks = Math.max(0, v); changed(); }));
                out.add(intRow(s5, "Max Pierce Targets", "maxPierceTargets", () -> d.maxPierceTargets, v -> { d.maxPierceTargets = Mth.clamp(v, 1, 16); changed(); }));
                out.add(new BoolRow(s5, "Lethal On Ray Hit", "lethalOnRayHit", () -> d.lethalOnRayHit, v -> { d.lethalOnRayHit = v; changed(); }));
                out.add(new BoolRow(s5, "Lethal On Final", "lethalOnFinal", () -> d.lethalOnFinal, v -> { d.lethalOnFinal = v; changed(); }));
                out.add(new TextRow(s5, "Death Reason", "lethalDeathReason", () -> d.lethalDeathReason, v -> { d.lethalDeathReason = v; changed(); }, SreFieldAutocompleteOverlay.Kind.DEATH_REASON));
                out.add(new BoolRow(s5, "Ammo System", "ammoSystem", () -> d.ammoSystem, v -> { d.ammoSystem = v; changed(); }));
                out.add(intRow(s5, "Max Ammo", "maxAmmo", () -> d.maxAmmo, v -> { d.maxAmmo = Math.max(1, v); changed(); }));
                addEffectList(out, s5, "Gun Hit Effect", "gunHitEffects", d.gunHitEffects);
                addCommandList(out, s5, "Shoot Cmd", "shootCommands", d.shootCommands);
                addCommandList(out, s5, "Hit Cmd", "hitCommands", d.hitCommands);
                addCommandList(out, s5, "Final Hit Cmd", "finalHitCommands", d.finalHitCommands);
            }
            case VANILLA_WEAPON -> {
                out.add(doubleRow(s5, "Attack Speed", "attackSpeed", () -> d.attackSpeed, v -> { d.attackSpeed = v; changed(); }));
                out.add(intRow(s5, "Virtual Damage", "virtualDamage", () -> d.virtualDamage, v -> { d.virtualDamage = Math.max(0, v); changed(); }));
                out.add(intRow(s5, "Lifesteal Virtual HP", "lifestealVirtualHealth", () -> d.lifestealVirtualHealth, v -> { d.lifestealVirtualHealth = Math.max(0, v); changed(); }));
                out.add(new BoolRow(s5, "Ignore Virtual Shield", "ignoreVirtualShield", () -> d.ignoreVirtualShield, v -> { d.ignoreVirtualShield = v; changed(); }));
                out.add(intRow(s5, "Durability (0=inf)", "durability", () -> d.durability, v -> { d.durability = Math.max(0, v); changed(); }));
                out.add(new TextRow(s5, "Kill Death Reason", "killDeathReason", () -> d.killDeathReason, v -> { d.killDeathReason = v; changed(); }, SreFieldAutocompleteOverlay.Kind.DEATH_REASON));
                addCommandList(out, s5, "Right-Click Cmd", "weaponRightClickCommands", d.weaponRightClickCommands);
                addCommandList(out, s5, "Attacker Hit Cmd", "attackerHitCommands", d.attackerHitCommands);
                addCommandList(out, s5, "Victim Cmd", "victimCommands", d.victimCommands);
            }
            case FOOD -> {
                out.add(intRow(s5, "Nutrition", "nutrition", () -> d.nutrition, v -> { d.nutrition = Mth.clamp(v, 0, 20); changed(); }));
                out.add(doubleRow(s5, "Saturation", "saturation", () -> d.saturation, v -> { d.saturation = v; changed(); }));
                out.add(new BoolRow(s5, "Is Drink", "isDrink", () -> d.isDrink, v -> { d.isDrink = v; changed(); }));
                out.add(intRow(s5, "Eat Ticks", "eatTicks", () -> d.eatTicks, v -> { d.eatTicks = Math.max(1, v); changed(); }));
                out.add(new BoolRow(s5, "Consume On Eat", "consumeOnEat", () -> d.consumeOnEat, v -> { d.consumeOnEat = v; changed(); }));
                out.add(intRow(s5, "Eat Cooldown Ticks", "eatCooldownTicks", () -> d.eatCooldownTicks, v -> { d.eatCooldownTicks = Math.max(0, v); changed(); }));
                addCommandList(out, s5, "Eat Cmd", "eatCommands", d.eatCommands);
            }
            case CUFF -> {
                out.add(intRow(s5, "Durability", "durability", () -> d.durability, v -> { d.durability = Math.max(0, v); changed(); }));
                out.add(new EnumRow(s5, "Cuff Wear Mode", "cuffWearMode", () -> d.cuffWearMode, enumNames(CustomItemData.CuffWearMode.values()), v -> { d.cuffWearMode = v; changed(); }));
                out.add(new EnumRow(s5, "Cuff Pose", "cuffPose", () -> d.cuffPose, enumNames(CustomItemData.CuffPose.values()), v -> { d.cuffPose = v; changed(); }));
                out.add(new BoolRow(s5, "Restrict Actions", "cuffRestrict", () -> d.cuffRestrict, v -> { d.cuffRestrict = v; changed(); }));
                addEffectList(out, s5, "Cuff Effect", "cuffEffects", d.cuffEffects);
                addCommandList(out, s5, "Cuff Cmd", "cuffCommands", d.cuffCommands);
            }
            case THROWABLE -> {
                out.add(intRow(s5, "Durability", "durability", () -> d.durability, v -> { d.durability = Math.max(0, v); changed(); }));
                out.add(new BoolRow(s5, "Need Pin", "throwNeedPin", () -> d.throwNeedPin, v -> { d.throwNeedPin = v; changed(); }));
                out.add(intRow(s5, "Pin Ticks", "throwPinTicks", () -> d.throwPinTicks, v -> { d.throwPinTicks = Math.max(1, v); changed(); }));
                out.add(new BoolRow(s5, "Sticky", "throwSticky", () -> d.throwSticky, v -> { d.throwSticky = v; changed(); }));
                out.add(new BoolRow(s5, "Explode", "throwExplode", () -> d.throwExplode, v -> { d.throwExplode = v; changed(); }));
                out.add(doubleRow(s5, "Radius", "throwRadius", () -> d.throwRadius, v -> { d.throwRadius = v; changed(); }));
                out.add(new TextRow(s5, "Explosion Sound", "throwExplosionSound", () -> d.throwExplosionSound, v -> { d.throwExplosionSound = v; changed(); }, SreFieldAutocompleteOverlay.Kind.SOUND_ID));
                out.add(new TextRow(s5, "Explosion Particle", "throwExplosionParticle", () -> d.throwExplosionParticle, v -> { d.throwExplosionParticle = v; changed(); }, SreFieldAutocompleteOverlay.Kind.PARTICLE_ID));
                addEffectList(out, s5, "Hit Effect", "throwHitEffects", d.throwHitEffects);
                addCommandList(out, s5, "Hit Cmd", "throwHitCommands", d.throwHitCommands);
            }
        }
    }

    private void buildRoleRows(List<Row> out, CustomRoleData r) {
        String s0 = "role_basic";
        out.add(new SectionRow(s0, SreI18n.tr("sre.auto.22a8212c6968")));
        out.add(new PreviewRow(s0, null, r));
        out.add(new TextRow(s0, "English ID", "englishId", () -> r.englishId, v -> { r.englishId = v.trim().toLowerCase(Locale.ROOT); changed(); }, null));
        out.add(new TextRow(s0, "Display Name", "displayName", () -> r.displayName, v -> { r.displayName = v; changed(); }, null));
        out.add(new TextRow(s0, "Goals", "goals", () -> r.goals, v -> { r.goals = v; changed(); }, null));
        out.add(new TextRow(s0, "Simple Description", "simpleDescription", () -> r.simpleDescription, v -> { r.simpleDescription = v; changed(); }, null));
        out.add(new TextRow(s0, "Detailed Description", "description", () -> r.description, v -> { r.description = v; changed(); }, null));
        out.add(new TextRow(s0, "Story (\\n multiline)", "story", () -> r.story, v -> { r.story = v; changed(); }, null));
        out.add(new ActionRow(s0, translate("role.story_editor", "Multi-line Story Editor"),
                translate("action.edit_story", "Edit Story"), host::openRoleStoryEditor));
        out.add(intRow(s0, "Color R (0-255)", "colorR", () -> r.colorR, v -> { r.colorR = Mth.clamp(v, 0, 255); changed(); }));
        out.add(intRow(s0, "Color G (0-255)", "colorG", () -> r.colorG, v -> { r.colorG = Mth.clamp(v, 0, 255); changed(); }));
        out.add(intRow(s0, "Color B (0-255)", "colorB", () -> r.colorB, v -> { r.colorB = Mth.clamp(v, 0, 255); changed(); }));
        out.add(new BoolRow(s0, "Is Innocent", "isInnocent", () -> r.isInnocent, v -> { r.isInnocent = v; changed(); }));
        out.add(new BoolRow(s0, "Can Use Killer Shop", "canUseKiller", () -> r.canUseKiller, v -> { r.canUseKiller = v; changed(); }));
        out.add(new TriBoolRow(s0, "Is Neutrals", "setNeutrals", () -> r.setNeutrals, v -> { r.setNeutrals = v; changed(); }));
        out.add(new TriBoolRow(s0, "Neutral For Killer", "setNeutralForKiller", () -> r.setNeutralForKiller, v -> { r.setNeutralForKiller = v; changed(); }));
        out.add(new TriBoolRow(s0, "Neutral For Innocent", "neutralForInnocent", () -> r.neutralForInnocent, v -> { r.neutralForInnocent = v; changed(); }));
        out.add(new EnumRow(s0, "Hidden Team", "hiddenTeam", () -> r.hiddenTeam, new String[]{"", "INNOCENT", "KILLER", "NEUTRAL"}, v -> { r.hiddenTeam = v; changed(); }));
        out.add(new ActionRow(s0, translate("role.classic_editor", "Classic Full Editor (Shop/Instinct)"),
                translate("action.open_classic", "Open Classic Form"), () -> host.openClassicRoleForm(r)));

        String sEco = "role_economy";
        out.add(new SectionRow(sEco, SreI18n.tr("sre.auto.770df9821d3d")));
        out.add(intRow(sEco, SreI18n.tr("sre.auto.8a046fc0ea39"), "initialCoinCount", () -> r.initialCoinCount,
                v -> { r.initialCoinCount = v < 0 ? -1 : Mth.clamp(v, 0, 1_000_000); changed(); }));
        out.add(new BoolRow(sEco, SreI18n.tr("sre.auto.74d298ec7d16"), "canSeeCoin", () -> r.canSeeCoin, v -> { r.canSeeCoin = v; changed(); }));
        out.add(new TriBoolRow(sEco, SreI18n.tr("sre.auto.2ea03c76a81c"), "noCoinSystem", () -> r.noCoinSystem, v -> { r.noCoinSystem = v; changed(); }));
        out.add(new TriBoolRow(sEco, SreI18n.tr("sre.auto.ae6fbd3c56e9"), "cannotEarnCoinFromKills", () -> r.cannotEarnCoinFromKills, v -> { r.cannotEarnCoinFromKills = v; changed(); }));
        out.add(intRow(sEco, SreI18n.tr("sre.auto.4f6d2cf50255"), "neutralKillCoin", () -> r.neutralKillCoin,
                v -> { r.neutralKillCoin = Mth.clamp(v, 0, 1_000_000); changed(); }));

        String s1 = "role_attr";
        out.add(new SectionRow(s1, SreI18n.tr("sre.auto.0234cb17fcc2")));
        out.add(new EnumRow(s1, "Mood Type", "moodType", () -> r.moodType, new String[]{"REAL", "FAKE"}, v -> { r.moodType = v; changed(); }));
        out.add(floatRow(s1, "Max Mood", "moodMax", () -> r.moodMax, v -> { r.moodMax = Math.max(0.0F, v); changed(); }));
        out.add(doubleRow(s1, "Sprint Multiplier", "sprintMultiplier", () -> r.sprintMultiplier, v -> { r.sprintMultiplier = v; changed(); }));
        out.add(new BoolRow(s1, "Infinite Sprint", "infiniteSprint", () -> r.infiniteSprint, v -> { r.infiniteSprint = v; changed(); }));
        out.add(doubleRow(s1, "Player Scale (0.4-2.5)", "playerScale", () -> r.playerScale, v -> { r.playerScale = Mth.clamp(v, 0.4, 2.5); changed(); }));
        out.add(doubleRow(s1, "Speed Multiplier", "movementSpeedMultiplier", () -> r.movementSpeedMultiplier, v -> { r.movementSpeedMultiplier = Mth.clamp(v, 0.2, 3.0); changed(); }));
        out.add(doubleRow(s1, "Jump Multiplier", "jumpStrengthMultiplier", () -> r.jumpStrengthMultiplier, v -> { r.jumpStrengthMultiplier = Mth.clamp(v, 0.2, 3.0); changed(); }));
        out.add(intRow(s1, "Bonus Virtual HP", "bonusVirtualMaxHealth", () -> r.bonusVirtualMaxHealth, v -> { r.bonusVirtualMaxHealth = Mth.clamp(v, 0, 200); changed(); }));

        String s2 = "role_events";
        out.add(new SectionRow(s2, SreI18n.tr("sre.auto.1fc98baaea26")));
        addCommandList(out, s2, "On Start Cmd", "onStartCommands", r.onStartCommands);
        addCommandList(out, s2, "On Kill Cmd (<victim>)", "onKillCommands", r.onKillCommands);
        out.add(floatRow(s2, "Kill Heal Mood", "killHealMood", () -> r.killHealMood, v -> { r.killHealMood = v; changed(); }));
        out.add(new BoolRow(s2, "Kill Reset Cooldown", "killResetSkillCooldown", () -> r.killResetSkillCooldown, v -> { r.killResetSkillCooldown = v; changed(); }));
        out.add(intRow(s2, "Kill Reduce CD (s)", "killReduceCooldownSeconds", () -> r.killReduceCooldownSeconds, v -> { r.killReduceCooldownSeconds = Math.max(0, v); changed(); }));
        out.add(new BoolRow(s2, "Vaporize Killed Body", "vaporizeKilledBody", () -> r.vaporizeKilledBody, v -> { r.vaporizeKilledBody = v; changed(); }));
        out.add(new BoolRow(s2, "Vaporize Own Body", "vaporizeOwnBodyOnDeath", () -> r.vaporizeOwnBodyOnDeath, v -> { r.vaporizeOwnBodyOnDeath = v; changed(); }));
        out.add(new TriBoolRow(s2, "Can Get Body Items", "canGetBodyItems", () -> r.canGetBodyItems, v -> { r.canGetBodyItems = v; changed(); }));
        addCommandList(out, s2, "On Death Cmd (<killer>)", "onDeathCommands", r.onDeathCommands);
        addCommandList(out, s2, "On Task Finish Cmd", "onTaskFinishCommands", r.onTaskFinishCommands);
        out.add(intRow(s2, "Passive Tick Interval", "passiveTickInterval", () -> r.passiveTickInterval, v -> { r.passiveTickInterval = Math.max(0, v); changed(); }));
        addCommandList(out, s2, "Passive Tick Cmd", "passiveTickCommands", r.passiveTickCommands);
        out.add(new BoolRow(s2, "Enable RightClick Player", "enableRightClickPlayer", () -> r.enableRightClickPlayer, v -> { r.enableRightClickPlayer = v; changed(); }));
        out.add(intRow(s2, "RightClick CD (ticks)", "rightClickPlayerCooldownTicks", () -> r.rightClickPlayerCooldownTicks, v -> { r.rightClickPlayerCooldownTicks = Math.max(0, v); changed(); }));
        out.add(doubleRow(s2, "RightClick Max Range", "rightClickPlayerMaxRange", () -> r.rightClickPlayerMaxRange, v -> { r.rightClickPlayerMaxRange = Math.max(0.5, v); changed(); }));
        addCommandList(out, s2, "RightClick Cmd (<target>)", "rightClickPlayerCommands", r.rightClickPlayerCommands);
        addCommandList(out, s2, "Game End Cmd", "gameEndCommands", r.gameEndCommands);

        addEvents(out, r.eventModules);
        String s3 = "role_ability";
        out.add(new SectionRow(s3, SreI18n.tr("sre.auto.89c9d928b26c")));
        out.add(new BoolRow(s3, "Enable Ability", "enableAbility", () -> r.enableAbility, v -> { r.enableAbility = v; changed(); }));
        // 切换技能（多技能模块）：开 → 编辑技能模块列表；关 → 编辑旧的单技能字段
        out.add(new BoolRow(s3, "Enable Skill Switch", "enableSkillSwitch", () -> r.enableSkillSwitch, v -> {
            r.enableSkillSwitch = v;
            if (v && r.skillModules.isEmpty()) {
                r.skillModules.add(new CustomRoleData.SkillData());
            }
            changed();
            rebuild();
        }));
        if (r.enableSkillSwitch) {
            addSkillModuleRows(out, s3, r);
        } else {
            out.add(new TextRow(s3, "Ability Name", "abilityName", () -> r.abilityName, v -> { r.abilityName = v; changed(); }, null));
            out.add(intRow(s3, "Cooldown (s)", "abilityCooldownSeconds", () -> r.abilityCooldownSeconds, v -> { r.abilityCooldownSeconds = Math.max(0, v); changed(); }));
            out.add(intRow(s3, "Initial CD (s)", "abilityInitialCooldownSeconds", () -> r.abilityInitialCooldownSeconds, v -> { r.abilityInitialCooldownSeconds = Math.max(0, v); changed(); }));
            out.add(intRow(s3, "Cost Coins", "abilityCostCoins", () -> r.abilityCostCoins, v -> { r.abilityCostCoins = Math.max(0, v); changed(); }));
            out.add(floatRow(s3, "Cost Mood", "abilityCostMood", () -> r.abilityCostMood, v -> { r.abilityCostMood = Math.max(0.0F, v); changed(); }));
            out.add(intRow(s3, "Max Uses (-1=inf)", "abilityMaxUsesPerRound", () -> r.abilityMaxUsesPerRound, v -> { r.abilityMaxUsesPerRound = v; changed(); }));
            out.add(new TextRow(s3, "Cast Sound ID", "abilityCastSound", () -> r.abilityCastSound, v -> { r.abilityCastSound = v; changed(); }, SreFieldAutocompleteOverlay.Kind.SOUND_ID));
            out.add(new TextRow(s3, "Open gui", "abilityOpenGui", () -> r.abilityOpenGui, v -> { r.abilityOpenGui = v; changed(); }, SreFieldAutocompleteOverlay.Kind.GUI_ID));
            out.add(new TextRow(s3, "Cost item", "abilityCostItem", () -> r.abilityCostItem, v -> { r.abilityCostItem = v; changed(); }, SreFieldAutocompleteOverlay.Kind.ITEM_ID));
            out.add(intRow(s3, "Cost item count", "abilityCostItemCount", () -> r.abilityCostItemCount, v -> { r.abilityCostItemCount = v; changed(); }));
            out.add(intRow(s3, "Cost tokens", "abilityCostTokens", () -> r.abilityCostTokens, v -> { r.abilityCostTokens = v; changed(); }));
            addRules(out, "", r.abilityConditions, r.abilityRewards);
            out.add(new TextRow(s3, "Ability Fn ID", "abilityFunctionId", () -> r.abilityFunctionId, v -> { r.abilityFunctionId = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
            out.add(new BoolRow(s3, "Require Target", "abilityRequireTarget", () -> r.abilityRequireTarget, v -> { r.abilityRequireTarget = v; changed(); }));
            out.add(doubleRow(s3, "Max Target Range", "abilityMaxTargetRange", () -> r.abilityMaxTargetRange, v -> { r.abilityMaxTargetRange = Math.max(1.0, v); changed(); }));
            out.add(new BoolRow(s3, "Require Sneak (Shift+G)", "abilityRequireSneak", () -> r.abilityRequireSneak, v -> { r.abilityRequireSneak = v; changed(); }));
            out.add(new BoolRow(s3, "Toggleable Skill", "abilityToggleable", () -> r.abilityToggleable, v -> { r.abilityToggleable = v; changed(); }));
            out.add(new TextRow(s3, "Toggle-Off Fn ID", "abilityToggleOffFunctionId", () -> r.abilityToggleOffFunctionId, v -> { r.abilityToggleOffFunctionId = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
            addCommandList(out, s3, "Toggle-Off Cmd", "abilityToggleOffCommands", r.abilityToggleOffCommands);
            out.add(new BoolRow(s3, "Announce Cast Self", "abilityAnnounceCast", () -> r.abilityAnnounceCast, v -> { r.abilityAnnounceCast = v; changed(); }));
            out.add(new TextRow(s3, "Cast Particle ID", "abilityCastParticle", () -> r.abilityCastParticle, v -> { r.abilityCastParticle = v; changed(); }, SreFieldAutocompleteOverlay.Kind.PARTICLE_ID));
            out.add(intRow(s3, "Cast Particle Count", "abilityCastParticleCount", () -> r.abilityCastParticleCount, v -> { r.abilityCastParticleCount = Mth.clamp(v, 1, 200); changed(); }));
            out.add(intRow(s3, "Grant Timed Shield Layers", "abilityGrantTimedArmorLayers", () -> r.abilityGrantTimedArmorLayers, v -> { r.abilityGrantTimedArmorLayers = Mth.clamp(v, 0, 20); changed(); }));
            out.add(intRow(s3, "Grant Timed Shield (s)", "abilityGrantTimedArmorSeconds", () -> r.abilityGrantTimedArmorSeconds, v -> { r.abilityGrantTimedArmorSeconds = Math.max(0, v); changed(); }));
            addCommandList(out, s3, "Ability Cmd", "abilitySkillCommands", r.abilitySkillCommands);
            out.add(intRow(s3, "Delay (s)", "abilityDelaySeconds", () -> r.abilityDelaySeconds, v -> { r.abilityDelaySeconds = Math.max(0, v); changed(); }));
            out.add(new TextRow(s3, "Delayed Fn ID", "abilityDelayedFunctionId", () -> r.abilityDelayedFunctionId, v -> { r.abilityDelayedFunctionId = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
            addCommandList(out, s3, "Delayed Cmd", "abilityDelayedCommands", r.abilityDelayedCommands);
        }

        String sFn = "role_functions";
        out.add(new SectionRow(sFn, SreI18n.tr("sre.auto.a97853d91c9b")));
        out.add(new TextRow(sFn, "On Start Fn", "onStartFunction", () -> r.onStartFunction, v -> { r.onStartFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        out.add(new TextRow(sFn, "On Kill Fn ($(victim))", "onKillFunction", () -> r.onKillFunction, v -> { r.onKillFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        out.add(new TextRow(sFn, "On Death Fn ($(killer))", "onDeathFunction", () -> r.onDeathFunction, v -> { r.onDeathFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        out.add(new TextRow(sFn, "On Task Finish Fn", "onTaskFinishFunction", () -> r.onTaskFinishFunction, v -> { r.onTaskFinishFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        out.add(new TextRow(sFn, "Passive Tick Fn", "passiveTickFunction", () -> r.passiveTickFunction, v -> { r.passiveTickFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        out.add(new TextRow(sFn, "RightClick Player Fn", "rightClickPlayerFunction", () -> r.rightClickPlayerFunction, v -> { r.rightClickPlayerFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        out.add(new TextRow(sFn, "LeftClick Player Fn", "leftClickPlayerFunction", () -> r.leftClickPlayerFunction, v -> { r.leftClickPlayerFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        out.add(new TextRow(sFn, "On Shield Broken Fn", "onShieldBrokenFunction", () -> r.onShieldBrokenFunction, v -> { r.onShieldBrokenFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        out.add(new TextRow(sFn, "On Death Prevented Fn", "onDeathPreventedFunction", () -> r.onDeathPreventedFunction, v -> { r.onDeathPreventedFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        out.add(new TextRow(sFn, "On Psycho Start Fn", "onPsychoStartFunction", () -> r.onPsychoStartFunction, v -> { r.onPsychoStartFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        out.add(new TextRow(sFn, "On Psycho Over Fn", "onPsychoOverFunction", () -> r.onPsychoOverFunction, v -> { r.onPsychoOverFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        out.add(new TextRow(sFn, "Game End Fn", "gameEndFunction", () -> r.gameEndFunction, v -> { r.gameEndFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));

        String sDef = "role_defense";
        out.add(new SectionRow(sDef, SreI18n.tr("sre.auto.ab9b4e01ee8c")));
        out.add(intRow(sDef, "Initial Armor", "initialArmor", () -> r.initialArmor, v -> { r.initialArmor = Mth.clamp(v, 0, 20); changed(); }));
        out.add(new BoolRow(sDef, "Armor Visible To Bartender", "initialArmorBartenderVisible", () -> r.initialArmorBartenderVisible, v -> { r.initialArmorBartenderVisible = v; changed(); }));
        out.add(intRow(sDef, "Initial Timed Armor", "initialTimedArmor", () -> r.initialTimedArmor, v -> { r.initialTimedArmor = Mth.clamp(v, 0, 20); changed(); }));
        out.add(intRow(sDef, "Initial Timed Armor (s)", "initialTimedArmorSeconds", () -> r.initialTimedArmorSeconds, v -> { r.initialTimedArmorSeconds = Math.max(0, v); changed(); }));
        out.add(intRow(sDef, "Prevent Death Charges", "preventDeathCharges", () -> r.preventDeathCharges, v -> { r.preventDeathCharges = Mth.clamp(v, 0, 99); changed(); }));
        out.add(intRow(sDef, "Totem Shield Duration (s)", "preventDeathTimedArmorSeconds", () -> r.preventDeathTimedArmorSeconds, v -> { r.preventDeathTimedArmorSeconds = Mth.clamp(v, 0, 600); changed(); }));
        out.add(new TextRow(sDef, "Prevent Death Sound", "preventDeathSound", () -> r.preventDeathSound, v -> { r.preventDeathSound = v; changed(); }, SreFieldAutocompleteOverlay.Kind.SOUND_ID));
        addCommandList(out, sDef, "On Death Prevented Cmd", "onDeathPreventedCommands", r.onDeathPreventedCommands);
        addCommandList(out, sDef, "On Shield Broken Cmd", "onShieldBrokenCommands", r.onShieldBrokenCommands);
        addCommandList(out, sDef, "On Psycho Start Cmd", "onPsychoStartCommands", r.onPsychoStartCommands);
        addCommandList(out, sDef, "On Psycho Over Cmd", "onPsychoOverCommands", r.onPsychoOverCommands);

        String sCombat = "role_combat_event";
        out.add(new SectionRow(sCombat, SreI18n.tr("sre.auto.ca39c3b49349")));
        out.add(new TriBoolRow(sCombat, "Can Use Gun", "canUseGun", () -> r.canUseGun, v -> { r.canUseGun = v; changed(); }));
        out.add(new TriBoolRow(sCombat, "Can Use Derringer", "canUseDerringer", () -> r.canUseDerringer, v -> { r.canUseDerringer = v; changed(); }));
        out.add(new TriBoolRow(sCombat, "Can Use Knife", "canUseKnife", () -> r.canUseKnife, v -> { r.canUseKnife = v; changed(); }));
        out.add(new TriBoolRow(sCombat, "Exclude CmdBlock Event", "cannotAppearInCommandBlockEvent", () -> r.cannotAppearInCommandBlockEvent, v -> { r.cannotAppearInCommandBlockEvent = v; changed(); }));
        out.add(new TextRow(sCombat, "On Gun Hit Fn", "onGunHitFunction", () -> r.onGunHitFunction, v -> { r.onGunHitFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        addCommandList(out, sCombat, "On Gun Hit Cmd", "onGunHitCommands", r.onGunHitCommands);
        out.add(new TextRow(sCombat, "On Knife Hit Fn", "onKnifeHitFunction", () -> r.onKnifeHitFunction, v -> { r.onKnifeHitFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        addCommandList(out, sCombat, "On Knife Hit Cmd", "onKnifeHitCommands", r.onKnifeHitCommands);
        out.add(new BoolRow(sCombat, "Enable LeftClick Player", "enableLeftClickPlayer", () -> r.enableLeftClickPlayer, v -> { r.enableLeftClickPlayer = v; changed(); }));
        out.add(new BoolRow(sCombat, "Cancel Attack On LeftClick", "leftClickPlayerCancelAttack", () -> r.leftClickPlayerCancelAttack, v -> { r.leftClickPlayerCancelAttack = v; changed(); }));
        out.add(intRow(sCombat, "LeftClick CD (ticks)", "leftClickPlayerCooldownTicks", () -> r.leftClickPlayerCooldownTicks, v -> { r.leftClickPlayerCooldownTicks = Math.max(0, v); changed(); }));
        addCommandList(out, sCombat, "LeftClick Cmd (<target>)", "leftClickPlayerCommands", r.leftClickPlayerCommands);
        out.add(new BoolRow(sCombat, "Pickup Whitelist Only", "pickupWhitelistOnly", () -> r.pickupWhitelistOnly, v -> { r.pickupWhitelistOnly = v; changed(); }));
        addStringList(out, sCombat, "Pickup Whitelist", "pickupWhitelistItems", r.pickupWhitelistItems, SreFieldAutocompleteOverlay.Kind.ITEM_ID);
        addStringList(out, sCombat, "Pickup Blacklist", "pickupBlacklistItems", r.pickupBlacklistItems, SreFieldAutocompleteOverlay.Kind.ITEM_ID);
        out.add(intRow(sCombat, "Round Event Chance (0-10000)", "roundEventChance", () -> r.roundEventChance, v -> { r.roundEventChance = Mth.clamp(v, 0, 10000); changed(); }));
        out.add(new TextRow(sCombat, "Round Event Start Fn", "roundEventStartFunction", () -> r.roundEventStartFunction, v -> { r.roundEventStartFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        addCommandList(out, sCombat, "Round Event Start Cmd", "roundEventStartCommands", r.roundEventStartCommands);
        out.add(new TextRow(sCombat, "Round Event End Fn", "roundEventEndFunction", () -> r.roundEventEndFunction, v -> { r.roundEventEndFunction = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
        addCommandList(out, sCombat, "Round Event End Cmd", "roundEventEndCommands", r.roundEventEndCommands);

        String sPassives = "role_passives";
        out.add(new SectionRow(sPassives, SreI18n.tr("sre.auto.85529d110a44")));
        addPassiveList(out, sPassives, r.passiveModules);

        String s4 = "role_adv";
        out.add(new SectionRow(s4, SreI18n.tr("sre.auto.8259540600b3")));
        out.add(new BoolRow(s4, "Can See Time", "canSeeTime", () -> r.canSeeTime, v -> { r.canSeeTime = v; changed(); }));
        out.add(new BoolRow(s4, "Can Use Instinct", "canUseInstinct", () -> r.canUseInstinct, v -> { r.canUseInstinct = v; changed(); }));
        out.add(new TriBoolRow(s4, "Pick Up Revolver", "ableToPickUpRevolver", () -> r.ableToPickUpRevolver, v -> { r.ableToPickUpRevolver = v; changed(); }));
        addStringList(out, s4, "Revolver Pickup Block Items", "revolverPickupBlockItems",
                r.revolverPickupBlockItems, SreFieldAutocompleteOverlay.Kind.ITEM_ID);
        out.add(new TriBoolRow(s4, "Can Climb Walls", "canClimbWalls", () -> r.canClimbWalls, v -> { r.canClimbWalls = v; changed(); }));
        out.add(new TriBoolRow(s4, "Can Uncuff Others", "canUncuffOthers", () -> r.canUncuffOthers, v -> { r.canUncuffOthers = v; changed(); }));
        out.add(new TriBoolRow(s4, "Fall Damage Immune", "fallDamageImmune", () -> r.fallDamageImmune, v -> { r.fallDamageImmune = v; changed(); }));
        out.add(new TriBoolRow(s4, "Darkness Immune", "darknessImmune", () -> r.darknessImmune, v -> { r.darknessImmune = v; changed(); }));
        out.add(new TriBoolRow(s4, "Env Immune", "environmentalImmune", () -> r.environmentalImmune, v -> { r.environmentalImmune = v; changed(); }));
        out.add(intRow(s4, "Max Count", "maxCount", () -> r.maxCount, v -> { r.maxCount = Math.max(0, v); changed(); }));
        out.add(intRow(s4, "Enable Chance (%)", "enableChance", () -> r.enableChance, v -> { r.enableChance = Mth.clamp(v, 0, 100); changed(); }));
        out.add(new TriBoolRow(s4, "Low Chance Compensation", "lowChanceCompensation", () -> r.lowChanceCompensation, v -> { r.lowChanceCompensation = v; changed(); }));
        addStringList(out, s4, "Opposing Role", "opposingJobs", r.opposingJobs, SreFieldAutocompleteOverlay.Kind.ROLE_ID);
        addStringList(out, s4, "Bind With Role", "bindWithRoles", r.bindWithRoles, SreFieldAutocompleteOverlay.Kind.ROLE_ID);
        addStringList(out, s4, "Tag", "tags", r.tags, null);
    }

    /**
     * 多技能模块（可切换技能）：每个模块 = 一行模块头（技能名 + 右侧 × 删除）+ 一组字段行。
     *
     * <p>
     * 模块行使用的 section 是 {@link #SKILL_MODULE_SECTION}（<b>不</b>以 {@code role_} 开头），
     * 这样字段名不会被「单技能字段」的翻译覆盖，能保留「技能 #N · 」前缀区分不同模块。
     */
    private void addSkillModuleRows(List<Row> out, String sec, CustomRoleData r) {
        out.add(new ActionRow(sec, translate("role.skill_count", "Skill Modules (%s)", r.skillModules.size()),
                translate("action.add_skill", "+ Add Skill"), () -> {
            CustomRoleData.SkillData sd = new CustomRoleData.SkillData();
            r.skillModules.add(sd);
            changed();
            rebuild();
        }));
        for (int i = 0; i < r.skillModules.size(); i++) {
            final int idx = i;
            CustomRoleData.SkillData sd = r.skillModules.get(idx);
            String prefix = translate("role.skill_entry", "Skill #%s", i + 1) + " · ";
            // 模块头：技能名（右侧 × 删除本模块）
            out.add(new ListItemRow(SKILL_MODULE_SECTION, prefix + skillField("abilityName", "Ability Name"),
                    "skillModules",
                    () -> idx < r.skillModules.size() ? r.skillModules.get(idx).name : "",
                    v -> { if (idx < r.skillModules.size()) { r.skillModules.get(idx).name = v; changed(); } },
                    () -> { if (idx < r.skillModules.size()) { r.skillModules.remove(idx); changed(); rebuild(); } },
                    null));
            out.add(skillIntRow(prefix, "abilityCooldownSeconds", "Cooldown (s)",
                    () -> sd.cooldownSeconds, v -> { sd.cooldownSeconds = Math.max(0, v); changed(); }));
            out.add(skillIntRow(prefix, "abilityInitialCooldownSeconds", "Initial CD (s)",
                    () -> sd.initialCooldownSeconds, v -> { sd.initialCooldownSeconds = Math.max(0, v); changed(); }));
            out.add(skillIntRow(prefix, "abilityCostCoins", "Cost Coins",
                    () -> sd.costCoins, v -> { sd.costCoins = Math.max(0, v); changed(); }));
            out.add(skillFloatRow(prefix, "abilityCostMood", "Cost Mood",
                    () -> sd.costMood, v -> { sd.costMood = Math.max(0.0F, v); changed(); }));
            out.add(skillIntRow(prefix, "abilityMaxUsesPerRound", "Max Uses (-1=inf)",
                    () -> sd.maxUsesPerRound, v -> { sd.maxUsesPerRound = v; changed(); }));
            out.add(skillTextRow(prefix, "abilityCastSound", "Cast Sound ID",
                    () -> sd.castSound, v -> { sd.castSound = v; changed(); },
                    SreFieldAutocompleteOverlay.Kind.SOUND_ID));
            out.add(new TextRow(SKILL_MODULE_SECTION, prefix + roleFieldLabel("abilityOpenGui", "Open gui"), "abilityOpenGui", () -> sd.openGui, v -> { sd.openGui = v; changed(); }, SreFieldAutocompleteOverlay.Kind.GUI_ID));
            out.add(new TextRow(SKILL_MODULE_SECTION, prefix + roleFieldLabel("abilityCostItem", "Cost item"), "abilityCostItem", () -> sd.costItem, v -> { sd.costItem = v; changed(); }, SreFieldAutocompleteOverlay.Kind.ITEM_ID));
            out.add(intRow(SKILL_MODULE_SECTION, prefix + roleFieldLabel("abilityCostItemCount", "Cost item count"), "abilityCostItemCount", () -> sd.costItemCount, v -> { sd.costItemCount = v; changed(); }));
            out.add(intRow(SKILL_MODULE_SECTION, prefix + roleFieldLabel("abilityCostTokens", "Cost tokens"), "abilityCostTokens", () -> sd.costTokens, v -> { sd.costTokens = v; changed(); }));
            addRules(out, prefix, sd.conditions, sd.rewards);
            out.add(skillTextRow(prefix, "abilityFunctionId", "Ability Fn ID",
                    () -> sd.functionId, v -> { sd.functionId = v; changed(); },
                    SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
            out.add(skillBoolRow(prefix, "abilityRequireTarget", "Require Target",
                    () -> sd.requireTarget, v -> { sd.requireTarget = v; changed(); }));
            out.add(skillDoubleRow(prefix, "abilityMaxTargetRange", "Max Target Range",
                    () -> sd.maxTargetRange, v -> { sd.maxTargetRange = Math.max(1.0, v); changed(); }));
            out.add(skillBoolRow(prefix, "abilityRequireSneak", "Require Sneak (Shift+G)",
                    () -> sd.requireSneak, v -> { sd.requireSneak = v; changed(); }));
            out.add(skillBoolRow(prefix, "abilityToggleable", "Toggleable Skill",
                    () -> sd.toggleable, v -> { sd.toggleable = v; changed(); }));
            out.add(skillTextRow(prefix, "abilityToggleOffFunctionId", "Toggle-Off Fn ID",
                    () -> sd.toggleOffFunctionId, v -> { sd.toggleOffFunctionId = v; changed(); },
                    SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
            out.add(skillBoolRow(prefix, "abilityAnnounceCast", "Announce Cast Self",
                    () -> sd.announceCast, v -> { sd.announceCast = v; changed(); }));
            out.add(skillTextRow(prefix, "abilityCastParticle", "Cast Particle ID",
                    () -> sd.castParticle, v -> { sd.castParticle = v; changed(); },
                    SreFieldAutocompleteOverlay.Kind.PARTICLE_ID));
            out.add(skillIntRow(prefix, "abilityCastParticleCount", "Cast Particle Count",
                    () -> sd.castParticleCount, v -> { sd.castParticleCount = Mth.clamp(v, 1, 200); changed(); }));
            out.add(skillIntRow(prefix, "abilityGrantTimedArmorLayers", "Grant Timed Shield Layers",
                    () -> sd.grantTimedArmorLayers, v -> { sd.grantTimedArmorLayers = Mth.clamp(v, 0, 20); changed(); }));
            out.add(skillIntRow(prefix, "abilityGrantTimedArmorSeconds", "Grant Timed Shield (s)",
                    () -> sd.grantTimedArmorSeconds, v -> { sd.grantTimedArmorSeconds = Math.max(0, v); changed(); }));
            addCommandList(out, SKILL_MODULE_SECTION, prefix + skillField("abilitySkillCommands", "Ability Cmd"),
                    "abilitySkillCommands", sd.commands, prefix + "abilitySkillCommands");
            out.add(skillIntRow(prefix, "abilityDelaySeconds", "Delay (s)",
                    () -> sd.delaySeconds, v -> { sd.delaySeconds = Math.max(0, v); changed(); }));
            out.add(skillTextRow(prefix, "abilityDelayedFunctionId", "Delayed Fn ID",
                    () -> sd.delayedFunctionId, v -> { sd.delayedFunctionId = v; changed(); },
                    SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
            addCommandList(out, SKILL_MODULE_SECTION, prefix + skillField("abilityDelayedCommands", "Delayed Cmd"),
                    "abilityDelayedCommands", sd.delayedCommands, prefix + "abilityDelayedCommands");
            addCommandList(out, SKILL_MODULE_SECTION, prefix + skillField("abilityToggleOffCommands", "Toggle-Off Cmd"),
                    "abilityToggleOffCommands", sd.toggleOffCommands, prefix + "abilityToggleOffCommands");
            addCommandList(out, SKILL_MODULE_SECTION, prefix + skillField("gameEndCommands", "Game End Cmd"),
                    "gameEndCommands", sd.gameEndCommands, prefix + "gameEndCommands");
        }
    }

    /** 技能模块字段名（复用单技能字段的翻译键，保证多语言一致）。 */
    private static String skillField(String key, String fallback) {
        return translate("role.field." + key, fallback);
    }

    private TextRow skillTextRow(String prefix, String key, String fallback, Supplier<String> get,
                                 Consumer<String> set, SreFieldAutocompleteOverlay.Kind acKind) {
        return new TextRow(SKILL_MODULE_SECTION, prefix + skillField(key, fallback), key, get, set, acKind);
    }

    private TextRow skillIntRow(String prefix, String key, String fallback, Supplier<Integer> get,
                                Consumer<Integer> set) {
        return new TextRow(SKILL_MODULE_SECTION, prefix + skillField(key, fallback), key,
                () -> String.valueOf(get.get()), v -> set.accept(parseIntSafe(v, get.get())), null);
    }

    private TextRow skillFloatRow(String prefix, String key, String fallback, Supplier<Float> get,
                                  Consumer<Float> set) {
        return new TextRow(SKILL_MODULE_SECTION, prefix + skillField(key, fallback), key,
                () -> String.valueOf(get.get()), v -> set.accept(parseFloatSafe(v, get.get())), null);
    }

    private TextRow skillDoubleRow(String prefix, String key, String fallback, Supplier<Double> get,
                                   Consumer<Double> set) {
        return new TextRow(SKILL_MODULE_SECTION, prefix + skillField(key, fallback), key,
                () -> String.valueOf(get.get()), v -> set.accept(parseDoubleSafe(v, get.get())), null);
    }

    private BoolRow skillBoolRow(String prefix, String key, String fallback, BooleanSupplier get,
                                 Consumer<Boolean> set) {
        return new BoolRow(SKILL_MODULE_SECTION, prefix + skillField(key, fallback), key, get, set);
    }

    private void addEvents(List<Row> out, List<CustomRoleData.EventModuleData> modules) {
        String sec = "role_events";
        out.add(new SectionRow(sec, "Event modules"));
        out.add(new ActionRow(sec, roleFieldLabel("eventModules", "Events") + " (" + modules.size() + "/64)",
                translate("action.add", "+ Add"), () -> {
            if (modules.size() >= 64) return;
            modules.add(new CustomRoleData.EventModuleData());
            changed();
            rebuild();
        }));
        for (int i = 0; i < modules.size(); i++) {
            var m = modules.get(i);
            String prefix = "#" + (i + 1) + " · ";
            out.add(new ListItemRow(sec, prefix + roleFieldLabel("eventModules", "Event"), "eventModules",
                    () -> m.name, v -> { m.name = v; changed(); },
                    () -> { modules.remove(m); changed(); rebuild(); }, null));
            out.add(new EnumRow(sec, "Trigger", "event", () -> m.event, enumNames(CustomRoleData.Trigger.values()),
                    v -> {
                        m.event = v;
                        if (!CustomRoleData.Trigger.ITEM_USE.name().equals(v)) m.conditions.usedItemId = "";
                        changed();
                        rebuild();
                    }));
            out.add(intRow(sec, "Interval ticks", "intervalTicks", () -> m.intervalTicks, v -> { m.intervalTicks = v; changed(); }));
            out.add(intRow(sec, "Every", "every", () -> m.every, v -> { m.every = v; changed(); }));
            out.add(intRow(sec, "Chance", "chance", () -> m.chance, v -> { m.chance = v; changed(); }));
            out.add(intRow(sec, "Cooldown ticks", "cooldownTicks", () -> m.cooldownTicks, v -> { m.cooldownTicks = v; changed(); }));
            out.add(intRow(sec, "Max triggers", "maxTriggers", () -> m.maxTriggers, v -> { m.maxTriggers = v; changed(); }));
            out.add(new TextRow(sec, "Function id", "functionId", () -> m.functionId, v -> { m.functionId = v; changed(); }, SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
            addCommandList(out, sec, "Event commands", "eventCommands", m.commands, prefix + m.event);
            if (CustomRoleData.Trigger.ITEM_USE.name().equals(m.event)) {
                out.add(skillTextRow(prefix, "conditions.usedItemId", "Used custom item ID", () -> m.conditions.usedItemId,
                        v -> { m.conditions.usedItemId = v; changed(); }, null));
            }
            addRules(out, prefix, m.conditions, m.rewards);
        }
    }

    private void addRules(List<Row> out, String prefix, CustomRoleData.Conditions c, CustomRoleData.Rewards rwd) {
        String cond = prefix + translate("role.conditions", "If · ");
        out.add(intRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.minCoins", "Min coins"), "conditions.minCoins", () -> c.minCoins, v -> { c.minCoins = v; changed(); }));
        out.add(intRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.minTokens", "Min tokens"), "conditions.minTokens", () -> c.minTokens, v -> { c.minTokens = v; changed(); }));
        out.add(floatRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.minMood", "Min mood"), "conditions.minMood", () -> c.minMood, v -> { c.minMood = v; changed(); }));
        out.add(floatRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.maxMood", "Max mood"), "conditions.maxMood", () -> c.maxMood, v -> { c.maxMood = v; changed(); }));
        out.add(intRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.minArmor", "Min armor"), "conditions.minArmor", () -> c.minArmor, v -> { c.minArmor = v; changed(); }));
        out.add(intRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.maxVirtualHealth", "Max virtual health"), "conditions.maxVirtualHealth", () -> c.maxVirtualHealth, v -> { c.maxVirtualHealth = v; changed(); }));
        out.add(new BoolRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.requireSneak", "Require sneak"), "conditions.requireSneak", () -> c.requireSneak, v -> { c.requireSneak = v; changed(); }));
        out.add(new BoolRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.requireSprint", "Require sprint"), "conditions.requireSprint", () -> c.requireSprint, v -> { c.requireSprint = v; changed(); }));
        out.add(new BoolRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.requireGround", "Require ground"), "conditions.requireGround", () -> c.requireGround, v -> { c.requireGround = v; changed(); }));
        out.add(new BoolRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.requireWater", "Require water"), "conditions.requireWater", () -> c.requireWater, v -> { c.requireWater = v; changed(); }));
        out.add(new BoolRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.requirePsycho", "Require psycho"), "conditions.requirePsycho", () -> c.requirePsycho, v -> { c.requirePsycho = v; changed(); }));
        out.add(new TextRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.heldItem", "Held item"), "conditions.heldItem", () -> c.heldItem, v -> { c.heldItem = v; changed(); }, SreFieldAutocompleteOverlay.Kind.ITEM_ID));
        out.add(new TextRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.effectId", "Effect id"), "conditions.effectId", () -> c.effectId, v -> { c.effectId = v; changed(); }, SreFieldAutocompleteOverlay.Kind.EFFECT_ID));
        out.add(intRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.nearbyRadius", "Nearby radius"), "conditions.nearbyRadius", () -> c.nearbyRadius, v -> { c.nearbyRadius = v; changed(); }));
        out.add(intRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.minNearby", "Min nearby"), "conditions.minNearby", () -> c.minNearby, v -> { c.minNearby = v; changed(); }));
        out.add(intRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.maxNearby", "Max nearby"), "conditions.maxNearby", () -> c.maxNearby, v -> { c.maxNearby = v; changed(); }));
        out.add(new TextRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.targetRole", "Target role"), "conditions.targetRole", () -> c.targetRole, v -> { c.targetRole = v; changed(); }, SreFieldAutocompleteOverlay.Kind.ROLE_ID));
        out.add(new BoolRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.requireSight", "Require sight"), "conditions.requireSight", () -> c.requireSight, v -> { c.requireSight = v; changed(); }));
        out.add(skillTextRow(cond, "conditions.requireTag", "Required tag", () -> c.requireTag, v -> { c.requireTag = v; changed(); }, null));
        out.add(skillTextRow(cond, "conditions.forbidTag", "Blocked tag", () -> c.forbidTag, v -> { c.forbidTag = v; changed(); }, null));
        out.add(new TextRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.task", "Task"), "conditions.task", () -> c.task, v -> { c.task = v; changed(); }, null));
        out.add(new TextRow(SKILL_MODULE_SECTION, cond + roleFieldLabel("conditions.skill", "Skill"), "conditions.skill", () -> c.skill, v -> { c.skill = v; changed(); }, null));
        String grant = prefix + translate("role.rewards", "Grant · ");
        out.add(new BoolRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.toTarget", "To target"), "rewards.toTarget", () -> rwd.toTarget, v -> { rwd.toTarget = v; changed(); }));
        out.add(intRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.coins", "Coins"), "rewards.coins", () -> rwd.coins, v -> { rwd.coins = v; changed(); }));
        out.add(intRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.tokens", "Tokens"), "rewards.tokens", () -> rwd.tokens, v -> { rwd.tokens = v; changed(); }));
        out.add(floatRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.mood", "Mood"), "rewards.mood", () -> rwd.mood, v -> { rwd.mood = v; changed(); }));
        out.add(intRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.virtualHealth", "Virtual health"), "rewards.virtualHealth", () -> rwd.virtualHealth, v -> { rwd.virtualHealth = v; changed(); }));
        out.add(intRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.armor", "Armor"), "rewards.armor", () -> rwd.armor, v -> { rwd.armor = v; changed(); }));
        out.add(intRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.timedArmor", "Timed armor"), "rewards.timedArmor", () -> rwd.timedArmor, v -> { rwd.timedArmor = v; changed(); }));
        out.add(intRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.timedArmorSeconds", "Timed armor seconds"), "rewards.timedArmorSeconds", () -> rwd.timedArmorSeconds, v -> { rwd.timedArmorSeconds = v; changed(); }));
        out.add(intRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.reduceCooldownSeconds", "Reduce cooldown seconds"), "rewards.reduceCooldownSeconds", () -> rwd.reduceCooldownSeconds, v -> { rwd.reduceCooldownSeconds = v; changed(); }));
        out.add(new TextRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.itemId", "Item id"), "rewards.itemId", () -> rwd.itemId, v -> { rwd.itemId = v; changed(); }, SreFieldAutocompleteOverlay.Kind.ITEM_ID));
        out.add(intRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.itemCount", "Item count"), "rewards.itemCount", () -> rwd.itemCount, v -> { rwd.itemCount = v; changed(); }));
        out.add(new TextRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.effectId", "Effect id"), "rewards.effectId", () -> rwd.effectId, v -> { rwd.effectId = v; changed(); }, SreFieldAutocompleteOverlay.Kind.EFFECT_ID));
        out.add(intRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.effectSeconds", "Effect seconds"), "rewards.effectSeconds", () -> rwd.effectSeconds, v -> { rwd.effectSeconds = v; changed(); }));
        out.add(intRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.amplifier", "Amplifier"), "rewards.amplifier", () -> rwd.amplifier, v -> { rwd.amplifier = v; changed(); }));
        out.add(new TextRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.removeEffectId", "Remove effect id"), "rewards.removeEffectId", () -> rwd.removeEffectId, v -> { rwd.removeEffectId = v; changed(); }, SreFieldAutocompleteOverlay.Kind.EFFECT_ID));
        out.add(new BoolRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.extinguish", "Extinguish"), "rewards.extinguish", () -> rwd.extinguish, v -> { rwd.extinguish = v; changed(); }));
        out.add(skillTextRow(grant, "rewards.addTag", "Add tag", () -> rwd.addTag, v -> { rwd.addTag = v; changed(); }, null));
        out.add(skillTextRow(grant, "rewards.removeTag", "Remove tag", () -> rwd.removeTag, v -> { rwd.removeTag = v; changed(); }, null));
        out.add(new TextRow(SKILL_MODULE_SECTION, grant + roleFieldLabel("rewards.message", "Message"), "rewards.message", () -> rwd.message, v -> { rwd.message = v; changed(); }, null));
    }

    private void addPassiveList(List<Row> out, String sec, List<CustomRoleData.PassiveModuleData> list) {
        out.add(new ActionRow(sec, translate("role.passive_count", "Passive Modules (%s)", list.size()),
                translate("action.add_passive", "+ Add Passive"), () -> {
            CustomRoleData.PassiveModuleData pm = new CustomRoleData.PassiveModuleData();
            pm.name = "passive_" + (list.size() + 1);
            pm.intervalTicks = 20;
            list.add(pm);
            changed();
            rebuild();
        }));
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            CustomRoleData.PassiveModuleData pm = list.get(i);
            out.add(new ListItemRow(sec, translate("role.passive_entry", "Passive #%s (name,ticks,alive,fn)", i + 1), "passiveModules",
                    () -> idx < list.size()
                            ? list.get(idx).name + "," + list.get(idx).intervalTicks + ","
                                + list.get(idx).requireAlive + "," + list.get(idx).functionId
                            : "",
                    v -> {
                        if (idx >= list.size()) return;
                        String[] p = v.split(",", -1);
                        CustomRoleData.PassiveModuleData cur = list.get(idx);
                        cur.name = p[0].trim();
                        if (p.length > 1) cur.intervalTicks = Math.max(1, parseIntSafe(p[1], cur.intervalTicks));
                        if (p.length > 2) cur.requireAlive = Boolean.parseBoolean(p[2].trim());
                        if (p.length > 3) cur.functionId = p[3].trim();
                        changed();
                    },
                    () -> { if (idx < list.size()) { list.remove(idx); changed(); rebuild(); } },
                    SreFieldAutocompleteOverlay.Kind.FUNCTION_ID));
            out.add(new ActionRow(sec, translate("role.passive_commands", "Passive #%s Cmds (%s)", i + 1, pm.commands.size()),
                    translate("action.open_pad", "Open Pad"),
                    () -> host.openCommandSlot("passive_" + (idx + 1), pm.commands)));
        }
    }

    private void addCommandList(List<Row> out, String sec, String label, String key, List<String> list) {
        addCommandList(out, sec, label, key, list, key);
    }

    /**
     * 命令列表行；{@code padLabel} 是「打开命令面板」后显示的标题
     * （多技能模块里同名列表有多个，标题要能看出是哪个模块的）。
     */
    private void addCommandList(List<Row> out, String sec, String label, String key, List<String> list,
            String padLabel) {
        String displayLabel = fieldLabel(sec, key, label);
        out.add(new ActionRow(sec, displayLabel + " (" + list.size() + ")",
                translate("action.open_pad", "Open Pad"), () -> host.openCommandSlot(padLabel, list), key));
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            out.add(new ListItemRow(sec, displayLabel + " #" + (i + 1), key,
                    () -> idx < list.size() ? list.get(idx) : "",
                    v -> { if (idx < list.size()) { list.set(idx, v); changed(); } },
                    () -> { if (idx < list.size()) { list.remove(idx); changed(); rebuild(); } },
                    SreFieldAutocompleteOverlay.Kind.COMMAND));
        }
    }

    private void addStringList(List<Row> out, String sec, String label, String key, List<String> list,
                               SreFieldAutocompleteOverlay.Kind acKind) {
        String displayLabel = fieldLabel(sec, key, label);
        out.add(new ActionRow(sec, displayLabel + " (" + list.size() + ")", translate("action.add", "+ Add"), () -> {
            list.add("");
            changed();
            rebuild();
        }, key));
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            out.add(new ListItemRow(sec, displayLabel + " #" + (i + 1), key,
                    () -> idx < list.size() ? list.get(idx) : "",
                    v -> { if (idx < list.size()) { list.set(idx, v); changed(); } },
                    () -> { if (idx < list.size()) { list.remove(idx); changed(); rebuild(); } },
                    acKind));
        }
    }

    private void addEffectList(List<Row> out, String sec, String label, String key, List<CustomItemData.EffectData> list) {
        String displayLabel = fieldLabel(sec, key, label);
        out.add(new ActionRow(sec, displayLabel + " (" + list.size() + ")", translate("action.add", "+ Add"), () -> {
            CustomItemData.EffectData ed = new CustomItemData.EffectData();
            ed.effectId = "minecraft:speed";
            list.add(ed);
            changed();
            rebuild();
        }));
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            out.add(new ListItemRow(sec, displayLabel + " #" + (i + 1) + " (" + translate("action.effect_format", "ID,amp,sec") + ")", key,
                    () -> {
                        if (idx >= list.size()) return "";
                        CustomItemData.EffectData ed = list.get(idx);
                        return ed.effectId + "," + ed.amplifier + "," + ed.durationSeconds;
                    },
                    v -> {
                        if (idx >= list.size()) return;
                        String[] p = v.split(",");
                        CustomItemData.EffectData ed = list.get(idx);
                        ed.effectId = p[0].trim();
                        if (p.length > 1) ed.amplifier = parseIntSafe(p[1], ed.amplifier);
                        if (p.length > 2) ed.durationSeconds = parseIntSafe(p[2], ed.durationSeconds);
                        changed();
                    },
                    () -> { if (idx < list.size()) { list.remove(idx); changed(); rebuild(); } },
                    SreFieldAutocompleteOverlay.Kind.EFFECT_ID));
        }
    }

    private TextRow intRow(String sec, String label, String key, Supplier<Integer> get, Consumer<Integer> set) {
        return new TextRow(sec, label, key, () -> String.valueOf(get.get()),
                v -> set.accept(parseIntSafe(v, get.get())), null);
    }

    private TextRow floatRow(String sec, String label, String key, Supplier<Float> get, Consumer<Float> set) {
        return new TextRow(sec, label, key, () -> String.valueOf(get.get()),
                v -> set.accept(parseFloatSafe(v, get.get())), null);
    }

    private TextRow doubleRow(String sec, String label, String key, Supplier<Double> get, Consumer<Double> set) {
        return new TextRow(sec, label, key, () -> String.valueOf(get.get()),
                v -> set.accept(parseDoubleSafe(v, get.get())), null);
    }

    private static int parseIntSafe(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    private static float parseFloatSafe(String s, float def) {
        try { return Float.parseFloat(s.trim()); } catch (Exception e) { return def; }
    }

    private static double parseDoubleSafe(String s, double def) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return def; }
    }

    private static String[] enumNames(Enum<?>[] values) {
        String[] out = new String[values.length];
        for (int i = 0; i < values.length; i++) out[i] = values[i].name();
        return out;
    }

    private void changed() {
        host.onDataChanged();
    }

    public void render(GuiGraphics g, int mouseX, int mouseY, int screenW, int screenH) {
        g.fill(x, y, x + width, y + height, 0xFF1E1E1E);
        int contentW = Math.max(80, width - 12);
        int curY = y + 4 - scrollY;

        g.enableScissor(x, y, x + width, y + height);
        boolean positionedBox = false;
        for (Row row : rows) {
            int rh = row.height();
            if (curY + rh >= y && curY <= y + height) {
                if (row instanceof SectionRow sr) {
                    g.fill(x + 4, curY + 1, x + contentW, curY + rh - 2, 0xFF252526);
                    g.fill(x + 4, curY + 1, x + 6, curY + rh - 2, 0xFF007ACC);
                    String arrow = collapsedSections.contains(sr.id()) ? "> " : "v ";
                    g.drawString(font, arrow + sr.title(), x + 10, curY + 6, 0xFFE5C07B, false);
                } else if (row instanceof PreviewRow pr) {
                    g.fill(x + 8, curY + 2, x + contentW, curY + rh - 2, 0xFF252526);
                    if (pr.item() != null) {
                        renderItemPreview(g, pr.item(), x + 14, curY + 6, 36);
                        String dp = (pr.item().sourcePack != null && pr.item().sourcePack.startsWith("datapack:")) ? " [DP]" : "";
                        g.drawString(font, translate("item.preview", "Item: %s", pr.item().id) + dp,
                                x + 58, curY + 10, 0xFFD4D4D4, false);
                        g.drawString(font, translate("item.preview_kind", "Kind: %s | Stack: %s",
                                        pr.item().kind, pr.item().maxStackSize),
                                x + 58, curY + 24, 0xFF858585, false);
                    } else if (pr.role() != null) {
                        int col = 0xFF000000 | ((pr.role().colorR & 0xFF) << 16)
                                | ((pr.role().colorG & 0xFF) << 8) | (pr.role().colorB & 0xFF);
                        g.fill(x + 14, curY + 8, x + 46, curY + 40, col);
                        g.renderOutline(x + 14, curY + 8, 32, 32, 0xFF454545);
                        String dp = (pr.role().sourcePack != null && pr.role().sourcePack.startsWith("datapack:")) ? " [DP]" : "";
                        g.drawString(font, translate("role.preview", "Role: %s", pr.role().englishId) + dp,
                                x + 56, curY + 10, 0xFFD4D4D4, false);
                        g.drawString(font, "RGB(" + pr.role().colorR + "," + pr.role().colorG + "," + pr.role().colorB + ")",
                                x + 56, curY + 24, 0xFF858585, false);
                    }
                } else if (row instanceof BoolRow br) {
                    drawLabelAndBox(g, br.label(), curY, contentW);
                    boolean val = br.get().getAsBoolean();
                    int bx = x + contentW - 58;
                    g.fill(bx, curY + 2, bx + 54, curY + rh - 2, val ? 0xFF2E6B3E : 0xFF3C3C3C);
                    g.drawCenteredString(font, toggleLabel(val), bx + 27, curY + 6, 0xFFFFFFFF);
                } else if (row instanceof TriBoolRow tb) {
                    drawLabelAndBox(g, tb.label(), curY, contentW);
                    Boolean val = tb.get().get();
                    String txt = val == null ? translate("value.default", "Default") : toggleLabel(val);
                    int bg = val == null ? 0xFF3C3C3C : (val ? 0xFF2E6B3E : 0xFF7A2D2D);
                    int bx = x + contentW - 64;
                    g.fill(bx, curY + 2, bx + 60, curY + rh - 2, bg);
                    g.drawCenteredString(font, txt, bx + 30, curY + 6, 0xFFFFFFFF);
                } else if (row instanceof EnumRow er) {
                    drawLabelAndBox(g, er.label(), curY, contentW);
                    int bx = x + Math.max(100, contentW / 2);
                    int bw = Math.max(60, x + contentW - bx - 4);
                    g.fill(bx, curY + 2, bx + bw, curY + rh - 2, 0xFF0E639C);
                    String displayValue = enumLabel(er, er.get().get());
                    g.drawString(font, font.plainSubstrByWidth(displayValue, bw - 8), bx + 4, curY + 6, 0xFFFFFFFF, false);
                } else if (row instanceof ActionRow ar) {
                    drawLabelAndBox(g, ar.label(), curY, contentW);
                    int bw = Math.max(70, font.width(ar.btnLabel()) + 14);
                    int bx = x + contentW - bw - 2;
                    g.fill(bx, curY + 2, bx + bw, curY + rh - 2, 0xFF007ACC);
                    g.drawCenteredString(font, ar.btnLabel(), bx + bw / 2, curY + 6, 0xFFFFFFFF);
                } else if (row instanceof TextRow tr) {
                    drawLabelAndBox(g, tr.label(), curY, contentW);
                    int bx = x + Math.max(100, contentW / 2);
                    int bw = Math.max(60, x + contentW - bx - 4);
                    if (activeBox != null && editingTextRow == tr) {
                        activeBox.setX(bx);
                        activeBox.setY(curY + 2);
                        activeBox.setWidth(bw);
                        activeBox.setHeight(rh - 4);
                        activeBox.visible = true;
                        activeBox.active = true;
                        activeBox.render(g, mouseX, mouseY, 0.0F);
                        positionedBox = true;
                    } else {
                        g.fill(bx, curY + 2, bx + bw, curY + rh - 2, 0xFF3C3C3C);
                        g.renderOutline(bx, curY + 2, bw, rh - 4, 0xFF454545);
                        String val = tr.get().get();
                        g.drawString(font, font.plainSubstrByWidth(val == null ? "" : val, bw - 8), bx + 4, curY + 6, 0xFFD4D4D4, false);
                    }
                } else if (row instanceof ListItemRow lr) {
                    drawLabelAndBox(g, lr.label(), curY, contentW);
                    int delX = x + contentW - 20;
                    g.fill(delX, curY + 2, delX + 18, curY + rh - 2, 0xFF7A2D2D);
                    g.drawCenteredString(font, "x", delX + 9, curY + 5, 0xFFFFFFFF);
                    int bx = x + Math.max(100, contentW / 2);
                    int bw = Math.max(40, delX - bx - 4);
                    if (activeBox != null && editingListRow == lr) {
                        activeBox.setX(bx);
                        activeBox.setY(curY + 2);
                        activeBox.setWidth(bw);
                        activeBox.setHeight(rh - 4);
                        activeBox.visible = true;
                        activeBox.active = true;
                        activeBox.render(g, mouseX, mouseY, 0.0F);
                        positionedBox = true;
                    } else {
                        g.fill(bx, curY + 2, bx + bw, curY + rh - 2, 0xFF3C3C3C);
                        g.renderOutline(bx, curY + 2, bw, rh - 4, 0xFF454545);
                        String val = lr.get().get();
                        g.drawString(font, font.plainSubstrByWidth(val == null ? "" : val, bw - 8), bx + 4, curY + 5, 0xFFD4D4D4, false);
                    }
                }
            }
            curY += rh;
        }
        if (activeBox != null && !positionedBox) {
            activeBox.visible = false;
            activeBox.active = false;
        }
        g.disableScissor();

        if (autocomplete.isVisible() && activeBox != null && activeBox.visible) {
            autocomplete.render(g, font, activeBox.getX(), activeBox.getY() + activeBox.getHeight() + 2, screenW, screenH);
        }
    }

    private static String toggleLabel(boolean value) {
        return value ? translate("value.on", "On") : translate("value.off", "Off");
    }

    private static String enumLabel(EnumRow row, String value) {
        if (value == null) return "";
        boolean role = row.section().startsWith("role_");
        boolean item = row.section().startsWith("item_");
        if (!role && !item) return value;
        if (!Arrays.asList(row.options()).contains(value)) return value;
        if (value.isEmpty()) return translate("value.default", "Default");
        String prefix = role ? "role.option." : "item.option.";
        return translate(prefix + row.key() + "." + value.toLowerCase(Locale.ROOT), value);
    }

    private void drawLabelAndBox(GuiGraphics g, String label, int curY, int contentW) {
        int maxW = Math.max(40, contentW / 2 - 14);
        g.drawString(font, font.plainSubstrByWidth(label, maxW), x + 10, curY + 6, 0xFF9CDCFE, false);
        g.fill(x + 8, curY + 19, x + contentW, curY + 20, 0xFF282828);
    }

    private static void renderItemPreview(GuiGraphics g, CustomItemData item, int px, int py, int size) {
        ResourceLocation packTex = CustomItemRenderer.resolvePackTexture(item.packTexturePath);
        if (packTex != null) {
            g.blit(packTex, px, py, size, size, 0.0F, 0.0F, 16, 16, 16, 16);
            return;
        }
        TextureAtlasSprite sprite = CustomItemRenderer.resolveInheritedSprite(item.inheritItemTexture);
        if (sprite != null) {
            g.blit(px, py, 0, size, size, sprite);
        } else {
            g.renderOutline(px, py, size, size, 0xFF454545);
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, Screen parent) {
        if (autocomplete.isVisible() && autocomplete.mouseClicked(mouseX, mouseY, button, this::acceptAutocomplete)) {
            return true;
        }
        if (mouseX < x || mouseX >= x + width || mouseY < y || mouseY >= y + height) {
            commitActiveEdit();
            autocomplete.hide();
            return false;
        }
        int contentW = Math.max(80, width - 12);
        int curY = y + 4 - scrollY;
        for (Row row : rows) {
            int rh = row.height();
            if (mouseY >= curY && mouseY < curY + rh) {
                if (row instanceof SectionRow sr) {
                    commitActiveEdit();
                    if (!collapsedSections.add(sr.id())) collapsedSections.remove(sr.id());
                    rebuild();
                    return true;
                } else if (row instanceof BoolRow br) {
                    commitActiveEdit();
                    br.set().accept(!br.get().getAsBoolean());
                    return true;
                } else if (row instanceof TriBoolRow tb) {
                    commitActiveEdit();
                    Boolean cur = tb.get().get();
                    Boolean next = cur == null ? Boolean.TRUE : (cur ? Boolean.FALSE : null);
                    tb.set().accept(next);
                    return true;
                } else if (row instanceof EnumRow er) {
                    commitActiveEdit();
                    String cur = er.get().get();
                    String[] opts = er.options();
                    int idx = 0;
                    for (int i = 0; i < opts.length; i++) {
                        if (opts[i].equalsIgnoreCase(cur)) { idx = i; break; }
                    }
                    er.set().accept(opts[(idx + 1) % opts.length]);
                    return true;
                } else if (row instanceof ActionRow ar) {
                    commitActiveEdit();
                    ar.action().run();
                    return true;
                } else if (row instanceof TextRow tr) {
                    startEditing(tr, null, tr.get().get(), tr.set(), tr.acKind(), parent);
                    return true;
                } else if (row instanceof ListItemRow lr) {
                    int delX = x + contentW - 20;
                    if (mouseX >= delX && mouseX < delX + 18) {
                        commitActiveEdit();
                        lr.onRemove().run();
                        return true;
                    }
                    startEditing(null, lr, lr.get().get(), lr.set(), lr.acKind(), parent);
                    return true;
                }
                return true;
            }
            curY += rh;
        }
        commitActiveEdit();
        return false;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double scrollYDelta) {
        if (mouseX < x || mouseX >= x + width || mouseY < y || mouseY >= y + height) return false;
        scrollY = Mth.clamp(scrollY - (int) (scrollYDelta * 26), 0, maxScrollY());
        return true;
    }

    public boolean keyPressed(int keyCode) {
        if (autocomplete.isVisible() && autocomplete.keyPressed(keyCode, this::acceptAutocomplete)) {
            return true;
        }
        if (activeBox != null && activeBox.visible && activeBox.isFocused()) {
            if (Screen.hasControlDown() && keyCode == GLFW.GLFW_KEY_SPACE && editingAcKind != null) {
                autocomplete.trigger(editingAcKind, activeBox.getValue(), activeBox.getCursorPosition());
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                commitActiveEdit();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                cancelActiveEdit();
                return true;
            }
        }
        return false;
    }

    public void onBoxEdited(String newValue) {
        if (editingCommit != null && editingAcKind != null && activeBox != null && activeBox.visible) {
            autocomplete.trigger(editingAcKind, newValue, activeBox.getCursorPosition());
        }
    }

    public boolean isEditingText() {
        return activeBox != null && activeBox.visible && activeBox.isFocused();
    }

    private void startEditing(TextRow tr, ListItemRow lr, String val, Consumer<String> commit,
                              SreFieldAutocompleteOverlay.Kind acKind, Screen parent) {
        commitActiveEdit();
        if (activeBox == null) return;
        editingTextRow = tr;
        editingListRow = lr;
        editingCommit = commit;
        editingAcKind = acKind;
        activeBox.setValue(val == null ? "" : val);
        activeBox.visible = true;
        activeBox.active = true;
        parent.setFocused(activeBox);
        if (acKind != null) {
            autocomplete.trigger(acKind, activeBox.getValue(), activeBox.getCursorPosition());
        } else {
            autocomplete.hide();
        }
    }

    public void commitActiveEdit() {
        if (editingCommit != null && activeBox != null) {
            editingCommit.accept(activeBox.getValue());
        }
        editingTextRow = null;
        editingListRow = null;
        editingCommit = null;
        editingAcKind = null;
        autocomplete.hide();
        if (activeBox != null) {
            activeBox.visible = false;
            activeBox.active = false;
        }
    }

    private void cancelActiveEdit() {
        editingTextRow = null;
        editingListRow = null;
        editingCommit = null;
        editingAcKind = null;
        autocomplete.hide();
        if (activeBox != null) {
            activeBox.visible = false;
            activeBox.active = false;
        }
    }

    private void acceptAutocomplete(SreFieldAutocompleteOverlay.Candidate c) {
        if (activeBox == null) return;
        String cur = activeBox.getValue();
        int s = Mth.clamp(c.replaceStart(), 0, cur.length());
        int e = Mth.clamp(c.replaceEnd(), s, cur.length());
        String next = cur.substring(0, s) + c.insertText() + cur.substring(e);
        activeBox.setValue(next);
        activeBox.setCursorPosition(s + c.insertText().length());
        if (editingCommit != null) {
            editingCommit.accept(next);
        }
    }

    private int maxScrollY() {
        int total = 12;
        for (Row r : rows) total += r.height();
        return Math.max(0, total - height);
    }
}
