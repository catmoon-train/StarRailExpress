/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package net.exmo.sre.loading;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.exmo.sre.loading.texture.ConfigTexture;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * <b>黄铜 HUD</b> 公共绘制（{@code docs/ui_style.md}）：深灰黑底 + 深炭灰卡片 + 1px 暗铜描边 + 明亮黄铜文字。
 * <p>
 * 供资源加载、进世界、多人加入与连接中界面复用同一套配色、面板范式与入场动画。
 * 形状一律走 {@link UiSurface}，本类只管「背景 + 面板 + 这几个页面的排版」。
 */
@Environment(EnvType.CLIENT)
public final class SreUiStyle {

    private SreUiStyle() {}

    // ── 色板（全部转发到 SRETheme，见 docs/ui_unified_style_plan.md §3）──────
    // static final int = SRETheme.X 仍是编译期常量，运行时零开销；
    // 新代码请直接用 SRETheme，这里保留只为不打断「SreUiStyle.GOLD」这类既有调用面。
    public static final int PANEL_BG_TOP = SRETheme.SURFACE_TOP;
    public static final int PANEL_BG_BOTTOM = SRETheme.SURFACE_BOTTOM;
    public static final int SCREEN_BG_TOP = SRETheme.SCREEN_TOP;
    public static final int SCREEN_BG_BOTTOM = SRETheme.SCREEN_BOTTOM;
    public static final int BORDER = SRETheme.BORDER;
    public static final int DECOR = SRETheme.DECOR_LINE;
    public static final int GOLD = SRETheme.GOLD;
    public static final int GOLD_SOFT = SRETheme.GOLD_DIM;
    public static final int TEXT = SRETheme.TEXT;
    public static final int TITLE = SRETheme.TITLE;
    public static final int MUTED = SRETheme.MUTED;
    public static final int BODY = SRETheme.BODY;

    public static final int JOIN_HEADER_H = 32;
    public static final int JOIN_FOOTER_H = 64;
    public static final long ENTER_MS = 380L;

    private static final float VIDEO_FPS = 20.0F;
    private static final FrameAnimationRenderer BACKDROP = new FrameAnimationRenderer(VIDEO_FPS);
    private static boolean backdropTried;
    private static boolean loadingBgRegistered;

    /** 加载页使用的静态背景（config/sre/background.png）。 */
    public static final ResourceLocation LOADING_BG =
            ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, "background.png");

    public static void ensureBackdrop() {
        if (backdropTried) {
            return;
        }
        backdropTried = true;
        BACKDROP.loadFrames();
    }

    public static FrameAnimationRenderer backdrop() {
        ensureBackdrop();
        return BACKDROP;
    }

    public static void registerLoadingBackground() {
        if (loadingBgRegistered) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        mc.getTextureManager().register(LOADING_BG, new ConfigTexture(LOADING_BG));
        loadingBgRegistered = true;
    }

    public static float enterT(long openedAtMillis) {
        if (openedAtMillis < 0L) {
            return 1.0F;
        }
        return LoadingFx.easeOutCubic((Util.getMillis() - openedAtMillis) / (float) ENTER_MS);
    }

    // ── 全屏背景 ──────────────────────────────────────────────────────

    /**
     * 列车视频（无帧则深棕渐变）+ 暗金遮罩 + 金色微粒 + 暗角。
     */
    public static void renderMenuBackdrop(GuiGraphics g, int w, int h, float delta, float alpha) {
        renderBackdrop(g, w, h, delta, alpha, true);
    }

    /** 加载界面背景：只铺静态 background.png，不用列车动态帧。 */
    public static void renderLoadingBackdrop(GuiGraphics g, int w, int h, float delta, float alpha) {
        registerLoadingBackground();
        g.fill(0, 0, w, h, SRETheme.BLACK);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1.0F, 1.0F, 1.0F, LoadingFx.clamp01(alpha));
        g.blit(LOADING_BG, 0, 0, 0, 0, w, h, w, h);
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        LoadingFx.drawVignette(g, w, h, alpha);
    }

    /** 实时进服渐显背景：随 alpha 淡出以透出原版渲染的三维实景世界。 */
    public static void renderLoadingBackdropTranslucent(GuiGraphics g, int w, int h, float delta, float alpha) {
        float clamped = LoadingFx.clamp01(alpha);
        if (clamped <= 0.004F) {
            return;
        }
        registerLoadingBackground();
        g.fill(0, 0, w, h, LoadingFx.withAlpha(0x090806, clamped));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1.0F, 1.0F, 1.0F, clamped * 0.92F);
        g.blit(LOADING_BG, 0, 0, 0, 0, w, h, w, h);
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        LoadingFx.drawVignette(g, w, h, clamped);
    }

    private static void renderBackdrop(GuiGraphics g, int w, int h, float delta, float alpha, boolean goldDust) {
        ensureBackdrop();
        g.fill(0, 0, w, h, SRETheme.BLACK);
        if (!SREClientConfig.instance().disableTitleScreenVideoBackground && BACKDROP.hasFrames()) {
            BACKDROP.render(g, w, h, delta, alpha);
        } else {
            g.fillGradient(0, 0, w, h,
                    LoadingFx.lerpArgb(alpha, SRETheme.TRANSPARENT, SCREEN_BG_TOP),
                    LoadingFx.lerpArgb(alpha, SRETheme.TRANSPARENT, SCREEN_BG_BOTTOM));
        }
        g.fillGradient(0, 0, w, h,
                LoadingFx.withAlpha(0x000000, 0.20F * alpha),
                LoadingFx.withAlpha(0x000010, 0.53F * alpha));
        g.fillGradient(0, h / 4, w, h, SRETheme.withAlpha(SRETheme.SURFACE_TOP, 0),
                LoadingFx.withAlpha(SRETheme.BORDER & 0xFFFFFF, 0.13F * alpha));
        if (goldDust) {
            drawGoldDust(g, w, h, alpha);
        }
        LoadingFx.drawVignette(g, w, h, alpha);
    }

    public static void drawGoldDust(GuiGraphics g, int w, int h, float alpha) {
        if (alpha <= 0.02F) {
            return;
        }
        long time = Util.getMillis();
        int count = 16;
        for (int i = 0; i < count; i++) {
            float x = (time * 0.012F * (1 + i % 3) + i * 67.0F) % (w + 20) - 10;
            float y = h / 2.0F + (float) Math.sin(time * 0.0007 + i * 1.7) * (h * 0.42F);
            float twinkle = 0.5F + 0.5F * (float) Math.sin(time * 0.0011 + i * 2.3);
            int a = Mth.clamp((int) ((12 + 38 * twinkle) * alpha), 0, 255);
            g.fill((int) x, (int) y, (int) x + 2, (int) y + 2, (a << 24) | (SRETheme.GOLD & 0xFFFFFF));
        }
    }

    // ── 面板（ui_style.md §3）──────────────────────────────────────────

    /**
     * 面板：纯色底 + 1px 圆角暗铜描边（扁平，无渐变 / 无装饰线），按 {@code alpha} 淡入。
     */
    public static void drawPanel(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        if (w <= 0 || h <= 0 || alpha <= 0.01F) {
            return;
        }
        int fill = LoadingFx.lerpArgb(alpha, SRETheme.withAlpha(SRETheme.SURFACE_TOP, 0), PANEL_BG_TOP);
        int border = LoadingFx.lerpArgb(alpha, SRETheme.withAlpha(SRETheme.BORDER, 0), BORDER);
        UiSurface.card(g, x, y, w, h, fill, border);
    }

    public static void drawTitleUnderline(GuiGraphics g, int cx, int y, int halfWidth, float alpha) {
        int pulseA = (int) ((0.55F + 0.25F * (float) Math.sin(Util.getMillis() / 360.0)) * alpha * 255.0F);
        int color = (Mth.clamp(pulseA, 0, 255) << 24) | (SRETheme.GOLD & 0xFFFFFF);
        g.fill(cx - halfWidth, y, cx + halfWidth, y + 1, color);
    }

    // ── 多人加入页 ────────────────────────────────────────────────────

    public static void renderJoinBackground(GuiGraphics g, int w, int h, float delta, float enter) {
        renderMenuBackdrop(g, w, h, delta, 1.0F);
        int listTop = JOIN_HEADER_H;
        int listH = h - JOIN_FOOTER_H - JOIN_HEADER_H;
        float listAlpha = Mth.clamp((enter - 0.08F) / 0.72F, 0.0F, 1.0F);
        float footerAlpha = Mth.clamp((enter - 0.16F) / 0.72F, 0.0F, 1.0F);
        int listSlide = (int) ((1.0F - listAlpha) * 10.0F);
        int footerSlide = (int) ((1.0F - footerAlpha) * 16.0F);
        drawPanel(g, 0, listTop + listSlide, w, listH, listAlpha);
        int footerW = Math.min(w - 16, 320);
        int footerX = (w - footerW) / 2;
        drawPanel(g, footerX, h - JOIN_FOOTER_H + 4 + footerSlide, footerW, JOIN_FOOTER_H - 8, footerAlpha);
    }

    public static void drawJoinHeader(GuiGraphics g, Font font, int w, float enter) {
        float headerAlpha = Mth.clamp(enter / 0.85F, 0.0F, 1.0F);
        int slide = (int) ((1.0F - headerAlpha) * -12.0F);
        g.pose().pushPose();
        g.pose().translate(0.0F, slide, 0.0F);
        Component title = Component.translatable("screen.sre.join.title").withStyle(ChatFormatting.BOLD);
        Component sub = Component.translatable("screen.sre.join.subtitle");
        int titleY = 6;
        g.drawString(font, title, (w - font.width(title)) / 2, titleY,
                LoadingFx.withAlpha(SRETheme.TITLE, headerAlpha), true);
        g.drawString(font, sub, (w - font.width(sub)) / 2, titleY + 12,
                LoadingFx.withAlpha(SRETheme.MUTED, headerAlpha * 0.95F), true);
        drawTitleUnderline(g, w / 2, JOIN_HEADER_H - 3, Math.min(90, w / 5), headerAlpha);
        g.pose().popPose();
    }

    // ── 连接中 ────────────────────────────────────────────────────────

    public static void renderConnectBackground(GuiGraphics g, int w, int h, float delta, float enter) {
        renderMenuBackdrop(g, w, h, delta, 1.0F);
        int panelW = Math.min(420, (int) (w * 0.72F));
        int panelH = 118;
        int x = (w - panelW) / 2;
        int y = h / 2 - 86 + (int) ((1.0F - enter) * 14.0F);
        drawPanel(g, x, y, panelW, panelH, enter);

        int half = Math.min(panelW / 2 - 24, 160);
        int cx = w / 2;
        int railY = y + panelH - 22;
        float phase = (Util.getMillis() % 2600L) / 2600.0F;
        LoadingFx.drawComet(g, cx - half, cx + half, railY, phase, enter);
    }

    public static void drawConnectStatus(GuiGraphics g, Font font, int w, int h, Component status, float enter) {
        float pulse = 0.70F + 0.30F * (float) Math.sin(Util.getMillis() / 180.0);
        Component title = Component.translatable("screen.sre.connect.title").withStyle(ChatFormatting.BOLD);
        int titleY = h / 2 - 72 + (int) ((1.0F - enter) * -8.0F);
        g.drawString(font, title, (w - font.width(title)) / 2, titleY,
                LoadingFx.withAlpha(SRETheme.TITLE, enter), true);
        drawTitleUnderline(g, w / 2, titleY + 12, 36, enter);
        g.drawString(font, status, (w - font.width(status)) / 2, h / 2 - 44,
                LoadingFx.withAlpha(SRETheme.TEXT, enter * pulse), true);
        Component hint = Component.translatable("screen.sre.connect.hint");
        g.drawString(font, hint, (w - font.width(hint)) / 2, h / 2 - 28,
                LoadingFx.withAlpha(SRETheme.MUTED, enter * 0.9F), true);
    }

    public static net.minecraft.client.gui.components.Button createConnectCancelButton(
            Component message, int x, int y, int w, int h,
            net.minecraft.client.gui.components.Button.OnPress onPress) {
        return new net.minecraft.client.gui.components.Button(
                x, y, w, h, message, onPress, java.util.function.Supplier::get) {
            private float hoverAnim = 0.0F;

            @Override
            protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
                float target = (this.isHoveredOrFocused() && this.active) ? 1.0F : 0.0F;
                this.hoverAnim += (target - this.hoverAnim) * Math.min(1.0F, delta * 0.35F);

                int top = blend(SRETheme.SURFACE_TOP, SRETheme.GOLD_DIM, 0.08F + 0.16F * this.hoverAnim);
                int bot = blend(SRETheme.SURFACE_TOP_SOFT, SRETheme.GOLD_DIM, 0.04F + 0.12F * this.hoverAnim);
                g.fillGradient(this.getX(), this.getY(), this.getX() + this.getWidth(), this.getY() + this.getHeight(), top, bot);

                int border = blend(SRETheme.BORDER, SRETheme.GOLD, 0.25F + 0.75F * this.hoverAnim);
                g.renderOutline(this.getX(), this.getY(), this.getWidth(), this.getHeight(), border);

                int textColor = blend(SRETheme.TEXT, SRETheme.GOLD, 0.35F * this.hoverAnim);
                Font font = net.minecraft.client.Minecraft.getInstance().font;
                g.drawCenteredString(font, this.getMessage(),
                        this.getX() + this.getWidth() / 2,
                        this.getY() + (this.getHeight() - 8) / 2,
                        textColor);
            }
        };
    }

    public static int blend(int c1, int c2, float t) {
        return LoadingFx.lerpArgb(t, c1, c2);
    }
}
