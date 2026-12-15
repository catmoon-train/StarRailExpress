package io.wifi.starrailexpress.client.gui.screen;

import static io.wifi.starrailexpress.client.gui.screen.RoleJourneyScreen.tr;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import io.wifi.starrailexpress.client.gui.widget.SreSwitchButton;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.roster.pool.RolePool;
import io.wifi.starrailexpress.roster.pool.RolePoolRegistry;
import io.wifi.starrailexpress.unlock.RoleJourneyClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.chat.Component;

/** 职业池草稿只存 path。排除基础职业不会丢掉草稿里的勾选，保存时才真正过滤。 */
@Environment(EnvType.CLIENT)
final class RoleJourneyPoolEditor extends CustomEditorScreen {
    private static final String KEY = RoleJourneyScreen.PREFIX + "editor";
    private final RoleJourneyScreen parent;
    private final RolePool original;
    private final Set<String> selected = new LinkedHashSet<>();
    private String id = "", name = "", query = "";
    private boolean excludeBase, selectedOnly;
    private Component error;

    RoleJourneyPoolEditor(RoleJourneyScreen parent, RolePool original) {
        super(tr("editor.title"));
        this.parent = parent;
        this.original = original;
        if (original != null) {
            id = original.id();
            name = original.fallbackName();
            selected.addAll(original.rolePaths());
        }
    }

    @Override
    protected String translationPrefix() {
        return KEY;
    }

    @Override
    protected String[] tabKeys() {
        return new String[] { "pool" };
    }

    private boolean allowed(String path) {
        var base = RolePoolRegistry.basePool();
        return !excludeBase || base == null || !base.allRoles() && !base.rolePaths().contains(path);
    }

    @Override
    protected void buildTab(int tab) {
        int row = 0;
        if (error != null) row = note(row, error, SRETheme.RED);
        if (original == null) {
            row = field(row, KEY + ".id", id, 32, tr("editor.id_hint"), v -> id = v);
            row = field(row, KEY + ".name", name, 32, tr("editor.name_hint"), v -> name = v);
        } else {
            row = note(row, original.displayName().copy().append("  /  " + id), SRETheme.GOLD);
        }
        row = toggle(row, KEY + ".exclude", excludeBase, v -> excludeBase = v, true);
        row = toggle(row, KEY + ".selected", selectedOnly, v -> selectedOnly = v, true);
        row = field(row, KEY + ".search", query, 96, tr("search"), v -> {
            query = v;
            resetScroll();
            requestRebuild();
        });
        String needle = query.strip().toLowerCase(Locale.ROOT);
        var visible = RoleJourneyScreen.roles().stream().filter(role -> {
            String path = role.identifier().getPath();
            return allowed(path) && (!selectedOnly || selected.contains(path)) && RoleJourneyScreen.matches(role, needle);
        }).toList();
        long count = selected.stream().filter(this::allowed).count();
        row = cluster(row, null, tag(tr("editor.count", count, visible.size()), SRETheme.GOLD),
                button(tr("editor.add"), () -> {
                    visible.forEach(role -> selected.add(role.identifier().getPath()));
                    requestRebuild();
                }), button(tr("editor.remove"), () -> {
                    visible.forEach(role -> selected.remove(role.identifier().getPath()));
                    requestRebuild();
                }));
        if (visible.isEmpty()) note(row, tr("empty"), SRETheme.MUTED);
        for (var role : visible) {
            String path = role.identifier().getPath();
            var toggle = SreSwitchButton.toggle(font, role.getName(), selected.contains(path), null, value -> {
                if (value) selected.add(path);
                else selected.remove(path);
                error = null;
                requestRebuild();
            });
            toggle.setTooltipText(Component.literal(role.identifier().toString()));
            row = cluster(row, null, cell(toggle, 122, 0, 1F));
        }
    }

    @Override
    public void tick() {
        if (!RoleJourneyClient.state().canEdit()) onClose();
    }

    @Override
    protected void onSave() {
        if (!RoleJourneyClient.state().canEdit()) {
            onClose();
            return;
        }
        List<String> paths = selected.stream().filter(this::allowed).toList();
        if (original != null && (!RoleJourneyScreen.editable(original) || !original.equals(RolePoolRegistry.byId(id)))) {
            error = tr("editor.changed");
        } else if (original == null && !id.matches("[a-z0-9_]{1,32}")) {
            error = tr("editor.id_hint");
        } else if (original == null && (RolePoolRegistry.BASE_POOL_ID.equals(id) || RolePoolRegistry.byId(id) != null)) {
            error = tr("editor.duplicate");
        } else if (original == null && (name.isBlank() || name.strip().length() > 32)) {
            error = tr("editor.name_hint");
        } else if (paths.isEmpty() || paths.size() > 1024) {
            error = tr("editor.size");
        } else {
            RoleJourneyClient.savePool(id, original == null ? name.strip() : original.fallbackName(), paths);
            onClose();
            return;
        }
        resetScroll();
        requestRebuild();
    }

    @Override
    protected void onOpenManage() {
        selectedOnly = !selectedOnly;
        query = "";
        resetScroll();
        requestRebuild();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
