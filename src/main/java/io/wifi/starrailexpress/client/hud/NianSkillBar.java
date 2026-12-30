package io.wifi.starrailexpress.client.hud;

import io.wifi.starrailexpress.game.modes.funny.nianshou.NianGun;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 年兽技能签。只消费已经本地化的展示数据，不读取世界、职业或按键。 */
public final class NianSkillBar {
    public enum Icon { CLAW, CHARGE, ROAR, SHOT, FIRECRACKER }

    /** 不限次数时 count 为 -1；耗尽时为 0，key 换成耗尽提示。 */
    public record Slot(Icon icon, Component name, Component key, boolean selected, int count,
                       int cooldownTicks, int totalTicks) {}

    /** 旧版展示没有弹量数据时用 -1；空枪是 0，仍可使用枪托、改装并显示冷却。 */
    public record Gun(Component materials, Component modules, boolean canUpgrade, int ammo) {
        public Gun(Component materials, Component modules, boolean canUpgrade) {
            this(materials, modules, canUpgrade, -1);
        }

        public Gun {
            if (ammo < -1 || ammo > NianGun.MAX_AMMO) throw new IllegalArgumentException("无效的烟花枪弹量");
        }
    }

    private static final int PAPER = 0xFFFFECD0, GOLD = 0xFFFFCF68, BRASS = 0xFFB08448;
    private static final int JADE = 0xFF80DED0, ASH = 0xFF95A4A1, INK = 0xFF11191E;
    private static final int HEIGHT = 27, GAP = 3, HINT_WIDTH = 82, GUN_WIDTH = 90;
    private static final String[] COUNTS = { "×0", "×1", "×2", "×3" };
    private static final String[] AMMO = new String[NianGun.MAX_AMMO + 1];
    private static final String[] TENTHS = new String[121];

    static {
        for (int n = 0; n < AMMO.length; n++) AMMO[n] = n + "/" + NianGun.MAX_AMMO;
        for (int n = 1; n < TENTHS.length; n++) TENTHS[n] = n / 10 + "." + n % 10 + "s";
    }

    private NianSkillBar() {}

    /** 向上取整，避免最后一刻提前显示 0 秒。 */
    static String seconds(int ticks) {
        if (ticks <= 0) return "";
        int tenths = (ticks - 1) / 2 + 1;
        return tenths < TENTHS.length ? TENTHS[tenths] : (ticks - 1) / 20 + 1 + "s";
    }

    record Layout(int x, int y, int width, int height, float scale, boolean inline) {}

    static Layout layout(int width, int height, int rowWidth) {
        // 动作栏及其上方一行手持物品名留空；小屏把操作提示移到签旁，避让准星。
        int bottom = height - 83;
        int room = bottom - (height / 2 + 10);
        boolean inline = room < HEIGHT + 16;
        int w = rowWidth + (inline ? HINT_WIDTH + GAP : 0);
        int h = HEIGHT + (inline ? 0 : 16);
        float scale = Math.min(1f, (width - 10f) / w);
        if (room < HEIGHT) {
            // 极矮窗口改靠右侧，仍不越过中线或压到下方动作栏。
            scale = Math.min(scale, Math.min((width / 2 - 15f) / w, (bottom - 4f) / h));
            return new Layout(width - 5 - Math.round(w * scale), bottom - Math.round(h * scale), w, h, scale, inline);
        }
        return new Layout((width - Math.round(w * scale)) / 2, bottom - Math.round(h * scale), w, h, scale, inline);
    }

    /** status 为空时仅绘制使用键提示。所有像素图案均随界面缩放，无需纹理或资源包。 */
    public static void render(GuiGraphics g, Font font, Component useHint, Component status, Slot... slots) {
        renderGun(g, font, useHint, status, null, slots);
    }

    static int rowWidth(int slots, boolean gun) {
        return ((slots == 2 ? 88 : 66) + GAP) * slots - GAP + (gun ? GUN_WIDTH + GAP : 0);
    }

    @SuppressWarnings("deprecation")
    public static void renderGun(GuiGraphics g, Font font, Component useHint, Component status, Gun gun, Slot... slots) {
        if (slots.length == 0) return;
        int cell = slots.length == 2 ? 88 : 66;
        int rowWidth = rowWidth(slots.length, gun != null);
        Layout l = layout(g.guiWidth(), g.guiHeight(), rowWidth);
        if (l.scale <= 0) return;
        g.pose().pushPose();
        g.pose().translate(l.x, l.y, 0);
        g.pose().scale(l.scale, l.scale, 1);
        // 小块像素合批提交，避免每一笔都刷新缓冲。
        g.drawManaged(() -> {
            for (int i = 0; i < slots.length; i++) drawSlot(g, font, slots[i], gun, i * (cell + GAP), cell);
            if (gun != null) drawGun(g, font, gun, rowWidth - GUN_WIDTH);
            drawHint(g, font, rowWidth, l.inline, useHint, status);
        });
        g.pose().popPose();
    }

    private static void drawGun(GuiGraphics g, Font font, Gun gun, int x) {
        int right = x + GUN_WIDTH, edge = gun.canUpgrade ? GOLD : BRASS;
        g.fill(x + 2, 0, right - 2, HEIGHT, edge);
        g.fill(x, 2, right, HEIGHT - 2, edge);
        g.fillGradient(x + 1, 2, right - 1, HEIGHT - 2, 0xFF20494A, INK);
        // 烟花火箭与上箭头分开绘制，区别可用余额和当前能否消费。
        g.fill(x + 6, 3, x + 8, 5, GOLD);
        g.fill(x + 5, 5, x + 9, 7, 0xFFFF7252);
        g.fill(x + 4, 7, x + 10, 8, GOLD);
        g.fill(x + 5, 8, x + 9, 11, 0xFFD52F2B);
        g.fill(x + 6, 11, x + 8, 13, PAPER);
        if (gun.canUpgrade) {
            for (int i = 0; i < 4; i++) g.fill(right - 9 - i, 4 + i, right - 7 + i, 5 + i, GOLD);
            g.fill(right - 9, 8, right - 7, 12, GOLD);
        }
        centered(g, font, gun.materials, x + 9, 4, GUN_WIDTH - 18, gun.canUpgrade ? GOLD : PAPER);
        centered(g, font, gun.modules, x, 15, GUN_WIDTH, JADE);
    }

    static String counter(Slot slot, Gun gun) {
        if (slot.icon == Icon.SHOT && slot.count != 0 && gun != null && gun.ammo >= 0) return AMMO[gun.ammo];
        return slot.count < 0 ? "" : slot.count < COUNTS.length ? COUNTS[slot.count] : "×" + slot.count;
    }

    private static void drawSlot(GuiGraphics g, Font font, Slot slot, Gun gun, int x, int w) {
        boolean empty = slot.count == 0, selected = slot.selected && !empty;
        boolean cooling = slot.cooldownTicks > 0 && !empty;
        int edge = selected ? GOLD : empty ? 0xFF495955 : BRASS;
        int accent = empty ? ASH : selected ? GOLD : JADE;
        int r = x + w;
        // 朱漆与墨青双层切角，角上点金。选中签另有上沿金印，不只靠色相辨认。
        g.fill(x + 2, 0, r - 2, HEIGHT, edge);
        g.fill(x, 2, r, HEIGHT - 2, edge);
        g.fillGradient(x + 1, 2, r - 1, HEIGHT - 2,
                selected ? 0xFFAD3124 : 0xFF1F4145, selected ? 0xFF541722 : INK);
        g.fill(x + 2, 1, r - 2, 2, selected ? 0xFFEC6940 : 0xFF345659);
        g.fill(x + 2, HEIGHT - 2, r - 2, HEIGHT - 1, INK);
        if (selected) {
            int cx = x + w / 2;
            g.fill(cx - 5, 0, cx + 5, 1, PAPER);
            g.fill(cx - 3, 1, cx + 3, 2, GOLD);
            g.fill(cx - 1, 2, cx + 1, 3, GOLD);
        }
        drawIcon(g, slot.icon, x + 4, 6, empty ? ASH : selected ? PAPER : GOLD, accent);
        int left = x + 20, right = r - 4;
        String count = counter(slot, gun);
        int countColor = slot.icon == Icon.SHOT && gun != null && gun.ammo == 0 ? 0xFFFFAD8C : accent;
        String time = cooling ? seconds(slot.cooldownTicks) : "";
        int keyTextWidth = font.width(slot.key), countWidth = font.width(count), timeWidth = font.width(time);
        int keySpace = right - left - keyTextWidth - 8;
        // 长键名优先避让倒计时；枪名较长时，将弹量挪到第二行的空位。
        boolean countBelow = (cooling && timeWidth > keySpace)
                || (slot.icon == Icon.SHOT && !empty && countWidth <= keySpace
                    && font.width(slot.name) + 2 + countWidth > right - left);
        String suffix = countBelow ? time : count;
        int suffixWidth = countBelow ? timeWidth : countWidth;
        if (!suffix.isEmpty()) g.drawString(font, suffix, right - suffixWidth, 4, countBelow ? GOLD : countColor, false);
        text(g, font, slot.name, left, 4, right - left - suffixWidth - (suffixWidth == 0 ? 0 : 2), empty ? ASH : PAPER);
        String lower = countBelow ? count : time;
        int lowerWidth = countBelow ? countWidth : timeWidth;
        int keyWidth = Math.min(Math.max(12, keyTextWidth + 6), right - left - lowerWidth - (lowerWidth > 0 ? 2 : 0));
        g.fill(left, 13, left + keyWidth, 23, selected ? GOLD : 0xFF0D2026);
        g.fill(left, 22, left + keyWidth, 23, selected ? BRASS : 0xFF417370);
        text(g, font, slot.key, left + 3, 14, keyWidth - 5, selected ? 0xFF55181B : empty ? 0xFFFF9C7E : JADE);
        if (!lower.isEmpty()) g.drawString(font, lower, right - lowerWidth, 14, countBelow ? countColor : GOLD, false);
        if (!empty) {
            int span = w - 8;
            int filled = cooling ? Math.round(span * (1f - Math.min(1f, slot.cooldownTicks / (float) Math.max(1, slot.totalTicks)))) : span;
            g.fill(x + 4, 24, right, 25, INK);
            if (filled > 0) g.fill(x + 4, 24, x + 4 + filled, 25, accent);
        }
    }

    private static void drawHint(GuiGraphics g, Font font, int width, boolean inline, Component use, Component status) {
        int useWidth = font.width(use), statusWidth = status == null ? 0 : font.width(status);
        int w = inline ? HINT_WIDTH : Math.min(width, useWidth + (status == null ? 0 : statusWidth + 12) + 24);
        int x = inline ? width + GAP : (width - w) / 2;
        int y = inline ? 0 : HEIGHT + 2;
        int h = inline ? HEIGHT : 14;
        g.fill(x + 2, y, x + w - 2, y + h, 0xDC101E24);
        g.fill(x, y + 2, x + 2, y + h - 2, BRASS);
        g.fill(x + w - 2, y + 2, x + w, y + h - 2, BRASS);
        if (inline) {
            if (status != null) centered(g, font, status, x, 3, w, GOLD);
            centered(g, font, use, x, status == null ? 9 : 15, w, PAPER);
        } else {
            int left = x + 12;
            if (status != null) {
                int split = Math.min(statusWidth, Math.max((w - 36) / 2, w - 36 - useWidth));
                text(g, font, status, left, y + 3, split, GOLD);
                left += split + 12;
                g.fill(left - 8, y + 5, left - 5, y + 8, 0xFFEB5440);
            }
            text(g, font, use, left, y + 3, x + w - 12 - left, PAPER);
        }
    }

    private static void centered(GuiGraphics g, Font font, Component value, int x, int y, int w, int color) {
        int width = Math.min(font.width(value), w - 10);
        text(g, font, value, x + (w - width) / 2, y, width, color);
    }

    /** 长键名只在自己的键帽内缩放，保留左右修饰键和鼠标编号的区别。 */
    static void text(GuiGraphics g, Font font, Component value, int x, int y, int maxWidth, int color) {
        if (maxWidth <= 0) return;
        int width = font.width(value);
        if (width <= maxWidth) {
            g.drawString(font, value, x, y, color, false);
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(maxWidth / (float) width, 1, 1);
        g.drawString(font, value, 0, 0, color, false);
        g.pose().popPose();
    }

    /** 十二像素签花：爪痕、飞矢、声浪、火铳和双响炮。 */
    static void drawIcon(GuiGraphics g, Icon icon, int x, int y, int light, int shade) {
        switch (icon) {
            case CLAW -> {
                for (int i = 0; i < 3; i++) {
                    int a = x + i * 4, b = y + (i == 1 ? 0 : 2);
                    g.fill(a + 3, b, a + 4, b + 3, light);
                    g.fill(a + 2, b + 2, a + 4, b + 6, light);
                    g.fill(a + 1, b + 5, a + 3, b + 8, shade);
                    g.fill(a, b + 8, a + 1, b + 10, shade);
                }
            }
            case CHARGE -> {
                for (int i = 0; i < 5; i++) {
                    int d = Math.abs(i - 2) * 2;
                    g.fill(x + 5 - d, y + 1 + 2 * i, x + 7 - d, y + 3 + 2 * i, shade);
                    g.fill(x + 9 - d, y + 1 + 2 * i, x + 12 - d, y + 3 + 2 * i, light);
                }
                g.fill(x, y + 5, x + 4, y + 7, light);
            }
            case ROAR -> {
                g.fill(x, y + 4, x + 2, y + 8, light);
                g.fill(x + 2, y + 3, x + 4, y + 9, light);
                g.fill(x + 4, y + 1, x + 5, y + 11, light);
                for (int i = 0; i <= 3; i += 3) {
                    g.fill(x + 7 + i, y + 4 - i, x + 8 + i, y + 8 + i, shade);
                    g.fill(x + 8 + i, y + 5 - i, x + 9 + i, y + 7 + i, shade);
                }
            }
            case SHOT -> {
                g.fill(x, y + 6, x + 3, y + 10, shade);
                g.fill(x + 2, y + 4, x + 11, y + 7, light);
                g.fill(x + 4, y + 2, x + 5, y + 4, shade);
                g.fill(x + 5, y + 7, x + 7, y + 9, shade);
                g.fill(x + 10, y + 3, x + 12, y + 8, shade);
            }
            case FIRECRACKER -> {
                g.fill(x + 4, y + 2, x + 9, y + 3, shade);
                g.fill(x + 6, y, x + 7, y + 4, light);
                for (int i = 0; i < 2; i++) {
                    int a = x + 1 + 6 * i, b = y + 3 + i;
                    g.fill(a, b, a + 4, b + 8, light);
                    g.fill(a, b + 2, a + 4, b + 6, 0xFFE44830);
                    g.fill(a + 1, b + 2, a + 2, b + 5, 0xFFFF9870);
                }
            }
        }
    }
}
