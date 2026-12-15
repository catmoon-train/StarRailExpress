package io.wifi.starrailexpress.client.gui.vscode;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.customitem.CustomItemLoader;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.lwjgl.glfw.GLFW;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * SRE 工作台上下文智能补全引擎与浮窗：支持 Brigadier 原版指令、工作区函数、职业/物品/修饰符/药水/音效/粒子/死因补全。
 */
@Environment(EnvType.CLIENT)
public final class SreFieldAutocompleteOverlay {

    public enum Kind {
        COMMAND,
        ITEM_ID,
        ROLE_ID,
        MODIFIER_ID,
        EFFECT_ID,
        SOUND_ID,
        PARTICLE_ID,
        DEATH_REASON,
        FUNCTION_ID,
        GUI_ID,
        RESOURCE
    }

    public record Candidate(String insertText, String label, String detail, int replaceStart, int replaceEnd) {}

    private static final List<String> COMMAND_PLACEHOLDERS = List.of(
            "<player>", "<attacker>", "<victim>", "<target>", "<task>", "~ ~ ~", "@p", "@s", "@a", "@r"
    );

    private static final List<String> COMMON_DEATH_REASONS = List.of(
            "starrailexpress:revolver_shot",
            "starrailexpress:knife_stab",
            "starrailexpress:grenade",
            "starrailexpress:poison",
            "starrailexpress:bat_hit",
            "starrailexpress:fell_out_of_train",
            "starrailexpress:generic",
            "noellesroles:dream_axe"
    );

    private boolean visible = false;
    private List<Candidate> candidates = List.of();
    private int selected = 0;
    private int scroll = 0;
    private int lastX, lastY, lastW, lastH;

    public boolean isVisible() {
        return visible && !candidates.isEmpty();
    }

    public void hide() {
        visible = false;
    }

    public List<Candidate> getCandidates() {
        return candidates;
    }

    public void trigger(Kind kind, String text, int cursorCol) {
        this.candidates = query(kind, text, cursorCol);
        this.selected = 0;
        this.scroll = 0;
        this.visible = !this.candidates.isEmpty();
    }

    public static List<Candidate> query(Kind kind, String rawText, int cursorCol) {
        String text = rawText == null ? "" : rawText;
        int col = Mth.clamp(cursorCol, 0, text.length());
        if (kind == Kind.COMMAND) {
            return queryCommand(text, col);
        }
        int wordStart = findTokenStart(text, col);
        String typed = text.substring(wordStart, col).toLowerCase(Locale.ROOT);
        List<Candidate> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        switch (kind) {
            case ITEM_ID -> {
                for (CustomItemData item : CustomItemLoader.getAllData()) {
                    if (item == null || item.id == null || item.id.isBlank()) continue;
                    String full = item.getFullIdentifier();
                    if (matches(full, item.displayName, typed) && seen.add(full)) {
                        out.add(new Candidate(full, full, "[CustomItem] " + item.displayName, wordStart, col));
                    }
                }
                for (ResourceLocation rl : BuiltInRegistries.ITEM.keySet()) {
                    String s = rl.toString();
                    if (s.toLowerCase(Locale.ROOT).contains(typed) && seen.add(s)) {
                        out.add(new Candidate(s, s, "[Item]", wordStart, col));
                        if (out.size() >= 50) break;
                    }
                }
            }
            case ROLE_ID -> {
                for (SRERole role : TMMRoles.ROLES.values()) {
                    if (role == null || role.identifier() == null) continue;
                    String id = role.identifier().toString();
                    String name = role.getName() != null ? role.getName().getString() : "";
                    if (matches(id, name, typed) && seen.add(id)) {
                        out.add(new Candidate(id, id, "[Role] " + name, wordStart, col));
                    }
                }
            }
            case MODIFIER_ID -> {
                for (SREModifier mod : HMLModifiers.MODIFIERS) {
                    if (mod == null || mod.identifier() == null) continue;
                    String id = mod.identifier().toString();
                    String name = mod.getName() != null ? mod.getName().getString() : "";
                    if (matches(id, name, typed) && seen.add(id)) {
                        out.add(new Candidate(id, id, "[Modifier] " + name, wordStart, col));
                    }
                }
            }
            case EFFECT_ID -> collectRegistry(BuiltInRegistries.MOB_EFFECT.keySet(), "[Effect]", typed, wordStart, col, seen, out);
            case SOUND_ID -> collectRegistry(BuiltInRegistries.SOUND_EVENT.keySet(), "[Sound]", typed, wordStart, col, seen, out);
            case PARTICLE_ID -> collectRegistry(BuiltInRegistries.PARTICLE_TYPE.keySet(), "[Particle]", typed, wordStart, col, seen, out);
            case DEATH_REASON -> {
                for (String dr : COMMON_DEATH_REASONS) {
                    if (dr.toLowerCase(Locale.ROOT).contains(typed) && seen.add(dr)) {
                        out.add(new Candidate(dr, dr, "[DeathReason]", wordStart, col));
                    }
                }
            }
            case GUI_ID -> {
                for (String gui : workspaceIds("list_guis")) {
                    if (gui.contains(typed) && seen.add(gui)) out.add(new Candidate(gui, gui, "[GUI]", wordStart, col));
                }
            }
            case FUNCTION_ID -> {
                for (String fn : getExternalWorkspaceFunctions()) {
                    if (fn.toLowerCase(Locale.ROOT).contains(typed) && seen.add(fn)) {
                        out.add(new Candidate(fn, fn, "[Function]", wordStart, col));
                    }
                }
            }
            case RESOURCE -> {
                for (CustomItemData item : CustomItemLoader.getAllData()) {
                    if (item == null) continue;
                    for (String res : new String[]{item.packTexturePath, item.modelPath, item.inheritItemTexture}) {
                        if (res != null && !res.isBlank() && res.toLowerCase(Locale.ROOT).contains(typed) && seen.add(res)) {
                            out.add(new Candidate(res, res, "[Existing Resource]", wordStart, col));
                        }
                    }
                }
            }
            default -> {}
        }
        return out;
    }

    private static List<Candidate> queryCommand(String raw, int col) {
        String trimmed = raw.stripLeading();
        int leadOffset = raw.length() - trimmed.length();
        boolean hasSlash = trimmed.startsWith("/");
        int cmdStart = leadOffset + (hasSlash ? 1 : 0);
        if (col < cmdStart) {
            return List.of();
        }
        String cmdText = raw.substring(cmdStart);
        int relCol = col - cmdStart;

        List<Candidate> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener conn = mc.getConnection();
        if (conn != null) {
            try {
                CommandDispatcher<SharedSuggestionProvider> dispatcher = conn.getCommands();
                SharedSuggestionProvider provider = conn.getSuggestionsProvider();
                ParseResults<SharedSuggestionProvider> parse = dispatcher.parse(cmdText, provider);
                Suggestions suggestions = dispatcher.getCompletionSuggestions(parse, relCol).getNow(null);
                if (suggestions != null) {
                    for (Suggestion s : suggestions.getList()) {
                        String t = s.getText();
                        if (seen.add(t)) {
                            String tip = s.getTooltip() != null ? s.getTooltip().getString() : "";
                            out.add(new Candidate(t, t, tip, cmdStart + s.getRange().getStart(), cmdStart + s.getRange().getEnd()));
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }

        int tokStart = findTokenStart(raw, col);
        String typed = raw.substring(tokStart, col).toLowerCase(Locale.ROOT);
        if (cmdText.substring(0, relCol).trim().startsWith("function")) {
            for (String fn : getExternalWorkspaceFunctions()) {
                if (fn.toLowerCase(Locale.ROOT).contains(typed) && seen.add(fn)) {
                    out.add(new Candidate(fn, fn, "[Function-Editer]", tokStart, col));
                }
            }
        }
        for (String ph : COMMAND_PLACEHOLDERS) {
            if (ph.toLowerCase(Locale.ROOT).contains(typed) && seen.add(ph)) {
                out.add(new Candidate(ph, ph, "[Placeholder]", tokStart, col));
            }
        }
        for (CustomItemData item : CustomItemLoader.getAllData()) {
            if (item != null && item.id != null && !item.id.isBlank()) {
                String full = item.getFullIdentifier();
                if (full.toLowerCase(Locale.ROOT).contains(typed) && seen.add(full)) {
                    out.add(new Candidate(full, full, "[CustomItem]", tokStart, col));
                }
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static List<String> getExternalWorkspaceFunctions() {
        return workspaceIds("list_functions");
    }

    private static List<String> workspaceIds(String key) {
        try {
            Object raw = FabricLoader.getInstance().getObjectShare().get("function_editer:" + key);
            if (raw instanceof Supplier<?> sup) {
                Object val = sup.get();
                if (val instanceof List<?> list) {
                    List<String> out = new ArrayList<>();
                    for (Object o : list) {
                        if (o != null) out.add(String.valueOf(o));
                    }
                    return out;
                }
            }
        } catch (Throwable ignored) {
        }
        return List.of();
    }

    private static void collectRegistry(Set<ResourceLocation> keys, String badge, String typed,
                                        int wordStart, int col, Set<String> seen, List<Candidate> out) {
        for (ResourceLocation rl : keys) {
            String s = rl.toString();
            if (s.toLowerCase(Locale.ROOT).contains(typed) && seen.add(s)) {
                out.add(new Candidate(s, s, badge, wordStart, col));
                if (out.size() >= 60) break;
            }
        }
    }

    private static boolean matches(String id, String name, String typed) {
        if (typed.isEmpty()) return true;
        return id.toLowerCase(Locale.ROOT).contains(typed)
                || (name != null && name.toLowerCase(Locale.ROOT).contains(typed));
    }

    private static int findTokenStart(String text, int col) {
        int i = col;
        while (i > 0) {
            char c = text.charAt(i - 1);
            if (Character.isWhitespace(c) || c == ',' || c == '，' || c == ';') {
                break;
            }
            i--;
        }
        return i;
    }

    public boolean keyPressed(int keyCode, Consumer<Candidate> onAccept) {
        if (!isVisible()) return false;
        int maxRows = 7;
        switch (keyCode) {
            case GLFW.GLFW_KEY_UP -> {
                selected = (selected - 1 + candidates.size()) % candidates.size();
                if (selected < scroll) scroll = selected;
                if (selected >= scroll + maxRows) scroll = selected - maxRows + 1;
                return true;
            }
            case GLFW.GLFW_KEY_DOWN -> {
                selected = (selected + 1) % candidates.size();
                if (selected < scroll) scroll = selected;
                if (selected >= scroll + maxRows) scroll = selected - maxRows + 1;
                return true;
            }
            case GLFW.GLFW_KEY_TAB, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (selected >= 0 && selected < candidates.size()) {
                    onAccept.accept(candidates.get(selected));
                    visible = false;
                    return true;
                }
            }
            case GLFW.GLFW_KEY_ESCAPE -> {
                visible = false;
                return true;
            }
        }
        return false;
    }

    public boolean mouseClicked(double mx, double my, int button, Consumer<Candidate> onAccept) {
        if (!isVisible() || button != 0) return false;
        if (mx < lastX || mx >= lastX + lastW || my < lastY || my >= lastY + lastH) {
            return false;
        }
        int slot = (int) ((my - lastY - 2) / 14);
        int idx = scroll + slot;
        if (idx >= 0 && idx < candidates.size()) {
            onAccept.accept(candidates.get(idx));
            visible = false;
            return true;
        }
        return false;
    }

    public void render(GuiGraphics g, Font font, int anchorX, int anchorY, int screenW, int screenH) {
        if (!isVisible()) return;
        int maxRows = 7;
        int rows = Math.min(maxRows, candidates.size());
        int popW = Math.min(340, screenW - 16);
        int popH = rows * 14 + 4;
        int px = Mth.clamp(anchorX, 6, screenW - popW - 6);
        int py = anchorY + popH + 6 <= screenH ? anchorY : Math.max(6, anchorY - popH - 18);

        lastX = px;
        lastY = py;
        lastW = popW;
        lastH = popH;

        g.fill(px, py, px + popW, py + popH, 0xFF252526);
        g.renderOutline(px, py, popW, popH, 0xFF007FD4);
        for (int i = 0; i < rows; i++) {
            int idx = scroll + i;
            if (idx >= candidates.size()) break;
            Candidate c = candidates.get(idx);
            int ry = py + 2 + i * 14;
            if (idx == selected) {
                g.fill(px + 1, ry, px + popW - 1, ry + 14, 0xFF04395E);
            }
            String lbl = font.plainSubstrByWidth(c.label(), popW - 96);
            g.drawString(font, lbl, px + 5, ry + 3, 0xFFD4D4D4, false);
            if (!c.detail().isEmpty()) {
                String det = font.plainSubstrByWidth(c.detail(), 86);
                g.drawString(font, det, px + popW - font.width(det) - 5, ry + 3, 0xFF858585, false);
            }
        }
    }
}
