package org.agmas.noellesroles.client.intro;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

/**
 * 介绍页里的按键图标。
 *
 * <p>键盘键画成键帽（一块小方格，里面是当前绑定的键名），鼠标键画成 Ponder 风格的鼠标
 * （左键 / 右键 / 中键高亮）。键帽只负责图形，键位名称由 {@link #caption()} 跟在后面显示，
 * 所以正文里统一是「图标 + 对应按键」的写法。
 */
public record IntroKeyCap(String label, String caption, int mouseButton) {

    /** 键帽 / 鼠标图标高度，与正文行高对齐。 */
    public static final int HEIGHT = 11;
    private static final int MOUSE_WIDTH = 9;
    private static final int PAD = 3;
    /** 键帽底色：比介绍页面板（#261E18）亮一档的暖灰，保证小方格能看清轮廓。 */
    private static final int BACKGROUND = 0xF03A3025;
    private static final int FOREGROUND = 0xFFFFFFFF;
    /** 写死在代码里、玩家改不了键的按键：只画键帽，不跟键位名称。 */
    private static final java.util.Map<String, String> LITERALS = java.util.Map.ofEntries(
            java.util.Map.entry("esc", "Esc"),
            java.util.Map.entry("alt", "Alt"),
            java.util.Map.entry("ctrl", "Ctrl"),
            java.util.Map.entry("shift", "Shift"),
            java.util.Map.entry("enter", "Enter"),
            java.util.Map.entry("tab", "Tab"),
            java.util.Map.entry("space", "Space"),
            java.util.Map.entry("backspace", "Backspace"),
            java.util.Map.entry("delete", "Del"),
            java.util.Map.entry("insert", "Ins"),
            java.util.Map.entry("home", "Home"),
            java.util.Map.entry("end", "End"),
            java.util.Map.entry("pageup", "PgUp"),
            java.util.Map.entry("pagedown", "PgDn"),
            java.util.Map.entry("capslock", "Caps"));

    /** 解析 {@code key:xxx} 引用；无法解析时返回 null，调用方保留原文。 */
    public static IntroKeyCap resolve(String value) {
        switch (value) {
            case "left_click", "lmb", "mouse_left" -> {
                return mouse(0, "key.mouse.left");
            }
            case "right_click", "rmb", "mouse_right" -> {
                return mouse(1, "key.mouse.right");
            }
            case "middle_click", "mmb", "mouse_middle" -> {
                return mouse(2, "key.mouse.middle");
            }
            default -> {
            }
        }
        // 写死在代码里、改不了键的按键（Esc / Alt / R …）：只画键帽，不跟键位名称。
        String literal = LITERALS.get(value);
        if (literal != null) return new IntroKeyCap(literal, "", -1);
        if (value.length() == 1 && Character.isLetter(value.charAt(0))) {
            return new IntroKeyCap(value.toUpperCase(java.util.Locale.ROOT), "", -1);
        }
        String key = switch (value) {
            case "skill", "ability" -> "key.noellesroles.ability";
            case "next_skill" -> "key.noellesroles.next_ability";
            case "intro" -> "key.noellesroles.role_intro";
            default -> value.startsWith("key.") ? value : "key." + value;
        };
        String bound = Component.keybind(key).getString();
        // 模组键位都注册在 key.noellesroles.* 下：短名先按 key.<名> 查，查不到再补 noellesroles 前缀。
        if (key.equals(bound) && !value.startsWith("key.")) {
            String modKey = "key.noellesroles." + value;
            String modBound = Component.keybind(modKey).getString();
            if (!modKey.equals(modBound) && !modBound.isBlank()) {
                key = modKey;
                bound = modBound;
            }
        }
        // 键位不存在时原版会回显键位名，此时不画图标。
        if (key.equals(bound) || bound.isBlank()) return null;
        String caption = Language.getInstance().has(key) ? Component.translatable(key).getString() : "";
        // 绑到鼠标上的键位（例如攻击 / 使用物品）也画鼠标，文字用「左键 / 右键 / 中键」，
        // 而不是原版键位名「攻击/破坏」「使用物品/放置方块」。
        int mouse = mouseButtonOf(bound);
        if (mouse >= 0) {
            return mouse(mouse, switch (mouse) {
                case 0 -> "key.mouse.left";
                case 1 -> "key.mouse.right";
                default -> "key.mouse.middle";
            });
        }
        return new IntroKeyCap(bound, caption, -1);
    }

    private static IntroKeyCap mouse(int button, String nameKey) {
        return new IntroKeyCap("", Component.translatable(nameKey).getString(), button);
    }

    private static int mouseButtonOf(String bound) {
        if (bound.equals(Component.translatable("key.mouse.left").getString())) return 0;
        if (bound.equals(Component.translatable("key.mouse.right").getString())) return 1;
        if (bound.equals(Component.translatable("key.mouse.middle").getString())) return 2;
        return -1;
    }

    public int width(Font font) {
        return mouseButton >= 0 ? MOUSE_WIDTH : Math.max(HEIGHT, font.width(label) + PAD * 2);
    }

    public void render(GuiGraphics g, Font font, int x, int y, int accent) {
        // 调用方给的多半是不带 alpha 的 RGB（如 SRETheme.BRASS_BRIGHT & 0xFFFFFF），
        // 而 GuiGraphics#fill 会把 alpha 原样写进顶点色，不补 0xFF 就会整块透明。
        int line = 0xFF000000 | accent;
        if (mouseButton >= 0) {
            renderMouse(g, x, y, line);
            return;
        }
        int w = width(font);
        g.fill(x, y, x + w, y + HEIGHT, BACKGROUND);
        g.renderOutline(x, y, w, HEIGHT, line);
        g.drawString(font, label, x + (w - font.width(label)) / 2,
                y + (HEIGHT - font.lineHeight) / 2 + 1, FOREGROUND, false);
    }

    /** 鼠标：外框 + 左右键分隔线，按下的那一半用强调色填满。 */
    private void renderMouse(GuiGraphics g, int x, int y, int line) {
        g.fill(x, y, x + MOUSE_WIDTH, y + HEIGHT, BACKGROUND);
        g.renderOutline(x, y, MOUSE_WIDTH, HEIGHT, line);
        int middle = x + MOUSE_WIDTH / 2;
        g.fill(middle, y + 1, middle + 1, y + 5, line);
        g.fill(x + 1, y + 5, x + MOUSE_WIDTH - 1, y + 6, line);
        switch (mouseButton) {
            case 0 -> g.fill(x + 1, y + 1, middle, y + 5, line);
            case 1 -> g.fill(middle + 1, y + 1, x + MOUSE_WIDTH - 1, y + 5, line);
            default -> g.fill(middle - 1, y + 1, middle + 2, y + 4, line);
        }
    }

    /** 非交互场景（物品提示、选角卡片等）只显示文字时的写法。 */
    public String readable() {
        if (mouseButton >= 0) return caption;
        return caption.isEmpty() ? "[" + label + "]" : "[" + label + "] " + caption;
    }
}
