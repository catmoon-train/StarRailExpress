package io.wifi.starrailexpress.client.media;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 可嵌入任意 SRE Screen 的 WebView2 视图面板，自动处理全屏与运行时缺失回退。 */
public final class WebView2Panel {
    private enum Mode {
        NONE,
        URL,
        HTML
    }

    private Mode mode = Mode.NONE;
    private String content = "";
    private String externalUrl = "";
    private Runnable onEscape;
    private boolean pushedToHost;
    private boolean fullscreenBlocked;

    public void setOnEscape(Runnable onEscape) {
        this.onEscape = onEscape;
    }

    public String getExternalUrl() {
        return externalUrl;
    }

    public boolean isFullscreenBlocked() {
        return fullscreenBlocked;
    }

    public boolean isRuntimeUnavailable() {
        return !WebView2Host.isSupported();
    }

    public void openUrl(String url) {
        this.mode = Mode.URL;
        this.content = url == null ? "about:blank" : url;
        this.externalUrl = url == null ? "" : url;
        this.pushedToHost = false;
    }

    public void openHtml(String html, String externalUrl) {
        this.mode = Mode.HTML;
        this.content = html == null ? "" : html;
        this.externalUrl = externalUrl == null ? "" : externalUrl;
        this.pushedToHost = false;
    }

    public void openBilibili(BilibiliMedia.BilibiliRef ref) {
        if (ref == null) {
            return;
        }
        openUrl(ref.embedUrl());
        this.externalUrl = ref.watchUrl();
    }

    public void reload() {
        if (mode == Mode.NONE) {
            return;
        }
        if (pushedToHost) {
            WebView2Host.reload();
        }
    }

    public void render(GuiGraphics g, Font font, int guiX, int guiY, int guiW, int guiH, int mouseX, int mouseY) {
        g.fill(guiX, guiY, guiX + guiW, guiY + guiH, 0xFF12100E);
        g.renderOutline(guiX, guiY, guiW, guiH, SRETheme.BORDER);

        if (isRuntimeUnavailable()) {
            fullscreenBlocked = false;
            drawCenteredNotice(g, font, guiX, guiY, guiW, guiH,
                    Component.translatable("screen.sre.media.webview.unavailable"));
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow().isFullscreen()) {
            if (!fullscreenBlocked) {
                fullscreenBlocked = true;
                pushedToHost = false;
                WebView2Host.hide();
            }
            drawCenteredNotice(g, font, guiX, guiY, guiW, guiH,
                    Component.translatable("screen.sre.media.webview.fullscreen_hint"));
            return;
        }
        fullscreenBlocked = false;

        if (mode == Mode.NONE) {
            return;
        }

        double scale = mc.getWindow().getGuiScale();
        int px = (int) Math.round(guiX * scale);
        int py = (int) Math.round(guiY * scale);
        int pw = Math.max(1, (int) Math.round(guiW * scale));
        int ph = Math.max(1, (int) Math.round(guiH * scale));
        long ownerHwnd = WebView2Host.currentMinecraftHwnd();

        if (!pushedToHost) {
            pushedToHost = true;
            if (mode == Mode.URL) {
                WebView2Host.showUrl(ownerHwnd, content, px, py, pw, ph, onEscape);
            } else {
                WebView2Host.showHtml(ownerHwnd, content, px, py, pw, ph, onEscape);
            }
        } else {
            WebView2Host.updateBounds(ownerHwnd, px, py, pw, ph);
        }

        WebView2Host.Status status = WebView2Host.status();
        if (status.state() == WebView2Host.State.INITIALIZING || status.state() == WebView2Host.State.IDLE) {
            drawCenteredNotice(g, font, guiX, guiY, guiW, guiH,
                    Component.translatable("screen.sre.media.webview.loading"));
        } else if (status.state() == WebView2Host.State.ERROR) {
            drawCenteredNotice(g, font, guiX, guiY, guiW, guiH,
                    Component.translatable("screen.sre.media.webview.unavailable"));
        }
    }

    public void close() {
        if (mode == Mode.NONE && !pushedToHost && !fullscreenBlocked) {
            return;
        }
        pushedToHost = false;
        fullscreenBlocked = false;
        mode = Mode.NONE;
        WebView2Host.hide();
    }

    private static void drawCenteredNotice(GuiGraphics g, Font font, int x, int y, int w, int h, Component message) {
        var lines = font.split(message, Math.max(80, w - 32));
        int totalH = lines.size() * (font.lineHeight + 3);
        int curY = y + Math.max(8, (h - totalH) / 2);
        for (var line : lines) {
            g.drawCenteredString(font, line, x + w / 2, curY, 0xFFE4DDD0);
            curY += font.lineHeight + 3;
        }
    }
}
