package net.exmo.sre.npc.client;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.exmo.sre.client.chat.ChatDialogueData.DialogueStyle;
import net.exmo.sre.npc.data.NpcItemSpec;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * NPC 与对话编辑界面的共享文本规格转换与控件构建工具。
 */
@Environment(EnvType.CLIENT)
public final class NpcClientSpecFormat {

    private NpcClientSpecFormat() {
    }

    public static String formatSpec(NpcItemSpec spec) {
        if (spec == null || spec.isEmpty()) return "";
        String key = !spec.customItemId.isEmpty() ? "custom:" + spec.customItemId : spec.itemId;
        return spec.count > 1 ? key + "*" + spec.count : key;
    }

    public static NpcItemSpec parseSpec(String raw) {
        if (raw == null || raw.isBlank()) return new NpcItemSpec();
        String s = raw.trim();
        int count = 1;
        int star = s.lastIndexOf('*');
        if (star > 0) {
            try {
                count = Math.max(1, Math.min(64, Integer.parseInt(s.substring(star + 1).trim())));
                s = s.substring(0, star).trim();
            } catch (NumberFormatException ignored) {
            }
        }
        if (s.startsWith("custom:")) {
            return NpcItemSpec.custom(s.substring("custom:".length()).trim(), count);
        }
        return new NpcItemSpec(s, count);
    }

    public static String formatSpecList(List<NpcItemSpec> list) {
        if (list == null || list.isEmpty()) return "";
        List<String> parts = new ArrayList<>(list.size());
        for (NpcItemSpec spec : list) {
            String f = formatSpec(spec);
            if (!f.isEmpty()) parts.add(f);
        }
        return String.join(", ", parts);
    }

    public static List<NpcItemSpec> parseSpecList(String raw) {
        List<NpcItemSpec> out = new ArrayList<>();
        if (raw == null || raw.isBlank()) return out;
        for (String token : raw.split("[,;]")) {
            NpcItemSpec spec = parseSpec(token);
            if (!spec.isEmpty()) out.add(spec);
        }
        return out;
    }

    public static int parseIntSafe(String raw, int fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public static double parseDoubleSafe(String raw, double fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            double v = Double.parseDouble(raw.trim());
            return Double.isFinite(v) ? v : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public static float parseFloatSafe(String raw, float fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            float v = Float.parseFloat(raw.trim());
            return Float.isFinite(v) ? v : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public static EditBox createBox(Font font, int x, int y, int w, int h, String value, int maxLen) {
        EditBox box = new EditBox(font, x, y, w, h, Component.empty());
        box.setMaxLength(maxLen);
        box.setValue(value == null ? "" : value);
        box.setTextColor(SRETheme.BODY);
        return box;
    }

    public static Button dialogueStyleButton(int x, int y, int width, boolean allowInherit,
                                              Supplier<DialogueStyle> get, Consumer<DialogueStyle> set) {
        return Button.builder(styleLabel(get.get()), b -> {
            DialogueStyle[] values = DialogueStyle.values();
            DialogueStyle current = get.get();
            int next = current == null ? 0 : current.ordinal() + 1;
            set.accept(allowInherit && next == values.length ? null : values[next % values.length]);
            b.setMessage(styleLabel(get.get()));
        }).bounds(x, y, width, 18).build();
    }

    private static Component styleLabel(DialogueStyle style) {
        String key = style == null ? "inherit" : style.name().toLowerCase(Locale.ROOT);
        return Component.translatable("screen.sre.dialogue.style." + key);
    }

    public static void drawBorder(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    public static String cycleValue(String current, List<String> options) {
        if (options.isEmpty()) return current;
        int idx = options.indexOf(current);
        return options.get((idx + 1) % options.size());
    }
}
