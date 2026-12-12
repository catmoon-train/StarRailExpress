package io.wifi.starrailexpress.settlement.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.settlement.SettlementSnapshot;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.utils.RoleUtils;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** GameRenderer 尾部唯一绘制点；漫画分镜不依赖可被取消的普通 HUD。 */
public final class SettlementOverlay {
    private static final int INK = 0xFF090B10, PAPER = 0xFFF0E6D2, SURFACE = 0xFF10141E,
            RED = 0xFFB92140, MUTED = 0xFF96A0B0, GOLD = 0xFFC89B4B;
    private static final SettlementNameplateLayout nameplates = new SettlementNameplateLayout();
    static void clear() { nameplates.clear(); }
    private SettlementOverlay() { }

    /** 聊天栏不应让回放黑屏；其它界面仍然遮黑。 */
    private static boolean screenAllowed(Minecraft mc) {
        return mc.screen == null || mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen;
    }

    public static void render(float partialTick) {
        if (!SettlementClient.isActive()) return;
        // 世界已重建完成：彻底放下叠层，画面交还原版（HUD 也已在 STOP 后交还）。
        if (SettlementClient.isFinished() && SettlementClient.isWorldReady()) return;
        Minecraft mc = Minecraft.getInstance();
        // 后处理及 HUD 共用状态保护，防止污染 Iris、原版后处理或下帧的 GUI。
        try (SettlementRenderState ignored = new SettlementRenderState()) {
            mc.getMainRenderTarget().bindWrite(true);
            RenderSystem.depthMask(false);
            if (!SettlementClient.isBlack() && screenAllowed(mc) && mc.getOverlay() == null)
                SettlementPostEffect.render(partialTick);
            mc.getMainRenderTarget().bindWrite(true);
            // 先提交残留世界/后处理批次并清空深度缓冲，防止 RenderType.text() 被残留深度剔除。
            mc.renderBuffers().bufferSource().endBatch();
            RenderSystem.disableScissor();
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthMask(true);
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
            RenderSystem.depthMask(false);

            int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
            RenderSystem.backupProjectionMatrix();
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, w, h, 0, 1000, 21000),
                    com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z);
            RenderSystem.getModelViewStack().pushMatrix();
            RenderSystem.getModelViewStack().identity().translate(0, 0, -11000);
            RenderSystem.applyModelViewMatrix();
            try {
                RenderSystem.disableDepthTest();
                RenderSystem.depthMask(false);
                RenderSystem.disableScissor();
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderColor(1, 1, 1, 1);
                GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
                if (!screenAllowed(mc) || mc.getOverlay() != null || SettlementClient.isBlack()) {
                    g.fill(0, 0, w, h, 0xFF000000);
                } else {
                    draw(g, w, h, partialTick);
                }
                g.flush();
            } finally {
                RenderSystem.getModelViewStack().popMatrix();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.restoreProjectionMatrix();
            }
        }
    }

    private static void draw(GuiGraphics g, int w, int h, float partial) {
        if (SettlementClient.isFinished() || SettlementClient.isVacated()) { g.fill(0, 0, w, h, 0xFF000000); return; }
        var snapshot = SettlementClient.snapshot();
        if (snapshot == null) { g.fill(0, 0, w, h, 0xFF000000); return; }
        var frame = SettlementClient.presentation(partial);
        var layout = SettlementClient.layout(partial);
        double time = frame.time();
        float ui = layout.ui();
        int edge = Math.max(3, Math.round(4 * ui)), margin = Math.round(22 * ui);
        boolean poster = time < SettlementPresentation.POSTER_TICKS;
        var feature = SettlementClient.comicFeature();
        var activeTpl = SettlementClient.activeTemplate(partial);
        float climax = (float) SettlementClient.climaxStrength(partial);

        if (!poster) {
            int headerBottom = Math.round(30 * ui);
            g.fill(0, 0, w, edge, SURFACE);
            g.fill(0, h - edge, w, h, SURFACE);
            g.fill(0, edge, edge, h - edge, SURFACE);
            g.fill(w - edge, edge, w, h - edge, SURFACE);
            g.renderOutline(edge, edge, w - edge * 2, h - edge * 2, GOLD);
            g.fill(edge + 1, edge + 1, w - edge - 1, headerBottom, SURFACE);
            text(g, Component.translatable("settlement.starrailexpress.comic.running"), margin, Math.round(7 * ui),
                    w - margin * 2, .68f * ui, MUTED, false);
            Component chapter = Component.translatable(frame.closing()
                    ? "settlement.starrailexpress.comic.next"
                    : "settlement.starrailexpress.comic.issue");
            text(g, chapter, w - Math.round(150 * ui) - margin, Math.round(7 * ui),
                    Math.round(150 * ui), .68f * ui, PAPER, true);
            g.fill(margin, headerBottom, w - margin, headerBottom + 1, 0x55C89B4B);
            if (!frame.closing() && time >= SettlementSnapshot.INTRO_TICKS && !feature.beats().isEmpty()) {
                drawComicStripRibbon(g, w, margin, Math.round(17 * ui), feature, activeTpl, climax, ui);
            }
        }

        float speedBoost = Math.max((float) frame.impact(), climax * .72f);
        int speedColor = climax > .05f ? (0xFF000000 | activeTpl.accentRgb) : PAPER;
        speedLines(g, w, h, speedBoost, ui, speedColor);

        if (!poster && time < SettlementSnapshot.INTRO_TICKS) {
            float fade = envelope(time - SettlementPresentation.POSTER_TICKS - 14, 0, 14, 179, 23);
            int pw = Math.min(w - margin * 2, Math.round(370 * ui)), x = (w - pw) / 2;
            text(g, Component.translatable("settlement.starrailexpress.comic.chapter"), x, Math.round(33 * ui),
                    pw, .65f * ui, tint(PAPER, fade * .75f), true);
            String titleStr = SettlementClient.title().getString();
            if (titleStr.isBlank()) titleStr = Component.translatable("settlement.starrailexpress.comic.chapter").getString();
            text(g, Component.literal(titleStr).withStyle(ChatFormatting.BOLD), x,
                    Math.round(45 * ui), pw, 1.55f * ui, tint(PAPER, fade), true);
        }

        if (poster) g.fill(0, 0, w, h, INK);
        if (!poster && !frame.closing() && time >= SettlementSnapshot.INTRO_TICKS) {
            drawComicPanelOverlay(g, layout, time, feature, activeTpl, climax, ui);
        }
        if (!frame.closing() && time >= SettlementSnapshot.INTRO_TICKS && SettlementClient.eventIndex() >= 0) {
            drawCaption(g, layout, time, activeTpl);
        }
        if (time >= SettlementPresentation.ENTRANCE_END + 8 && !frame.closing() && frame.hero() < .02) {
            drawIdentities(g, layout, frame);
        }

        if (!poster && time >= SettlementSnapshot.SKIP_AFTER_TICKS && !frame.closing()) {
            int pw = Math.round(155 * ui), x = w - margin - pw, y = h - Math.round(16 * ui);
            g.fill(x - 4, y - 3, w - margin + 4, y + Math.round(10 * ui), tint(SURFACE, .87f));
            text(g, Component.translatable("settlement.starrailexpress.hud.skip"), x, y, pw, .72f * ui, MUTED, true);
            float held = Math.min(1, SettlementClient.holdTicks() / (float) SettlementSnapshot.HOLD_TICKS);
            if (held > 0) g.fill(x, y + Math.round(10 * ui), x + Math.round(pw * held), y + Math.round(12 * ui), RED);
        }
        if (!poster) shutters(g, w, h, time, snapshot.durationTicks());
        if (poster) drawMvp(g, layout, (float) frame.hero(), time + 202, feature);

        if (frame.closing()) {
            float fade = envelope(time, snapshot.durationTicks() - 58, 18, snapshot.durationTicks() - 22, 22);
            int pw = Math.min(w - margin * 2, Math.round(264 * ui)), ph = Math.round(72 * ui),
                    x = (w - pw) / 2, y = (h - ph) / 2;
            paperPanel(g, x, y, pw, ph, fade, ui);
            text(g, Component.translatable("settlement.starrailexpress.hud.curtain_call").withStyle(ChatFormatting.BOLD),
                    x + 10, y + Math.round(17 * ui), pw - 20, 1.55f * ui, tint(PAPER, fade), true);
            text(g, Component.translatable("settlement.starrailexpress.comic.next"),
                    x + 10, y + Math.round(45 * ui), pw - 20, .8f * ui, tint(MUTED, fade), true);
        }
        float black = (float) Math.max(1 - SettlementClient.smooth(time / 28),
                SettlementClient.smooth((time - snapshot.durationTicks() + 20) / 20));
        if (black > 0) g.fill(0, 0, w, h, tint(0xFF000000, black));
    }

    private static void drawMvp(GuiGraphics g, SettlementPresentation.Layout layout, float fade, double time,
                                SettlementComic.ComicFeature feature) {
        var mvp = SettlementClient.byId.get(SettlementClient.snapshot().mvp());
        if (mvp == null || fade < .01f) return;
        int w = layout.width(), h = layout.height(), edge = Math.max(4, Math.round(5 * layout.ui()));
        float ui = layout.ui();
        var poster = SettlementPresentation.heroLayout(w, h);
        var primary = feature.primary();
        double local = Math.max(0, time - 202);
        withScissor(g, edge, edge, w - edge, h - edge, () -> {
            g.fill(edge, edge, w - edge, h - edge, tint(0xFF0B1322, fade));
            g.fillGradient(edge, edge, w - edge, h - edge, tint(0xFF091224, fade), tint(0xFF152846, fade));
            int top = (int) (h * .145), bottom = (int) (h * .91);
            g.fill(edge, top, w - edge, bottom, tint(0xFF9E1B37, fade));
            g.fillGradient(edge, top, w - edge, bottom, tint(0x004D0F22, 0), tint(0xFF4B1024, fade * .62f));
            // 疾驰星轨流光束横穿海报背板
            drawPosterStarStreaks(g, edge, top, w - edge, bottom, local, fade, ui, primary.accentRgb);

            // 巨幅半透明 MVP 水印底字
            text(g, Component.literal("M V P").withStyle(ChatFormatting.BOLD),
                    Math.round(w * .44f), Math.round(h * .22f), Math.round(w * .52f),
                    5.4f * ui, tint(PAPER, fade * .08f), false);

            text(g, Component.translatable("settlement.starrailexpress.hero.banner"), Math.round(w * .055f), Math.round(h * .175f),
                    Math.round(w * .72f), .82f * ui, tint(PAPER, fade * .85f), false);
            int step = Math.max(8, Math.round(11 * ui));
            for (int y = top + step * 3; y < bottom; y += step)
                for (int x = w / 2; x < w - edge; x += step)
                    if ((x / step + y / step) % 3 == 0) g.fill(x, y, x + 1, y + 1, tint(PAPER, fade * .14f));
            g.fill(Math.round(w * .055f), top - 2, Math.round(w * .31f), top, tint(GOLD, fade));
            text(g, Component.translatable("settlement.starrailexpress.comic.running"), Math.round(w * .055f), Math.round(h * .066f),
                    Math.round(w * .55f), .82f * ui, tint(PAPER, fade * .82f), false);

            // 右上角决胜招式模板印章
            int badgeW = Math.min(Math.round(150 * ui), Math.round(w * .30f));
            int badgeX = w - edge - Math.round(14 * ui) - badgeW;
            int badgeY = Math.round(h * .058f);
            g.fill(badgeX, badgeY, badgeX + badgeW, badgeY + Math.round(14 * ui), tint(SURFACE, fade * .88f));
            g.fill(badgeX, badgeY, badgeX + 2, badgeY + Math.round(14 * ui), tint(0xFF000000 | primary.accentRgb, fade));
            text(g, Component.translatable(primary.titleKey()), badgeX + Math.round(6 * ui), badgeY + Math.round(3 * ui),
                    badgeW - Math.round(10 * ui), .70f * ui, tint(PAPER, fade * .92f), true);

            // 招式爆发时在人像背后扫过斜向刀芒/冲击光束
            float flash = (float) SettlementPresentation.pulse(local, 15, 16);
            if (flash > .02f) {
                drawSlashStreak(g, poster.portrait(), flash * fade, 0xFF000000 | primary.accentRgb, 0xFF000000 | primary.subRgb);
            }

            g.flush();
            SettlementHeroRenderer.render(g, mvp, poster.portrait(), time, fade, ui,
                    SettlementClient.mvpPortraitStyle(), SettlementClient.mvpShowcaseItem());
            var copy = SettlementPresentation.heroText(poster, ui);
            text(g, Component.translatable("settlement.starrailexpress.hero.award").withStyle(ChatFormatting.BOLD),
                    (int) copy.award().x(), (int) copy.award().y(), (int) copy.award().w(),
                    (poster.stacked() ? .82f : 1.15f) * ui, tint(PAPER, fade), false);
            labelText(g, mvp.fact.name(), (int) copy.name().x(), (int) copy.name().y(), (int) copy.name().w(),
                    (poster.stacked() ? .95f : 1.25f) * ui, tint(PAPER, fade));
            String roleName = safeRoleName(mvp.fact.role());
            text(g, Component.literal(roleName).withStyle(ChatFormatting.BOLD), (int) copy.role().x(), (int) copy.role().y(),
                    (int) copy.role().w(), copy.roleScale(), tint(PAPER, fade), false);
            double count = SettlementPresentation.easeOut((time - 222) / 30);
            int shown = Math.max(0, (int) Math.round(mvp.fact.score() * count));
            text(g, Component.literal(Integer.toString(shown)).withStyle(ChatFormatting.BOLD),
                    (int) copy.score().x(), (int) copy.score().y(), (int) copy.score().w(), copy.scoreScale(), tint(PAPER, fade), false);
            text(g, Component.translatable("settlement.starrailexpress.hud.score"),
                    (int) copy.score().x(), (int) (copy.score().bottom() - 9 * ui), (int) copy.score().w(), .62f * ui, tint(PAPER, fade * .75f), false);
            drawBreakdown(g, mvp.fact, copy.breakdown(), ui, fade, time);
            String victoryStr = SettlementClient.title().getString();
            if (victoryStr.isBlank()) victoryStr = Component.translatable("settlement.starrailexpress.comic.chapter").getString();
            text(g, Component.literal(victoryStr).withStyle(ChatFormatting.BOLD),
                    (int) copy.victory().x(), (int) copy.victory().y(), (int) copy.victory().w(), copy.victoryScale(), tint(PAPER, fade), false);
        });
    }

    private static void drawPosterStarStreaks(GuiGraphics g, int x0, int y0, int x1, int y1,
                                              double local, float fade, float ui, int accentRgb) {
        int width = Math.max(1, x1 - x0), height = Math.max(1, y1 - y0);
        for (int i = 0; i < 14; i++) {
            float speed = .018f + (i % 4) * .011f;
            float phase = (float) ((local * speed + i * .19) % 1.0);
            int len = Math.round((38 + (i % 5) * 26) * ui);
            int sx = x0 + Math.round(phase * (width + len)) - len;
            int sy = y0 + Math.round(((i * 37) % 100) / 100f * (height - 8));
            int h = Math.max(1, Math.round((i % 3 == 0 ? 2.2f : 1.1f) * ui));
            int col = (i % 4 == 0) ? (0xFF000000 | accentRgb) : (i % 2 == 0 ? 0xFFAEE2FF : PAPER);
            g.fill(Math.max(x0, sx), sy, Math.min(x1, sx + len), sy + h, tint(col, fade * (i % 3 == 0 ? .32f : .18f)));
        }
    }

    private static void drawSlashStreak(GuiGraphics g, SettlementPresentation.Rect rect, float alpha, int accent, int sub) {
        g.flush();
        RenderSystem.disableDepthTest(); RenderSystem.depthMask(false);
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = g.pose().last().pose();
        float x0 = (float) rect.x(), y0 = (float) rect.y(), x1 = (float) rect.right(), y1 = (float) rect.bottom();
        float cy = (y0 + y1) * .48f;
        quad(b, m, x0, cy + 28, x1, cy - 92, x1, cy - 72, x0, cy + 44, tint(accent, alpha * .75f));
        quad(b, m, x0 + 18, cy + 34, x1, cy - 84, x1, cy - 79, x0 + 18, cy + 39, tint(sub, alpha * .90f));
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
    }

    /** 顶部连环列车分镜轨：置于顶栏内部安全区上方，展示本局高光叙事车厢。 */
    private static void drawComicStripRibbon(GuiGraphics g, int w, int margin, int y,
                                             SettlementComic.ComicFeature feature, SettlementComic.Template activeTpl,
                                             float climax, float ui) {
        var beats = feature.beats();
        int count = Math.min(4, beats.size());
        if (count <= 0) return;
        int cellW = Math.min(Math.round(92 * ui), Math.max(Math.round(52 * ui), (w - margin * 2 - (count - 1) * Math.round(12 * ui)) / count));
        int cellH = Math.round(11 * ui);
        int gap = Math.round(10 * ui);
        int totalW = count * cellW + (count - 1) * gap;
        int startX = (w - totalW) / 2;
        int currentEvent = SettlementClient.eventIndex();
        int activeBeat = 0;
        for (int i = 0; i < count; i++) {
            if (beats.get(i).eventIndex() <= currentEvent) activeBeat = i;
        }
        if (climax > .05f) {
            for (int i = 0; i < count; i++) if (beats.get(i).climax()) activeBeat = i;
        }
        for (int i = 0; i < count; i++) {
            var beat = beats.get(i);
            int cx = startX + i * (cellW + gap);
            boolean current = i == activeBeat;
            boolean past = i < activeBeat;
            int barCol = current ? (0xCC000000 | beat.template().accentRgb) : (past ? 0x99342D24 : 0x88151A26);
            g.fill(cx, y, cx + cellW, y + cellH, barCol);
            g.renderOutline(cx, y, cellW, cellH, current ? GOLD : (past ? 0x888F6F3A : 0x554D586B));
            if (i < count - 1) {
                g.fill(cx + cellW, y + cellH / 2, cx + cellW + gap, y + cellH / 2 + 1, 0x88C89B4B);
            }
            String prefix = (beat.climax() ? "★" : String.format(Locale.ROOT, "%02d ", i + 1));
            String title = Component.translatable(beat.template().titleKey()).getString();
            labelText(g, prefix + title, cx + Math.round(3 * ui), y + Math.round(2 * ui),
                    cellW - Math.round(6 * ui), .58f * ui, current ? PAPER : (past ? 0xFFD0C4AE : MUTED));
        }
    }

    /** 28 套漫画模板的半透明边缘画格、8 类招式矢量光效、拟声词印章与最帅一幅决胜定格框。 */
    private static void drawComicPanelOverlay(GuiGraphics g, SettlementPresentation.Layout layout, double time,
                                              SettlementComic.ComicFeature feature, SettlementComic.Template tpl,
                                              float climax, float ui) {
        int w = layout.width(), h = layout.height();
        int margin = Math.round(18 * ui);
        int topY = (int) Math.round(layout.safe().y() + 4 * ui);
        int botY = (int) Math.round(layout.safe().bottom() - 4 * ui);
        int accent = 0xFF000000 | tpl.accentRgb;
        int sub = 0xFF000000 | tpl.subRgb;

        var snapshot = SettlementClient.snapshot();
        int idx = Math.max(0, SettlementClient.eventIndex());
        double eventAge = time - SettlementSnapshot.INTRO_TICKS - (double) idx * snapshot.eventTicks();
        float eventPulse = (float) SettlementPresentation.pulse(eventAge, 0, Math.max(12, snapshot.eventTicks() * .75));
        float fxStrength = Math.max(eventPulse * .78f, climax);

        if (fxStrength > .03f) {
            drawMotifVector(g, w, h, topY, botY, tpl.motif, accent, sub, fxStrength, ui);
        }

        // 右上边缘斜倾拟声词漫画印章（避开人物中心与页眉）
        float sfxFade = Math.max(eventPulse, climax);
        if (sfxFade > .06f) {
            String sfx = Component.translatable(tpl.sfxKey()).getString();
            int sx = w - margin - Math.round(14 * ui);
            int sy = topY + Math.round(10 * ui);
            g.pose().pushPose();
            g.pose().translate(sx, sy, 0.5f);
            g.pose().mulPose(Axis.ZP.rotationDegrees(-7.5f));
            float scale = (1.15f + climax * .30f) * ui;
            g.pose().scale(scale, scale, 1);
            var font = Minecraft.getInstance().font;
            int sw = font.width(sfx);
            g.drawString(font, sfx, -sw + 2, 2, tint(INK, sfxFade * .85f), false);
            g.drawString(font, sfx, -sw, 0, tint(accent, sfxFade), false);
            g.pose().popPose();
        }

        // 最帅一幅决胜高光定格框
        if (climax > .03f) {
            int frameCol = tint(accent, climax * .85f);
            int goldCol = tint(GOLD, climax * .92f);
            int framePad = Math.round(10 * ui);
            g.fill(framePad, topY, w - framePad, topY + 2, goldCol);
            g.fill(framePad, botY - 2, w - framePad, botY, frameCol);
            g.fill(framePad, topY, framePad + 2, botY, goldCol);
            g.fill(w - framePad - 2, topY, w - framePad, botY, frameCol);

            int cardW = Math.min(Math.round(176 * ui), w / 2 - margin);
            int cardH = Math.round(30 * ui);
            int cardX = margin;
            int cardY = topY + Math.round(6 * ui);
            g.fill(cardX + 2, cardY + 2, cardX + cardW + 2, cardY + cardH + 2, tint(INK, climax * .45f));
            g.fill(cardX, cardY, cardX + cardW, cardY + cardH, tint(SURFACE, climax * .86f));
            g.fill(cardX, cardY, cardX + Math.round(3 * ui), cardY + cardH, frameCol);
            g.fill(cardX, cardY, cardX + cardW, cardY + 1, goldCol);
            text(g, Component.translatable("settlement.starrailexpress.comic.highlight"),
                    cardX + Math.round(7 * ui), cardY + Math.round(4 * ui),
                    cardW - Math.round(12 * ui), .62f * ui, tint(GOLD, climax), false);
            text(g, Component.translatable(feature.primary().titleKey()).withStyle(ChatFormatting.BOLD),
                    cardX + Math.round(7 * ui), cardY + Math.round(14 * ui),
                    cardW - Math.round(12 * ui), .95f * ui, tint(PAPER, climax), false);
        }
    }

    /** 8 类程序化矢量招式光效：仅沿画面四周与对角切入，保持中央 3D 舞台通透。 */
    private static void drawMotifVector(GuiGraphics g, int w, int h, int topY, int botY,
                                        SettlementComic.Motif motif, int accent, int sub, float strength, float ui) {
        g.flush();
        RenderSystem.disableDepthTest(); RenderSystem.depthMask(false);
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = g.pose().last().pose();
        int c1 = tint(accent, strength * .75f);
        int c2 = tint(sub, strength * .55f);
        switch (motif) {
            case SLASH_ARC -> {
                quad(b, m, 0, botY - 24 * ui, w * .36f, topY, w * .39f, topY, 0, botY - 12 * ui, c1);
                quad(b, m, w * .68f, botY, w, topY + 26 * ui, w, topY + 38 * ui, w * .71f, botY, c2);
            }
            case HEAVY_IMPACT -> {
                float len = 76 * ui;
                quad(b, m, 0, topY, len, topY + 18 * ui, len - 14 * ui, topY + 28 * ui, 0, topY + 14 * ui, c1);
                quad(b, m, w, topY, w - len, topY + 18 * ui, w - len + 14 * ui, topY + 28 * ui, w, topY + 14 * ui, c2);
                quad(b, m, 0, botY, len, botY - 18 * ui, len - 14 * ui, botY - 28 * ui, 0, botY - 14 * ui, c2);
                quad(b, m, w, botY, w - len, botY - 18 * ui, w - len + 14 * ui, botY - 28 * ui, w, botY - 14 * ui, c1);
            }
            case PIERCE_LANCE -> {
                float cy = (topY + botY) * .42f;
                quad(b, m, 0, cy + 16 * ui, w * .28f, cy + 4 * ui, w * .28f, cy + 9 * ui, 0, cy + 24 * ui, c1);
                quad(b, m, w * .72f, cy - 10 * ui, w, cy - 22 * ui, w, cy - 15 * ui, w * .72f, cy - 6 * ui, c2);
            }
            case CROSSHAIR_SHOT -> {
                float rx = w - 68 * ui, ry = topY + 52 * ui, r = 24 * ui;
                quad(b, m, rx - r, ry - 1, rx - 8 * ui, ry - 1, rx - 8 * ui, ry + 1, rx - r, ry + 1, c1);
                quad(b, m, rx + 8 * ui, ry - 1, rx + r, ry - 1, rx + r, ry + 1, rx + 8 * ui, ry + 1, c1);
                quad(b, m, rx - 1, ry - r, rx + 1, ry - r, rx + 1, ry - 8 * ui, rx - 1, ry - 8 * ui, c1);
                quad(b, m, rx - 1, ry + 8 * ui, rx + 1, ry + 8 * ui, rx + 1, ry + r, rx - 1, ry + r, c1);
                quad(b, m, 0, botY - 38 * ui, rx, ry, rx, ry + 2 * ui, 0, botY - 32 * ui, c2);
            }
            case BLAST_BURST -> {
                for (int i = 0; i < 6; i++) {
                    float a = (float) (i * Math.PI / 3 + .25);
                    float ox = (float) Math.cos(a), oy = (float) Math.sin(a);
                    float x0 = w * .5f + ox * w * .38f, y0 = (topY + botY) * .5f + oy * (botY - topY) * .38f;
                    float x1 = w * .5f + ox * w * .55f, y1 = (topY + botY) * .5f + oy * (botY - topY) * .55f;
                    quad(b, m, x0 - oy * 2, y0 + ox * 2, x1 - oy * 10 * ui, y1 + ox * 10 * ui,
                            x1 + oy * 10 * ui, y1 - ox * 10 * ui, x0 + oy * 2, y0 - ox * 2, i % 2 == 0 ? c1 : c2);
                }
            }
            case SHADOW_WEB -> {
                quad(b, m, 0, topY, w * .32f, topY + 34 * ui, w * .32f, topY + 36 * ui, 0, topY + 2, c1);
                quad(b, m, w, topY, w * .68f, topY + 34 * ui, w * .68f, topY + 36 * ui, w, topY + 2, c2);
                quad(b, m, 0, botY, w * .26f, botY - 28 * ui, w * .26f, botY - 26 * ui, 0, botY - 2, c2);
                quad(b, m, w, botY, w * .74f, botY - 28 * ui, w * .74f, botY - 26 * ui, w, botY - 2, c1);
            }
            case ASTRAL_ARCANE -> {
                float cx = w - 64 * ui, cy = topY + 54 * ui;
                for (int i = 0; i < 12; i++) {
                    double a0 = i * Math.PI / 6, a1 = (i + 1) * Math.PI / 6;
                    float r0 = 20 * ui, r1 = 23 * ui;
                    quad(b, m, cx + (float) Math.cos(a0) * r0, cy + (float) Math.sin(a0) * r0,
                            cx + (float) Math.cos(a0) * r1, cy + (float) Math.sin(a0) * r1,
                            cx + (float) Math.cos(a1) * r1, cy + (float) Math.sin(a1) * r1,
                            cx + (float) Math.cos(a1) * r0, cy + (float) Math.sin(a1) * r0, c1);
                }
                quad(b, m, 18 * ui, topY + 6 * ui, 54 * ui, topY + 46 * ui, 34 * ui, topY + 50 * ui, 68 * ui, topY + 96 * ui, c2);
            }
            case TACTICAL_SEAL -> {
                float s = 26 * ui;
                quad(b, m, 12 * ui, topY, 12 * ui + s, topY, 12 * ui, topY + s, 12 * ui, topY + s - 4 * ui, c1);
                quad(b, m, w - 12 * ui - s, botY, w - 12 * ui, botY, w - 12 * ui, botY - s, w - 12 * ui - s, botY, c2);
            }
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
    }

    private static void drawBreakdown(GuiGraphics g, SettlementSnapshot.Actor fact, SettlementPresentation.Rect area,
                                      float ui, float fade, double time) {
        record Line(String key, int points) { }
        Line[] lines = {
                new Line("kills", fact.kills() * 3),
                new Line("tasks", fact.killer() ? 0 : fact.tasks() * 2),
                new Line("skills", fact.skillPoints()),
                new Line("purchases", fact.purchases()),
                new Line("survival", fact.survivalPoints())
        };
        int shown = 0;
        for (Line line : lines) if (line.points > 0) shown++;
        if (shown == 0) {
            float alpha = fade * (float) SettlementPresentation.smooth((time - 226) / 8);
            text(g, Component.translatable("settlement.starrailexpress.hud.bonus.mvp_presence"),
                    (int) area.x(), (int) area.y(), (int) area.w(), .66f * ui, tint(PAPER, alpha * .88f), false);
            return;
        }
        int row = Math.max(8, (int) (area.h() / Math.max(1, (shown + 1) / 2)));
        int col = (int) (area.w() / 2);
        int index = 0;
        for (Line line : lines) {
            if (line.points <= 0) continue;
            int column = index % 2, rowIndex = index / 2;
            int x = (int) area.x() + column * col;
            int y = (int) area.y() + rowIndex * row;
            float alpha = fade * (float) SettlementPresentation.smooth((time - 226 - index * 3) / 8);
            text(g, Component.translatable("settlement.starrailexpress.hud.bonus." + line.key(), line.points),
                    x, y, col - 4, .62f * ui, tint(PAPER, alpha * .9f), false);
            index++;
        }
    }

    private static void drawCaption(GuiGraphics g, SettlementPresentation.Layout layout, double time,
                                    SettlementComic.Template activeTpl) {
        var snapshot = SettlementClient.snapshot(); int index = SettlementClient.eventIndex();
        var event = snapshot.events().get(index); var r = layout.caption(); float ui = layout.ui();
        int x = (int) r.x(), y = (int) r.y(), w = (int) r.w(), h = (int) r.h(), pad = Math.round(11 * ui);
        int accent = 0xFF000000 | activeTpl.accentRgb;
        g.fill(x + 2, y + 3, x + w + 2, y + h + 3, 0x33272B29);
        g.fill(x, y, x + w, y + h, 0xF21E2326);
        g.fill(x, y, x + Math.max(2, Math.round(3 * ui)), y + h, accent);
        g.fill(x, y, x + w, y + 1, 0x66F3EDDD);
        var category = SettlementPresentation.category(event.type());
        Component label = Component.translatable("settlement.starrailexpress.comic.category." + category.name().toLowerCase(Locale.ROOT))
                .append(Component.literal(" · " + Component.translatable(activeTpl.titleKey()).getString()));
        long seconds = Math.max(0, event.time()) / 1000;
        Component stamp = Component.literal(String.format(Locale.ROOT, "%02d:%02d   /   %02d · %02d",
                seconds / 60, seconds % 60, index + 1, snapshot.events().size()));
        text(g, label, x + pad, y + Math.round(5 * ui), Math.round(230 * ui), .68f * ui, 0xFFE4B79D, false);
        text(g, stamp, x + w - Math.round(170 * ui) - pad, y + Math.round(5 * ui), Math.round(170 * ui), .65f * ui, 0xFFB9BDAF, true);
        int top = y + Math.round(19 * ui), visible = h - Math.round(24 * ui);
        var lines = SettlementClient.captionLines();
        double age = time - SettlementSnapshot.INTRO_TICKS - index * snapshot.eventTicks();
        double scroll = SettlementPresentation.scroll(age, snapshot.eventTicks(), lines.size() * 12 * ui, visible);
        withScissor(g, x + pad, top, x + w - pad, top + visible, () -> {
            g.pose().pushPose();
            try {
                // 正向 Z 偏移避免与同帧填充矩形发生浮点深度冲突。
                g.pose().translate(x + pad, top - scroll, 0.5f);
                g.pose().scale(ui, ui, 1);
                for (int i = 0; i < lines.size(); i++)
                    g.drawString(Minecraft.getInstance().font, lines.get(i), 0, i * 12, PAPER, false);
            } finally {
                g.pose().popPose();
            }
        });
        float progress = (float) (time - SettlementSnapshot.INTRO_TICKS) / Math.max(1, snapshot.events().size() * snapshot.eventTicks());
        g.fill(x, y + h - 1, x + Math.round(w * Mth.clamp(progress, 0, 1)), y + h, accent);
    }

    /** 姓名最多三条，职业集中在固定信息栏；占用面积不随总人数增加。 */
    private static void drawIdentities(GuiGraphics g, SettlementPresentation.Layout layout, SettlementPresentation.Frame frame) {
        var snapshot = SettlementClient.snapshot();
        var event = SettlementClient.eventIndex() < 0 ? null : snapshot.events().get(SettlementClient.eventIndex());
        var identities = SettlementPresentation.identityActors(snapshot, frame, event);
        var rail = layout.identity(); float ui = layout.ui();
        int x = (int) rail.x(), y = (int) rail.y(), w = (int) rail.w(), h = (int) rail.h();
        if (!identities.isEmpty()) {
            g.fill(x, y, x + w, y + h, 0xE3252C29);
            int col = w / identities.size(), pad = Math.round(7 * ui);
            withScissor(g, x, y, x + w, y + h, () -> {
                for (int i = 0; i < identities.size(); i++) {
                    var actor = SettlementClient.byId.get(identities.get(i));
                    if (actor == null) continue;
                    int left = x + i * col, nameW = (int) (col * .51) - pad;
                    int roleColor = 0xFF000000 | SettlementCaption.readableColor(actor.fact.color() & 0xFFFFFF);
                    if (i > 0) g.fill(left, y + Math.round(4 * ui), left + 1, y + h - Math.round(4 * ui), 0x556F796E);
                    g.fill(left + Math.round(3 * ui), y + Math.round(5 * ui), left + Math.round(4 * ui), y + h - Math.round(5 * ui), roleColor);
                    String name = (actor.fact.id().equals(snapshot.mvp()) ? "MVP · " : "")
                            + (SettlementClient.isDeathMarked(actor) ? "× " : "") + actor.fact.name();
                    int baseline = y + Math.round(5 * ui);
                    labelText(g, name, left + pad, baseline, nameW, .78f * ui, PAPER);
                    String roleName = safeRoleName(actor.role);
                    labelText(g, roleName, left + pad + nameW, baseline, col - nameW - pad * 2, .78f * ui, roleColor);
                }
            });
        }
        if (Math.abs(SettlementStageRenderer.labelsAt - SettlementClient.tick()) > 1
                || SettlementStageRenderer.labelsWidth != layout.width()
                || SettlementStageRenderer.labelsHeight != layout.height()) return;
        var selected = SettlementPresentation.nameActors(snapshot, frame, event);
        Object shot = frame.time() < SettlementSnapshot.INTRO_TICKS ? "cast" : "replay/" + frame.primary();
        nameplates.begin(shot, layout.width(), layout.height());
        nameplates.retain(selected);
        List<SettlementPresentation.Rect> occupied = new ArrayList<>();
        for (var l : SettlementStageRenderer.labels) if (l.actor().fact.winner()) occupied.add(l.head().grow(2 * ui));
        double top = (frame.time() < SettlementSnapshot.INTRO_TICKS ? 62 : 32) * ui;
        var screen = new SettlementPresentation.Rect(12 * ui, top, layout.width() - 24 * ui, Math.max(0, rail.y() - 5 * ui - top));
        var font = Minecraft.getInstance().font;
        for (var id : selected) {
            var label = SettlementStageRenderer.labels.stream().filter(l -> l.actor().fact.id().equals(id)).findFirst().orElse(null);
            if (label == null) continue;
            var actor = label.actor(); boolean mvp = id.equals(snapshot.mvp());
            String name = (mvp ? "MVP · " : "") + (SettlementClient.isDeathMarked(actor) ? "× " : "") + actor.fact.name();
            double width = Math.min(SettlementPresentation.NAME_MARKER_WIDTH * ui, font.width(name) * .74f * ui + 8 * ui);
            var box = nameplates.place(id, label.x(), label.head().y() - 9 * ui, width,
                    SettlementPresentation.NAME_MARKER_HEIGHT * ui, screen, occupied, 4 * ui, false);
            if (box == null) continue;
            int bx = (int) box.x(), by = (int) box.y(), bw = (int) box.w(), bh = (int) box.h();
            g.fill(bx, by, bx + bw, by + bh, 0xC9262E2A);
            labelText(g, name, bx + Math.round(4 * ui), by + Math.round(2 * ui), bw - Math.round(8 * ui), .74f * ui, PAPER);
        }
    }

    private static String safeRoleName(String roleId) {
        ResourceLocation role = roleId == null || roleId.isBlank() ? null : ResourceLocation.tryParse(roleId);
        if (role != null) {
            String resolved = RoleUtils.getRoleName(role).getString();
            if (resolved != null && !resolved.isBlank()) return resolved;
        }
        return Component.translatable("settlement.starrailexpress.unknown_role").getString();
    }

    private static void labelText(GuiGraphics g, String value, int x, int y, int width, float scale, int color) {
        var font = Minecraft.getInstance().font;
        if (font.width(value) * scale > width)
            value = font.plainSubstrByWidth(value, Math.max(1, (int) (width / scale) - font.width("…"))) + "…";
        text(g, Component.literal(value), x, y, width, scale, color, false);
    }

    /** 纸片、错位墨影与局部网点构成分镜标题块；每个元素共享淡入透明度。 */
    private static void paperPanel(GuiGraphics g, int x, int y, int w, int h, float alpha, float ui) {
        if (alpha <= .01f) return;
        int shift = Math.max(2, Math.round(3 * ui)), cut = Math.max(4, Math.round(7 * ui));
        g.fill(x + shift, y + shift, x + w + shift, y + h + shift, tint(INK, alpha * .20f));
        g.fill(x, y + cut, x + w, y + h, tint(SURFACE, alpha * .98f));
        g.fill(x, y, x + w - cut, y + cut, tint(SURFACE, alpha * .98f));
        g.fill(x, y, x + w - cut, y + 1, tint(GOLD, alpha * .85f));
        g.fill(x, y, x + 2, y + h, tint(RED, alpha * .90f));
        g.fill(x, y + h - 2, x + w, y + h, tint(GOLD, alpha * .75f));
        g.fill(x + w - 1, y + cut, x + w, y + h, tint(GOLD, alpha * .65f));
        g.flush(); RenderSystem.disableDepthTest(); RenderSystem.depthMask(false);
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc(); RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bevel = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        quad(bevel, g.pose().last().pose(), x + w - cut, y, x + w - cut, y + cut, x + w, y + cut, x + w - cut, y, tint(SURFACE, alpha * .98f));
        quad(bevel, g.pose().last().pose(), x + w - cut, y, x + w - cut - 1, y + 1, x + w - 1, y + cut + 1, x + w, y + cut, tint(GOLD, alpha * .85f));
        BufferUploader.drawWithShader(bevel.buildOrThrow());
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        int step = Math.max(4, Math.round(6 * ui)), dot = Math.max(1, Math.round(ui));
        for (int row = 0; row < 6; row++) for (int col = 0; col < 6 - row; col++) {
            int px = x + w - 5 - col * step, py = y + 5 + row * step;
            if (px > x && py + dot < y + h)
                g.fill(px, py, px + dot, py + dot, tint(INK, alpha * .12f));
        }
    }

    /** 斜切黑页从两侧揭开/合上，不再保留与场景割裂的剧场侧帘。 */
    private static void shutters(GuiGraphics g, int w, int h, double time, int duration) {
        double opened = SettlementPresentation.curtainOpen(time)
                * (1 - SettlementClient.smooth((time - duration + 66) / 46));
        float side = (float) (w * .65 * (1 - opened));
        if (side < .5f) return;
        float skew = (float) (w * .045 * (1 - opened));
        g.flush();
        RenderSystem.disableDepthTest(); RenderSystem.depthMask(false);
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = g.pose().last().pose();
        quad(b, m, 0, 0, 0, h, side - skew, h, side + skew, 0, INK);
        quad(b, m, w - side - skew, 0, w - side + skew, h, w, h, w, 0, INK);
        quad(b, m, side + skew - 3, 0, side - skew - 3, h, side - skew, h, side + skew, 0, GOLD);
        quad(b, m, w - side - skew, 0, w - side + skew, h, w - side + skew + 3, h, w - side - skew + 3, 0, GOLD);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
    }

    /** 仅边缘出现短促放射线；合批绘制，不覆盖人物中央，不做整屏爆闪。 */
    private static void speedLines(GuiGraphics g, int w, int h, float strength, float ui, int color) {
        if (strength <= .02f) return;
        g.flush();
        RenderSystem.disableDepthTest(); RenderSystem.depthMask(false);
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = g.pose().last().pose();
        float cx = w * .54f, cy = h * .50f, radius = (float) Math.hypot(w, h);
        for (int i = 0; i < 32; i++) {
            double angle = i * Math.PI * 2 / 32 + .035 * Math.sin(i * 7.3);
            float dx = (float) Math.cos(angle), dy = (float) Math.sin(angle);
            float innerX = cx + dx * w * (.31f + .04f * (i % 3));
            float innerY = cy + dy * h * (.33f + .03f * (i % 4));
            float outerX = cx + dx * radius, outerY = cy + dy * radius;
            float thick = (2 + i % 3) * ui * strength;
            quad(b, m, innerX - dy * .3f, innerY + dx * .3f, outerX - dy * thick, outerY + dx * thick,
                    outerX + dy * thick, outerY - dx * thick, innerX + dy * .3f, innerY - dx * .3f,
                    tint(i % 3 == 0 ? color : PAPER, strength * .56f));
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
    }

    private static void quad(BufferBuilder b, Matrix4f m, float x0, float y0, float x1, float y1,
                             float x2, float y2, float x3, float y3, int color) {
        b.addVertex(m, x0, y0, 0).setColor(color); b.addVertex(m, x1, y1, 0).setColor(color);
        b.addVertex(m, x2, y2, 0).setColor(color); b.addVertex(m, x3, y3, 0).setColor(color);
    }

    private static float envelope(double time, double start, double in, double end, double out) {
        return (float) (SettlementClient.smooth((time - start) / in) * (1 - SettlementClient.smooth((time - end) / out)));
    }

    private static int tint(int color, float alpha) {
        return Math.round(Mth.clamp(alpha, 0, 1) * 255) << 24 | color & 0xFFFFFF;
    }

    private static void withScissor(GuiGraphics g, int minX, int minY, int maxX, int maxY, Runnable body) {
        if (maxX <= minX || maxY <= minY) return;
        g.flush();
        var win = Minecraft.getInstance().getWindow();
        double scale = win.getGuiScale();
        int fbH = win.getHeight();
        int sx = (int) (minX * scale);
        int sy = (int) (fbH - maxY * scale);
        int sw = Math.max(0, (int) ((maxX - minX) * scale));
        int sh = Math.max(0, (int) ((maxY - minY) * scale));
        RenderSystem.enableScissor(sx, sy, sw, sh);
        try {
            body.run();
        } finally {
            g.flush();
            RenderSystem.disableScissor();
        }
    }

    private static void text(GuiGraphics g, Component text, int x, int y, int width, float preferredScale,
                             int color, boolean center) {
        if ((color >>> 24) < 4 || width <= 0) return;
        var font = Minecraft.getInstance().font;
        float scale = Math.min(preferredScale, width / (float) Math.max(1, font.width(text)));
        g.pose().pushPose();
        g.pose().translate(center ? x + width / 2f : x, y, 0.5f);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, center ? -font.width(text) / 2 : 0, 0, color, false);
        g.pose().popPose();
    }
}
