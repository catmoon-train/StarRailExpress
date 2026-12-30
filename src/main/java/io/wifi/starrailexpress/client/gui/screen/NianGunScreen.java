package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.game.modes.funny.nianshou.NianGunDamage;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianGunState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.IntConsumer;

/** 烟花枪改装台。只展示已确认的快照，网络与局内资格由注册端处理。 */
public final class NianGunScreen extends Screen {
    private static final int GOLD = 0xFFFFD37B, JADE = 0xFF94F3CF, PAPER = 0xFFFFE9C0, INK = 0xFF0D1828;
    private static final String[] MODULES = {"chamber", "fuse", "barrel"};
    private static final String[] STATS = {"damage", "cooldown", "range"};

    final UUID roundId;
    private final NianGunDamage damage;
    private final BiConsumer<Integer, Integer> onUpgrade;
    private final ModuleButton[] cards = new ModuleButton[MODULES.length];
    private NianGunState state;
    private Layout layout;
    private Component balance, collected, feedback;
    private int pending = -1;
    private boolean closed;

    public NianGunScreen(int chamber, int fuse, int barrel, int materials, IntConsumer onUpgrade) {
        this(null, new NianGunState(chamber, fuse, barrel, materials), (module, revision) -> onUpgrade.accept(module));
    }

    NianGunScreen(UUID roundId, NianGunState initial, BiConsumer<Integer, Integer> onUpgrade) {
        this(roundId, initial, NianGunDamage.DEFAULT, onUpgrade);
    }

    NianGunScreen(UUID roundId, NianGunState initial, NianGunDamage damage, BiConsumer<Integer, Integer> onUpgrade) {
        super(text("title"));
        this.roundId = roundId;
        this.state = initial;
        this.damage = damage;
        this.onUpgrade = onUpgrade;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("screen.sre.niangun." + key, args);
    }

    @Override
    protected void init() {
        layout = Layout.compute(width, height);
        for (int i = 0; i < cards.length; i++) cards[i] = addRenderableWidget(new ModuleButton(layout.card(i), i));
        addRenderableWidget(new DoneButton(layout.done));
        refresh();
    }

    private void refresh() {
        balance = text("materials", state.materials());
        collected = text("collected", state.collected(), NianGunState.MAX_MATERIALS);
        for (var card : cards) card.refresh();
        if (feedback == null) feedback = text(state.canUpgrade() ? "hint" : state.canCollect() ? "find" : "complete");
    }

    private void submit(int module) {
        if (closed || pending >= 0 || !state.canUpgrade(module)) return;
        pending = module;
        feedback = text("pending");
        refresh();
        onUpgrade.accept(module, state.revision());
    }

    /** 玩家打开面板时仍可能拾到烟花，但拾取不代表上一次改装请求已经完成。 */
    void update(NianGunState next) {
        if (closed || next.equals(state)) return;
        state = next;
        if (pending < 0) feedback = null;
        refresh();
    }

    void acknowledge(NianGunState next, boolean applied) {
        if (closed || pending < 0) return;
        state = next;
        feedback = applied ? text("applied", text(MODULES[pending]), state.level(pending)) : text("rejected");
        pending = -1;
        refresh();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void onClose() {
        closed = true;
        if (minecraft != null) super.onClose();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int u = layout.unit;
        Box panel = layout.panel;
        g.fillGradient(0, 0, width, height, 0xBC11243A, 0xD0050C16);
        g.fill(panel.x, panel.y + 3 * u, panel.right(), panel.bottom() + 3 * u, 0xAA02050B);
        g.fill(panel.x, panel.y, panel.right(), panel.bottom(), INK);
        g.renderOutline(panel.x, panel.y, panel.w, panel.h, 0xFF94744B);
        corners(g, panel, u);
        int cy = panel.y + layout.header / 2;
        int titleWidth = Math.max(1, font.width(title));
        int scale = Math.clamp((panel.w - 60 * u) / titleWidth, u, Math.min(2 * u, layout.header / 12));
        int offset = titleWidth * scale / 2 + 9 * u;
        if (offset < panel.w / 2 - 12 * u) {
            for (int side = -1; side <= 1; side += 2) {
                int x = panel.cx() + side * offset;
                g.fill(x, cy, panel.cx() + side * (panel.w / 2 - 12 * u), cy + u, 0xFFA18357);
                g.fill(x - 2 * u, cy - u, x + 3 * u, cy + 2 * u, GOLD);
                g.fill(x - u, cy - 2 * u, x + 2 * u, cy + 3 * u, GOLD);
                g.fill(x, cy, x + u, cy + u, INK);
            }
        }
        label(g, title, panel.cx(), cy, scale, panel.w - 24 * u, PAPER);
        Box strip = layout.strip;
        g.fill(strip.x, strip.y, strip.right(), strip.bottom(), 0xFF113637);
        g.fill(strip.x, strip.y, strip.x + 2 * u, strip.bottom(), JADE);
        int half = strip.w / 2;
        label(g, balance, strip.x + half / 2, strip.cy(), u, half - 12 * u, JADE);
        label(g, collected, strip.cx() + half / 2, strip.cy(), u, half - 12 * u, PAPER);
        g.fill(strip.cx(), strip.y + 4 * u, strip.cx() + u, strip.bottom() - 4 * u, 0xFF397067);
        int room = layout.done.x - strip.x - 6 * u;
        label(g, feedback, strip.x + room / 2, layout.done.cy(), u, room, pending < 0 ? GOLD : JADE);
    }

    private void label(GuiGraphics g, Component value, int x, int y, int size, int limit, int color) {
        float sx = Math.min(size, limit / (float) Math.max(1, font.width(value)));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(sx, size, 1);
        g.drawCenteredString(font, value, 0, -font.lineHeight / 2, color);
        g.pose().popPose();
    }

    private static void corners(GuiGraphics g, Box box, int u) {
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dy = -1; dy <= 1; dy += 2) {
                int x = dx > 0 ? box.x : box.right();
                int y = dy > 0 ? box.y : box.bottom();
                g.fill(x, y, x + 8 * dx * u, y + 2 * dy * u, GOLD);
                g.fill(x, y, x + 2 * dx * u, y + 8 * dy * u, GOLD);
            }
        }
    }

    private String value(int module, int level) {
        int value = NianGunState.stat(module, level, damage);
        return module == NianGunState.FUSE ? value / 20 + "." + value % 20 / 2 : Integer.toString(value);
    }

    private final class ModuleButton extends Button {
        private final Box box;
        private final int module;
        private final Component name, stat;
        private Component level, values, action;
        private boolean max;

        ModuleButton(Box box, int module) {
            super(box.x, box.y, box.w, box.h, Component.empty(), button -> submit(module), DEFAULT_NARRATION);
            this.box = box;
            this.module = module;
            name = text(MODULES[module]).copy().withStyle(ChatFormatting.BOLD);
            stat = text(STATS[module]);
        }

        void refresh() {
            int current = state.level(module);
            max = current == NianGunState.MAX_LEVEL;
            active = !closed && pending < 0 && state.canUpgrade(module);
            level = Component.literal(current + "/" + NianGunState.MAX_LEVEL);
            values = Component.literal(value(module, current) + (max ? "" : "  →  " + value(module, current + 1)));
            action = max ? text("max") : text(state.canUpgrade(module) ? "upgrade" : "need", state.cost(module));
            setMessage(Component.empty().append(name).append(" ").append(level).append(" ").append(stat)
                    .append(" ").append(values).append(" ").append(action));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int u = layout.unit, cx = box.cx(), limit = box.w - 10 * u;
            boolean compact = box.h < 90 * u;
            int button = box.bottom() - (compact ? 22 : 25) * u;
            int divider = button - (compact ? 26 : 31) * u;
            boolean hot = active && isHoveredOrFocused();
            int edge = hot ? GOLD : max ? 0xFF5EB599 : active ? 0xFFC9925C : 0xFF596679;
            g.fillGradient(box.x, box.y, box.right(), divider, max ? 0xFF122F38 : 0xFF311D2A,
                    max ? 0xFF165253 : hot ? 0xFF89352E : 0xFF612827);
            g.fill(box.x, divider, box.right(), box.bottom(), 0xFF151F30);
            g.fill(box.x, divider, box.right(), divider + u, edge);
            g.renderOutline(box.x, box.y, box.w, box.h, edge);
            if (hot) corners(g, box, u);
            label(g, name, cx, box.y + 10 * u, u, limit, PAPER);
            NianGunIcons.draw(g, module, cx, box.y + 17 * u, divider - 16 * u, limit);
            label(g, level, cx, divider - 8 * u, u, limit, max ? JADE : GOLD);
            for (int i = 0; i < 2; i++) {
                int x = cx + (i == 0 ? -23 : 12) * u;
                g.fill(x, divider - 9 * u, x + 11 * u, divider - 6 * u,
                        state.level(module) > i ? GOLD : 0xFF311C25);
            }
            label(g, stat, cx, divider + 9 * u, u, limit, 0xFFB4C7DC);
            label(g, values, cx, divider + 21 * u, u, limit, max ? JADE : PAPER);
            int left = box.x + 5 * u, right = box.right() - 5 * u;
            g.fillGradient(left, button, right, button + 20 * u, active ? 0xFF287B70 : 0xFF2D4056,
                    active ? 0xFF15504D : 0xFF18283B);
            g.renderOutline(left, button, right - left, 20 * u, hot ? GOLD : active ? JADE : 0xFF526479);
            label(g, action, cx, button + 10 * u, u, limit - 6 * u,
                    hot ? GOLD : max ? JADE : active ? 0xFFF0FAFC : 0xFFC4CED7);
        }
    }

    private final class DoneButton extends Button {
        DoneButton(Box b) {
            super(b.x, b.y, b.w, b.h, CommonComponents.GUI_DONE, button -> onClose(), DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            Box b = layout.done;
            g.fillGradient(b.x, b.y, b.right(), b.bottom(), 0xFF933C34, 0xFF532129);
            g.renderOutline(b.x, b.y, b.w, b.h, isHoveredOrFocused() ? GOLD : 0xFFB8724A);
            label(g, getMessage(), b.cx(), b.cy(), layout.unit, b.w - 8 * layout.unit, PAPER);
        }
    }

    record Box(int x, int y, int w, int h) {
        int cx() { return x + w / 2; }
        int cy() { return y + h / 2; }
        int right() { return x + w; }
        int bottom() { return y + h; }
    }

    record Layout(Box panel, Box strip, Box done, int header, int gap, int unit) {
        static Layout compute(int width, int height) {
            int u = width >= 820 && height >= 480 ? 2 : 1;
            int margin = Math.min(width, height) / 30;
            int gap = Math.clamp(margin, 5 * u, 8 * u);
            int w = Math.min(456 * u, width - 2 * margin), h = Math.min(268 * u, height - 2 * margin);
            Box panel = new Box((width - w) / 2, (height - h) / 2, w, h);
            int header = Math.clamp(h / 7, 22 * u, 34 * u);
            int inset = gap + 3 * u;
            Box strip = new Box(panel.x + inset, panel.y + header, w - 2 * inset, 16 * u);
            int button = Math.min(88 * u, strip.w / 3);
            Box done = new Box(strip.right() - button, panel.bottom() - gap - 20 * u, button, 20 * u);
            return new Layout(panel, strip, done, header, gap, u);
        }

        Box card(int module) {
            int w = (strip.w - 2 * gap) / 3;
            int y = strip.bottom() + gap;
            return new Box(strip.cx() - w / 2 + (module - 1) * (w + gap), y, w, done.y - gap - y);
        }
    }
}
