package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.client.gui.widget.SreButton;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianConfigPackets.Panel;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianConfigPackets.Result;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianConfigPackets.Save;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSettings;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

/** OP 的设置草稿仅存在于当前窗口。预览和下一局实际分队调用相同的规则。 */
public final class NianConfigScreen extends CustomEditorScreen {
    private static final String KEY = "screen.sre.nianconfig";
    private static final String[] TABS = {"teams", "combat"};
    private static final String[] COLUMNS = {"min", "max", "count", "beast", "hunter"};
    private static final int BEAST = 0xFFFFA18C, HUNTER = 0xFF96E4D2;
    private final UUID window, revision;
    private final Consumer<Save> submit;
    private final List<EditBox> rowStarts = new ArrayList<>();
    private NianConfigDraft draft;
    private int safeSeconds, overrideMinutes;
    private String players = "12";
    private EditBox preview;
    private NianSettings validated;
    private Component summary, beastLine, hunterLine, feedback;
    private int errorRow, pendingTicks;
    private boolean stale, focusLast;

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Panel.TYPE, (packet, ctx) -> ctx.client().execute(() -> {
            var client = ctx.client();
            if (client.player == null || packet.settings() == null) return;
            if (packet.result() == Result.OPEN) {
                client.setScreen(new NianConfigScreen(packet, ClientPlayNetworking::send));
            } else if (client.screen instanceof NianConfigScreen screen && screen.window.equals(packet.window())) {
                screen.receive(packet);
            }
        }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            if (client.screen instanceof NianConfigScreen screen) screen.onClose();
        }));
    }

    NianConfigScreen(Panel packet, Consumer<Save> submit) {
        super(tr("title"));
        this.window = packet.window();
        this.revision = packet.revision();
        this.submit = submit;
        safeSeconds = packet.safeSeconds();
        overrideMinutes = packet.overrideMinutes();
        draft = new NianConfigDraft(packet.settings());
        refresh();
    }

    private static Component tr(String name, Object... args) {
        return Component.translatable(KEY + "." + name, args);
    }

    @Override protected String translationPrefix() { return KEY; }
    @Override protected String[] tabKeys() { return TABS; }
    @Override protected EditorLayout.Config layoutConfig() {
        return EditorLayout.Config.defaults().panelSize(.95F, 528, 354, 300, 210).labelColumn(72).topStrip(44);
    }

    @Override
    protected void init() {
        rowStarts.clear();
        super.init();
        var l = layout();
        preview = addWidget(digits(players, "players", value -> players = value));
        preview.setWidth(43);
        preview.setX(l.contentX() + font.width(tr("players")) + 11);
        preview.setY(l.stripTop() + 4);
        for (var child : children()) {
            if (child instanceof SreButton b) {
                if (b.getMessage().equals(tr("save"))) b.setStyle(SreButton.Style.PRIMARY);
                if (stale && (b.getMessage().equals(tr("save")) || b.getMessage().equals(tr("manage")))) b.active = false;
            }
        }
        if (focusLast && !rowStarts.isEmpty()) focus(rowStarts.getLast());
        focusLast = false;
        if (pendingTicks > 0) lockInputs();
    }

    @Override
    protected void buildTab(int tab) {
        if (tab == 0) buildTeams();
        else buildCombat();
    }

    private EditBox digits(String value, String name, Consumer<String> setter) {
        var box = editBox(value, 9, 48, null, next -> {
            setter.accept(next);
            refresh();
        });
        box.setMessage(tr(name));
        box.setTooltip(Tooltip.create(tr(name)));
        box.setFilter(v -> v.chars().allMatch(c -> c >= '0' && c <= '9'));
        return box;
    }

    private Cell input(String value, String name, Consumer<String> setter) {
        return cell(digits(value, name, setter), 46, 80, 1F);
    }

    private void buildTeams() {
        int row = section(0, KEY + ".defaults");
        row = cluster(row, KEY + ".beast", stateButtonCell(() -> tr(draft.dynamic ? "dynamic" : "fixed"), () -> {
            draft.dynamic = !draft.dynamic;
            refresh();
        }, true), draft.dynamic ? tag(tr("formula")) : input(draft.beastHealth, "beast", v -> draft.beastHealth = v));
        row = cluster(row, KEY + ".hunter", input(draft.hunterHealth, "hunter", v -> draft.hunterHealth = v),
                tag(tr("count_rule")));
        row = gap(row);
        row = section(row, KEY + ".bands");
        row = note(row, tr("inherit"), SRETheme.MUTED, 3);
        if (!draft.rows.isEmpty()) {
            var headers = new Cell[6];
            for (int i = 0; i < 5; i++) {
                int color = i == 4 ? HUNTER : i >= 2 ? BEAST : SRETheme.GOLD;
                headers[i] = column(new StringWidget(0, 0, 40, WIDGET_H, tr(COLUMNS[i]), font).setColor(color), i);
            }
            headers[5] = cell(new StringWidget(0, 0, 20, WIDGET_H, Component.empty(), font), 20, 20, 0);
            row = cluster(row, KEY + ".row", headers);
        }
        for (var band : draft.rows) {
            EditBox min = digits(band.min, "min", v -> band.min = v);
            rowStarts.add(min);
            var remove = new SreButton(font, Component.literal("×"), b -> {
                draft.rows.remove(band);
                refresh();
                requestRebuild();
            });
            remove.setTooltipText(tr("remove", rowStarts.size()));
            row = cluster(row, null, column(min, 0), column(digits(band.max, "max", v -> band.max = v), 1),
                    column(digits(band.beasts, "count", v -> band.beasts = v), 2),
                    column(digits(band.beastHp, "beast", v -> band.beastHp = v), 3),
                    column(digits(band.hunterHp, "hunter", v -> band.hunterHp = v), 4), cell(remove, 20, 20, 0));
        }
        if (draft.rows.size() < NianSettings.MAX_BANDS) {
            cluster(row, null, button(tr("add"), () -> {
                if (draft.rows.size() >= NianSettings.MAX_BANDS) return;
                draft.rows.add(new NianConfigDraft.Row());
                focusLast = true;
                refresh();
                requestRebuild();
            }));
        } else note(row, tr("error.limit"), SRETheme.MUTED);
    }

    private Cell column(AbstractWidget widget, int index) {
        // 让表头和每一行用同一套宽度，即使是 320×240 的 GUI 也能对齐五列。
        return cell(widget, index >= 3 ? 38 : 28, 0, index >= 3 ? 1.4F : 1F);
    }

    private void buildCombat() {
        int row = section(0, KEY + ".gun");
        for (int i = 0; i < 3; i++) {
            int level = i;
            row = cluster(row, KEY + ".level" + i, input(draft.damage[i], "level" + i, v -> draft.damage[level] = v),
                    tag(tr("per_shot")));
        }
        row = note(row, tr("gun_hint"), SRETheme.MUTED);
        row = section(gap(row), KEY + ".time");
        row = cluster(row, KEY + ".length", input(draft.minutes, "length", v -> draft.minutes = v),
                tag(tr("unit", safeSeconds)));
        row = note(row, tr("priority"), SRETheme.MUTED, 3);
        if (overrideMinutes > 0) note(row, tr("override", overrideMinutes), SRETheme.GOLD);
    }

    private void refresh() {
        errorRow = 0;
        feedback = null;
        validated = null;
        summary = beastLine = hunterLine = null;
        try {
            validated = draft.settings(safeSeconds);
        } catch (NianSettings.Invalid error) {
            errorRow = error.row;
            var reason = tr("error." + error.getMessage(), safeSeconds);
            feedback = errorRow == 0 ? reason : tr("row_error", errorRow, reason);
            return;
        }
        int n = parseInt(players, 0);
        if (n < 2 || n > NianSettings.MAX_PLAYERS) {
            summary = tr("preview_range");
            return;
        }
        var teams = validated.resolve(n);
        summary = teams.bandNumber() == 0 ? tr("using_defaults") : tr("using_band", teams.bandNumber());
        beastLine = tr("preview_beast", teams.beasts(), teams.beastHealth(), (long) teams.beasts() * teams.beastHealth());
        hunterLine = tr("preview_hunter", teams.hunters(), teams.hunterHealth(), (long) teams.hunters() * teams.hunterHealth());
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        var l = layout();
        int x = l.contentX(), y = l.stripTop(), right = l.panelX() + l.panelW() - EditorLayout.PAD;
        g.fill(x, y, right, y + 26, 0x80342520);
        g.fill(x, y, x + 2, y + 26, SRETheme.GOLD);
        g.drawString(font, tr("players"), x + 6, y + 9, SRETheme.GOLD, false);
        preview.render(g, mouseX, mouseY, partialTick);
        int tx = preview.getX() + preview.getWidth() + 8;
        if (beastLine != null) {
            drawLine(g, beastLine, tx, y + 3, right - tx - 3, BEAST);
            drawLine(g, hunterLine, tx, y + 15, right - tx - 3, HUNTER);
        } else {
            drawLine(g, tr(validated == null ? "preview_invalid" : "preview_range"), tx, y + 9, right - tx - 3, SRETheme.MUTED);
        }
        Component status = stale ? tr("error.stale") : pendingTicks > 0 ? tr("pending") : feedback;
        if (status == null) status = beastLine == null ? tr("players_hint") : tr("preview_note", summary);
        drawLine(g, status, x + 2, y + 30, right - x - 4, stale || feedback != null ? SRETheme.RED : SRETheme.GOLD_DIM);
    }

    private void drawLine(GuiGraphics g, Component value, int x, int y, int width, int color) {
        String full = value.getString();
        g.drawString(font, MapUiGraphics.clip(font, full, width), x, y, color, false);
    }

    @Override
    protected void renderContentExtra(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (layout().compact()) return;
        for (int i = 0; i < rowStarts.size(); i++) {
            EditBox first = rowStarts.get(i);
            if (!first.visible) continue;
            boolean error = errorRow == i + 1;
            g.drawString(font, "#" + (i + 1), layout().contentX() + 3, first.getY() + 5,
                    error ? SRETheme.RED : SRETheme.MUTED, false);
            if (error) g.renderOutline(layout().contentX(), first.getY() - 1, layout().textW(), WIDGET_H + 2, SRETheme.RED);
        }
    }

    @Override
    protected void onSave() {
        if (stale || pendingTicks > 0) return;
        refresh();
        if (validated == null) {
            if (errorRow > 0 && errorRow <= rowStarts.size()) focus(rowStarts.get(errorRow - 1));
            return;
        }
        pendingTicks = 200;
        lockInputs();
        submit.accept(new Save(window, revision, validated));
    }

    private void lockInputs() {
        setFocused(null);
        for (var child : children()) if (child instanceof AbstractWidget widget) {
            widget.active = false;
            if (widget instanceof EditBox field) field.setEditable(false);
        }
    }

    @Override
    public void tick() {
        if (pendingTicks > 0 && --pendingTicks == 0) {
            feedback = tr("error.timeout");
            requestRebuild();
        }
    }

    void receive(Panel packet) {
        if (!window.equals(packet.window())) return;
        pendingTicks = 0;
        if (packet.result() == Result.APPLIED || packet.result() == Result.DENIED) {
            if (packet.result() == Result.DENIED && minecraft.player != null)
                minecraft.player.sendSystemMessage(tr("error.denied"));
            onClose();
            return;
        }
        safeSeconds = packet.safeSeconds();
        overrideMinutes = packet.overrideMinutes();
        stale = packet.result() == Result.STALE;
        refresh();
        feedback = tr("error." + packet.result().name().toLowerCase(Locale.ROOT), safeSeconds);
        requestRebuild();
    }

    @Override
    protected void onOpenManage() {
        if (pendingTicks > 0 || stale) return;
        draft = new NianConfigDraft(NianSettings.DEFAULT);
        refresh();
        resetScroll();
        requestRebuild();
    }
}
