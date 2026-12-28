/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package io.wifi.starrailexpress.client.gui.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.cca.MapVotingComponent;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapBackdropRenderer;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapCapabilitySummary;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapIntroClientCache;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapVoteLayout;
import io.wifi.starrailexpress.client.gui.screen.maprotation.MapIntroDetail;
import io.wifi.starrailexpress.content.vote.client.ChristmasVoteBackdrop;
import io.wifi.starrailexpress.content.vote.client.SpringFestival;
import io.wifi.starrailexpress.content.vote.client.SpringMapVote;
import io.wifi.starrailexpress.content.vote.client.SpringVoteLayout;
import io.wifi.starrailexpress.content.vote.client.VoteStyle;
import io.wifi.starrailexpress.content.vote.client.VoteFlowFrame;
import io.wifi.starrailexpress.content.vote.client.VoteFlowTransition;
import io.wifi.starrailexpress.content.vote.client.VoteModePresentation;
import io.wifi.starrailexpress.network.MapDisplayInfo;
import io.wifi.starrailexpress.network.MapIntroRequestPayload;
import io.wifi.starrailexpress.network.MapIntroSyncPayload;
import io.wifi.starrailexpress.network.VoteForMapPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** One information column, an open landscape, and a browsable destination route. */
public class MapVoteScreen extends Screen {
    private final VoteStyle.Menu styleMenu = new VoteStyle.Menu(() -> lastMapClickIndex = -1);

    private static final long RESULT_COUNTDOWN_MS = 2_500L;
    private static final float COVER_FADE_MS = 480.0F;
    private static final long DOUBLE_CLICK_MS = 400L;

    /** PageUp/PageDown 一次翻几行详情 */
    private static final int DETAIL_PAGE_LINES = 8;
    private final MapBackdropRenderer backdrop = new MapBackdropRenderer(0.28F);
    private final ChristmasMapView christmas = new ChristmasMapView();
    private final List<MapRow> rows = new ArrayList<>();
    private int focusIndex;
    private String votedMapId;
    private String resultMapId;
    private long resultStartedAt;
    private long selectionChangedAt;
    private float routePosition;
    private float resultTitleHeight = 22;
    private boolean introDataReceived;
    private MapCapabilitySummary summary;
    /** 与地图轮换界面同源的完整详情行（MapIntroDetail.build） */
    private List<FormattedCharSequence> detailLines = List.of();
    private String detailCacheKey = "";
    private int detailScroll = 0;
    private int springPageLines = 1;
    private long lastMapClickAt;
    private int lastMapClickIndex = -1;

    public MapVoteScreen() { super(Component.translatable("gui.sre.map_vote.logo")); }

    public static Screen create() {
        return SREClientConfig.instance().useLegacyMapSelector ? new MapSelectorScreen() : new MapVoteScreen();
    }

    @Override
    protected void init() {
        styleMenu.close();
        String focusedId = focused() == null ? null : focused().id();
        rebuildRows();
        int restored = indexOf(resultMapId != null ? resultMapId : focusedId);
        focusIndex = Mth.clamp(restored >= 0 ? restored : focusIndex, 0, Math.max(0, rows.size() - 1));
        routePosition = focusIndex;
        backdrop.resize(width, height);
        if (selectionChangedAt == 0) selectionChangedAt = System.currentTimeMillis();
        summary = MapCapabilitySummary.forMap(targetMapId());
        if (!introDataReceived) ClientPlayNetworking.send(new MapIntroRequestPayload(false));
    }

    public void updateIntroFromPacket(MapIntroSyncPayload payload) {
        MapIntroClientCache.update(payload);
        if (payload == null || payload.isIgnored()) {
            return; // 不兼容/损坏的包：不标记已收到，避免用空数据重建列表
        }
        introDataReceived = true;
        // 候选 id 可能先到、DTO 后到：数据到齐后重建列表（否则会出现空列表）
        rebuildRows();
        summary = MapCapabilitySummary.forMap(targetMapId());
    }

    /** 用当前缓存里的投票候选重建行（候选 id 由投票包给出）。 */
    private void rebuildRows() {
        rows.clear();
        for (var info : MapIntroClientCache.candidates()) {
            rows.add(new MapRow(info));
        }
        if (SREClientConfig.instance().autoSortVotes) {
            rows.sort(Comparator.comparingInt((MapRow row) -> voteCount(row.id())).reversed());
        }
        focusIndex = Mth.clamp(focusIndex, 0, Math.max(0, rows.size() - 1));
    }

    public void showResult(String mapId) {
        styleMenu.close();
        resultMapId = mapId;
        resultStartedAt = System.currentTimeMillis();
        int index = indexOf(mapId);
        if (index >= 0 && index != focusIndex) setFocus(index);
    }

    public boolean isShowingResult() { return resultMapId != null; }

    /** 发车倒计时结束后才在 GUI 内铺黑。 */
    public float guiCoverAmount() {
        if (!isShowingResult()) return 0.0F;
        return VoteFlowFrame.ease((System.currentTimeMillis() - resultStartedAt - RESULT_COUNTDOWN_MS) / COVER_FADE_MS);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return !isShowingResult(); }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (isShowingResult() && OpeningPresentationCoordinator.shouldCoverVoteGui()) {
            g.fill(0, 0, width, height, 0xFF000000);
            return;
        }
        if (VoteStyle.isSpring()) {
            SpringFestival.backdrop(g, width, height, backdrop.animTime(), isShowingResult());
            return;
        }
        if (useChristmasView()) {
            christmas.background.render(g, width, height, backdrop.animTime());
            return;
        }
        backdrop.renderBackdrop(g);
        g.fillGradient(0, 0, width, Math.min(height, 120), 0xED120D08, 0x00120D08);
        g.fillGradient(0, Math.max(0, height - 140), width, height, 0x00120D08, 0xF00B0907);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (isShowingResult() && OpeningPresentationCoordinator.shouldCoverVoteGui()) {
            g.fill(0, 0, width, height, 0xFF000000);
            return;
        }
        float dt = backdrop.advance(targetMapId());
        if (VoteStyle.current() != VoteStyle.CLASSIC) {
            super.render(g, mouseX, mouseY, partialTick);
            if (VoteStyle.isSpring()) renderSpring(g, styleMenu.isOpen() ? -1 : mouseX, mouseY, System.currentTimeMillis(), dt);
            else christmas.render(g, mouseX, mouseY, dt);
            if (!isShowingResult()) styleMenu.render(g, font, width, mouseX, mouseY);
            VoteFlowTransition.render(g, width, height);
            return;
        }
        routePosition = MapUiGraphics.approach(routePosition, focusIndex, dt, 13);
        var l = MapVoteLayout.of(width, height);
        super.render(g, mouseX, mouseY, partialTick);
        var voting = votingComponent();
        VoteFlowFrame.renderProgress(g, font, l.board(),
                isShowingResult() ? VoteFlowFrame.STEP_START : VoteFlowFrame.STEP_MAP, modeName(),
                isShowingResult() ? -1 : remainingSeconds(),
                voting == null || io.wifi.starrailexpress.content.vote.RolePoolVote.supportsMode(voting.getPresetGameMode()));
        renderDestination(g, l);
        float result = resultProgress();
        if (result < 1) {
            renderRoute(g, mouseX, mouseY, l, dt, 1 - result);
            renderActions(g, l, 1 - result);
        }
        if (isShowingResult()) renderDeparture(g, l, result);
        else styleMenu.render(g, font, width, mouseX, mouseY);
        VoteFlowTransition.render(g, width, height);
    }

    /** 复用官服的站牌与圣诞站台，切换风格不重开屏幕，也不重置投票、倒计时或幕布。 */
    public void renderResultOverlay(GuiGraphics g, int mouseX, int mouseY, float opacity) {
        if (opacity > .55F && !VoteStyle.isSpring()) {
            float dt = backdrop.advance(resultMapId);
            if (useChristmasView()) {
                christmas.background.render(g, width, height, backdrop.animTime());
                christmas.render(g, mouseX, mouseY, dt);
            } else {
                backdrop.renderBackdrop(g);
                g.fill(0, 0, width, height, 0x98080604);
                var layout = MapVoteLayout.of(width, height);
                renderDestination(g, layout);
                renderDeparture(g, layout, 1);
            }
            int shade = Math.round(255 * (1 - opacity) / .45F);
            if (shade > 0) g.fill(0, 0, width, height, shade << 24);
        }
        styleMenu.render(g, font, width, mouseX, mouseY);
    }

    private void renderSpring(GuiGraphics g, int mouseX, int mouseY, long now, float dt) {
        SpringFestival.header(g, font, width, height, isShowingResult() ? "result" : "map",
                isShowingResult() ? -1 : remainingSeconds());
        if (isShowingResult()) {
            long elapsed = Math.max(0, now - resultStartedAt);
            SpringMapVote.finale(g, font, width, height, resultName(), modeName(), departureStatus(elapsed), elapsed);
            return;
        }
        if (rows.isEmpty()) {
            SpringMapVote.empty(g, font, width, height);
            return;
        }
        var layout = SpringVoteLayout.maps(width, height, rows.size(), focusIndex);
        int hovered = layout.rowAt(mouseX, mouseY);
        SpringMapVote.navigation(g, font, layout, rows.size(), mouseX, mouseY, width, height);
        for (int i = 0; i < layout.count(); i++) {
            int index = layout.first() + i;
            MapRow row = rows.get(index);
            row.hover = MapUiGraphics.approach(row.hover, hovered == index ? 1 : 0, dt, 14);
            SpringMapVote.row(g, font, layout.row(i), row.name(), voteCount(row.id()), row.info.canSelect(),
                    index == focusIndex, row.id().equals(votedMapId), row.hover);
        }
        MapRow row = focused();
        SpringMapVote.destination(g, font, layout, row.id(), row.name(), capacity(row), modeName(),
                row.info.canSelect(), row.id().equals(votedMapId), mouseX, mouseY);
        var detail = layout.detail();
        renderSpringDetails(g, row, detail);
    }

    private void renderSpringDetails(GuiGraphics g, MapRow row, SpringVoteLayout.Box detail) {
        int tx = detail.x(), lineY = detail.y(), tw = detail.w(), bottom = detail.bottom();
        int lineH = detail.h() < 90 ? 11 : 15;
        float scale = tw >= 225 ? 1.15F : 1;
        ensureDetail(row, (int) ((tw - 6) / scale));
        int visible = Math.max(1, (bottom - lineY + 2) / lineH);
        springPageLines = visible;
        int maxScroll = Math.max(0, detailLines.size() - visible);
        detailScroll = Mth.clamp(detailScroll, 0, maxScroll);
        g.enableScissor(tx, lineY, tx + tw, bottom + 2);
        g.pose().pushPose();
        g.pose().translate(tx, lineY, 0);
        g.pose().scale(scale, scale, 1);
        for (int i = 0; i < visible && i + detailScroll < detailLines.size(); i++) {
            g.drawString(font, detailLines.get(i + detailScroll), 0, Math.round(i * lineH / scale), 0xFFFFF2D9, false);
        }
        g.pose().popPose();
        if (maxScroll > 0) {
            int track = bottom - lineY;
            int thumb = Math.max(6, track * visible / detailLines.size());
            int pos = lineY + (track - thumb) * detailScroll / maxScroll;
            g.fill(tx + tw - 2, lineY, tx + tw, bottom, 0xFF76322A);
            g.fill(tx + tw - 2, pos, tx + tw, pos + thumb, 0xFFFFDA92);
        }
        g.disableScissor();
    }

    private static Component departureStatus(long elapsed) {
        if (OpeningPresentationCoordinator.shouldCoverVoteGui()) return Component.translatable("gui.sre.spring.loading");
        return elapsed < RESULT_COUNTDOWN_MS
                ? Component.translatable("gui.sre.map_vote.result_countdown", String.format(java.util.Locale.ROOT,
                        "%.1f", (RESULT_COUNTDOWN_MS - elapsed) / 1000F))
                : Component.translatable("gui.sre.map_vote.result_departing");
    }

    private void renderDestination(GuiGraphics g, MapVoteLayout l) {
        MapRow row = focused();
        if (row == null && !isShowingResult()) {
            VoteFlowFrame.scaledCentered(g, font, Component.translatable("gui.sre.map_vote.empty"),
                    width / 2.0F, height / 2.0F, 1, VoteFlowFrame.MUTED);
            return;
        }
        float result = resultProgress();
        float enter = VoteFlowFrame.ease((System.currentTimeMillis() - selectionChangedAt) / 280.0F);
        int alpha = Math.round(255 * enter);
        int detailAlpha = Math.round(alpha * (1 - result));
        int x = l.contentX() + 8, y = l.contentY();
        // A continuous edge wash keeps the landscape readable without nesting panels.
        if (detailAlpha > 0) {
            int washWidth = l.infoWidth() + 32;
            for (int band = 0; band < 24; band++) {
                float strength = 1 - band / 24.0F;
                g.fill(x - 12 + band * washWidth / 24, y - 5,
                        x - 12 + (band + 1) * washWidth / 24, y + l.contentHeight(),
                        VoteFlowFrame.withAlpha(0xFF0C0906, Math.round(155 * strength * detailAlpha / 255.0F)));
            }
        }
        Component name = Component.literal(isShowingResult() ? resultName() : row.name())
                .withStyle(ChatFormatting.BOLD);
        float titleScale = l.compact() ? 1.5F : 2.15F;
        var titleLines = font.split(name, Math.max(1, (int) ((l.infoWidth() - 12) / titleScale)));
        if (titleLines.size() > 2) {
            titleScale = Math.min(titleScale, (l.infoWidth() - 12.0F) * 1.7F / Math.max(1, font.width(name)));
            titleLines = font.split(name, Math.max(1, (int) ((l.infoWidth() - 12) / titleScale)));
        }
        int titleHeight = Math.round(titleLines.size() * (font.lineHeight + 3) * titleScale);
        int titleY = y + 18;
        if (detailAlpha > 3)
            g.drawString(font, Component.translatable("gui.sre.map_vote.destination", String.format("%02d", focusIndex + 1)),
                    x, y, VoteFlowFrame.withAlpha(VoteFlowFrame.GOLD_DIM, detailAlpha), false);
        if (isShowingResult()) {
            int widestLine = titleLines.stream().mapToInt(font::width).max().orElse(1);
            float targetScale = Math.min(l.compact() ? 1.9F : 2.6F,
                    (l.contentWidth() - 20.0F) / Math.max(1, widestLine));
            float scale = Mth.lerp(result, titleScale, targetScale);
            resultTitleHeight = ((titleLines.size() - 1) * (font.lineHeight + 3) + font.lineHeight) * targetScale;
            for (int i = 0; i < titleLines.size(); i++) {
                var line = titleLines.get(i);
                g.pose().pushPose();
                g.pose().translate(Mth.lerp(result, x, width / 2.0F - font.width(line) * scale / 2),
                        Mth.lerp(result, titleY + i * (font.lineHeight + 3) * titleScale,
                                height / 2.0F - resultTitleHeight / 2 + i * (font.lineHeight + 3) * targetScale), 0);
                g.pose().scale(scale, scale, 1);
                if (alpha > 3) g.drawString(font, line, 0, 0, VoteFlowFrame.withAlpha(VoteFlowFrame.TEXT, alpha), false);
                g.pose().popPose();
            }
        } else if (alpha > 3) {
            g.pose().pushPose();
            g.pose().translate(x + (1 - enter) * 10, titleY, 0);
            g.pose().scale(titleScale, titleScale, 1);
            int lineY = 0;
            for (var line : titleLines) {
                g.drawString(font, line, 0, lineY, VoteFlowFrame.withAlpha(VoteFlowFrame.TEXT, alpha), false);
                lineY += font.lineHeight + 3;
            }
            g.pose().popPose();
        }
        if (detailAlpha <= 3 || row == null) return;
        int metaY = titleY + titleHeight + 1;
        int bottom = y + l.contentHeight() - 4;
        g.enableScissor(x, y, x + l.infoWidth(), y + l.contentHeight());
        if (metaY + 9 <= bottom) {
            Component meta = Component.empty().append(capacity(row)).append("   /   ")
                    .append(Component.translatable("gui.sre.map_vote.votes", voteCount(row.id())));
            g.drawString(font, MapUiGraphics.clip(font, meta.getString(), l.infoWidth() - 12), x, metaY,
                    VoteFlowFrame.withAlpha(VoteFlowFrame.GOLD_DIM, detailAlpha), false);
        }
        int textY = metaY + 21;
        g.fill(x, textY - 7, x + Math.round(Math.min(180, l.infoWidth() - 12) * enter), textY - 6,
                VoteFlowFrame.withAlpha(VoteFlowFrame.GOLD, Math.round(detailAlpha * 0.55F)));
        // 非紧凑布局把描述压到 2 行，腾出的空间给完整属性详情
        int maxLines = Math.min(2, Math.max(0, (bottom - textY - 25) / 13));
        var lines = font.split(row.description(), l.infoWidth() - 12);
        for (int i = 0; i < Math.min(maxLines, lines.size()); i++) {
            g.drawString(font, lines.get(i), x, textY, VoteFlowFrame.withAlpha(0xFFD8C9AC, detailAlpha), false);
            textY += 13;
        }
        if (textY + 20 < bottom) textY += 9;
        if (l.compact()) {
            // 窗口太矮时退回简短摘要（否则一行详情都放不下）
            if (summary != null) {
                for (Component rule : summary.ruleLines(2)) {
                    if (textY + 10 > bottom) break;
                    g.fill(x, textY + 3, x + 3, textY + 6, VoteFlowFrame.withAlpha(VoteFlowFrame.GOLD_DIM, detailAlpha));
                    g.drawString(font, MapUiGraphics.clip(font, rule.getString(), l.infoWidth() - 22), x + 11, textY,
                            VoteFlowFrame.withAlpha(VoteFlowFrame.MUTED, detailAlpha), false);
                    textY += 15;
                }
            }
            g.disableScissor();
            return;
        }
        // 与地图轮换界面显示同样多的信息：完整的属性/投票/特殊职业行，可 PageUp/PageDown 翻看
        ensureDetail(row, l.infoWidth() - 26);
        int lineH = 13;
        int viewTop = textY;
        int viewHeight = Math.max(0, bottom - viewTop);
        int visible = Math.max(1, viewHeight / lineH);
        int maxScroll = Math.max(0, detailLines.size() - visible);
        detailScroll = Mth.clamp(detailScroll, 0, maxScroll);
        int end = Math.min(detailLines.size(), detailScroll + visible);
        for (int i = detailScroll; i < end; i++) {
            FormattedCharSequence line = detailLines.get(i);
            int lineY = viewTop + (i - detailScroll) * lineH;
            g.drawString(font, line, x, lineY, VoteFlowFrame.withAlpha(0xFFD8C9AC, detailAlpha), false);
        }
        if (maxScroll > 0) {
            // 右侧细滚动条 + 位置提示
            int trackX = x + l.infoWidth() - 6;
            g.fill(trackX, viewTop, trackX + 2, viewTop + visible * lineH,
                    VoteFlowFrame.withAlpha(0xFF000000, Math.round(detailAlpha * 0.35F)));
            int thumbH = Math.max(10, visible * visible * lineH / (detailLines.size() * lineH));
            int thumbY = viewTop + (visible * lineH - thumbH) * detailScroll / maxScroll;
            g.fill(trackX, thumbY, trackX + 2, thumbY + thumbH,
                    VoteFlowFrame.withAlpha(VoteFlowFrame.GOLD, detailAlpha));
        }
        g.disableScissor();
    }

    private void renderRoute(GuiGraphics g, int mouseX, int mouseY, MapVoteLayout l, float dt, float visibility) {
        int y = l.routeY(), a = Math.round(visibility * 255);
        int left = l.routeLeft(), right = l.routeRight();
        g.fill(l.contentX(), y - 7, l.contentX() + l.contentWidth(), y - 6,
                VoteFlowFrame.withAlpha(VoteFlowFrame.GOLD_DIM, Math.round(a * 0.28F)));
        g.enableScissor(left, y, right, y + l.routeHeight());
        g.pose().pushPose();
        g.pose().translate(0, (1 - visibility) * 24, 0);
        int stride = l.stationWidth() + 6;
        float center = (left + right) / 2.0F;
        int totalVotes = rows.stream().mapToInt(row -> voteCount(row.id())).sum();
        int hovered = isShowingResult() ? -1 : stationAt(mouseX, mouseY, l);
        for (int i = 0; i < rows.size(); i++) {
            int x = Math.round(center + (i - routePosition) * stride - l.stationWidth() / 2.0F);
            if (x + l.stationWidth() < left || x > right) continue;
            MapRow row = rows.get(i);
            boolean focused = focusIndex == i;
            row.hover = MapUiGraphics.approach(row.hover, hovered == i || focused ? 1 : 0, dt, 14);
            boolean voted = row.id().equals(votedMapId);
            int top = y + 4 - Math.round(row.hover * 3);
            g.fillGradient(x, top, x + l.stationWidth(), y + l.routeHeight() - 3,
                    VoteFlowFrame.withAlpha(0xFF6C512B, Math.round((18 + row.hover * 40) * visibility)),
                    VoteFlowFrame.withAlpha(0xFF17100A, Math.round(85 * visibility)));
            g.fill(x, top, x + l.stationWidth(), top + 1,
                    VoteFlowFrame.withAlpha(focused ? VoteFlowFrame.GOLD : VoteFlowFrame.MUTED,
                            Math.round(a * (focused ? 1 : 0.25F))));
            int color = !row.info.canSelect() ? VoteFlowFrame.MUTED : focused ? VoteFlowFrame.TEXT : SRETheme.BODY;
            if (voted) g.fill(x + 7, top + 9, x + 10, top + 12, VoteFlowFrame.withAlpha(VoteFlowFrame.GOLD, a));
            String name = MapUiGraphics.clip(font, row.name(), l.stationWidth() - 22);
            drawScaled(g, Component.literal(name), x + 8 + (voted ? 6 : 0), top + 8, 1,
                    VoteFlowFrame.withAlpha(color, a));
            Component votes = row.info.canSelect() ? Component.translatable("gui.sre.map_vote.votes", voteCount(row.id()))
                    : Component.translatable("gui.sre.map_vote.unavailable");
            if (a > 3) g.drawString(font, MapUiGraphics.clip(font, votes.getString(), l.stationWidth() - 16),
                    x + 8, top + 23, VoteFlowFrame.withAlpha(voted ? VoteFlowFrame.GOLD_DIM : VoteFlowFrame.MUTED, a), false);
            if (l.routeHeight() > 55) {
                int railY = y + l.routeHeight() - 12;
                g.fill(x + 8, railY, x + l.stationWidth() - 8, railY + 1,
                        VoteFlowFrame.withAlpha(VoteFlowFrame.MUTED, a / 4));
                float share = totalVotes == 0 ? 0 : voteCount(row.id()) / (float) totalVotes;
                g.fill(x + 8, railY, x + 8 + Math.round((l.stationWidth() - 16) * share), railY + 1,
                        VoteFlowFrame.withAlpha(VoteFlowFrame.GOLD_DIM, a));
            }
        }
        g.pose().popPose();
        g.disableScissor();
        drawArrow(g, l.contentX(), y + 10, "‹", focusIndex > 0, visibility);
        drawArrow(g, l.contentX() + l.contentWidth() - 16, y + 10, "›", focusIndex < rows.size() - 1, visibility);
    }

    private void renderActions(GuiGraphics g, MapVoteLayout l, float visibility) {
        int alpha = Math.round(255 * visibility);
        if (alpha <= 3) return;
        int y = l.footerY() + Math.round((1 - visibility) * 12);
        boolean selected = focused() != null && focused().id().equals(votedMapId);
        Component hint = Component.translatable("gui.sre.map_vote.browse_hint",
                rows.isEmpty() ? 0 : focusIndex + 1, rows.size());
        if (selected) {
            hint = Component.empty().append(hint).append("  ·  ")
                    .append(Component.translatable("gui.sre.vote_flow.voted"));
        }
        g.drawString(font, MapUiGraphics.clip(font, hint.getString(), l.contentWidth()),
                l.contentX(), y + 7,
                VoteFlowFrame.withAlpha(selected ? VoteFlowFrame.GOLD_DIM : VoteFlowFrame.MUTED, alpha), false);
    }

    private void renderDeparture(GuiGraphics g, MapVoteLayout l, float progress) {
        int alpha = Math.round(255 * progress);
        if (alpha <= 3) return;
        float centerX = width / 2.0F, centerY = height / 2.0F;
        VoteFlowFrame.scaledCentered(g, font, Component.translatable("gui.sre.map_vote.result_title"),
                centerX, centerY - resultTitleHeight / 2 - 22, 1, VoteFlowFrame.withAlpha(VoteFlowFrame.GOLD_DIM, alpha));
        int half = Math.round(Math.min(155, l.contentWidth() * 0.34F) * progress);
        int railY = Math.round(centerY + resultTitleHeight / 2 + 14);
        g.fill(Math.round(centerX) - half, railY, Math.round(centerX) + half, railY + 1,
                VoteFlowFrame.withAlpha(VoteFlowFrame.GOLD_DIM, alpha / 2));
        long elapsed = System.currentTimeMillis() - resultStartedAt;
        Component status = departureStatus(elapsed);
        VoteFlowFrame.scaledCentered(g, font, status, centerX, railY + 13, 1,
                VoteFlowFrame.withAlpha(VoteFlowFrame.MUTED, alpha));
        float travel = Mth.clamp(elapsed / (float) RESULT_COUNTDOWN_MS, 0, 1);
        int end = Math.round(centerX - half + 2 * half * travel);
        g.fill(Math.round(centerX) - half, railY, end, railY + 1,
                VoteFlowFrame.withAlpha(VoteFlowFrame.GOLD, alpha));
    }

    private void drawArrow(GuiGraphics g, int x, int y, String label, boolean enabled, float alpha) {
        drawScaled(g, Component.literal(label), x + 3, y + 3, 1.6F,
                VoteFlowFrame.withAlpha(enabled ? VoteFlowFrame.GOLD_DIM : VoteFlowFrame.MUTED,
                        Math.round((enabled ? 255 : 90) * alpha)));
    }
    private float resultProgress() {
        return isShowingResult() ? VoteFlowFrame.ease((System.currentTimeMillis() - resultStartedAt) / 420.0F) : 0;
    }

    private int stationAt(double mouseX, double mouseY, MapVoteLayout l) {
        if (mouseX < l.routeLeft() || mouseX >= l.routeRight() || mouseY < l.routeY()
                || mouseY >= l.routeY() + l.routeHeight()) return -1;
        float center = (l.routeLeft() + l.routeRight()) / 2.0F;
        int index = Math.round((float) ((mouseX - center) / (l.stationWidth() + 6) + routePosition));
        if (index < 0 || index >= rows.size()) return -1;
        float stationCenter = center + (index - routePosition) * (l.stationWidth() + 6);
        return Math.abs(mouseX - stationCenter) <= l.stationWidth() / 2.0F ? index : -1;
    }
    private boolean insideDestination(double mouseX, double mouseY, MapVoteLayout l) {
        return mouseX >= l.contentX() && mouseX < l.contentX() + l.infoWidth()
                && mouseY >= l.contentY() && mouseY < l.routeY();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (styleMenu.click(width, mouseX, mouseY, button)) {
            lastMapClickIndex = -1;
            return true;
        }
        if (isShowingResult()) return true;
        if (button == 0 && useChristmasView()) {
            return christmas.click(mouseX, mouseY) || super.mouseClicked(mouseX, mouseY, button);
        }
        if (button == 0) {
            if (VoteStyle.isSpring()) {
                if (rows.isEmpty()) return false;
                var layout = SpringVoteLayout.maps(width, height, rows.size(), focusIndex);
                int index = layout.rowAt(mouseX, mouseY);
                if (index >= 0) {
                    handleMapClick(index);
                    return true;
                }
                if (layout.inWindow(mouseX, mouseY)) {
                    handleMapClick(focusIndex);
                    return true;
                }
                lastMapClickIndex = -1;
                if (layout.submit().contains(mouseX, mouseY)) {
                    submitFocused();
                    return true;
                }
                int step = layout.turn(mouseX, mouseY, rows.size());
                if (step != 0) moveFocus(step);
                return step != 0;
            }
            var l = MapVoteLayout.of(width, height);
            int index = stationAt(mouseX, mouseY, l);
            if (index >= 0) {
                handleMapClick(index);
                return true;
            }
            if (insideDestination(mouseX, mouseY, l) && focused() != null) {
                handleMapClick(focusIndex);
                return true;
            }
            if (mouseY >= l.routeY() && mouseY < l.routeY() + l.routeHeight()) {
                if (mouseX >= l.contentX() && mouseX < l.routeLeft()) { moveFocus(-1); return true; }
                if (mouseX >= l.routeRight() && mouseX < l.contentX() + l.contentWidth()) { moveFocus(1); return true; }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (styleMenu.isOpen()) return true;
        if (isShowingResult()) return true;
        double amount = verticalAmount != 0 ? verticalAmount : -horizontalAmount;
        if (amount != 0) moveFocus(amount < 0 ? 1 : -1);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (styleMenu.keyPressed(keyCode)) return true;
        if (isShowingResult()) {
            // 结果铺黑期间允许用 ESC 打开暂停菜单，作为手动脱困出口
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                minecraft.setScreen(new WithParentScreenPauseScreen(this, true));
            }
            return true;
        }
        int pageLines = switch (VoteStyle.current()) {
            case SPRING -> springPageLines;
            case CHRISTMAS -> christmas.detailPageLines;
            case CLASSIC -> DETAIL_PAGE_LINES;
        };
        switch (keyCode) {
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_DOWN -> { moveFocus(1); return true; }
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_UP -> { moveFocus(-1); return true; }
            case GLFW.GLFW_KEY_HOME -> { moveFocus(-focusIndex); return true; }
            case GLFW.GLFW_KEY_END -> { moveFocus(rows.size() - 1 - focusIndex); return true; }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> { submitFocused(); return true; }
            case GLFW.GLFW_KEY_PAGE_UP -> { detailScroll = Math.max(0, detailScroll - pageLines); return true; }
            case GLFW.GLFW_KEY_PAGE_DOWN -> {
                detailScroll = Math.min(Math.max(0, detailLines.size()), detailScroll + pageLines);
                return true;
            }
            default -> { return super.keyPressed(keyCode, scanCode, modifiers); }
        }
    }

    private void handleMapClick(int index) {
        long now = System.currentTimeMillis();
        boolean doubleClick = index == lastMapClickIndex && now - lastMapClickAt <= DOUBLE_CLICK_MS;
        lastMapClickIndex = index;
        lastMapClickAt = now;
        if (index != focusIndex) moveFocus(index - focusIndex);
        if (doubleClick) submitFocused();
    }

    private void moveFocus(int direction) {
        if (rows.isEmpty()) return;
        int next = Mth.clamp(focusIndex + direction, 0, rows.size() - 1);
        if (next == focusIndex) return;
        setFocus(next);
        playClick(1.15F);
    }
    private void setFocus(int index) {
        if (rows.isEmpty()) return;
        focusIndex = Mth.clamp(index, 0, rows.size() - 1);
        selectionChangedAt = System.currentTimeMillis();
        summary = MapCapabilitySummary.forMap(targetMapId());
        detailCacheKey = "";
        detailScroll = 0;
    }

    /** 详情行：聚焦地图变化或换行宽时重建（内容与地图轮换界面完全一致）。 */
    private void ensureDetail(MapRow row, int wrapW) {
        if (row == null) {
            detailLines = List.of();
            detailCacheKey = "";
            return;
        }
        VoteStyle style = VoteStyle.current();
        String key = row.id() + "|" + wrapW + "|" + style;
        if (key.equals(detailCacheKey)) {
            return;
        }
        boolean sameRow = detailCacheKey.startsWith(row.id() + "|");
        detailCacheKey = key;
        // 投票界面自己已有大标题，详情不重复输出「名称 + ID」
        detailLines = MapIntroDetail.build(font, Math.max(60, wrapW), row.info, false);
        if (style != VoteStyle.CLASSIC) {
            var lines = new ArrayList<>(font.split(row.description(), wrapW));
            if (summary != null) {
                for (Component rule : summary.ruleLines(2)) lines.addAll(font.split(rule, wrapW));
            }
            lines.addAll(detailLines);
            // 新春深漆面和圣诞浅色明信片共用详情，只调整墨色，不改动经典布局的样式。
            int emphasis = style == VoteStyle.SPRING ? 0xFFFFDA92 : ChristmasMapView.RED;
            int body = style == VoteStyle.SPRING ? 0xFFFFF2D9 : ChristmasMapView.NAVY;
            detailLines = lines.stream().<FormattedCharSequence>map(line -> sink -> line.accept((index, textStyle, codePoint) ->
                    sink.accept(index, textStyle.withColor(textStyle.isBold() ? emphasis : body), codePoint))).toList();
        }
        if (!sameRow) {
            detailScroll = 0;
        }
    }
    private boolean canVote() {
        MapRow row = focused();
        var voting = votingComponent();
        return row != null && voting != null && voting.isVotingActive() && row.info.canSelect();
    }
    private void submitFocused() {
        if (!canVote() || focused().id().equals(votedMapId)) return;
        ClientPlayNetworking.send(new VoteForMapPayload(focused().id()));
        votedMapId = focused().id();
        christmas.votedAt = System.currentTimeMillis();
        playClick(0.95F);
    }
    private void playClick(float pitch) {
        if (minecraft != null && minecraft.player != null)
            minecraft.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.35F, pitch);
    }
    private MapRow focused() { return rows.isEmpty() ? null : rows.get(Mth.clamp(focusIndex, 0, rows.size() - 1)); }
    private String targetMapId() { return resultMapId != null ? resultMapId : focused() == null ? null : focused().id(); }
    private int indexOf(String id) {
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).id().equals(id)) return i;
        return -1;
    }
    private String resultName() {
        int index = indexOf(resultMapId);
        if (index >= 0) return rows.get(index).name();
        var map = MapIntroClientCache.get(resultMapId);
        String value = map == null ? resultMapId : map.displayName();
        return value == null || value.isBlank() ? resultMapId : Component.translatableWithFallback(value, value).getString();
    }
    private MapVotingComponent votingComponent() {
        return minecraft == null || minecraft.level == null ? null : MapVotingComponent.KEY.get(minecraft.level);
    }
    private int remainingSeconds() {
        var voting = votingComponent();
        return voting == null || !voting.isVotingActive() ? -1 : Math.max(0, (voting.getVotingTimeLeft() + 19) / 20);
    }
    private int voteCount(String id) { var voting = votingComponent(); return voting == null ? 0 : voting.getVoteCount(id); }
    private String modeName() {
        var voting = votingComponent();
        if (voting == null) return "";
        String mode = voting.getPresetGameMode();
        String path = VoteModePresentation.path(mode);
        Component fallback = Component.translatableWithFallback("game_mode.noellesroles." + path,
                Component.translatableWithFallback("game_mode.starrailexpress." + path, path).getString());
        return VoteModePresentation.name(mode, fallback).getString();
    }
    private static Component capacity(MapRow row) {
        int min = row.info.minCount();
        int max = row.info.maxCount();
        if (min > 0 && max > 0) return Component.translatable("gui.sre.map_vote.capacity", min, max);
        if (max > 0) return Component.translatable("gui.sre.map_vote.capacity_max", max);
        return Component.translatable("gui.sre.map_vote.capacity_unlimited");
    }
    private void drawScaled(GuiGraphics g, Component text, float x, float y, float scale, int color) {
        if ((color >>> 24) <= 3) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    private boolean useChristmasView() {
        return VoteStyle.isChristmas();
    }

    /** 仅替换投票阶段的绘制和命中区域，复用外层的地图、焦点和投票处理。 */
    private final class ChristmasMapView {
        private static final int PAPER = 0xFFFFF2D9;
        private static final int BRASS = 0xFFBC945B;
        private static final int GOLD = 0xFFFFDA92;
        private static final int NAVY = 0xFF1C2943;
        private static final int ICE = 0xFFDBE4FA;
        private static final int RED = 0xFF982629;
        private static final ResourceLocation POSTCARD = art("postcard");
        private static final ResourceLocation SEAL = art("seal");
        private static final ResourceLocation TRAIN = art("departure_train");
        private static final ResourceLocation PLATFORM = art("platform");
        private static final int TRAIN_FRAMES = 16;
        private static final int TRAIN_WIDTH = 288;
        private static final int TRAIN_HEIGHT = 80;
        private final ChristmasVoteBackdrop background = new ChristmasVoteBackdrop();
        private long votedAt;
        private int detailPageLines = 1;

        private static ResourceLocation art(String name) {
            return ResourceLocation.fromNamespaceAndPath("starrailexpress", "textures/gui/vote/christmas/" + name + ".png");
        }

        private void render(GuiGraphics g, int mouseX, int mouseY, float dt) {
            var l = ChristmasMapVoteLayout.of(width, height);
            ChristmasVoteBackdrop.renderHeader(g, font, width, l.header(),
                    isShowingResult() ? VoteFlowFrame.STEP_START : VoteFlowFrame.STEP_MAP);
            if (isShowingResult()) {
                renderDeparture(g, l, System.currentTimeMillis());
            } else if (rows.isEmpty()) {
                int cy = height / 2;
                g.fill(l.contentX(), cy - 15, l.contentX() + l.contentWidth(), cy + 15, NAVY);
                centered(g, Component.translatable("gui.sre.map_vote.empty"), width / 2, cy, l.contentWidth() - 12, 1, PAPER);
            } else {
                routePosition = MapUiGraphics.approach(routePosition, focusIndex, dt, 15);
                renderDestination(g, l, System.currentTimeMillis());
                renderRoute(g, mouseX, mouseY, l, dt);
                renderActions(g, l);
            }
        }

        private void renderDestination(GuiGraphics g, ChristmasMapVoteLayout l, long now) {
            MapRow row = focused();
            int x = l.contentX(), y = l.contentY(), w = l.contentWidth(), h = l.contentHeight();
            int border = l.compact() ? 4 : 7;
            int photoW = w - l.infoWidth();
            int split = x + photoW;
            int caption = l.compact() ? 16 : 24;
            int photoH = h - border * 2 - caption;
            int photoX = x + border, photoY = y + border;
            float enter = VoteFlowFrame.ease((now - selectionChangedAt) / 260F);
            int slide = Math.round((1 - enter) * 12);
            g.fill(x + 2, y + 4, x + w + 2, y + h + 4, 0x70060912);
            g.fill(x, y, x + w, y + h, PAPER);
            g.renderOutline(x, y, w, h, BRASS);
            g.fillGradient(split, y + 1, x + w - 1, y + h - 1, 0xFFFFF6E5, 0xFFF9E6C7);
            g.fill(split, y + border, split + 1, y + h - border, 0xFFD8B98A);

            ResourceLocation texture = MapUiGraphics.thumbnailTexture(row.id());
            g.enableScissor(photoX, photoY, split - border, photoY + photoH);
            MapUiGraphics.drawCover(g, texture != null ? texture : POSTCARD, photoX - slide, photoY,
                    photoW - 2 * border + slide, photoH);
            g.disableScissor();
            int stamp = Math.clamp(photoH / 4, 16, 40);
            int sx = split - border - stamp - 5, sy = photoY + 5;
            g.fill(sx, sy, sx + stamp, sy + stamp, PAPER);
            g.renderOutline(sx + 1, sy + 1, stamp - 2, stamp - 2, BRASS);
            RenderSystem.enableBlend();
            ChristmasVoteBackdrop.globe(g, focusIndex, sx + 2, sy + 2, stamp - 4);
            RenderSystem.disableBlend();
            Component station = Component.translatable("gui.sre.map_vote.destination", String.format(java.util.Locale.ROOT, "%02d", focusIndex + 1));
            int captionY = photoY + photoH + caption / 2;
            int captionW = photoW - border * 2;
            String mode = modeName();
            if (mode.isBlank() || font.width(station) + font.width(mode) + 10 > captionW) {
                centered(g, mode.isBlank() ? station : Component.literal(mode), x + photoW / 2, captionY, captionW, 1, NAVY);
            } else {
                g.drawString(font, station, photoX, captionY - 4, RED, false);
                g.drawString(font, mode, split - border - font.width(mode), captionY - 4, NAVY, false);
            }
            if (row.id().equals(votedMapId)) {
                float impact = 1 - VoteFlowFrame.ease((now - votedAt) / 210F);
                int size = Math.min(80, Math.min(photoW / 2, Math.round(photoH * .52F)));
                g.pose().pushPose();
                g.pose().translate(photoX + size * .65F, photoY + photoH - size * .42F, 0);
                g.pose().mulPose(Axis.ZP.rotationDegrees(-11));
                float scale = 1 + .15F * impact;
                g.pose().scale(scale, scale, 1);
                g.fill(-size / 2, -size / 5, size / 2, size / 5, 0xEEFFF0CB);
                RenderSystem.enableBlend();
                g.blit(SEAL, -size / 2, -size * 7 / 30, size, size * 7 / 15, 0, 0, 180, 84, 180, 84);
                RenderSystem.disableBlend();
                centered(g, Component.translatable("gui.sre.vote_flow.voted").withStyle(ChatFormatting.BOLD), 0, 0, size * 2 / 3, 1.4F, RED);
                g.pose().popPose();
            }

            int inset = l.compact() ? 9 : 15;
            int tx = split + inset, tw = l.infoWidth() - 2 * inset - border;
            int top = y + border + inset, bottom = y + h - border - inset;
            Component name = Component.literal(row.name()).withStyle(ChatFormatting.BOLD);
            float scale = Math.min(l.compact() ? 1.5F : 2F, (tw - slide) / (float) Math.max(1, font.width(name)));
            drawScaled(g, name, tx + slide, top, scale, NAVY);
            int metaY = top + (l.compact() ? 17 : 28);
            Component meta = Component.empty().append(capacity(row)).append("   /   ").append(row.info.canSelect()
                    ? Component.translatable("gui.sre.map_vote.votes", voteCount(row.id()))
                    : Component.translatable("gui.sre.map_vote.unavailable"));
            g.drawString(font, MapUiGraphics.clip(font, meta.getString(), tw), tx, metaY, RED, false);
            int lineY = metaY + (l.compact() ? 13 : 17);
            g.fill(tx, lineY, tx + tw, lineY + 1, 0xFFD2AC78);
            lineY += l.compact() ? 4 : 8;
            ensureDetail(row, tw - 6);
            int lineH = l.compact() ? 11 : 13;
            int visible = Math.max(1, (bottom - lineY + 2) / lineH);
            detailPageLines = visible;
            int maxScroll = Math.max(0, detailLines.size() - visible);
            detailScroll = Mth.clamp(detailScroll, 0, maxScroll);
            g.enableScissor(tx, lineY, tx + tw, bottom + 2);
            for (int i = 0; i < visible && i + detailScroll < detailLines.size(); i++) {
                g.drawString(font, detailLines.get(i + detailScroll), tx, lineY + i * lineH, NAVY, false);
            }
            if (maxScroll > 0) {
                int track = bottom - lineY;
                int thumb = Math.max(6, track * visible / detailLines.size());
                int pos = lineY + (track - thumb) * detailScroll / maxScroll;
                g.fill(tx + tw - 2, lineY, tx + tw, bottom, 0xFFE0C9A6);
                g.fill(tx + tw - 2, pos, tx + tw, pos + thumb, RED);
            }
            g.disableScissor();
        }

        private float routeCenter(ChristmasMapVoteLayout l) {
            int half = l.stationCount() / 2;
            return rows.size() <= l.stationCount() ? (rows.size() - 1) / 2F
                    : Mth.clamp(routePosition, half, rows.size() - 1 - half);
        }

        private void renderRoute(GuiGraphics g, int mouseX, int mouseY, ChristmasMapVoteLayout l, float dt) {
            int y = l.routeY(), left = l.routeLeft(), right = l.routeRight();
            int bottom = y + l.routeHeight(), rail = y + 6;
            int stride = l.stationWidth() + 6;
            float center = (left + right) / 2F;
            int hovered = stationAt(mouseX, mouseY, l);
            int total = rows.stream().mapToInt(row -> voteCount(row.id())).sum();
            g.fill(l.contentX(), y, l.contentX() + l.contentWidth(), bottom, 0xED10192E);
            g.fill(left, rail, right, rail + 1, BRASS);
            g.enableScissor(left, y, right, bottom);
            float middle = routeCenter(l);
            for (int i = 0; i < rows.size(); i++) {
                int x = Math.round(center + (i - middle) * stride - l.stationWidth() / 2F);
                int end = x + l.stationWidth();
                if (end < left || x > right) continue;
                MapRow row = rows.get(i);
                boolean focused = i == focusIndex, voted = row.id().equals(votedMapId);
                row.hover = MapUiGraphics.approach(row.hover, hovered == i || focused ? 1 : 0, dt, 14);
                int top = y + 14 - Math.round(row.hover * 3);
                int cx = (x + end) / 2;
                int accent = voted ? 0xFFDE6552 : focused ? GOLD : BRASS;
                g.fill(cx - 3, rail - 3, cx + 4, rail + 4, accent);
                if (!focused && !voted) g.fill(cx - 2, rail - 2, cx + 3, rail + 3, NAVY);
                g.fill(x, top, end, bottom - 2, focused ? PAPER : MapUiGraphics.mix(NAVY, 0xFF40577D, row.hover));
                if (voted) g.fill(x, top, x + 3, bottom - 2, 0xFFDE6552);
                int nameColor = !row.info.canSelect() ? (focused ? 0xFF736357 : 0xFFA8B2C7) : focused ? NAVY : PAPER;
                centered(g, Component.literal(MapUiGraphics.clip(font, row.name(), l.stationWidth() - 10)),
                        cx, top + 7, l.stationWidth() - 10, 1, nameColor);
                Component count = row.info.canSelect() ? Component.translatable("gui.sre.map_vote.votes", voteCount(row.id()))
                        : Component.translatable("gui.sre.map_vote.unavailable");
                if (voted) count = Component.translatable("gui.sre.vote_flow.voted").append(" · ").append(count);
                centered(g, count, cx, top + (l.routeHeight() > 48 ? 21 : 19), l.stationWidth() - 8, 1,
                        focused ? RED : voted ? 0xFFFFA18D : GOLD);
                if (l.routeHeight() > 48) {
                    int length = l.stationWidth() - 16;
                    int share = total == 0 ? 0 : Math.round(length * voteCount(row.id()) / (float) total);
                    g.fill(x + 8, bottom - 8, end - 8, bottom - 6, focused ? 0xFFCEBA94 : 0xFF415478);
                    g.fill(x + 8, bottom - 8, x + 8 + share, bottom - 6, focused ? RED : GOLD);
                }
            }
            g.disableScissor();
            int arrowY = y + l.routeHeight() / 2;
            centered(g, Component.literal("‹"), l.contentX() + 10, arrowY, 16, 1.8F, focusIndex > 0 ? GOLD : 0xFF697E9D);
            centered(g, Component.literal("›"), l.contentX() + l.contentWidth() - 10, arrowY, 16, 1.8F,
                    focusIndex < rows.size() - 1 ? GOLD : 0xFF697E9D);
        }

        private void renderActions(GuiGraphics g, ChristmasMapVoteLayout l) {
            int x = l.contentX(), y = l.footerY(), w = l.contentWidth(), h = height < 300 ? 20 : 26;
            int seconds = remainingSeconds();
            Component timer = Component.translatable("gui.sre.vote_flow.time", seconds);
            int timerW = seconds < 0 ? 0 : Math.min(w / 3, font.width(timer) + 22);
            g.fill(x, y, x + w, y + h, 0xEE10192E);
            g.renderOutline(x, y, w, h, BRASS);
            Component hint = Component.translatable("gui.sre.map_vote.browse_hint", focusIndex + 1, rows.size());
            if (font.width(hint) > w - timerW - 16)
                hint = Component.translatable("gui.sre.map_vote.route_hint");
            centered(g, hint, x + (w - timerW) / 2, y + h / 2, w - timerW - 16, 1, ICE);
            if (seconds >= 0) {
                g.fill(x + w - timerW, y + 4, x + w - timerW + 1, y + h - 4, BRASS);
                centered(g, timer, x + w - timerW / 2, y + h / 2, timerW - 8, 1, seconds <= 10 ? 0xFFFF9885 : GOLD);
            }
        }

        private void centered(GuiGraphics g, Component value, int cx, int cy, int maxWidth, float scale, int color) {
            int tw = font.width(value);
            scale = Math.min(scale, maxWidth / (float) Math.max(1, tw));
            drawScaled(g, value, Math.round(cx - tw * scale / 2), Math.round(cy - scale * 4), scale, color);
        }

        private void renderDeparture(GuiGraphics g, ChristmasMapVoteLayout l, long now) {
            long elapsed = Math.max(0, now - resultStartedAt);
            float enter = VoteFlowFrame.ease(elapsed / 380F);
            float travel = Mth.clamp(elapsed / (float) RESULT_COUNTDOWN_MS, 0, 1);
            int cx = width / 2;
            int w = Math.min(484, Math.min(width - 42, height + 80));
            int h = Math.clamp((height - l.header()) / 2, 92, 152);
            int x = cx - w / 2;
            int y = l.header() + (height - l.header() - h) / 3 - Math.round((1 - enter) * 22);
            int right = x + w, bottom = y + h;
            int railY = Math.min(height - 12, bottom + Math.clamp(h / 2, 42, 64));
            for (int mount : new int[]{x + 25, right - 25}) {
                g.fill(mount - 4, y - 10, mount + 4, railY, 0xFF101A30);
                g.fill(mount - 2, y - 10, mount, railY, BRASS);
                g.fill(mount - 6, y - 12, mount + 6, y - 9, GOLD);
                g.fill(mount - 7, railY - 5, mount + 7, railY, 0xFF202C43);
            }
            g.fill(x - 2, y + 3, right + 2, bottom + 5, 0x99050910);
            g.fill(x, y, right, bottom, 0xFF10182D);
            g.blit(PLATFORM, x + 3, y + 3, w - 6, h - 6, 0, 0, 480, 152, 480, 152);
            g.renderOutline(x + 1, y + 1, w - 2, h - 2, BRASS);
            g.renderOutline(x + 5, y + 5, w - 10, h - 10, GOLD);
            for (int boltX : new int[]{x + 9, right - 10}) {
                for (int boltY : new int[]{y + 9, bottom - 10}) {
                    g.fill(boltX - 1, boltY - 1, boltX + 2, boltY + 2, BRASS);
                    g.fill(boltX - 1, boltY - 1, boltX + 1, boltY, PAPER);
                }
            }
            int labelY = y + h / 5;
            Component heading = Component.translatable("gui.sre.map_vote.result_title");
            int wing = Math.min(w / 4, font.width(heading) / 2 + 11);
            g.fill(x + 27, labelY, cx - wing, labelY + 1, BRASS);
            g.fill(cx + wing, labelY, right - 27, labelY + 1, BRASS);
            centered(g, heading, cx, labelY, w / 2 - 12, 1, GOLD);
            String mode = modeName();
            int nameY = y + (mode.isBlank() ? 46 : 40) * h / 100;
            centered(g, Component.literal(resultName()).withStyle(ChatFormatting.BOLD), cx, nameY, w - 54,
                    Math.min(3F, h / 48F), PAPER);
            if (!mode.isBlank()) centered(g, Component.literal(mode), cx, y + h * 60 / 100, w - 38, 1, ICE);

            Component status = departureStatus(elapsed);
            int statusY = y + h * 79 / 100;
            int half = Math.min(w / 2 - 24, Math.max(75, font.width(status) / 2 + 39));
            g.fill(cx - half, statusY - 9, cx + half, statusY + 10, 0xFF0D1428);
            centered(g, status, cx + 15, statusY, half * 2 - 44, 1, GOLD);
            int signal = travel < .32F ? 0 : travel < .68F ? 1 : 2;
            for (int i = 0; i < 3; i++) {
                int lamp = cx - half + 10 + 9 * i;
                int color = i != signal ? 0xFF394962 : i == 0 ? 0xFFFF6650 : i == 1 ? GOLD : 0xFF77F3AA;
                g.fill(lamp - 2, statusY - 1, lamp + 3, statusY + 2, color);
                g.fill(lamp - 1, statusY - 2, lamp + 2, statusY + 3, color);
            }
            int trainW = Math.min(w / 2, Math.min(196, (railY - bottom - 4) * TRAIN_WIDTH / TRAIN_HEIGHT));
            int trainH = Math.round(trainW * TRAIN_HEIGHT / (float) TRAIN_WIDTH);
            float distance = (w - trainW) * travel * travel * (3 - 2 * travel);
            int trainX = x + Math.round(distance);
            // 以主动轮实际滚过的周长取帧，让连杆和车轮随车速同步。
            float circumference = Mth.TWO_PI * 10 * trainW / TRAIN_WIDTH;
            int frame = (int) (distance / circumference * TRAIN_FRAMES) % TRAIN_FRAMES;
            g.fill(x, railY, right, railY + 5, 0xFF0D1428);
            g.fill(x, railY, right, railY + 1, BRASS);
            g.fill(x, railY, trainX + trainW, railY + 1, GOLD);
            for (int tie = x + 3; tie < right - 2; tie += 8) g.fill(tie, railY + 2, tie + 3, railY + 4, 0xFF936E46);
            RenderSystem.enableBlend();
            g.blit(TRAIN, trainX, railY - trainH, trainW, trainH, 0, frame * TRAIN_HEIGHT,
                    TRAIN_WIDTH, TRAIN_HEIGHT, TRAIN_WIDTH, TRAIN_HEIGHT * TRAIN_FRAMES);
            RenderSystem.disableBlend();
        }

        private int stationAt(double mouseX, double mouseY, ChristmasMapVoteLayout l) {
            if (mouseX < l.routeLeft() || mouseX >= l.routeRight() || mouseY < l.routeY()
                    || mouseY >= l.routeY() + l.routeHeight()) return -1;
            float center = (l.routeLeft() + l.routeRight()) / 2.0F;
            int index = Math.round((float) ((mouseX - center) / (l.stationWidth() + 6) + routeCenter(l)));
            if (index < 0 || index >= rows.size()) return -1;
            float stationCenter = center + (index - routeCenter(l)) * (l.stationWidth() + 6);
            return Math.abs(mouseX - stationCenter) <= l.stationWidth() / 2.0F ? index : -1;
        }
        private boolean insideDestination(double mouseX, double mouseY, ChristmasMapVoteLayout l) {
            return mouseX >= l.contentX() && mouseX < l.contentX() + l.contentWidth()
                    && mouseY >= l.contentY() && mouseY < l.contentY() + l.contentHeight();
        }

        private boolean click(double mouseX, double mouseY) {
            var l = ChristmasMapVoteLayout.of(width, height);
            int index = stationAt(mouseX, mouseY, l);
            if (index >= 0) {
                handleMapClick(index);
                return true;
            }
            if (insideDestination(mouseX, mouseY, l) && focused() != null) {
                handleMapClick(focusIndex);
                return true;
            }
            if (mouseY >= l.routeY() && mouseY < l.routeY() + l.routeHeight()) {
                if (mouseX >= l.contentX() && mouseX < l.routeLeft()) { moveFocus(-1); return true; }
                if (mouseX >= l.routeRight() && mouseX < l.contentX() + l.contentWidth()) { moveFocus(1); return true; }
            }
            return false;
        }
    }

    private static final class MapRow {
        private final MapDisplayInfo info;
        private float hover;
        private MapRow(MapDisplayInfo info) { this.info = info; }
        private String id() { return info.id(); }
        private String name() {
            String value = info.displayName();
            return value == null || value.isBlank() ? id() : Component.translatableWithFallback(value, value).getString();
        }
        private Component description() {
            String value = info.description();
            return value == null || value.isBlank() ? Component.translatable("gui.sre.map_vote.no_description")
                    : Component.translatableWithFallback(value, value);
        }
    }
}
