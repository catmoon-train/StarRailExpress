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

/** GameRenderer 尾部唯一绘制点；极简宽银幕构图，让视线聚焦于 3D 人物与星海列车。 */
public final class SettlementOverlay {
    private static final int INK = 0xFF080A0F, PAPER = 0xFFF0E6D2, SURFACE = 0xFF0C1018,
            RED = 0xFFAD1E3A, MUTED = 0xFF8E98A8, GOLD = 0xFFC89B4B;
    private static final SettlementNameplateLayout nameplates = new SettlementNameplateLayout();
    static void clear() { nameplates.clear(); }
    private SettlementOverlay() { }

    /** 聊天栏不应让回放黑屏；其它界面仍然遮黑。 */
    private static boolean screenAllowed(Minecraft mc) {
        return mc.screen == null || mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen;
    }

    public static void render(float partialTick) {
        if (!SettlementClient.isActive()) return;
        if (SettlementClient.isFinished() && SettlementClient.isWorldReady()) return;
        Minecraft mc = Minecraft.getInstance();
        try (SettlementRenderState ignored = new SettlementRenderState()) {
            mc.getMainRenderTarget().bindWrite(true);
            RenderSystem.depthMask(false);
            if (!SettlementClient.isBlack() && screenAllowed(mc) && mc.getOverlay() == null)
                SettlementPostEffect.render(partialTick);
            mc.getMainRenderTarget().bindWrite(true);
            // 提交残留世界/后处理批次并清空深度缓冲，防止 RenderType.text() 被残留深度剔除。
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
        int edge = Math.max(2, Math.round(3 * ui)), margin = Math.round(22 * ui);
        boolean poster = time < SettlementPresentation.POSTER_TICKS;
        var feature = SettlementClient.comicFeature();
        var activeTpl = SettlementClient.activeTemplate(partial);
        float climax = (float) SettlementClient.climaxStrength(partial);

        // 仅在真正重击脉冲峰值于最外侧边缘短暂浮现极细墨线，日常回放保持完全干净
        if (!poster && frame.impact() > .18) {
            speedLines(g, w, h, (float) frame.impact() * .65f, ui);
        }

        if (!poster) {
            // 决胜高光时刻上下黑边轻度收拢为 2.39:1 宽银幕画幅，不加任何遮挡中间的杂框
            int squeeze = (!frame.closing() && climax > .04f) ? Math.round(6 * ui * climax) : 0;
            int headerBottom = Math.round(22 * ui) + squeeze;
            int footerTop = h - edge - squeeze;
            g.fill(0, 0, w, headerBottom, SURFACE);
            g.fill(0, footerTop, w, h, SURFACE);
            g.fill(0, headerBottom, edge, footerTop, SURFACE);
            g.fill(w - edge, headerBottom, w, footerTop, SURFACE);

            int ruleCol = squeeze > 0 ? tint(0xFF000000 | feature.primary().accentRgb, .35f + climax * .50f) : 0x44C89B4B;
            g.fill(edge, headerBottom, w - edge, headerBottom + 1, ruleCol);
            if (squeeze > 0) g.fill(edge, footerTop - 1, w - edge, footerTop, ruleCol);

            int headerTextY = Math.round(7 * ui) + squeeze / 2;
            text(g, Component.translatable("settlement.starrailexpress.comic.running"), margin, headerTextY,
                    w - margin * 2, .66f * ui, MUTED, false);
            Component rightTag = frame.closing()
                    ? Component.translatable("settlement.starrailexpress.comic.next")
                    : (climax > .12f
                    ? Component.literal("★ ").append(Component.translatable(feature.primary().titleKey()))
                    : Component.translatable("settlement.starrailexpress.comic.issue"));
            text(g, rightTag, w - Math.round(160 * ui) - margin, headerTextY,
                    Math.round(160 * ui), .66f * ui, climax > .12f ? GOLD : PAPER, true);
        }

        if (!poster && time < SettlementSnapshot.INTRO_TICKS) {
            float fade = envelope(time - SettlementPresentation.POSTER_TICKS - 14, 0, 14, 179, 23);
            int pw = Math.min(w - margin * 2, Math.round(360 * ui)), x = (w - pw) / 2;
            text(g, Component.translatable("settlement.starrailexpress.comic.chapter"), x, Math.round(29 * ui),
                    pw, .64f * ui, tint(MUTED, fade * .85f), true);
            String titleStr = SettlementClient.title().getString();
            if (titleStr.isBlank()) titleStr = Component.translatable("settlement.starrailexpress.comic.chapter").getString();
            text(g, Component.literal(titleStr).withStyle(ChatFormatting.BOLD), x,
                    Math.round(40 * ui), pw, 1.45f * ui, tint(PAPER, fade), true);
        }

        if (poster) g.fill(0, 0, w, h, INK);
        if (!poster && !frame.closing() && time >= SettlementSnapshot.INTRO_TICKS && climax > .06f) {
            drawClimaxSignature(g, w, margin, Math.round(30 * ui), feature.primary(), climax, ui);
        }
        if (!frame.closing() && time >= SettlementSnapshot.INTRO_TICKS && SettlementClient.eventIndex() >= 0) {
            drawCaption(g, layout, time, activeTpl);
        }
        if (time >= SettlementPresentation.ENTRANCE_END + 8 && !frame.closing() && frame.hero() < .02) {
            drawIdentities(g, layout, frame);
        }

        if (!poster && time >= SettlementSnapshot.SKIP_AFTER_TICKS && !frame.closing()) {
            int pw = Math.round(145 * ui), x = w - margin - pw, y = h - Math.round(15 * ui);
            text(g, Component.translatable("settlement.starrailexpress.hud.skip"), x, y, pw, .68f * ui, MUTED, true);
            float held = Math.min(1, SettlementClient.holdTicks() / (float) SettlementSnapshot.HOLD_TICKS);
            if (held > 0) g.fill(x, y + Math.round(9 * ui), x + Math.round(pw * held), y + Math.round(11 * ui), RED);
        }
        if (!poster) shutters(g, w, h, time, snapshot.durationTicks());
        if (poster) drawMvp(g, layout, (float) frame.hero(), time + 202);

        if (frame.closing()) {
            float fade = envelope(time, snapshot.durationTicks() - 58, 18, snapshot.durationTicks() - 22, 22);
            int pw = Math.min(w - margin * 2, Math.round(252 * ui)), ph = Math.round(68 * ui),
                    x = (w - pw) / 2, y = (h - ph) / 2;
            paperPanel(g, x, y, pw, ph, fade, ui);
            text(g, Component.translatable("settlement.starrailexpress.hud.curtain_call").withStyle(ChatFormatting.BOLD),
                    x + 10, y + Math.round(16 * ui), pw - 20, 1.48f * ui, tint(PAPER, fade), true);
            text(g, Component.translatable("settlement.starrailexpress.comic.next"),
                    x + 10, y + Math.round(43 * ui), pw - 20, .78f * ui, tint(MUTED, fade), true);
        }
        float black = (float) Math.max(1 - SettlementClient.smooth(time / 28),
                SettlementClient.smooth((time - snapshot.durationTicks() + 20) / 20));
        if (black > 0) g.fill(0, 0, w, h, tint(0xFF000000, black));
    }

    /** 仅在最帅一幅决胜瞬间浮现极简无底框杂志落款与短促拟声词，绝不遮挡 3D 人物与车窗。 */
    private static void drawClimaxSignature(GuiGraphics g, int w, int margin, int topY,
                                            SettlementComic.Template primary, float climax, float ui) {
        int accent = 0xFF000000 | primary.accentRgb;
        int barH = Math.round(22 * ui);
        g.fill(margin, topY, margin + Math.max(2, Math.round(2 * ui)), topY + barH, tint(accent, climax * .92f));
        int tx = margin + Math.round(7 * ui);
        int maxW = Math.round(160 * ui);
        text(g, Component.translatable("settlement.starrailexpress.comic.highlight"),
                tx, topY + Math.round(1 * ui), maxW, .58f * ui, tint(GOLD, climax * .90f), false);
        text(g, Component.translatable(primary.titleKey()).withStyle(ChatFormatting.BOLD),
                tx, topY + Math.round(10 * ui), maxW, .96f * ui, tint(PAPER, climax), false);

        if (climax > .35f) {
            float sfxAlpha = Math.min(1f, (climax - .35f) / .45f);
            String sfx = Component.translatable(primary.sfxKey()).getString();
            g.pose().pushPose();
            g.pose().translate(w - margin - Math.round(6 * ui), topY + Math.round(8 * ui), 0.5f);
            g.pose().mulPose(Axis.ZP.rotationDegrees(-5.0f));
            float scale = 1.05f * ui;
            g.pose().scale(scale, scale, 1);
            var font = Minecraft.getInstance().font;
            int sw = font.width(sfx);
            g.drawString(font, sfx, -sw + 1, 1, tint(INK, sfxAlpha * .80f), false);
            g.drawString(font, sfx, -sw, 0, tint(accent, sfxAlpha * .92f), false);
            g.pose().popPose();
        }
    }

    private static void drawMvp(GuiGraphics g, SettlementPresentation.Layout layout, float fade, double time) {
        var mvp = SettlementClient.byId.get(SettlementClient.snapshot().mvp());
        if (mvp == null || fade < .01f) return;
        int w = layout.width(), h = layout.height(), edge = Math.max(3, Math.round(4 * layout.ui()));
        float ui = layout.ui();
        var poster = SettlementPresentation.heroLayout(w, h);
        withScissor(g, edge, edge, w - edge, h - edge, () -> {
            g.fill(edge, edge, w - edge, h - edge, tint(0xFF080C14, fade));
            int top = (int) (h * .155), bottom = (int) (h * .90);
            g.fill(edge, top, w - edge, bottom, tint(0xFF8F1A34, fade));
            g.fillGradient(edge, top, w - edge, bottom, tint(0x00470D1D, 0), tint(0xFF470D1D, fade * .60f));

            text(g, Component.translatable("settlement.starrailexpress.hero.banner"), Math.round(w * .055f), Math.round(h * .182f),
                    Math.round(w * .40f), .76f * ui, tint(PAPER, fade * .78f), false);
            int step = Math.max(9, Math.round(12 * ui));
            for (int y = (top + bottom) / 2; y < bottom; y += step)
                for (int x = (int) (w * .58f); x < w - edge; x += step)
                    if ((x / step + y / step) % 3 == 0) g.fill(x, y, x + 1, y + 1, tint(PAPER, fade * .10f));
            g.fill(Math.round(w * .055f), top - 2, Math.round(w * .26f), top, tint(GOLD, fade));
            text(g, Component.translatable("settlement.starrailexpress.comic.running"), Math.round(w * .055f), Math.round(h * .072f),
                    Math.round(w * .55f), .76f * ui, tint(MUTED, fade * .85f), false);

            g.flush();
            SettlementHeroRenderer.render(g, mvp, poster.portrait(), time, fade, ui,
                    SettlementClient.mvpPortraitStyle(), SettlementClient.mvpShowcaseItem());
            var copy = SettlementPresentation.heroText(poster, ui);
            text(g, Component.translatable("settlement.starrailexpress.hero.award").withStyle(ChatFormatting.BOLD),
                    (int) copy.award().x(), (int) copy.award().y(), (int) copy.award().w(),
                    (poster.stacked() ? .82f : 1.12f) * ui, tint(PAPER, fade), false);
            labelText(g, mvp.fact.name(), (int) copy.name().x(), (int) copy.name().y(), (int) copy.name().w(),
                    (poster.stacked() ? .95f : 1.22f) * ui, tint(PAPER, fade));
            String roleName = safeRoleName(mvp.fact.role());
            text(g, Component.literal(roleName).withStyle(ChatFormatting.BOLD), (int) copy.role().x(), (int) copy.role().y(),
                    (int) copy.role().w(), copy.roleScale(), tint(PAPER, fade), false);
            double count = SettlementPresentation.easeOut((time - 222) / 30);
            int shown = Math.max(0, (int) Math.round(mvp.fact.score() * count));
            text(g, Component.literal(Integer.toString(shown)).withStyle(ChatFormatting.BOLD),
                    (int) copy.score().x(), (int) copy.score().y(), (int) copy.score().w(), copy.scoreScale(), tint(PAPER, fade), false);
            text(g, Component.translatable("settlement.starrailexpress.hud.score"),
                    (int) copy.score().x(), (int) (copy.score().bottom() - 9 * ui), (int) copy.score().w(), .60f * ui, tint(PAPER, fade * .72f), false);
            drawBreakdown(g, mvp.fact, copy.breakdown(), ui, fade, time);
            String victoryStr = SettlementClient.title().getString();
            if (victoryStr.isBlank()) victoryStr = Component.translatable("settlement.starrailexpress.comic.chapter").getString();
            text(g, Component.literal(victoryStr).withStyle(ChatFormatting.BOLD),
                    (int) copy.victory().x(), (int) copy.victory().y(), (int) copy.victory().w(), copy.victoryScale(), tint(PAPER, fade), false);
        });
    }

    private static void drawBreakdown(GuiGraphics g, SettlementSnapshot.Actor fact, SettlementPresentation.Rect area,
                                      float ui, float fade, double time) {
        record Line(String key, int points) { }
        Line[] lines = {
                // 击杀按真实阵营分三档：高价值击杀 +5、普通击杀 +3、误杀同阵营 -5。
                new Line("kill_elite", fact.eliteKills() * SettlementSnapshot.ELITE_KILL_POINTS),
                new Line("kills", fact.kills() * SettlementSnapshot.NORMAL_KILL_POINTS),
                new Line("kill_friend", fact.friendlyKills() * SettlementSnapshot.FRIENDLY_KILL_POINTS),
                new Line("tasks", fact.killer() ? 0 : fact.tasks() * 2),
                new Line("skills", fact.skillPoints()),
                // 购物分已由服务端按消耗的货币折算（金币 /175、游戏币 /4）。
                new Line("purchases", fact.purchases()),
                new Line("survival", fact.survivalPoints())
        };
        int shown = 0;
        for (Line line : lines) if (line.points != 0) shown++;
        if (shown == 0) {
            float alpha = fade * (float) SettlementPresentation.smooth((time - 226) / 8);
            text(g, Component.translatable("settlement.starrailexpress.hud.bonus.mvp_presence"),
                    (int) area.x(), (int) area.y(), (int) area.w(), .64f * ui, tint(PAPER, alpha * .85f), false);
            return;
        }
        int row = Math.max(8, (int) (area.h() / Math.max(1, (shown + 1) / 2)));
        int col = (int) (area.w() / 2);
        int index = 0;
        for (Line line : lines) {
            if (line.points == 0) continue;
            int column = index % 2, rowIndex = index / 2;
            int x = (int) area.x() + column * col;
            int y = (int) area.y() + rowIndex * row;
            float alpha = fade * (float) SettlementPresentation.smooth((time - 226 - index * 3) / 8);
            text(g, Component.translatable("settlement.starrailexpress.hud.bonus." + line.key(), line.points),
                    x, y, col - 4, .62f * ui, tint(PAPER, alpha * .88f), false);
            index++;
        }
    }

    private static void drawCaption(GuiGraphics g, SettlementPresentation.Layout layout, double time,
                                    SettlementComic.Template activeTpl) {
        var snapshot = SettlementClient.snapshot(); int index = SettlementClient.eventIndex();
        var event = snapshot.events().get(index); var r = layout.caption(); float ui = layout.ui();
        int x = (int) r.x(), y = (int) r.y(), w = (int) r.w(), h = (int) r.h(), pad = Math.round(11 * ui);
        int accent = 0xFF000000 | activeTpl.accentRgb;
        g.fill(x, y, x + w, y + h, 0xEA11151E);
        g.fill(x, y, x + Math.max(2, Math.round(2 * ui)), y + h, accent);
        g.fill(x, y, x + w, y + 1, 0x33F3EDDD);
        var category = SettlementPresentation.category(event.type());
        Component label = Component.translatable("settlement.starrailexpress.comic.category." + category.name().toLowerCase(Locale.ROOT));
        if (activeTpl != SettlementComic.Template.EXPRESS_CHRONICLE) {
            label = label.copy().append(Component.literal(" · " + Component.translatable(activeTpl.titleKey()).getString()));
        }
        long seconds = Math.max(0, event.time()) / 1000;
        Component stamp = Component.literal(String.format(Locale.ROOT, "%02d:%02d  ·  %02d/%02d",
                seconds / 60, seconds % 60, index + 1, snapshot.events().size()));
        text(g, label, x + pad, y + Math.round(5 * ui), Math.round(210 * ui), .66f * ui, GOLD, false);
        text(g, stamp, x + w - Math.round(140 * ui) - pad, y + Math.round(5 * ui), Math.round(140 * ui), .62f * ui, MUTED, true);
        int top = y + Math.round(18 * ui), visible = h - Math.round(23 * ui);
        var lines = SettlementClient.captionLines();
        double age = time - SettlementSnapshot.INTRO_TICKS - index * snapshot.eventTicks();
        double scroll = SettlementPresentation.scroll(age, snapshot.eventTicks(), lines.size() * 12 * ui, visible);
        withScissor(g, x + pad, top, x + w - pad, top + visible, () -> {
            g.pose().pushPose();
            try {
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
            g.fill(x, y, x + w, y + h, 0xDC141923);
            int col = w / identities.size(), pad = Math.round(7 * ui);
            withScissor(g, x, y, x + w, y + h, () -> {
                for (int i = 0; i < identities.size(); i++) {
                    var actor = SettlementClient.byId.get(identities.get(i));
                    if (actor == null) continue;
                    int left = x + i * col, nameW = (int) (col * .52) - pad;
                    int roleColor = 0xFF000000 | SettlementCaption.readableColor(actor.fact.color() & 0xFFFFFF);
                    if (i > 0) g.fill(left, y + Math.round(4 * ui), left + 1, y + h - Math.round(4 * ui), 0x446F796E);
                    g.fill(left + Math.round(3 * ui), y + Math.round(5 * ui), left + Math.round(4 * ui), y + h - Math.round(5 * ui), roleColor);
                    String name = (actor.fact.id().equals(snapshot.mvp()) ? "MVP · " : "")
                            + (SettlementClient.isDeathMarked(actor) ? "× " : "") + actor.fact.name();
                    int baseline = y + Math.round(5 * ui);
                    labelText(g, name, left + pad, baseline, nameW, .76f * ui, PAPER);
                    String roleName = safeRoleName(actor.role);
                    labelText(g, roleName, left + pad + nameW, baseline, col - nameW - pad * 2, .76f * ui, roleColor);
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
        double top = (frame.time() < SettlementSnapshot.INTRO_TICKS ? 44 : 28) * ui;
        var screen = new SettlementPresentation.Rect(12 * ui, top, layout.width() - 24 * ui, Math.max(0, rail.y() - 5 * ui - top));
        var font = Minecraft.getInstance().font;
        for (var id : selected) {
            var label = SettlementStageRenderer.labels.stream().filter(l -> l.actor().fact.id().equals(id)).findFirst().orElse(null);
            if (label == null) continue;
            var actor = label.actor(); boolean mvp = id.equals(snapshot.mvp());
            String name = (mvp ? "MVP · " : "") + (SettlementClient.isDeathMarked(actor) ? "× " : "") + actor.fact.name();
            double width = Math.min(SettlementPresentation.NAME_MARKER_WIDTH * ui, font.width(name) * .72f * ui + 8 * ui);
            var box = nameplates.place(id, label.x(), label.head().y() - 9 * ui, width,
                    SettlementPresentation.NAME_MARKER_HEIGHT * ui, screen, occupied, 4 * ui, false);
            if (box == null) continue;
            int bx = (int) box.x(), by = (int) box.y(), bw = (int) box.w(), bh = (int) box.h();
            g.fill(bx, by, bx + bw, by + bh, 0xBA141923);
            labelText(g, name, bx + Math.round(4 * ui), by + Math.round(2 * ui), bw - Math.round(8 * ui), .72f * ui, PAPER);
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

    private static void paperPanel(GuiGraphics g, int x, int y, int w, int h, float alpha, float ui) {
        if (alpha <= .01f) return;
        int shift = Math.max(2, Math.round(3 * ui)), cut = Math.max(4, Math.round(7 * ui));
        g.fill(x + shift, y + shift, x + w + shift, y + h + shift, tint(INK, alpha * .25f));
        g.fill(x, y + cut, x + w, y + h, tint(SURFACE, alpha * .96f));
        g.fill(x, y, x + w - cut, y + cut, tint(SURFACE, alpha * .96f));
        g.fill(x, y, x + w - cut, y + 1, tint(GOLD, alpha * .80f));
        g.fill(x, y, x + 2, y + h, tint(RED, alpha * .85f));
        g.fill(x, y + h - 1, x + w, y + h, tint(GOLD, alpha * .65f));
        g.flush(); RenderSystem.disableDepthTest(); RenderSystem.depthMask(false);
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc(); RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bevel = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        quad(bevel, g.pose().last().pose(), x + w - cut, y, x + w - cut, y + cut, x + w, y + cut, x + w - cut, y, tint(SURFACE, alpha * .96f));
        BufferUploader.drawWithShader(bevel.buildOrThrow());
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
    }

    private static void shutters(GuiGraphics g, int w, int h, double time, int duration) {
        double opened = SettlementPresentation.curtainOpen(time)
                * (1 - SettlementClient.smooth((time - duration + 66) / 46));
        float side = (float) (w * .65 * (1 - opened));
        if (side < .5f) return;
        float skew = (float) (w * .04 * (1 - opened));
        g.flush();
        RenderSystem.disableDepthTest(); RenderSystem.depthMask(false);
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = g.pose().last().pose();
        quad(b, m, 0, 0, 0, h, side - skew, h, side + skew, 0, INK);
        quad(b, m, w - side - skew, 0, w - side + skew, h, w, h, w, 0, INK);
        quad(b, m, side + skew - 2, 0, side - skew - 2, h, side - skew, h, side + skew, 0, GOLD);
        quad(b, m, w - side - skew, 0, w - side + skew, h, w - side + skew + 2, h, w - side - skew + 2, 0, GOLD);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
    }

    /** 极细极克制的外边缘短墨线，留出中央 80% 完全通透的 3D 视野。 */
    private static void speedLines(GuiGraphics g, int w, int h, float strength, float ui) {
        if (strength <= .02f) return;
        g.flush();
        RenderSystem.disableDepthTest(); RenderSystem.depthMask(false);
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = g.pose().last().pose();
        float cx = w * .50f, cy = h * .50f, radius = (float) Math.hypot(w, h);
        for (int i = 0; i < 16; i++) {
            double angle = i * Math.PI * 2 / 16 + .12;
            float dx = (float) Math.cos(angle), dy = (float) Math.sin(angle);
            float innerX = cx + dx * w * .41f;
            float innerY = cy + dy * h * .41f;
            float outerX = cx + dx * radius, outerY = cy + dy * radius;
            float thick = 1.4f * ui * strength;
            quad(b, m, innerX - dy * .2f, innerY + dx * .2f, outerX - dy * thick, outerY + dx * thick,
                    outerX + dy * thick, outerY - dx * thick, innerX + dy * .2f, innerY - dx * .2f,
                    tint(PAPER, strength * .32f));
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
