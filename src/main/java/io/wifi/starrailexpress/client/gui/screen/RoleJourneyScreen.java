package io.wifi.starrailexpress.client.gui.screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.gui.SREPanelStyle;
import io.wifi.starrailexpress.client.gui.widget.SreButton;
import io.wifi.starrailexpress.client.gui.widget.SreSwitchButton;
import io.wifi.starrailexpress.client.gui.widget.SreTabButton;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.roster.pool.RolePool;
import io.wifi.starrailexpress.roster.pool.RolePoolRegistry;
import io.wifi.starrailexpress.unlock.JourneyState;
import io.wifi.starrailexpress.unlock.RoleJourneyClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** 大厅职业旅程。进度和权限以服务器快照为准，关闭解锁时仍可查阅职业与职业池。 */
@Environment(EnvType.CLIENT)
public final class RoleJourneyScreen extends Screen {
    static final String PREFIX = "gui.sre.journey.";
    public static final Component HUB_LABEL = tr("hub");
    private enum Tab { PROGRESS, ROLES, POOLS, SETTINGS }
    private enum Status { ALL, ACTIVE, LOCKED, DISABLED }

    private final Screen parent;
    private JourneyState state;
    private List<RolePool> pools;
    private Tab tab;
    private Status filter = Status.ALL;
    private String poolId;
    private String query = "";
    private int page, pages, poolPage;
    private int x, y, w, bottom;
    private boolean refresh;
    private EditBox search;
    private boolean enabled, forceVote, includeBase;
    private String interval;
    private SreButton apply;
    private final List<SRERole> shown = new ArrayList<>();
    private int columns, cellWidth, gridY;

    public RoleJourneyScreen(Screen parent) {
        super(tr("title"));
        this.parent = parent;
        tab = RoleJourneyClient.state().enabled() ? Tab.PROGRESS : Tab.ROLES;
    }

    static Component tr(String key, Object... args) {
        return Component.translatable(PREFIX + key, args);
    }

    public static String hubCount() {
        var s = RoleJourneyClient.state();
        int total = s.eligible().size();
        return s.enabled() ? Math.max(0, total - s.locked().size()) + "/" + total
                : Integer.toString(RolePoolRegistry.all().size());
    }

    public static Component hubHint() {
        var s = RoleJourneyClient.state();
        int total = s.eligible().size();
        return s.enabled() ? tr("unlocked", Math.max(0, total - s.locked().size()), total)
                : tr("pools", RolePoolRegistry.all().size());
    }

    static List<SRERole> roles() {
        return TMMRoles.ROLES.values().stream().sorted(Comparator.comparingInt(RoleTeam::factionDisplayOrder)
                .thenComparing(role -> role.identifier().toString())).toList();
    }

    static boolean matches(SRERole role, String query) {
        return query.isEmpty() || role.identifier().toString().contains(query)
                || role.getName().getString().toLowerCase(Locale.ROOT).contains(query);
    }

    static boolean editable(RolePool pool) {
        return pool != null && !pool.allRoles() && !RolePoolRegistry.BASE_POOL_ID.equals(pool.id());
    }

    private void open(Tab next) {
        tab = next;
        poolId = null;
        query = "";
        filter = Status.ALL;
        page = 0;
        interval = null;
        refresh = true;
    }

    @Override
    protected void init() {
        state = RoleJourneyClient.state();
        pools = RolePoolRegistry.all();
        if (tab == Tab.PROGRESS && !state.enabled() || tab == Tab.SETTINGS && !state.canEdit()) open(Tab.ROLES);
        if (poolId != null && RolePoolRegistry.byId(poolId) == null) open(Tab.POOLS);
        refresh = false;
        search = null;
        pages = 1;
        shown.clear();
        w = Math.min(width - 28, 536);
        x = (width - w) / 2;
        int h = Math.min(height - 16, 360);
        int top = (height - h) / 2;
        bottom = top + h - 26;
        y = top + 54;
        button(x + w - 60, top + 5, 60, CommonComponents.GUI_BACK, this::onClose);
        var tabs = new ArrayList<Tab>();
        if (state.enabled()) tabs.add(Tab.PROGRESS);
        tabs.add(Tab.ROLES);
        tabs.add(Tab.POOLS);
        if (state.canEdit()) tabs.add(Tab.SETTINGS);
        for (int i = 0; i < tabs.size(); i++) {
            Tab t = tabs.get(i);
            int left = i * (w + 3) / tabs.size();
            int right = (i + 1) * (w + 3) / tabs.size();
            addRenderableWidget(new SreTabButton(font, x + left, top + 28, right - left - 3,
                    tr("tab." + t.name().toLowerCase(Locale.ROOT)), t == tab, () -> open(t)));
        }
        switch (tab) {
            case PROGRESS -> button(x, bottom, w, tr("view_locked", state.locked().size()), () -> {
                open(Tab.ROLES);
                filter = Status.LOCKED;
            }).active = !state.locked().isEmpty();
            case ROLES -> buildRoles(null);
            case POOLS -> {
                if (poolId == null) buildPools();
                else buildRoles(RolePoolRegistry.byId(poolId));
            }
            case SETTINGS -> buildSettings();
        }
    }

    private SreButton button(int left, int top, int width, Component text, Runnable action) {
        return addRenderableWidget(SreButton.create(text, b -> action.run()).bounds(left, top, width, 19).build());
    }

    private int paginate(int count, int capacity) {
        pages = Math.max(1, (count + capacity - 1) / capacity);
        page = Math.min(page, pages - 1);
        button(x + w - 106, bottom, 24, Component.literal("<"), () -> turn(-1)).active = page > 0;
        button(x + w - 24, bottom, 24, Component.literal(">"), () -> turn(1)).active = page + 1 < pages;
        return page * capacity;
    }

    private void turn(int delta) {
        if (page + delta >= 0 && page + delta < pages) {
            page += delta;
            refresh = true;
        }
    }

    private void buildPools() {
        if (state.canEdit()) button(x + w - 90, y, 90, tr("new"), () -> edit(null));
        int cols = w >= 410 ? 3 : 2;
        int capacity = Math.max(1, (bottom - y - 24) / 24) * cols;
        int start = paginate(pools.size(), capacity);
        int stride = (w + 4) / cols;
        for (int i = 0; i < capacity && start + i < pools.size(); i++) {
            RolePool pool = pools.get(start + i);
            int n = pool.allRoles() ? TMMRoles.ROLES.size() : pool.rolePaths().size();
            boolean excluded = state.excludedPools().contains(pool.id());
            var label = Component.literal((excluded ? "✕ " : "") + n + "  ")
                    .withStyle(excluded ? ChatFormatting.RED : ChatFormatting.GOLD)
                    .append(pool.displayName().copy().withStyle(ChatFormatting.WHITE));
            var tile = button(x + i % cols * stride, y + 24 + i / cols * 24, stride - 4, label, () -> {
                poolPage = page;
                open(Tab.POOLS);
                poolId = pool.id();
            });
            tile.setTooltipText(Component.literal(pool.id()).append(editable(pool) ? Component.empty() : tr("readonly")));
        }
    }

    private void edit(RolePool pool) {
        if (RoleJourneyClient.state().canEdit() && (pool == null || editable(pool))) {
            minecraft.setScreen(new RoleJourneyPoolEditor(this, pool));
        }
    }

    private void reset(RolePool pool) {
        minecraft.setScreen(new ConfirmScreen(ok -> {
            if (ok && RoleJourneyClient.state().canEdit() && editable(pool) && pool.equals(RolePoolRegistry.byId(pool.id()))) {
                RoleJourneyClient.resetPool(pool.id());
                open(Tab.POOLS);
            }
            minecraft.setScreen(this);
        }, tr("reset_title", pool.displayName()), tr("reset_hint")));
    }

    private Status status(SRERole role) {
        String id = role.identifier().toString();
        if (filter == Status.LOCKED && state.enabled() && state.locked().contains(id)) return Status.LOCKED;
        if (state.disabled().contains(id)) return Status.DISABLED;
        return state.enabled() && state.locked().contains(id) ? Status.LOCKED : Status.ACTIVE;
    }

    private void buildRoles(RolePool pool) {
        int top = y;
        if (pool != null) {
            if (state.canEdit() && !RolePoolRegistry.BASE_POOL_ID.equals(pool.id())) {
                boolean active = !state.excludedPools().contains(pool.id());
                addRenderableWidget(SreSwitchButton.toggle(font, tr("votable"), active, null,
                        value -> RoleJourneyClient.setVotable(pool.id(), value))
                        .at(x + w - (editable(pool) ? 240 : 100), top, 100, 19));
            }
            if (state.canEdit() && editable(pool)) {
                button(x + w - 136, top, 57, tr("edit"), () -> edit(pool));
                button(x + w - 75, top, 75, tr("reset"), () -> reset(pool)).setTooltipText(tr("reset_hint"));
            }
            top += 23;
        }
        search = addRenderableWidget(new EditBox(font, x + 1, top + 1, w - 112, 17, tr("search")));
        search.setHint(SREPanelStyle.hint(tr("search")));
        search.setMaxLength(96);
        search.setValue(query);
        search.setResponder(text -> {
            query = text;
            page = 0;
            refresh = true;
        });
        button(x + w - 105, top, 105, statusText(filter), () -> {
            do {
                filter = Status.values()[(filter.ordinal() + 1) % Status.values().length];
            } while (!state.enabled() && filter == Status.LOCKED);
            page = 0;
            refresh = true;
        });
        gridY = top + 24;
        columns = Math.max(1, (w + 4) / 137);
        cellWidth = (w + 4) / columns - 4;
        int capacity = columns * Math.max(1, (bottom - gridY) / 23);
        String needle = query.strip().toLowerCase(Locale.ROOT);
        List<SRERole> source = pool == null ? roles() : RolePoolRegistry.rolesOf(pool);
        var filtered = source.stream().filter(role -> filter == Status.ALL || status(role) == filter)
                .filter(role -> matches(role, needle)).toList();
        int start = paginate(filtered.size(), capacity);
        shown.addAll(filtered.subList(start, Math.min(start + capacity, filtered.size())));
        resultCount = filtered.size();
    }

    private int resultCount;

    private Component statusText(Status value) {
        return tr("status." + value.name().toLowerCase(Locale.ROOT));
    }

    private void buildSettings() {
        if (interval == null) {
            enabled = state.enabled();
            forceVote = state.forceVote();
            includeBase = state.includeBase();
            interval = Integer.toString(state.interval());
        }
        int half = (w - 4) / 2;
        addRenderableWidget(SreSwitchButton.toggle(font, tr("enable"), enabled, null, v -> enabled = v)
                .at(x, y, half, 20));
        var input = addRenderableWidget(new EditBox(font, x + w - 43, y + 1, 42, 18, tr("interval")));
        input.setMaxLength(3);
        input.setFilter(s -> s.matches("[0-9]{0,3}"));
        input.setValue(interval);
        input.setResponder(v -> interval = v);
        addRenderableWidget(SreSwitchButton.toggle(font, tr("force"), forceVote, null, v -> forceVote = v)
                .at(x, y + 26, half, 20)).setTooltipText(tr("force_hint"));
        addRenderableWidget(SreSwitchButton.toggle(font, tr("base"), includeBase, null, v -> includeBase = v)
                .at(x + half + 4, y + 26, half, 20)).setTooltipText(tr("base_hint"));
        apply = button(x, bottom, w, tr("apply"), () -> {
            if (RoleJourneyClient.state().canEdit() && validInterval()) {
                RoleJourneyClient.settings(enabled, Integer.parseInt(interval), forceVote, includeBase);
                open(Tab.ROLES);
            }
        });
    }

    private boolean validInterval() {
        return !interval.isEmpty() && Integer.parseInt(interval) >= 1 && Integer.parseInt(interval) <= 100;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        var live = RoleJourneyClient.state();
        if (refresh || !live.equals(state) || pools != RolePoolRegistry.all()) {
            boolean focus = search != null && search.isFocused();
            int cursor = focus ? search.getCursorPosition() : 0;
            if (!live.enabled() && filter == Status.LOCKED) filter = Status.ALL;
            if (live.enabled() != state.enabled() || live.interval() != state.interval()
                    || live.includeBase() != state.includeBase() || live.forceVote() != state.forceVote()) interval = null;
            clearWidgets();
            setFocused(null);
            init();
            if (focus && search != null) {
                setFocused(search);
                search.moveCursorTo(cursor, false);
            }
        }
        if (tab == Tab.SETTINGS) apply.active = validInterval();
        super.render(g, mx, my, delta);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        g.fillGradient(0, 0, width, height, SREPanelStyle.SCREEN_BG_TOP, SREPanelStyle.SCREEN_BG_BOTTOM);
        SREPanelStyle.drawPanel(g, x - 8, y - 54, w + 16, bottom + 26 - (y - 54));
        g.drawString(font, title.copy().withStyle(ChatFormatting.BOLD), x + 2, y - 44, SRETheme.GOLD, false);
        if (tab == Tab.PROGRESS) {
            drawProgress(g);
        } else if (tab == Tab.SETTINGS) {
            g.drawString(font, tr("interval"), x + w / 2 + 7, y + 6, validInterval() ? SRETheme.TEXT : SRETheme.RED, false);
            UiSurface.card(g, x, y + 52, w, bottom - y - 57);
            g.drawString(font, tr("vote", onOff(state.voteEnabled()), onOff(state.shouldVote())), x + 8, y + 60, SRETheme.GOLD, false);
            g.drawString(font, tr("force_hint"), x + 8, y + 76, SRETheme.BODY, false);
            g.drawString(font, tr("base_hint"), x + 8, y + 90, SRETheme.BODY, false);
        } else {
            if (tab == Tab.POOLS && poolId == null) {
                g.drawString(font, tr("pools", pools.size()), x, y + 6, SRETheme.GOLD, false);
                g.drawString(font, tr("merge", onOff(state.includeBase())), x, bottom + 6, SRETheme.BODY, false);
            } else {
                drawRoles(g, mx, my);
            }
            g.drawCenteredString(font, (page + 1) + " / " + pages, x + w - 53, bottom + 6, SRETheme.TEXT);
        }
    }

    private Component onOff(boolean value) {
        return value ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
    }

    private void drawProgress(GuiGraphics g) {
        int available = bottom - y;
        int total = state.eligible().size();
        int locked = state.locked().size();
        int gap = Math.min(24, available / 7);
        int top = y + (available - gap * 6) / 2;
        UiSurface.card(g, x, y, w, available - 5);
        g.drawString(font, tr("unlocked", Math.max(0, total - locked), total), x + 10, top, SRETheme.GOLD, false);
        var games = tr("games", state.games());
        g.drawString(font, games, x + w - font.width(games) - 10, top, SRETheme.BODY, false);
        int track = w - 20;
        int fill = locked == 0 ? track : Math.clamp((long) track * state.progress() / Math.max(1, state.interval()), 0, track);
        UiSurface.roundRect(g, x + 10, top + gap, x + w - 10, top + gap + 6, 3, SRETheme.SURFACE_BOTTOM);
        if (fill > 0) UiSurface.roundRect(g, x + 10, top + gap, x + 10 + fill, top + gap + 6, 3, SRETheme.BRASS_BRIGHT);
        var cycle = locked == 0 ? tr("complete") : tr("cycle", state.progress(), state.interval(),
                Math.max(0, state.interval() - state.progress()));
        g.drawCenteredString(font, cycle, width / 2, top + 2 * gap, SRETheme.TEXT);
        String latest = state.latest();
        var name = latest.isEmpty() ? tr("none") : Component.translatableWithFallback(
                "announcement.star.role." + latest.substring(latest.indexOf(':') + 1), latest);
        line(g, tr("latest", name), x + 10, top + 3 * gap, track, SRETheme.GREEN);
        g.drawString(font, tr("vote", onOff(state.voteEnabled()), onOff(state.shouldVote())), x + 10, top + 4 * gap, SRETheme.BODY, false);
        g.drawString(font, tr("command", "/roleunlock all"), x + 10, top + 5 * gap, SRETheme.MUTED, false);
    }

    private void drawRoles(GuiGraphics g, int mx, int my) {
        if (poolId != null) {
            RolePool pool = RolePoolRegistry.byId(poolId);
            if (pool != null) {
                int controls = state.canEdit() && !RolePoolRegistry.BASE_POOL_ID.equals(pool.id())
                        ? (editable(pool) ? 244 : 104) : 0;
                line(g, pool.displayName(), x, y + 6, w - controls, SRETheme.GOLD);
            }
        }
        g.drawString(font, tr("results", resultCount), x, bottom + 6, SRETheme.BODY, false);
        if (shown.isEmpty()) g.drawCenteredString(font, tr("empty"), width / 2, (gridY + bottom) / 2 - 4, SRETheme.MUTED);
        for (int i = 0; i < shown.size(); i++) {
            SRERole role = shown.get(i);
            int left = x + i % columns * (cellWidth + 4);
            int top = gridY + i / columns * 23;
            boolean hover = mx >= left && mx < left + cellWidth && my >= top && my < top + 20;
            Status status = status(role);
            int tint = status == Status.ACTIVE ? SRETheme.GREEN : status == Status.LOCKED ? SRETheme.GOLD : SRETheme.RED;
            UiSurface.card(g, left, top, cellWidth, 20, SRETheme.SURFACE_BOTTOM, hover ? tint : SRETheme.CARD_BORDER);
            UiSurface.circle(g, left + 7, top + 10, 2, role.getColor() | 0xFF000000);
            Component label = statusText(status);
            int right = left + cellWidth - font.width(label) - 6;
            line(g, role.getName(), left + 14, top + 6, right - left - 17, SRETheme.TEXT);
            g.drawString(font, label, right, top + 6, tint, false);
            if (hover) {
                String id = role.identifier().toString();
                var tip = role.getName().copy().append("\n" + id);
                if (state.enabled() && state.locked().contains(id) && state.disabled().contains(id)) {
                    tip.append("\n").append(statusText(Status.DISABLED)).append(" / ").append(statusText(Status.LOCKED));
                }
                setTooltipForNextRenderPass(tip);
            }
        }
    }

    private void line(GuiGraphics g, Component text, int left, int top, int limit, int color) {
        String value = text.getString();
        if (font.width(value) > limit) value = font.plainSubstrByWidth(value, limit - font.width("…")) + "…";
        g.drawString(font, value, left, top, color, false);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (pages <= 1 || dy == 0) return super.mouseScrolled(mx, my, dx, dy);
        turn(dy > 0 ? -1 : 1);
        return true;
    }

    @Override
    public void onClose() {
        if (poolId != null) {
            open(Tab.POOLS);
            page = poolPage;
        } else minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
