package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.screen.SkinManagementScreen;
import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.emote.EmoteClient;
import org.agmas.noellesroles.client.emote.EmoteIcon;
import org.agmas.noellesroles.emote.EmoteCatalog;
import org.agmas.noellesroles.emote.EmoteNetwork;
import org.agmas.noellesroles.emote.EmoteWheel;
import org.lwjgl.glfw.GLFW;

import static org.agmas.noellesroles.emote.EmoteWheel.PAGE;

public final class EmoteWheelScreen extends Screen {
    private static final float STEP = Mth.TWO_PI / PAGE;
    private final long opened = Util.getMillis();
    private int page, hover = -1;
    private boolean closed;

    public EmoteWheelScreen() { super(Component.translatable("key.noellesroles.emote_wheel")); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void tick() { if (!EmoteNetwork.canPlay(minecraft.player)) onClose(); }

    private float scale() { return Math.min(1f, Math.min(width / 256f, height / 274f)); }

    private int index(double x, double y) {
        double dx = x - width / 2, dy = y - height / 2;
        if (Math.hypot(dx, dy) < 36 * scale()) return -1;
        return Math.floorMod((int) Math.floor(Math.atan2(dx, -dy) / STEP + .5), PAGE);
    }

    private void confirm() {
        if (closed) return;
        closed = true;
        if (hover >= 0) {
            int slot = page * PAGE + hover;
            EmoteClient.request(false, slot, EmoteClient.wheel().slots().get(slot));
        }
        onClose();
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical != 0) page ^= 1;
        return true;
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN) {
            page ^= 1;
            return true;
        }
        if (SREClient.skinsKeybind.matches(key, scan)) {
            minecraft.setScreen(SkinManagementScreen.emotes());
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private boolean release() {
        // 中心轻点只打开；按住划选则松键确认，长按后回中心取消。
        if (hover >= 0 || Util.getMillis() - opened > 250) confirm();
        return true;
    }

    @Override public boolean keyReleased(int key, int scan, int mods) {
        return EmoteClient.KEY.matches(key, scan) ? release() : super.keyReleased(key, scan, mods);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        return EmoteClient.KEY.matchesMouse(button) ? release() : super.mouseReleased(x, y, button);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            hover = index(x, y);
            confirm();
        } else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) onClose();
        return true;
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        hover = index(mouseX, mouseY);
        g.fill(0, 0, width, height, SRETheme.withAlpha(SRETheme.INK, 90));
        g.pose().pushPose();
        g.pose().translate(width / 2, height / 2, 0);
        g.pose().scale(scale(), scale(), 1);
        var wheel = EmoteClient.wheel();
        for (int i = 0; i < PAGE; i++) {
            float mid = i * STEP - Mth.HALF_PI, a = mid - STEP / 2 + .012f, b = mid + STEP / 2 - .012f;
            boolean hot = hover == i;
            SkillWheelScreen.drawRingSector(g, 0, 0, 37, 117, a, b, SRETheme.withAlpha(hot ? SRETheme.CARD_BG_HOVER : SRETheme.SURFACE_TOP, 225));
            SkillWheelScreen.drawRingSector(g, 0, 0, 117, hot ? 121 : 118, a, b, hot ? SRETheme.BRASS_BRIGHT : SRETheme.BORDER);
            var entry = EmoteCatalog.get(wheel.slots().get(page * PAGE + i));
            int x = Math.round(Mth.cos(mid) * 77), y = Math.round(Mth.sin(mid) * 77);
            if (entry == null) {
                g.drawCenteredString(font, "-", x, y - 4, SRETheme.MUTED);
                continue;
            }
            boolean owned = EmoteCatalog.owned(minecraft.player, entry.id());
            long left = EmoteClient.remaining(entry.kind());
            EmoteIcon.draw(g, entry, x, y - 7, hot ? 30 : 26, hot);
            String label = Component.translatable(entry.nameKey()).getString();
            if (!owned) label = Component.translatable("screen.sre.emote.locked").getString();
            else if (left > 0) {
                label = (left + 1) / 2 / 10.0 + "s";
                SkillWheelScreen.drawRingSector(g, 0, 0, 38, 41, a, a + (b - a) * left / entry.kind().ticks, SRETheme.BLUE);
            }
            g.drawCenteredString(font, font.plainSubstrByWidth(label, 64), x, y + 10,
                    !owned ? SRETheme.MUTED : left > 0 ? SRETheme.BLUE : hot ? SRETheme.BRASS_BRIGHT : SRETheme.TITLE);
        }
        SkillWheelScreen.drawDisc(g, 0, 0, 35, SRETheme.withAlpha(SRETheme.INK, 235));
        g.drawCenteredString(font, (page + 1) + " / 2", 0, -11, SRETheme.BRASS_BRIGHT);
        var focus = hover < 0 ? null : EmoteCatalog.get(wheel.slots().get(page * PAGE + hover));
        var name = Component.translatable(focus == null ? "screen.sre.skill_wheel.cancel" : focus.nameKey());
        g.drawCenteredString(font, font.plainSubstrByWidth(name.getString(), 60), 0, 3, SRETheme.TITLE);
        g.drawCenteredString(font, Component.translatable("screen.sre.emote.controls", SREClient.skinsKeybind.getTranslatedKeyMessage()),
                0, 125, SRETheme.TITLE);
        g.pose().popPose();
    }
}
