package org.agmas.noellesroles.game.modes.breach.client;

import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.modes.breach.BreachNet;
import org.lwjgl.glfw.GLFW;

import static org.agmas.noellesroles.game.modes.breach.client.BreachClient.*;

/** 烟位主技能：直接在全屏战术图上选择落点，滚轮调整墙向，确认后由服务端按平台高度放置。 */
final class SmokeMapScreen extends Screen {
    private final int token;
    private final boolean curtain;
    private float yaw;
    private boolean hovering;
    private int worldX, worldZ;
    private boolean finished;

    SmokeMapScreen(int token, boolean curtain, float yaw) {
        super(Component.translatable(curtain ? "breach.smoke.map.curtain" : "breach.smoke.map.dome"));
        this.token = token;
        this.curtain = curtain;
        this.yaw = yaw;
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }

    private int mapSize() { return Math.max(120, Math.min(width - 250, height - 72)); }
    private double scale() {
        int cols = radar[3] - radar[1] + 1, rows = radar[4] - radar[2] + 1;
        return (double)mapSize() / Math.max(1, Math.max(cols, rows));
    }
    private float mapLeft() { return (width - mapSize()) / 2f; }
    private float mapTop() { return (height - mapSize()) / 2f; }

    private void locate(double mx, double my) {
        double scale = scale();
        int x = (int)Math.floor(radar[1] + (mx - mapLeft()) / scale);
        int z = (int)Math.floor(radar[2] + (my - mapTop()) / scale);
        boolean inside = radar.length >= 5 && x >= radar[1] && x <= radar[3] && z >= radar[2] && z <= radar[4]
                && mx >= mapLeft() && my >= mapTop();
        hovering = inside;
        if (inside) { worldX = x; worldZ = z; }
    }
    private float screenX(double x) { return mapLeft() + (float)((x - radar[1]) * scale()); }
    private float screenZ(double z) { return mapTop() + (float)((z - radar[2]) * scale()); }
    private static int color(int ordinal) {
        return switch (ordinal) {
            case 0 -> 0xff65ffdc; case 1 -> 0xffffce72; case 2 -> 0xffbd8bff; case 3 -> 0xffff8fba;
            default -> 0xff8ddaff;
        };
    }

    private void finish(boolean cancel) {
        if (finished) return;
        finished = true;
        if (cancel) ClientPlayNetworking.send(new BreachNet.SmokeTarget(token, 0, 0, 0, yaw, true));
        else ClientPlayNetworking.send(new BreachNet.SmokeTarget(token, worldX + .5, 0, worldZ + .5, yaw, false));
        minecraft.setScreen(null);
    }

    @Override public void mouseMoved(double mx, double my) { locate(mx, my); }
    @Override public boolean mouseClicked(double mx, double my, int button) {
        locate(mx, my);
        if (button == 0 && hovering) finish(false);
        else if (button == 1) finish(true);
        return true;
    }
    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (curtain) yaw = Mth.wrapDegrees(yaw + (float)(sy >= 0 ? 7.5f : -7.5f));
        return true;
    }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) { finish(true); return true; }
        if (curtain && (key == GLFW.GLFW_KEY_A || key == GLFW.GLFW_KEY_LEFT)) {
            yaw = Mth.wrapDegrees(yaw - 7.5f); return true;
        }
        if (curtain && (key == GLFW.GLFW_KEY_D || key == GLFW.GLFW_KEY_RIGHT)) {
            yaw = Mth.wrapDegrees(yaw + 7.5f); return true;
        }
        return super.keyPressed(key, scan, mods);
    }
    @Override public void onClose() {
        if (!finished) {
            finished = true;
            try { ClientPlayNetworking.send(new BreachNet.SmokeTarget(token, 0, 0, 0, yaw, true)); }
            catch (RuntimeException ignored) { }
        }
        super.onClose();
    }
    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        if (!active() || radar.length < 5) { finish(true); return; }
        locate(mx, my);
        int w = width, h = height, size = mapSize();
        int accent = color(state.getInt("agent"));
        g.fillGradient(0, 0, w, h, 0xd906101c, 0xf20a1a28);
        g.fill(0, 0, w, 2, accent);
        var f = font;
        g.drawCenteredString(f, title, w / 2, 14, 0xffeefcff);
        g.drawCenteredString(f, Component.translatable("breach.smoke.map.hint"), w / 2, 28, 0xffa7c7d4);
        float tx = mapLeft() - 6, ty = mapTop() - 6;
        g.pose().pushPose();
        g.pose().translate(tx, ty, 0);
        BreachHud.drawMap(g, size, true);
        g.pose().popPose();
        if (hovering) {
            double scale = scale();
            float px = screenX(worldX + .5), pz = screenZ(worldZ + .5);
            if (!curtain) {
                float radius = (float)(4 * scale);
                g.fill((int)(px - radius), (int)(pz - radius), (int)(px + radius), (int)(pz + radius), 0x4065ffdc);
                for (int i = 0; i < 48; i++) {
                    double a = i * Math.PI / 24, b = (i + 1) * Math.PI / 24;
                    BreachIcons.line(g, px + (float)(Math.cos(a) * radius), pz + (float)(Math.sin(a) * radius),
                            px + (float)(Math.cos(b) * radius), pz + (float)(Math.sin(b) * radius), accent);
                }
            } else {
                float dx = (float)(Math.cos(Math.toRadians(yaw)) * 7 * scale);
                float dz = (float)(Math.sin(Math.toRadians(yaw)) * 7 * scale);
                float half = (float)Math.hypot(dx, dz);
                g.pose().pushPose();
                g.pose().translate(px, pz, 0);
                g.pose().mulPose(Axis.ZP.rotationDegrees((float)-Math.toDegrees(Math.atan2(dz, dx))));
                g.fill((int)-half, -3, (int)half, 3, 0x5565ffdc);
                g.fill((int)-half, -1, (int)half, 1, accent);
                g.pose().popPose();
            }
            g.fill((int)px - 2, (int)pz - 2, (int)px + 3, (int)pz + 3, 0xffffffff);
        }
        int panelX = w - 220, panelY = Math.max(52, (h - 156) / 2);
        g.fill(panelX, panelY, w - 16, panelY + 130, 0xe60a1b2b);
        g.renderOutline(panelX, panelY, w - 16 - panelX, 130, 0x8865ffdc);
        g.drawString(f, Component.translatable(curtain ? "breach.smoke.map.curtain" : "breach.smoke.map.dome").getString(),
                panelX + 10, panelY + 10, 0xff65ffdc);
        g.drawWordWrap(f, Component.translatable(curtain ? "breach.smoke.map.wallHint" : "breach.smoke.map.domeHint"),
                panelX + 10, panelY + 26, 180, 0xffc5dbe5);
        g.drawString(f, Component.translatable("breach.smoke.confirm", key(0)).getString(),
                panelX + 10, panelY + 102, accent);
        g.drawString(f, "[Esc] " + Component.translatable("breach.map.close", key(0)).getString(),
                panelX + 10, panelY + 115, 0xff92a9b8);
        g.drawString(f, "X " + worldX + "  Z " + worldZ + (curtain ? "  ∠ " + (int)yaw + "°" : ""),
                (int)mapLeft(), height - 17, 0xffc7ddeb);
    }
}
