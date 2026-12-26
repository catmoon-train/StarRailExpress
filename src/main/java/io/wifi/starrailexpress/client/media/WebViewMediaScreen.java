package io.wifi.starrailexpress.client.media;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 通用媒体浮层界面：支持在任意 Screen 上叠加播放 B 站视频、远程图片或网页。 */
public final class WebViewMediaScreen extends Screen {
    private enum ContentMode {
        BILIBILI,
        IMAGE,
        URL
    }

    private record ToolbarBtn(int x, int y, int w, int h, Component label, Runnable action) {
        boolean hit(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private static final int TOOLBAR_H = 26;
    private static final int FRAME_PAD = 4;

    private final Screen parent;
    private final ContentMode contentMode;
    private final String titleText;
    private final String targetUrl;
    private final WebView2Panel webViewPanel = new WebView2Panel();
    private final List<ToolbarBtn> toolbarButtons = new ArrayList<>();

    private BilibiliMedia.BilibiliRef bilibiliRef;
    private boolean preferWebView;
    private boolean resolvingShortLink;
    private int frameX, frameY, frameW, frameH;
    private int contentX, contentY, contentW, contentH;

    private WebViewMediaScreen(Screen parent, ContentMode contentMode, String titleText,
                               String targetUrl, BilibiliMedia.BilibiliRef bilibiliRef, boolean preferWebView) {
        super(Component.literal(titleText == null || titleText.isBlank() ? "Media" : titleText));
        this.parent = parent;
        this.contentMode = contentMode;
        this.titleText = titleText == null ? "" : titleText;
        this.targetUrl = targetUrl == null ? "" : targetUrl;
        this.bilibiliRef = bilibiliRef;
        this.preferWebView = preferWebView;
        this.webViewPanel.setOnEscape(this::onClose);
    }

    public static void openBilibili(Screen parent, BilibiliMedia.BilibiliRef ref, String title) {
        if (ref == null) {
            return;
        }
        String label = (title == null || title.isBlank()) ? ref.displayId() : title;
        Minecraft.getInstance().setScreen(
                new WebViewMediaScreen(parent, ContentMode.BILIBILI, label, ref.watchUrl(), ref, true));
    }

    public static void openRemoteImage(Screen parent, String url, String title, boolean preferWebView) {
        if (MediaUrlSafety.normalizeHttpUrl(url).isEmpty()) {
            return;
        }
        Minecraft.getInstance().setScreen(
                new WebViewMediaScreen(parent, ContentMode.IMAGE, title == null ? "" : title, url, null, preferWebView));
    }

    public static void openUrl(Screen parent, String url, String title) {
        if (MediaUrlSafety.normalizeHttpUrl(url).isEmpty()) {
            return;
        }
        Minecraft.getInstance().setScreen(
                new WebViewMediaScreen(parent, ContentMode.URL, title == null ? url : title, url, null, true));
    }

    @Override
    protected void init() {
        computeBounds();
        if (contentMode == ContentMode.BILIBILI) {
            if (bilibiliRef != null && bilibiliRef.shortLink()) {
                resolvingShortLink = true;
                BilibiliMedia.resolveEmbedUrlAsync(bilibiliRef).thenAccept(resolved -> {
                    Minecraft mc = Minecraft.getInstance();
                    mc.execute(() -> {
                        resolvingShortLink = false;
                        if (mc.screen != this) {
                            return;
                        }
                        if (resolved.isPresent()) {
                            bilibiliRef = resolved.get();
                            webViewPanel.openBilibili(bilibiliRef);
                        }
                    });
                });
            } else {
                webViewPanel.openBilibili(bilibiliRef);
            }
        } else if (contentMode == ContentMode.URL) {
            webViewPanel.openUrl(targetUrl);
        } else if (contentMode == ContentMode.IMAGE && preferWebView) {
            openImageInWebView();
        }
    }

    private void openImageInWebView() {
        String safe = MediaUrlSafety.escapeHtml(targetUrl);
        String html = "<!doctype html><html><head><meta charset='utf-8'>"
                + "<meta name='referrer' content='no-referrer'>"
                + "<style>html,body{margin:0;padding:0;width:100%;height:100%;background:#111;display:flex;align-items:center;justify-content:center;overflow:hidden;}"
                + "img{max-width:100%;max-height:100%;object-fit:contain;}</style></head>"
                + "<body><img src='" + safe + "' alt=''></body></html>";
        webViewPanel.openHtml(html, targetUrl);
    }

    private void computeBounds() {
        int maxW = Math.max(220, (int) (width * 0.84f));
        int maxContentH = Math.max(120, (int) (height * 0.80f) - TOOLBAR_H - FRAME_PAD * 2);
        int cw = maxW - FRAME_PAD * 2;
        int ch = cw * 9 / 16;
        if (ch > maxContentH) {
            ch = maxContentH;
            cw = Math.max(180, ch * 16 / 9);
        }
        frameW = cw + FRAME_PAD * 2;
        frameH = ch + TOOLBAR_H + FRAME_PAD * 2;
        frameX = (width - frameW) / 2;
        frameY = (height - frameH) / 2;
        contentX = frameX + FRAME_PAD;
        contentY = frameY + TOOLBAR_H + FRAME_PAD;
        contentW = cw;
        contentH = ch;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        computeBounds();
        g.fill(0, 0, width, height, 0xCC0A0908);

        g.fill(frameX, frameY, frameX + frameW, frameY + frameH, 0xF0171310);
        g.renderOutline(frameX, frameY, frameW, frameH, SRETheme.GOLD);
        g.fill(frameX + 1, frameY + TOOLBAR_H, frameX + frameW - 1, frameY + TOOLBAR_H + 1, SRETheme.BORDER);

        buildToolbarButtons();

        int titleMaxW = toolbarButtons.isEmpty()
                ? frameW - 16
                : Math.max(40, toolbarButtons.get(toolbarButtons.size() - 1).x() - frameX - 12);
        String header = buildHeaderTitle();
        g.drawString(font, font.plainSubstrByWidth(header, titleMaxW),
                frameX + 8, frameY + (TOOLBAR_H - font.lineHeight) / 2, 0xFFF0E6D2, false);

        for (ToolbarBtn btn : toolbarButtons) {
            boolean hovered = btn.hit(mouseX, mouseY);
            g.fill(btn.x(), btn.y(), btn.x() + btn.w(), btn.y() + btn.h(),
                    hovered ? 0xFF4A3A20 : 0xFF282018);
            g.renderOutline(btn.x(), btn.y(), btn.w(), btn.h(),
                    hovered ? SRETheme.GOLD : SRETheme.BORDER);
            g.drawCenteredString(font, btn.label(), btn.x() + btn.w() / 2,
                    btn.y() + (btn.h() - font.lineHeight) / 2,
                    hovered ? SRETheme.TEXT : 0xFFE4C982);
        }

        if (contentMode == ContentMode.IMAGE) {
            renderImageContent(g, mouseX, mouseY);
        } else if (contentMode == ContentMode.BILIBILI && resolvingShortLink) {
            g.fill(contentX, contentY, contentX + contentW, contentY + contentH, 0xFF12100E);
            g.renderOutline(contentX, contentY, contentW, contentH, SRETheme.BORDER);
            g.drawCenteredString(font, Component.translatable("screen.sre.media.bilibili.resolving"),
                    contentX + contentW / 2, contentY + contentH / 2 - font.lineHeight / 2, 0xFFE4DDD0);
        } else {
            webViewPanel.render(g, font, contentX, contentY, contentW, contentH, mouseX, mouseY);
        }
    }

    private void renderImageContent(GuiGraphics g, int mouseX, int mouseY) {
        RemoteImageCache.Entry entry = RemoteImageCache.getOrFetch(targetUrl);
        if (!preferWebView && entry.state() == RemoteImageCache.State.UNSUPPORTED_FORMAT) {
            preferWebView = true;
            openImageInWebView();
        }
        if (preferWebView) {
            webViewPanel.render(g, font, contentX, contentY, contentW, contentH, mouseX, mouseY);
            return;
        }
        webViewPanel.close();
        g.fill(contentX, contentY, contentX + contentW, contentY + contentH, 0xFF12100E);
        g.renderOutline(contentX, contentY, contentW, contentH, SRETheme.BORDER);
        if (entry.state() == RemoteImageCache.State.READY && entry.textureId() != null && entry.width() > 0 && entry.height() > 0) {
            float scale = Math.min((float) (contentW - 8) / entry.width(), (float) (contentH - 8) / entry.height());
            int dw = Math.max(1, Math.round(entry.width() * scale));
            int dh = Math.max(1, Math.round(entry.height() * scale));
            int dx = contentX + (contentW - dw) / 2;
            int dy = contentY + (contentH - dh) / 2;
            g.blit(entry.textureId(), dx, dy, dw, dh, 0f, 0f, entry.width(), entry.height(), entry.width(), entry.height());
        } else if (entry.state() == RemoteImageCache.State.LOADING) {
            g.drawCenteredString(font, Component.translatable("screen.sre.media.image.loading"),
                    contentX + contentW / 2, contentY + contentH / 2 - font.lineHeight / 2, 0xFFE4DDD0);
        } else {
            g.drawCenteredString(font, Component.translatable("screen.sre.media.image.failed"),
                    contentX + contentW / 2, contentY + contentH / 2 - font.lineHeight / 2, 0xFFFF927E);
        }
    }

    private void buildToolbarButtons() {
        toolbarButtons.clear();
        int btnY = frameY + 4;
        int btnH = TOOLBAR_H - 8;
        int rightCursor = frameX + frameW - 6;

        rightCursor = pushButton(rightCursor, btnY, btnH,
                Component.translatable("screen.sre.media.btn.close"), this::onClose);
        rightCursor = pushButton(rightCursor, btnY, btnH,
                Component.translatable("screen.sre.media.btn.browser"), this::openExternalBrowser);
        rightCursor = pushButton(rightCursor, btnY, btnH,
                Component.translatable("screen.sre.media.btn.reload"), this::handleReload);

        if (contentMode == ContentMode.IMAGE) {
            Component toggleLabel = Component.translatable(
                    preferWebView ? "screen.sre.media.btn.native" : "screen.sre.media.btn.webview");
            rightCursor = pushButton(rightCursor, btnY, btnH, toggleLabel, () -> {
                preferWebView = !preferWebView;
                if (preferWebView) {
                    openImageInWebView();
                } else {
                    webViewPanel.close();
                }
            });
        }

        boolean usingWebView = contentMode != ContentMode.IMAGE || preferWebView;
        if (usingWebView && WebView2Host.isSupported() && Minecraft.getInstance().getWindow().isFullscreen()) {
            pushButton(rightCursor, btnY, btnH,
                    Component.translatable("screen.sre.media.btn.windowed"),
                    () -> Minecraft.getInstance().getWindow().toggleFullScreen());
        }
    }

    private int pushButton(int rightCursor, int y, int h, Component label, Runnable action) {
        int w = Math.max(36, font.width(label) + 12);
        int x = rightCursor - w;
        toolbarButtons.add(new ToolbarBtn(x, y, w, h, label, action));
        return x - 4;
    }

    private void handleReload() {
        if (contentMode == ContentMode.IMAGE && !preferWebView) {
            RemoteImageCache.retry(targetUrl);
        } else {
            webViewPanel.reload();
        }
    }

    private void openExternalBrowser() {
        String raw = externalUrl();
        Optional<URI> safe = MediaUrlSafety.normalizeHttpUrl(raw);
        safe.ifPresent(uri -> Util.getPlatform().openUri(uri));
    }

    private String externalUrl() {
        if (contentMode == ContentMode.BILIBILI && bilibiliRef != null) {
            return bilibiliRef.watchUrl();
        }
        return targetUrl;
    }

    private String buildHeaderTitle() {
        if (contentMode == ContentMode.BILIBILI && bilibiliRef != null) {
            String badge = "Bilibili · " + bilibiliRef.displayId();
            return titleText.isBlank() || titleText.equals(bilibiliRef.displayId())
                    ? badge : badge + " — " + titleText;
        }
        return titleText.isBlank() ? targetUrl : titleText;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            for (ToolbarBtn btn : toolbarButtons) {
                if (btn.hit(mx, my)) {
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                    btn.action().run();
                    return true;
                }
            }
            if (mx < frameX || mx >= frameX + frameW || my < frameY || my >= frameY + frameH) {
                onClose();
                return true;
            }
        }
        if (button == 1) {
            onClose();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean isPauseScreen() {
        return parent != null && parent.isPauseScreen();
    }

    @Override
    public void onClose() {
        webViewPanel.close();
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void removed() {
        webViewPanel.close();
        super.removed();
    }
}
