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

package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.replay.ReplayDisplayUtils;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import io.wifi.starrailexpress.client.gui.SREPanelStyle;
import io.wifi.starrailexpress.client.gui.anim.GuiAnim;
import io.wifi.starrailexpress.client.gui.screen.PlayerStatsLayout.Rect;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.gui.widget.SreButton;
import io.wifi.starrailexpress.client.stats.ClientPlayerStatsCache;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.ui.UiText;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.network.RequestPlayerStatsPayload;
import io.wifi.starrailexpress.stats.PlayerStats;
import net.exmo.sre.nametag.NameTagInventoryComponent;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 玩家统计信息复合面板（黄铜 HUD 风格）：
 * 顶部主 KPI 带 + 左栏阵营对比与生涯明细 + 右栏检索排序职业表与聚焦详情。
 */
public class PlayerStatsScreen extends Screen {

    private static final int SCROLLBAR_HIT_PAD = 3;
    private static final int SCROLL_MIN_THUMB = 20;

    private final UUID targetPlayerUuid;
    private final @Nullable Screen parent;

    private PlayerStats stats;
    private PlayerStatsLayout layout;

    private boolean initialSyncRequested = false;
    private boolean syncInFlight = false;
    private long lastRequestMs = 0L;

    // 紧凑模式视图页签：0 = 总览与阵营，1 = 职业档案
    private int compactTab = 0;

    private FactionFilter factionFilter = FactionFilter.ALL;
    private SortMode sortMode = SortMode.GAMES;
    private String searchQuery = "";

    private final List<RoleStatEntry> allRoleEntries = new ArrayList<>();
    private final List<RoleStatEntry> filteredRoleEntries = new ArrayList<>();
    private @Nullable ResourceLocation selectedRoleId;

    private double roleScroll = 0.0;
    private boolean draggingRoleScroll = false;
    private double roleDragStartY = 0.0;
    private double roleDragStartScroll = 0.0;

    private double summaryScroll = 0.0;
    private int maxSummaryScroll = 0;

    private final float[] factionHoverAnim = new float[4];

    private SreButton refreshButton;
    private SreButton closeButton;
    private SreButton compactOverviewBtn;
    private SreButton compactRolesBtn;
    private EditBox searchBox;
    private SreButton factionFilterButton;
    private SreButton sortButton;

    public PlayerStatsScreen(UUID targetPlayerUuid) {
        this(targetPlayerUuid, null);
    }

    public PlayerStatsScreen(UUID targetPlayerUuid, @Nullable Screen parent) {
        super(Component.translatable("screen." + SRE.MOD_ID + ".player_stats.title"));
        this.targetPlayerUuid = targetPlayerUuid;
        this.parent = parent;
        this.stats = ClientPlayerStatsCache.getOrEmpty(targetPlayerUuid);
    }

    public UUID getTargetPlayerUuid() {
        return targetPlayerUuid;
    }

    public void onStatsUpdated() {
        this.stats = ClientPlayerStatsCache.getOrEmpty(targetPlayerUuid);
        this.syncInFlight = false;
        rebuildRoleEntries();
    }

    private void requestStatsSync(boolean force) {
        if (targetPlayerUuid == null || !ClientPlayNetworking.canSend(RequestPlayerStatsPayload.ID)) {
            return;
        }
        long knownUpdatedAt = force ? -1L : ClientPlayerStatsCache.getUpdatedAt(targetPlayerUuid);
        ClientPlayNetworking.send(new RequestPlayerStatsPayload(targetPlayerUuid, knownUpdatedAt));
        syncInFlight = true;
        lastRequestMs = System.currentTimeMillis();
    }

    @Override
    protected void init() {
        super.init();
        this.layout = PlayerStatsLayout.compute(this.width, this.height);

        refreshButton = SreButton.create(Component.literal("↻"), b -> requestStatsSync(true))
                .bounds(layout.refreshBtnRect.x(), layout.refreshBtnRect.y(),
                        layout.refreshBtnRect.w(), layout.refreshBtnRect.h())
                .build();
        refreshButton.setTooltipText(Component.translatable("screen.starrailexpress.player_stats.refresh_hint"));
        addRenderableWidget(refreshButton);

        Component closeLabel = Component.translatable(parent != null
                ? "screen.starrailexpress.player_stats.back"
                : "screen.starrailexpress.player_stats.close");
        closeButton = SreButton.create(closeLabel, b -> onClose())
                .bounds(layout.closeBtnRect.x(), layout.closeBtnRect.y(),
                        layout.closeBtnRect.w(), layout.closeBtnRect.h())
                .build();
        addRenderableWidget(closeButton);

        compactOverviewBtn = null;
        compactRolesBtn = null;
        if (layout.compactMode && layout.compactTabButtons.length == 2) {
            Rect r0 = layout.compactTabButtons[0];
            compactOverviewBtn = SreButton.create(
                    Component.translatable("screen.starrailexpress.player_stats.tab_overview"),
                    b -> setCompactTab(0))
                    .bounds(r0.x(), r0.y(), r0.w(), r0.h())
                    .build();
            addRenderableWidget(compactOverviewBtn);

            Rect r1 = layout.compactTabButtons[1];
            compactRolesBtn = SreButton.create(
                    Component.translatable("screen.starrailexpress.player_stats.tab_roles"),
                    b -> setCompactTab(1))
                    .bounds(r1.x(), r1.y(), r1.w(), r1.h())
                    .build();
            addRenderableWidget(compactRolesBtn);
        }

        searchBox = new EditBox(this.font,
                layout.searchBoxRect.x(), layout.searchBoxRect.y(),
                layout.searchBoxRect.w(), layout.searchBoxRect.h(),
                Component.translatable("screen.starrailexpress.player_stats.search_role"));
        searchBox.setMaxLength(50);
        searchBox.setHint(SREPanelStyle.hint(Component.translatable("screen.starrailexpress.player_stats.search_role")));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(text -> {
            searchQuery = text == null ? "" : text;
            applyRoleFilterAndSort();
        });
        addRenderableWidget(searchBox);

        factionFilterButton = SreButton.create(factionFilter.label(), b -> {
            factionFilter = factionFilter.next();
            b.setMessage(factionFilter.label());
            applyRoleFilterAndSort();
        }).bounds(layout.factionFilterBtnRect.x(), layout.factionFilterBtnRect.y(),
                layout.factionFilterBtnRect.w(), layout.factionFilterBtnRect.h())
                .build();
        addRenderableWidget(factionFilterButton);

        sortButton = SreButton.create(sortMode.label(), b -> {
            sortMode = sortMode.next();
            b.setMessage(sortMode.label());
            applyRoleFilterAndSort();
        }).bounds(layout.sortBtnRect.x(), layout.sortBtnRect.y(),
                layout.sortBtnRect.w(), layout.sortBtnRect.h())
                .build();
        addRenderableWidget(sortButton);

        updateCompactWidgetVisibility();
        rebuildRoleEntries();

        if (!initialSyncRequested) {
            initialSyncRequested = true;
            if (!ClientPlayerStatsCache.wasRecentlySynced(targetPlayerUuid, 1500L)) {
                requestStatsSync(false);
            }
        }
    }

    private void setCompactTab(int tab) {
        compactTab = tab;
        if (compactTab == 0 && searchBox != null && searchBox.isFocused()) {
            searchBox.setFocused(false);
            setFocused(null);
        }
        updateCompactWidgetVisibility();
    }

    private void updateCompactWidgetVisibility() {
        boolean showRoles = !layout.compactMode || compactTab == 1;
        if (searchBox != null) {
            searchBox.visible = showRoles;
            searchBox.active = showRoles;
        }
        if (factionFilterButton != null) {
            factionFilterButton.visible = showRoles;
            factionFilterButton.active = showRoles;
        }
        if (sortButton != null) {
            sortButton.visible = showRoles;
            sortButton.active = showRoles;
        }
        if (compactOverviewBtn != null && compactRolesBtn != null) {
            compactOverviewBtn.active = compactTab != 0;
            compactRolesBtn.active = compactTab != 1;
        }
    }

    private void rebuildRoleEntries() {
        allRoleEntries.clear();
        if (stats != null) {
            for (Map.Entry<ResourceLocation, PlayerStats.RoleStats> entry : stats.getRoleStats().entrySet()) {
                ResourceLocation id = entry.getKey();
                PlayerStats.RoleStats rs = entry.getValue();
                if (id == null || rs == null) {
                    continue;
                }
                if (rs.getTimesPlayed() == 0 && rs.getKillsAsRole() == 0 && rs.getDeathsAsRole() == 0
                        && rs.getWinsAsRole() == 0 && rs.getLossesAsRole() == 0
                        && rs.getTeamKillsAsRole() == 0 && rs.getMvpsAsRole() == 0) {
                    continue;
                }
                SRERole role = TMMRoles.getRole(id);
                Component displayName = ReplayDisplayUtils.getRoleDisplayName(id.toString());
                FactionFilter faction = classifyRoleFaction(role);
                allRoleEntries.add(new RoleStatEntry(id, role, displayName, faction, rs));
            }
        }
        applyRoleFilterAndSort();
    }

    private void applyRoleFilterAndSort() {
        filteredRoleEntries.clear();
        String lower = searchQuery.trim().toLowerCase(Locale.ROOT);
        for (RoleStatEntry entry : allRoleEntries) {
            if (factionFilter != FactionFilter.ALL && entry.faction != factionFilter) {
                continue;
            }
            if (!lower.isEmpty()) {
                String nameStr = entry.displayName.getString().toLowerCase(Locale.ROOT);
                String idStr = entry.roleId.toString().toLowerCase(Locale.ROOT);
                if (!nameStr.contains(lower) && !idStr.contains(lower)) {
                    continue;
                }
            }
            filteredRoleEntries.add(entry);
        }

        filteredRoleEntries.sort(sortMode.comparator);

        if (filteredRoleEntries.isEmpty()) {
            selectedRoleId = null;
        } else if (selectedRoleId == null || filteredRoleEntries.stream().noneMatch(e -> e.roleId.equals(selectedRoleId))) {
            selectedRoleId = filteredRoleEntries.get(0).roleId;
        }
        clampRoleScroll();
    }

    private void clampRoleScroll() {
        int max = getMaxRoleScroll();
        roleScroll = Mth.clamp(roleScroll, 0.0, max);
    }

    private int getMaxRoleScroll() {
        if (layout == null) {
            return 0;
        }
        int step = PlayerStatsLayout.ROLE_ROW_H + PlayerStatsLayout.ROLE_ROW_GAP;
        int totalH = Math.max(0, filteredRoleEntries.size() * step - PlayerStatsLayout.ROLE_ROW_GAP);
        return Math.max(0, totalH - (layout.roleListRect.h() - 8));
    }

    @Override
    public void tick() {
        super.tick();
        if (syncInFlight && System.currentTimeMillis() - lastRequestMs > 1200L) {
            syncInFlight = false;
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, this.width, this.height,
                SRETheme.withAlpha(SRETheme.SCREEN_TOP, 0xCC),
                SRETheme.withAlpha(SRETheme.SCREEN_BOTTOM, 0xDE));
        if (layout != null) {
            Rect outer = layout.outerPanel;
            UiSurface.panel(g, outer.x(), outer.y(), outer.w(), outer.h());
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (layout == null) {
            layout = PlayerStatsLayout.compute(this.width, this.height);
        }
        float dt = GuiAnim.frameDeltaSeconds();
        super.render(g, mouseX, mouseY, partialTick);

        renderTopBar(g);
        renderHeroRow(g);

        if (!layout.compactMode || compactTab == 0) {
            renderLeftColumn(g, mouseX, mouseY, dt);
        }
        if (!layout.compactMode || compactTab == 1) {
            renderRightColumn(g, mouseX, mouseY);
        }

        renderFooter(g);
    }

    private void renderTopBar(GuiGraphics g) {
        Rect top = layout.topBarRect;
        int titleW = UiText.draw(g, this.font, title.copy().withStyle(ChatFormatting.BOLD),
                top.x(), top.y() + 6, SRETheme.TITLE);

        String statusKey = syncInFlight
                ? "screen.starrailexpress.player_stats.syncing"
                : (ClientPlayerStatsCache.hasSnapshot(targetPlayerUuid)
                        ? "screen.starrailexpress.player_stats.synced"
                        : "screen.starrailexpress.player_stats.not_synced");
        int badgeColor = syncInFlight
                ? SRETheme.AMBER
                : (ClientPlayerStatsCache.hasSnapshot(targetPlayerUuid) ? SRETheme.GREEN : SRETheme.MUTED);
        Component statusComp = UiText.of(statusKey);
        int badgeX = top.x() + titleW + 10;
        int maxBadgeW = layout.refreshBtnRect.x() - 8 - badgeX;
        if (maxBadgeW > 28) {
            String clipped = MapUiGraphics.clip(this.font, statusComp.getString(), maxBadgeW);
            UiText.draw(g, this.font, UiText.literal(clipped), badgeX, top.y() + 6, badgeColor);
        }
        UiSurface.divider(g, top.x(), top.bottom() + 2, top.w());
    }

    private void renderHeroRow(GuiGraphics g) {
        // 左侧玩家身份卡片
        Rect idRect = layout.identityRect;
        UiSurface.card(g, idRect.x(), idRect.y(), idRect.w(), idRect.h(), SRETheme.CARD_BG, SRETheme.BORDER);
        g.fill(idRect.x() + 1, idRect.y() + 4, idRect.x() + 3, idRect.bottom() - 4, SRETheme.BRASS);

        int avatarSize = Math.min(34, idRect.h() - 10);
        int avatarX = idRect.x() + 8;
        int avatarY = idRect.y() + (idRect.h() - avatarSize) / 2;
        PlayerInfo playerInfo = resolvePlayerInfo();
        if (playerInfo != null && playerInfo.getSkin().texture() != null) {
            PlayerFaceRenderer.draw(g, playerInfo.getSkin().texture(), avatarX, avatarY, avatarSize);
            UiSurface.roundBorder(g, avatarX - 1, avatarY - 1, avatarX + avatarSize + 1, avatarY + avatarSize + 1,
                    UiSurface.RADIUS_CHIP, 1, SRETheme.CARD_BORDER);
        } else {
            UiSurface.card(g, avatarX, avatarY, avatarSize, avatarSize,
                    SRETheme.SURFACE_BOTTOM_ALT, SRETheme.CARD_BORDER, UiSurface.RADIUS_CHIP);
        }

        int textX = avatarX + avatarSize + 7;
        int textMaxW = Math.max(24, idRect.right() - textX - 6);
        String name = MapUiGraphics.clip(this.font, resolvePlayerName(playerInfo), textMaxW);
        int nameY = idRect.y() + (idRect.h() >= 50 ? 9 : 6);
        UiText.draw(g, this.font, Component.literal(name).withStyle(ChatFormatting.BOLD), textX, nameY, SRETheme.BRASS_BRIGHT);

        Component tag = resolveNameTag();
        if (tag != null && idRect.h() >= 48) {
            String clippedTag = MapUiGraphics.clip(this.font, tag.getString(), textMaxW);
            UiText.draw(g, this.font, UiText.literal(clippedTag), textX, nameY + 12, SRETheme.GREEN);
            UiText.draw(g, this.font,
                    UiText.literal(MapUiGraphics.clip(this.font, formatPlayTime(stats.getTotalPlayTime()), textMaxW)),
                    textX, nameY + 23, SRETheme.MUTED);
        } else {
            UiText.draw(g, this.font,
                    UiText.literal(MapUiGraphics.clip(this.font, formatPlayTime(stats.getTotalPlayTime()), textMaxW)),
                    textX, nameY + 13, SRETheme.MUTED);
        }

        // 右侧 4 个主 KPI 卡
        int games = stats.getTotalGamesPlayed();
        int wins = stats.getTotalWins();
        int losses = stats.getTotalLosses();
        int kills = stats.getTotalKills();
        int deaths = stats.getTotalDeaths();
        int mvps = stats.getTotalMvps();
        double winRate = getRate(wins, games);
        double mvpRate = getRate(mvps, games);
        double kd = deaths == 0 ? kills : (double) kills / deaths;

        renderKpiCard(g, layout.kpiCards[0],
                UiText.of("screen.starrailexpress.player_stats.kpi_win_rate"),
                String.format(Locale.ROOT, "%.1f%%", winRate),
                Component.translatable("screen.starrailexpress.player_stats.kpi_wl", wins, losses),
                SRETheme.BRASS_BRIGHT,
                (float) (winRate / 100.0), SRETheme.BRASS);

        renderKpiCard(g, layout.kpiCards[1],
                UiText.of("screen.starrailexpress.player_stats.kpi_games"),
                String.valueOf(games),
                UiText.literal(formatPlayTime(stats.getTotalPlayTime())),
                SRETheme.TITLE,
                -1f, 0);

        renderKpiCard(g, layout.kpiCards[2],
                UiText.of("screen.starrailexpress.player_stats.kpi_mvp"),
                String.valueOf(mvps),
                Component.translatable("screen.starrailexpress.player_stats.kpi_mvp_rate",
                        String.format(Locale.ROOT, "%.1f%%", mvpRate)),
                SRETheme.AMBER,
                (float) (mvpRate / 100.0), SRETheme.AMBER);

        renderKpiCard(g, layout.kpiCards[3],
                UiText.of("screen.starrailexpress.player_stats.kpi_kd"),
                String.format(Locale.ROOT, "%.2f", kd),
                Component.translatable("screen.starrailexpress.player_stats.kpi_kd_sub", kills, deaths),
                SRETheme.TEXT,
                -1f, 0);
    }

    private void renderKpiCard(GuiGraphics g, Rect rect, Component label, String primaryValue,
            Component subLine, int valueColor, float barRatio, int barColor) {
        UiSurface.card(g, rect.x(), rect.y(), rect.w(), rect.h(), SRETheme.CARD_BG, SRETheme.BORDER);
        int padX = 7;
        int maxW = Math.max(12, rect.w() - padX * 2);
        String clippedLabel = MapUiGraphics.clip(this.font, label.getString(), maxW);
        int topY = rect.y() + (rect.h() >= 50 ? 6 : 4);
        UiText.draw(g, this.font, UiText.literal(clippedLabel), rect.x() + padX, topY, SRETheme.MUTED);

        String clippedVal = MapUiGraphics.clip(this.font, primaryValue, maxW);
        int valY = topY + (rect.h() >= 50 ? 12 : 11);
        UiText.draw(g, this.font, Component.literal(clippedVal).withStyle(ChatFormatting.BOLD),
                rect.x() + padX, valY, valueColor);

        if (rect.h() >= 48) {
            String clippedSub = MapUiGraphics.clip(this.font, subLine.getString(), maxW);
            UiText.draw(g, this.font, UiText.literal(clippedSub), rect.x() + padX, valY + 12, SRETheme.MUTED);
        }

        if (barRatio >= 0f) {
            int barX = rect.x() + padX;
            int barW = maxW;
            int barY = rect.bottom() - 4;
            drawProgressBar(g, barX, barY, barW, 2, barRatio, barColor);
        }
    }

    private void renderLeftColumn(GuiGraphics g, int mouseX, int mouseY, float dt) {
        FactionCardSpec[] specs = {
                new FactionCardSpec(FactionFilter.CIVILIAN, RoleTeam.CIVILIAN,
                        stats.getTotalCivilianGames(), stats.getTotalCivilianWins(),
                        stats.getTotalCivilianKills(), stats.getTotalCivilianDeaths()),
                new FactionCardSpec(FactionFilter.KILLER, RoleTeam.KILLER,
                        stats.getTotalKillerGames(), stats.getTotalKillerWins(),
                        stats.getTotalKillerKills(), stats.getTotalKillerDeaths()),
                new FactionCardSpec(FactionFilter.NEUTRAL, RoleTeam.NEUTRAL,
                        stats.getTotalNeutralGames(), stats.getTotalNeutralWins(),
                        stats.getTotalNeutralKills(), stats.getTotalNeutralDeaths()),
                new FactionCardSpec(FactionFilter.SHERIFF, RoleTeam.SHERIFF,
                        stats.getTotalSheriffGames(), stats.getTotalSheriffWins(),
                        stats.getTotalSheriffKills(), stats.getTotalSheriffDeaths())
        };

        for (int i = 0; i < 4; i++) {
            Rect card = layout.factionCards[i];
            FactionCardSpec spec = specs[i];
            boolean selected = factionFilter == spec.filter;
            boolean hovered = card.contains(mouseX, mouseY);
            factionHoverAnim[i] = GuiAnim.toggle(factionHoverAnim[i], hovered || selected, 12.0F, dt);

            int accent = spec.team.color();
            int bg = selected ? SRETheme.SELECTED_TOP
                    : SRETheme.blendColors(SRETheme.CARD_BG, SRETheme.CARD_BG_HOVER, factionHoverAnim[i]);
            int border = selected ? SRETheme.BRASS_BRIGHT
                    : (hovered ? SRETheme.BRASS : SRETheme.CARD_BORDER);
            UiSurface.card(g, card.x(), card.y(), card.w(), card.h(), bg, border);
            g.fill(card.x() + 1, card.y() + 3, card.x() + 3, card.bottom() - 3, accent);

            int innerX = card.x() + 7;
            int innerW = Math.max(20, card.w() - 12);
            double wr = getRate(spec.wins, spec.games);
            String wrStr = String.format(Locale.ROOT, "%.0f%%", wr);
            int wrW = this.font.width(wrStr);

            String titleStr = MapUiGraphics.clip(this.font,
                    Component.translatable(spec.team.displayKey()).getString(),
                    Math.max(16, innerW - wrW - 4));
            int row1Y = card.y() + 5;
            UiText.draw(g, this.font, Component.literal(titleStr).withStyle(ChatFormatting.BOLD),
                    innerX, row1Y, accent);
            UiText.drawRight(g, this.font, UiText.literal(wrStr), card.right() - 6, row1Y, SRETheme.TITLE);

            if (card.h() >= 38) {
                String line2 = MapUiGraphics.clip(this.font,
                        Component.translatable("screen.starrailexpress.player_stats.faction_gw",
                                spec.games, spec.wins).getString(),
                        innerW);
                UiText.draw(g, this.font, UiText.literal(line2), innerX, row1Y + 12, SRETheme.TEXT);
            }
            if (card.h() >= 48) {
                String line3 = MapUiGraphics.clip(this.font,
                        Component.translatable("screen.starrailexpress.player_stats.faction_kd",
                                spec.kills, spec.deaths).getString(),
                        innerW);
                UiText.draw(g, this.font, UiText.literal(line3), innerX, row1Y + 23, SRETheme.MUTED);
            }

            drawProgressBar(g, innerX, card.bottom() - 4, innerW, 2, (float) (wr / 100.0), accent);
        }

        // 下方生涯明细卡片（次级层：SURFACE_BOTTOM_ALT）
        Rect sum = layout.combatSummaryRect;
        UiSurface.card(g, sum.x(), sum.y(), sum.w(), sum.h(), SRETheme.SURFACE_BOTTOM_ALT, SRETheme.CARD_BORDER);

        int headerY = sum.y() + 6;
        UiText.draw(g, this.font,
                UiText.of("screen.starrailexpress.player_stats.career_summary").copy().withStyle(ChatFormatting.BOLD),
                sum.x() + 8, headerY, SRETheme.BRASS);
        UiSurface.divider(g, sum.x() + 8, headerY + 11, sum.w() - 16);

        int contentX = sum.x() + 8;
        int contentY = headerY + 15;
        int contentW = sum.w() - 16;
        int contentH = Math.max(0, sum.bottom() - 5 - contentY);
        if (contentH <= 0) {
            return;
        }

        SummaryRow[] rows = {
                new SummaryRow("screen.starrailexpress.player_stats.short_wins", String.valueOf(stats.getTotalWins()), SRETheme.GREEN),
                new SummaryRow("screen.starrailexpress.player_stats.short_losses", String.valueOf(stats.getTotalLosses()), SRETheme.RED),
                new SummaryRow("screen.starrailexpress.player_stats.short_kills", String.valueOf(stats.getTotalKills()), SRETheme.TEXT),
                new SummaryRow("screen.starrailexpress.player_stats.short_deaths", String.valueOf(stats.getTotalDeaths()), SRETheme.TEXT),
                new SummaryRow("screen.starrailexpress.player_stats.short_team_kills", String.valueOf(stats.getTotalTeamKills()), SRETheme.AMBER),
                new SummaryRow("screen.starrailexpress.player_stats.short_lovers_wins", String.valueOf(stats.getTotalLoversWins()), SRETheme.BRASS_BRIGHT),
                new SummaryRow("screen.starrailexpress.player_stats.short_roles_played", String.valueOf(allRoleEntries.size()), SRETheme.BLUE),
                new SummaryRow("screen.starrailexpress.player_stats.short_play_time", formatPlayTime(stats.getTotalPlayTime()), SRETheme.MUTED)
        };

        boolean twoCols = contentW >= 180;
        int rowStep = 13;
        int totalRows = twoCols ? (rows.length + 1) / 2 : rows.length;
        int totalContentH = totalRows * rowStep;
        maxSummaryScroll = Math.max(0, totalContentH - contentH);
        summaryScroll = Mth.clamp(summaryScroll, 0.0, maxSummaryScroll);

        g.enableScissor(contentX, contentY, contentX + contentW, contentY + contentH);
        int scroll = (int) summaryScroll;
        int colW = twoCols ? (contentW - 10) / 2 : contentW;
        for (int i = 0; i < rows.length; i++) {
            int col = twoCols ? (i % 2) : 0;
            int rowIdx = twoCols ? (i / 2) : i;
            int rx = contentX + col * (colW + 10);
            int ry = contentY + rowIdx * rowStep - scroll;
            if (ry + rowStep < contentY || ry > contentY + contentH) {
                continue;
            }
            SummaryRow row = rows[i];
            int valW = this.font.width(row.value);
            String lbl = MapUiGraphics.clip(this.font, UiText.of(row.key).getString(), Math.max(16, colW - valW - 4));
            UiText.draw(g, this.font, UiText.literal(lbl), rx, ry, SRETheme.MUTED);
            UiText.drawRight(g, this.font, UiText.literal(row.value), rx + colW, ry, row.valueColor);
        }
        g.disableScissor();
    }

    private void renderRightColumn(GuiGraphics g, int mouseX, int mouseY) {
        // 1. 选中职业聚焦详情卡
        renderRoleSpotlight(g);

        // 2. 可滚动职业总表
        Rect listRect = layout.roleListRect;
        UiSurface.card(g, listRect.x(), listRect.y(), listRect.w(), listRect.h(),
                SRETheme.SURFACE_BOTTOM_ALT, SRETheme.CARD_BORDER);

        if (filteredRoleEntries.isEmpty()) {
            Component emptyHint = allRoleEntries.isEmpty()
                    ? UiText.of("screen.starrailexpress.player_stats.no_role_records")
                    : UiText.of("screen.starrailexpress.player_stats.no_matching_roles");
            UiText.drawCentered(g, this.font, emptyHint,
                    listRect.x() + listRect.w() / 2,
                    listRect.y() + (listRect.h() - this.font.lineHeight) / 2,
                    SRETheme.MUTED);
            return;
        }

        int pad = 4;
        int maxScroll = getMaxRoleScroll();
        boolean hasScrollbar = maxScroll > 0;
        int sbW = hasScrollbar ? UiSurface.SCROLL_WIDTH + 4 : 0;
        int innerX = listRect.x() + pad;
        int innerY = listRect.y() + pad;
        int innerW = listRect.w() - pad * 2 - sbW;
        int innerH = listRect.h() - pad * 2;
        int step = PlayerStatsLayout.ROLE_ROW_H + PlayerStatsLayout.ROLE_ROW_GAP;

        g.enableScissor(innerX, innerY, innerX + innerW, innerY + innerH);
        int scrollInt = (int) roleScroll;
        int startIdx = Math.max(0, scrollInt / step);
        int endIdx = Math.min(filteredRoleEntries.size(), startIdx + innerH / step + 2);

        for (int i = startIdx; i < endIdx; i++) {
            RoleStatEntry entry = filteredRoleEntries.get(i);
            int rowY = innerY + i * step - scrollInt;
            int rowH = PlayerStatsLayout.ROLE_ROW_H;
            boolean selected = entry.roleId.equals(selectedRoleId);
            boolean hovered = !selected
                    && mouseX >= innerX && mouseX < innerX + innerW
                    && mouseY >= Math.max(rowY, innerY) && mouseY < Math.min(rowY + rowH, innerY + innerH);

            if (!selected && !hovered) {
                UiSurface.card(g, innerX, rowY, innerW, rowH, SRETheme.CARD_BG, SRETheme.CARD_BORDER, UiSurface.RADIUS_ROW);
            } else {
                UiSurface.rowHighlight(g, innerX, rowY, innerW, rowH, selected, hovered);
            }

            int roleColor = getRoleColor(entry.role);
            g.fill(innerX + 1, rowY + 3, innerX + 3, rowY + rowH - 3, roleColor);

            int iconSize = 20;
            int iconX = innerX + 7;
            int iconY = rowY + (rowH - iconSize) / 2;
            drawRoleIcon(g, entry.role, iconX, iconY, iconSize);

            int textX = iconX + iconSize + 6;
            double wr = getRate(entry.stats.getWinsAsRole(), entry.stats.getTimesPlayed());
            String rightMeta = Component.translatable("screen.starrailexpress.player_stats.role_row_meta",
                    entry.stats.getTimesPlayed(),
                    String.format(Locale.ROOT, "%.0f%%", wr)).getString();
            if (entry.stats.getMvpsAsRole() > 0) {
                rightMeta += " · MVP " + entry.stats.getMvpsAsRole();
            }
            int metaW = this.font.width(rightMeta);
            int nameMaxW = Math.max(24, innerW - (textX - innerX) - metaW - 10);

            String clippedName = MapUiGraphics.clip(this.font, entry.displayName.getString(), nameMaxW);
            UiText.draw(g, this.font, Component.literal(clippedName).withStyle(ChatFormatting.BOLD),
                    textX, rowY + 5, roleColor);

            String subInfo = Component.translatable("screen.starrailexpress.player_stats.role_row_sub",
                    entry.stats.getWinsAsRole(), entry.stats.getKillsAsRole(), entry.stats.getDeathsAsRole()).getString();
            String clippedSub = MapUiGraphics.clip(this.font, subInfo, Math.max(24, innerW - (textX - innerX) - 70));
            UiText.draw(g, this.font, UiText.literal(clippedSub), textX, rowY + 17, SRETheme.MUTED);

            UiText.drawRight(g, this.font, UiText.literal(rightMeta),
                    innerX + innerW - 6, rowY + 5, selected ? SRETheme.BRASS_BRIGHT : SRETheme.TEXT);

            int miniBarW = Math.min(54, Math.max(24, innerW / 5));
            drawProgressBar(g, innerX + innerW - 6 - miniBarW, rowY + 20, miniBarW, 2,
                    (float) (wr / 100.0), roleColor);
        }
        g.disableScissor();

        if (hasScrollbar) {
            int sbX = listRect.right() - pad - UiSurface.SCROLL_WIDTH;
            int totalH = Math.max(1, filteredRoleEntries.size() * step - PlayerStatsLayout.ROLE_ROW_GAP);
            int thumbH = Math.max(SCROLL_MIN_THUMB, Math.round((float) innerH * innerH / totalH));
            int thumbY = innerY + Math.round((float) roleScroll / maxScroll * (innerH - thumbH));
            boolean sbHover = draggingRoleScroll || (mouseX >= sbX - SCROLLBAR_HIT_PAD
                    && mouseX <= sbX + UiSurface.SCROLL_WIDTH + SCROLLBAR_HIT_PAD
                    && mouseY >= innerY && mouseY <= innerY + innerH);
            UiSurface.scrollbar(g, sbX, innerY, innerH, thumbY, thumbH, sbHover);
        }
    }

    private void renderRoleSpotlight(GuiGraphics g) {
        Rect spot = layout.roleSpotlightRect;
        UiSurface.card(g, spot.x(), spot.y(), spot.w(), spot.h(), SRETheme.CARD_BG, SRETheme.BORDER);

        RoleStatEntry selected = findSelectedRole();
        if (selected == null) {
            UiText.drawCentered(g, this.font,
                    UiText.of("screen.starrailexpress.select_hint"),
                    spot.x() + spot.w() / 2,
                    spot.y() + (spot.h() - this.font.lineHeight) / 2,
                    SRETheme.MUTED);
            return;
        }

        int roleColor = getRoleColor(selected.role);
        g.fill(spot.x() + 1, spot.y() + 4, spot.x() + 3, spot.bottom() - 4, roleColor);

        int iconSize = spot.h() >= 60 ? 28 : 20;
        int iconX = spot.x() + 8;
        int iconY = spot.y() + 7;
        drawRoleIcon(g, selected.role, iconX, iconY, iconSize);

        PlayerStats.RoleStats rs = selected.stats;
        double wr = getRate(rs.getWinsAsRole(), rs.getTimesPlayed());
        String wrStr = String.format(Locale.ROOT, "%.1f%%", wr);
        int wrW = this.font.width(wrStr);

        int titleX = iconX + iconSize + 7;
        int titleMaxW = Math.max(30, spot.right() - titleX - wrW - 14);
        String roleName = MapUiGraphics.clip(this.font, selected.displayName.getString(), titleMaxW);
        UiText.draw(g, this.font, Component.literal(roleName).withStyle(ChatFormatting.BOLD),
                titleX, spot.y() + 6, roleColor);

        Component teamComp = selected.faction == FactionFilter.ALL
                ? UiText.of("display.type.role.innocent")
                : selected.faction.team.displayName();
        int teamColor = selected.faction == FactionFilter.ALL ? SRETheme.MUTED : selected.faction.team.color();
        String clippedTeam = MapUiGraphics.clip(this.font, teamComp.getString(), titleMaxW);
        UiText.draw(g, this.font, UiText.literal(clippedTeam), titleX, spot.y() + 18, teamColor);

        UiText.drawRight(g, this.font, Component.literal(wrStr).withStyle(ChatFormatting.BOLD),
                spot.right() - 8, spot.y() + 6, SRETheme.BRASS_BRIGHT);
        int barW = Math.min(72, Math.max(32, spot.w() / 4));
        drawProgressBar(g, spot.right() - 8 - barW, spot.y() + 19, barW, 3, (float) (wr / 100.0), roleColor);

        int metricTop = spot.y() + (spot.h() >= 60 ? 37 : 29);
        int metricW = spot.w() - 16;
        int cols = metricW >= 240 ? 6 : 3;
        int cellW = metricW / cols;
        String kdStr = rs.getDeathsAsRole() == 0
                ? String.valueOf(rs.getKillsAsRole())
                : String.format(Locale.ROOT, "%.1f", (double) rs.getKillsAsRole() / rs.getDeathsAsRole());

        String[] keys = {
                "screen.starrailexpress.player_stats.cell_games",
                "screen.starrailexpress.player_stats.cell_wins",
                "screen.starrailexpress.player_stats.cell_losses",
                "screen.starrailexpress.player_stats.cell_mvp",
                "screen.starrailexpress.player_stats.cell_kills",
                "screen.starrailexpress.player_stats.cell_kd"
        };
        String[] vals = {
                String.valueOf(rs.getTimesPlayed()),
                String.valueOf(rs.getWinsAsRole()),
                String.valueOf(rs.getLossesAsRole()),
                String.valueOf(rs.getMvpsAsRole()),
                rs.getKillsAsRole() + "/" + rs.getDeathsAsRole(),
                kdStr
        };

        boolean stackedCells = cols == 6 && spot.h() >= 60;
        int rowStep = stackedCells ? 24 : 12;
        for (int i = 0; i < 6; i++) {
            int cx = spot.x() + 8 + (i % cols) * cellW;
            int cy = metricTop + (i / cols) * rowStep;
            if (cy + 9 > spot.bottom() - 2) {
                break;
            }
            if (stackedCells) {
                String lbl = MapUiGraphics.clip(this.font, UiText.of(keys[i]).getString(), Math.max(12, cellW - 4));
                UiText.draw(g, this.font, UiText.literal(lbl), cx, cy, SRETheme.MUTED);
                UiText.draw(g, this.font, UiText.literal(vals[i]), cx, cy + 11, SRETheme.TEXT);
            } else {
                String inline = MapUiGraphics.clip(this.font,
                        UiText.of(keys[i]).getString() + " " + vals[i], Math.max(16, cellW - 4));
                UiText.draw(g, this.font, UiText.literal(inline), cx, cy, SRETheme.TEXT);
            }
        }
    }

    private void renderFooter(GuiGraphics g) {
        Rect f = layout.footerRect;
        UiSurface.divider(g, f.x(), f.y() - 3, f.w());
        Component leftHint = UiText.of("screen.starrailexpress.player_stats.footer_hint");
        Component rightCount = Component.translatable("screen.starrailexpress.player_stats.footer_count",
                filteredRoleEntries.size(), allRoleEntries.size());
        int rightW = this.font.width(rightCount);
        String clippedLeft = MapUiGraphics.clip(this.font, leftHint.getString(), Math.max(20, f.w() - rightW - 8));
        UiText.draw(g, this.font, UiText.literal(clippedLeft), f.x(), f.y() + 2, SRETheme.MUTED);
        UiText.drawRight(g, this.font, rightCount, f.right(), f.y() + 2, SRETheme.MUTED);
    }

    private void drawRoleIcon(GuiGraphics g, @Nullable SRERole role, int x, int y, int size) {
        ResourceLocation icon = role != null ? HudMoodRenderer.getMoodTextureByTeam(role) : null;
        if (icon != null) {
            g.blit(icon, x, y, 0, 0, size, size, size, size);
        } else {
            UiSurface.card(g, x, y, size, size, SRETheme.SURFACE_BOTTOM_ALT, SRETheme.CARD_BORDER, UiSurface.RADIUS_CHIP);
        }
    }

    private void drawProgressBar(GuiGraphics g, int x, int y, int w, int h, float ratio, int fillColor) {
        if (w <= 0 || h <= 0) {
            return;
        }
        UiSurface.roundRect(g, x, y, x + w, y + h, 1, SRETheme.SCROLL_TRACK);
        float clamped = Mth.clamp(ratio, 0.0F, 1.0F);
        int fillW = Math.round(w * clamped);
        if (fillW > 0) {
            UiSurface.roundRect(g, x, y, x + fillW, y + h, 1, fillColor);
        }
    }

    private @Nullable RoleStatEntry findSelectedRole() {
        if (selectedRoleId == null) {
            return null;
        }
        for (RoleStatEntry entry : filteredRoleEntries) {
            if (entry.roleId.equals(selectedRoleId)) {
                return entry;
            }
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (searchBox != null && searchBox.isFocused() && !searchBox.isMouseOver(mouseX, mouseY)) {
            searchBox.setFocused(false);
            if (getFocused() == searchBox) {
                setFocused(null);
            }
        }

        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && layout != null) {
            // 左栏阵营卡点击 -> 切换右栏阵营筛选
            if (!layout.compactMode || compactTab == 0) {
                FactionFilter[] cardFilters = {
                        FactionFilter.CIVILIAN, FactionFilter.KILLER, FactionFilter.NEUTRAL, FactionFilter.SHERIFF
                };
                for (int i = 0; i < 4; i++) {
                    if (layout.factionCards[i].contains(mouseX, mouseY)) {
                        FactionFilter clicked = cardFilters[i];
                        factionFilter = (factionFilter == clicked) ? FactionFilter.ALL : clicked;
                        if (factionFilterButton != null) {
                            factionFilterButton.setMessage(factionFilter.label());
                        }
                        applyRoleFilterAndSort();
                        playClick();
                        return true;
                    }
                }
            }

            // 右栏职业列表与滚动条点击
            if ((!layout.compactMode || compactTab == 1) && layout.roleListRect.contains(mouseX, mouseY)) {
                Rect listRect = layout.roleListRect;
                int pad = 4;
                int maxScroll = getMaxRoleScroll();
                if (maxScroll > 0) {
                    int sbX = listRect.right() - pad - UiSurface.SCROLL_WIDTH;
                    if (mouseX >= sbX - SCROLLBAR_HIT_PAD && mouseX <= sbX + UiSurface.SCROLL_WIDTH + SCROLLBAR_HIT_PAD) {
                        draggingRoleScroll = true;
                        roleDragStartY = mouseY;
                        roleDragStartScroll = roleScroll;
                        return true;
                    }
                }

                int innerX = listRect.x() + pad;
                int innerY = listRect.y() + pad;
                int innerW = listRect.w() - pad * 2 - (maxScroll > 0 ? UiSurface.SCROLL_WIDTH + 4 : 0);
                int innerH = listRect.h() - pad * 2;
                if (mouseX >= innerX && mouseX < innerX + innerW && mouseY >= innerY && mouseY < innerY + innerH) {
                    int step = PlayerStatsLayout.ROLE_ROW_H + PlayerStatsLayout.ROLE_ROW_GAP;
                    int idx = (int) ((mouseY - innerY + roleScroll) / step);
                    double inRowY = (mouseY - innerY + roleScroll) % step;
                    if (idx >= 0 && idx < filteredRoleEntries.size() && inRowY <= PlayerStatsLayout.ROLE_ROW_H) {
                        selectedRoleId = filteredRoleEntries.get(idx).roleId;
                        playClick();
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingRoleScroll && layout != null) {
            int maxScroll = getMaxRoleScroll();
            if (maxScroll > 0) {
                int innerH = layout.roleListRect.h() - 8;
                int step = PlayerStatsLayout.ROLE_ROW_H + PlayerStatsLayout.ROLE_ROW_GAP;
                int totalH = Math.max(1, filteredRoleEntries.size() * step - PlayerStatsLayout.ROLE_ROW_GAP);
                int thumbH = Math.max(SCROLL_MIN_THUMB, Math.round((float) innerH * innerH / totalH));
                double trackH = Math.max(1.0, innerH - thumbH);
                roleScroll = Mth.clamp(roleDragStartScroll + (mouseY - roleDragStartY) / trackH * maxScroll, 0.0, maxScroll);
                return true;
            }
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingRoleScroll = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (layout != null) {
            if ((!layout.compactMode || compactTab == 1) && layout.roleListRect.contains(mouseX, mouseY)) {
                int max = getMaxRoleScroll();
                if (max > 0) {
                    roleScroll = Mth.clamp(roleScroll - scrollY * 22.0, 0.0, max);
                    return true;
                }
            }
            if ((!layout.compactMode || compactTab == 0) && layout.combatSummaryRect.contains(mouseX, mouseY)
                    && maxSummaryScroll > 0) {
                summaryScroll = Mth.clamp(summaryScroll - scrollY * 14.0, 0.0, maxSummaryScroll);
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchBox != null && searchBox.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                searchBox.setFocused(false);
                setFocused(null);
                return true;
            }
            if (searchBox.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
            if (this.minecraft != null && this.minecraft.options.keyInventory.matches(keyCode, scanCode)) {
                return true;
            }
        }
        if (super.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (this.minecraft != null && this.minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return false;
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(parent);
        }
    }

    private void playClick() {
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    private @Nullable PlayerInfo resolvePlayerInfo() {
        PlayerInfo cached = ClientSkinCache.getCachedPlayerInfo(targetPlayerUuid);
        if (cached != null) {
            return cached;
        }
        if (this.minecraft != null && this.minecraft.getConnection() != null) {
            return this.minecraft.getConnection().getPlayerInfo(targetPlayerUuid);
        }
        return null;
    }

    private String resolvePlayerName(@Nullable PlayerInfo info) {
        if (info != null && info.getProfile() != null && info.getProfile().getName() != null) {
            return info.getProfile().getName();
        }
        if (this.minecraft != null && this.minecraft.player != null
                && this.minecraft.player.getUUID().equals(targetPlayerUuid)) {
            return this.minecraft.player.getName().getString();
        }
        String raw = targetPlayerUuid.toString();
        return raw.length() > 8 ? raw.substring(0, 8) : raw;
    }

    private @Nullable Component resolveNameTag() {
        String tag = ClientSkinCache.displayTags.get(targetPlayerUuid);
        if ((tag == null || tag.isBlank()) && this.minecraft != null && this.minecraft.player != null
                && this.minecraft.player.getUUID().equals(targetPlayerUuid)) {
            tag = NameTagInventoryComponent.KEY.get(this.minecraft.player).CurrentNameTag;
        }
        if (tag == null || tag.isBlank()) {
            return null;
        }
        return I18n.exists(tag) ? Component.translatable(tag) : Component.literal(tag);
    }

    private static FactionFilter classifyRoleFaction(@Nullable SRERole role) {
        if (role == null) {
            return FactionFilter.ALL;
        }
        if (RoleTeam.SHERIFF.matches(role)) {
            return FactionFilter.SHERIFF;
        }
        if (RoleTeam.KILLER.matches(role)) {
            return FactionFilter.KILLER;
        }
        if (RoleTeam.NEUTRAL.matches(role)) {
            return FactionFilter.NEUTRAL;
        }
        if (RoleTeam.CIVILIAN.matches(role)) {
            return FactionFilter.CIVILIAN;
        }
        return FactionFilter.ALL;
    }

    private static int getRoleColor(@Nullable SRERole role) {
        if (role == null) {
            return SRETheme.TEXT;
        }
        int rgb = role.getColor() & SRETheme.RGB;
        return rgb == 0 ? SRETheme.TEXT : (0xFF000000 | rgb);
    }

    private static double getRate(int numerator, int denominator) {
        return denominator <= 0 ? 0.0 : (double) numerator / denominator * 100.0;
    }

    private static String formatPlayTime(long ticks) {
        long sec = Math.max(0L, ticks) / 20L;
        long min = sec / 60L;
        long hour = min / 60L;
        long day = hour / 24L;
        if (day > 0) {
            return Component.translatable("screen.starrailexpress.player_stats.time.days_hours_minutes",
                    day, hour % 24, min % 60).getString();
        }
        if (hour > 0) {
            return Component.translatable("screen.starrailexpress.player_stats.time.hours_minutes",
                    hour, min % 60).getString();
        }
        if (min > 0) {
            return Component.translatable("screen.starrailexpress.player_stats.time.minutes_seconds",
                    min, sec % 60).getString();
        }
        return Component.translatable("screen.starrailexpress.player_stats.time.seconds", sec).getString();
    }

    private enum FactionFilter {
        ALL("screen.starrailexpress.player_stats.filter_all", null),
        CIVILIAN("screen.starrailexpress.player_stats.filter_civilian", RoleTeam.CIVILIAN),
        KILLER("screen.starrailexpress.player_stats.filter_killer", RoleTeam.KILLER),
        NEUTRAL("screen.starrailexpress.player_stats.filter_neutral", RoleTeam.NEUTRAL),
        SHERIFF("screen.starrailexpress.player_stats.filter_sheriff", RoleTeam.SHERIFF);

        final String key;
        final @Nullable RoleTeam team;

        FactionFilter(String key, @Nullable RoleTeam team) {
            this.key = key;
            this.team = team;
        }

        Component label() {
            return Component.translatable(key);
        }

        FactionFilter next() {
            FactionFilter[] all = values();
            return all[(ordinal() + 1) % all.length];
        }
    }

    private enum SortMode {
        GAMES("screen.starrailexpress.player_stats.sort_games",
                Comparator.<RoleStatEntry>comparingInt(e -> e.stats.getTimesPlayed()).reversed()
                        .thenComparing(e -> e.displayName.getString())),
        WIN_RATE("screen.starrailexpress.player_stats.sort_win_rate",
                Comparator.<RoleStatEntry>comparingDouble(e -> getRate(e.stats.getWinsAsRole(), e.stats.getTimesPlayed())).reversed()
                        .thenComparing(Comparator.<RoleStatEntry>comparingInt(e -> e.stats.getTimesPlayed()).reversed())),
        MVPS("screen.starrailexpress.player_stats.sort_mvps",
                Comparator.<RoleStatEntry>comparingInt(e -> e.stats.getMvpsAsRole()).reversed()
                        .thenComparing(Comparator.<RoleStatEntry>comparingInt(e -> e.stats.getTimesPlayed()).reversed())),
        KILLS("screen.starrailexpress.player_stats.sort_kills",
                Comparator.<RoleStatEntry>comparingInt(e -> e.stats.getKillsAsRole()).reversed()
                        .thenComparing(Comparator.<RoleStatEntry>comparingInt(e -> e.stats.getTimesPlayed()).reversed()));

        final String key;
        final Comparator<RoleStatEntry> comparator;

        SortMode(String key, Comparator<RoleStatEntry> comparator) {
            this.key = key;
            this.comparator = comparator;
        }

        Component label() {
            return Component.translatable(key);
        }

        SortMode next() {
            SortMode[] all = values();
            return all[(ordinal() + 1) % all.length];
        }
    }

    private record RoleStatEntry(
            ResourceLocation roleId,
            @Nullable SRERole role,
            Component displayName,
            FactionFilter faction,
            PlayerStats.RoleStats stats) {
    }

    private record FactionCardSpec(
            FactionFilter filter,
            RoleTeam team,
            int games,
            int wins,
            int kills,
            int deaths) {
    }

    private record SummaryRow(String key, String value, int valueColor) {
    }
}
