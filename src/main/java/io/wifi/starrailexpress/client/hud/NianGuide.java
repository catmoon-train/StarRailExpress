package io.wifi.starrailexpress.client.hud;

import io.wifi.starrailexpress.client.hud.NianSkillBar.Icon;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSight;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import static io.wifi.starrailexpress.client.hud.NianSkillBar.drawIcon;
import static io.wifi.starrailexpress.client.hud.NianSkillBar.text;

/** 两张操作卡与战斗技能签共用图案和键名缩放。讨伐者卡在背包左上，年兽卡独立居中。 */
public final class NianGuide {
    private static final int PAPER = 0xfffcecd5, GOLD = 0xffffce70, JADE = 0xff88e4d3;
    private static final int BRASS = 0xffa87d45, MUTED = 0xffbdceca, INK = 0xff101b20;
    private static final int BEAST_W = 292, BEAST_H = 194, HUNTER_W = 218, HUNTER_H = 122;

    private NianGuide() {}

    public record Panel(int x, int y, int w, int h, float scale, boolean compact) {
        public int width() { return Math.round(w * scale); }
        public int height() { return Math.round(h * scale); }

        boolean hovered(int mx, int my) {
            return mx >= x && my >= y && mx < x + width() && my < y + height();
        }
    }

    static Panel layout(int width, int height, boolean beast) {
        // 中间 32 像素为真实背包。小窗压缩行距和留白，优先保留原生字高。
        boolean compact = !beast && (height < 300 || width < 460);
        int w = beast ? BEAST_W : Math.clamp(width / 2 - 12, 148, HUNTER_W);
        int h = beast ? BEAST_H : compact ? 92 : HUNTER_H;
        float roomX = beast ? width - 16 : width / 2f - 12;
        float roomY = beast ? height - 16 : height / 2f - 28;
        float scale = Math.min(1, Math.min(roomX / w, roomY / h));
        return new Panel(beast ? (width - Math.round(w * scale)) / 2 : 8,
                beast ? (height - Math.round(h * scale)) / 2 : 8, w, h, scale, compact);
    }

    public static Component key(KeyMapping mapping) {
        return mapping == null || mapping.isUnbound() ? Component.translatable("hud.sre.nianshou.unbound")
                : mapping.getTranslatedKeyMessage();
    }

    private static Component guide(String name, Object... args) {
        return Component.translatable("screen.sre.nianguide." + name, args);
    }

    private static void begin(GuiGraphics g, Panel p, boolean beast, boolean hover) {
        g.pose().pushPose();
        g.pose().translate(p.x, p.y, 0);
        g.pose().scale(p.scale, p.scale, 1);
        int w = p.w, h = p.h, header = p.compact ? 16 : 22;
        int edge = hover ? GOLD : BRASS;
        g.fill(2, 0, w - 2, h, edge);
        g.fill(0, 2, w, h - 2, edge);
        g.fill(1, 2, w - 1, h - 2, INK);
        g.fillGradient(2, 2, w - 2, header, beast ? 0xff9d3528 : 0xff225052, beast ? 0xff622329 : 0xff193537);
        g.fill(2, header, w - 2, header + 1, edge);
        for (int x : new int[]{3, w - 12}) {
            g.fill(x, 1, x + 9, 2, GOLD);
            g.fill(x, h - 2, x + 9, h - 1, GOLD);
        }
    }

    public static Panel hunter(GuiGraphics g, Font font, Options options, int mouseX, int mouseY) {
        Panel p = layout(g.guiWidth(), g.guiHeight(), false);
        boolean hover = p.hovered(mouseX, mouseY);
        begin(g, p, false, hover);
        int x = p.compact ? 6 : 9, w = p.w - 2 * x;
        int header = p.compact ? 5 : 8, y = p.compact ? 19 : 29, step = p.compact ? 10 : 12;
        Component details = guide("details");
        int link = Math.min(42, font.width(details));
        drawIcon(g, Icon.SHOT, x, header - 2, GOLD, JADE);
        text(g, font, guide("hunter"), x + 17, header, w - link - 20, PAPER);
        text(g, font, details, x + w - link, header, link, hover ? PAPER : JADE);
        text(g, font, guide("hunt"), x, y, w, PAPER);
        text(g, font, guide("supply"), x, y + step, w, GOLD);
        Component use = key(options.keyUse).copy().withStyle(ChatFormatting.AQUA);
        text(g, font, guide("fire", use), x, y + 2 * step, w, PAPER);
        text(g, font, guide("bash", key(options.keyAttack).copy().withStyle(ChatFormatting.AQUA)), x, y + 3 * step, w, PAPER);
        text(g, font, guide("upgrade", key(options.keyShift).copy().withStyle(ChatFormatting.AQUA), use), x, y + 4 * step, w, PAPER);
        int divider = p.compact ? 68 : 92;
        g.fill(x, divider, x + w, divider + 1, 0xff3d5454);
        text(g, font, guide("track", NianSight.RANGE), x, p.h - step - 13, w, JADE);
        text(g, font, guide("last"), x, p.h - 12, w, MUTED);
        g.pose().popPose();
        return p;
    }

    public static void beast(GuiGraphics g, Font font, Component[] keys, Options options, KeyMapping instinct, KeyMapping map) {
        begin(g, layout(g.guiWidth(), g.guiHeight(), true), true, false);
        text(g, font, guide("beast").copy().withStyle(ChatFormatting.BOLD), 12, 8, 170, GOLD);
        text(g, font, guide("close", key(options.keyInventory)), 216, 8, 66, PAPER);
        text(g, font, guide("survive"), 12, 31, 268, PAPER);
        text(g, font, guide("cast", key(options.keyUse).copy().withStyle(ChatFormatting.GOLD)), 12, 46, 268, JADE);
        skill(g, font, 62, keys[0], Icon.CLAW, "claw");
        skill(g, font, 84, keys[1], Icon.CHARGE, "charge");
        skill(g, font, 106, keys[2], Icon.ROAR, "roar");
        text(g, font, guide("vision", key(instinct).copy().withStyle(ChatFormatting.GOLD)), 12, 134, 268, PAPER);
        text(g, font, guide("spawn", key(map).copy().withStyle(ChatFormatting.GOLD)), 12, 148, 268, PAPER);
        g.fill(12, 161, BEAST_W - 12, 162, 0xff54443a);
        text(g, font, guide("exposed", NianSight.RANGE), 12, 166, 268, MUTED);
        text(g, font, guide("last"), 12, 179, 268, MUTED);
        g.pose().popPose();
    }

    private static void skill(GuiGraphics g, Font font, int y, Component key, Icon icon, String name) {
        g.fill(10, y, BEAST_W - 10, y + 20, 0xff1a3035);
        g.fill(10, y, 42, y + 20, 0xff254348);
        int w = Math.min(26, font.width(key));
        text(g, font, key, 26 - w / 2, y + 6, 26, JADE);
        drawIcon(g, icon, 50, y + 4, GOLD, JADE);
        text(g, font, Component.translatable("message.sre.nianshou." + name), 69, y + 6, 58, GOLD);
        text(g, font, guide(name), 130, y + 6, 144, PAPER);
    }
}
