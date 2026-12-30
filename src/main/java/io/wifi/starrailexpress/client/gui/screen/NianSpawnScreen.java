package io.wifi.starrailexpress.client.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntConsumer;

/** 年兽安全期选点。只展示服务器回执；点击地图和编号列表提交的是同一个编号。 */
public final class NianSpawnScreen extends Screen {
    public record Point(int id, double x, double y, double z, boolean reserved) {}

    @FunctionalInterface
    public interface Painter {
        void draw(GuiGraphics g, int x, int y, int width, int height);
    }

    /** 地图范围使用世界坐标，左上是西北，地形缺失时仍可在相对位置图上选点。 */
    public record Terrain(double minX, double minZ, double maxX, double maxZ, Painter painter) {}

    private static final int GOLD = 0xFFFFD37B, JADE = 0xFF94F3CF, INK = 0xFF0D1828;
    private static final int PEARL = 0xFFE2F6F4, MUTED = 0xFF9BB5C7, LINE = 0xFF41616B;
    private static final int TAKEN = 0xFFCE9E98;
    private final IntConsumer onSelect;
    private final Component reopen;
    private List<Point> points;
    private int selectedId, remainingTicks, page, hovered;
    private boolean closed;
    private Terrain terrain;
    private Layout layout;
    private Box image;
    private final List<Pin> pins = new ArrayList<>();
    private final List<Key> rows = new ArrayList<>();
    private Key prev, next;

    public NianSpawnScreen(List<Point> points, int selectedId, int remainingTicks, Component reopenKey,
                           Terrain terrain, IntConsumer onSelect) {
        super(text("title"));
        this.points = List.copyOf(points);
        this.selectedId = selectedId;
        this.remainingTicks = remainingTicks;
        this.terrain = terrain;
        this.onSelect = Objects.requireNonNull(onSelect);
        this.reopen = text("reopen", reopenKey);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("screen.sre.nianspawn." + key, args);
    }

    @Override
    protected void init() {
        layout = Layout.compute(width, height);
        rows.clear();
        for (int i = 0; i < layout.rows; i++) {
            int row = i;
            rows.add(addRenderableWidget(new Key(layout.row(row), Component.empty(), row,
                    b -> select(pointAt(row)))));
        }
        prev = addRenderableWidget(new Key(layout.prev, Component.literal("<"), -1, b -> turn(-1)));
        next = addRenderableWidget(new Key(layout.next, Component.literal(">"), -1, b -> turn(1)));
        addRenderableWidget(new Key(layout.close, text("close"), -1, b -> onClose()));
        refresh(true);
    }

    void update(List<Point> points, int selectedId, int ticks, Terrain terrain) {
        boolean changed = this.selectedId != selectedId;
        boolean refresh = changed || !this.points.equals(points) || !Objects.equals(this.terrain, terrain);
        this.points = List.copyOf(points);
        this.selectedId = selectedId;
        this.remainingTicks = ticks;
        this.terrain = terrain;
        if (ticks <= 0) onClose();
        else if (refresh && layout != null) refresh(changed);
    }

    private void refresh(boolean revealSelection) {
        // 同一车厢内的标记容易挤在一起。将相撞的编号移至最近空位，用引线标出真实位置。
        double x0 = terrain == null ? points.stream().mapToDouble(Point::x).min().orElse(0) - 2 : terrain.minX;
        double z0 = terrain == null ? points.stream().mapToDouble(Point::z).min().orElse(0) - 2 : terrain.minZ;
        double x1 = terrain == null ? points.stream().mapToDouble(Point::x).max().orElse(0) + 2 : terrain.maxX;
        double z1 = terrain == null ? points.stream().mapToDouble(Point::z).max().orElse(0) + 2 : terrain.maxZ;
        double dx = Math.max(1, x1 - x0), dz = Math.max(1, z1 - z0);
        Box view = layout.view;
        double scale = Math.min(view.w / dx, view.h / dz);
        int w = Math.max(1, (int) Math.round(dx * scale)), h = Math.max(1, (int) Math.round(dz * scale));
        image = new Box(view.cx() - w / 2, view.cy() - h / 2, w, h);
        pins.clear();
        for (Point p : points) {
            if (revealSelection && p.id == selectedId) page = pins.size() / layout.rows;
            int x = Math.clamp(image.x + Math.round((p.x - x0) * w / dx), view.x, view.right() - 1);
            int y = Math.clamp(image.y + Math.round((p.z - z0) * h / dz), view.y, view.bottom() - 1);
            pins.add(new Pin(p, x, y, place(x, y)));
        }
        turn(0);
    }

    private Box place(int x, int y) {
        int u = layout.unit;
        Box view = layout.view;
        for (int r = 0; r <= 10; r++) {
            for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) {
                if (Math.abs(i) + Math.abs(j) != r) continue;
                int cx = x + i * 21 * u, cy = y + j * 18 * u;
                if (!view.contains(cx, cy)) continue;
                if (pins.stream().noneMatch(p -> Math.abs(p.box.cx() - cx) < 21 * u
                        && Math.abs(p.box.cy() - cy) < 18 * u)) {
                    return new Box(cx - 9 * u, cy - 7 * u, 18 * u, 14 * u);
                }
            }
        }
        return new Box(x - 9 * u, y - 7 * u, 18 * u, 14 * u);
    }

    private Point pointAt(int row) {
        int i = page * layout.rows + row;
        return row < 0 || i >= points.size() ? null : points.get(i);
    }

    private int lastPage() { return Math.max(0, points.size() - 1) / layout.rows; }

    private void turn(int by) {
        page = Math.clamp(page + by, 0, lastPage());
        for (Key key : rows) {
            Point p = pointAt(key.row);
            key.visible = p != null;
            key.active = p != null && !p.reserved;
            if (p != null) key.setMessage(Component.literal(number(p) + "  " + coords(p)));
        }
        prev.active = page > 0;
        next.active = page < lastPage();
        prev.visible = next.visible = lastPage() > 0;
    }

    private void select(Point point) {
        if (closed || remainingTicks <= 0 || point == null || point.reserved) return;
        onSelect.accept(point.id);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void onClose() {
        if (closed) return;
        closed = true;
        if (minecraft != null && minecraft.screen == this) super.onClose();
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (closed || button != InputConstants.MOUSE_BUTTON_LEFT) return false;
        for (Pin pin : pins) if (pin.box.contains(x, y)) {
            select(pin.point);
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (closed || vertical == 0 || !layout.list.contains(x, y)) return false;
        turn(vertical < 0 ? 1 : -1);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (closed) return false;
        if (keyCode == InputConstants.KEY_LEFT || keyCode == InputConstants.KEY_RIGHT) {
            turn(keyCode == InputConstants.KEY_LEFT ? -1 : 1);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private static String number(Point p) { return p.id < 10 ? "0" + p.id : Integer.toString(p.id); }
    private static String coord(double value) { return value == (int) value ? Integer.toString((int) value) : Double.toString(value); }
    private static String coords(Point p) { return coord(p.x) + ", " + coord(p.z); }
    private int color(Point p) { return p.reserved ? TAKEN : p.id == selectedId ? GOLD : JADE; }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partialTick) {
        int u = layout.unit;
        Box panel = layout.panel, map = layout.map, list = layout.list;
        hovered = 0;
        for (Pin pin : pins) if (pin.box.contains(mx, my)) hovered = pin.point.id;
        for (Key row : rows) if (row.visible && row.box.contains(mx, my)) hovered = pointAt(row.row).id;

        g.fillGradient(0, 0, width, height, 0xB511243A, 0xDB050C16);
        g.fill(panel.x, panel.y + 3 * u, panel.right(), panel.bottom() + 3 * u, 0xA002050B);
        g.fillGradient(panel.x, panel.y, panel.right(), panel.bottom(), 0xFF132D38, INK);
        outline(g, panel, 0xFFA18357);
        corners(g, panel, 9 * u, 2 * u, GOLD);
        int cy = (map.y + panel.y) / 2;
        Box timer = new Box(list.x, cy - 10 * u, list.w, 20 * u);
        g.fill(timer.x, timer.y, timer.right(), timer.bottom(), 0xFF104440);
        outline(g, timer, 0xFF4FAD95);
        label(g, text("time", (remainingTicks + 19L) / 20), timer.cx(), cy, timer.w - 6 * u, u,
                remainingTicks <= 100 ? 0xFFFFAD87 : JADE);
        int titleW = Math.min(map.w - 22 * u, font.width(title) * 2 * u);
        for (int sign : new int[]{-1, 1}) {
            int x = map.cx() + sign * (titleW / 2 + 6 * u);
            g.fill(x, cy, map.cx() + sign * (map.w / 2 - 2 * u), cy + u, 0xFFA18357);
            g.fill(x - 2 * u, cy - u, x + 3 * u, cy + 2 * u, GOLD);
            g.fill(x - u, cy - 2 * u, x + 2 * u, cy + 3 * u, GOLD);
            g.fill(x, cy, x + u, cy + u, INK);
        }
        label(g, title, map.cx(), cy, titleW, 2 * u, 0xFFFFE6A7);
        drawMap(g);
        g.fill(list.x, list.y, list.right(), list.bottom(), 0xFF091625);
        outline(g, list, LINE);
        label(g, text("list"), list.cx(), list.y + 10 * u, list.w - 6 * u, u, JADE);
        if (points.isEmpty()) label(g, text("search"), list.cx(), list.cy(), list.w - 8 * u, u, MUTED);
        if (lastPage() > 0) label(g, Component.literal((page + 1) + " / " + (lastPage() + 1)),
                list.cx(), layout.prev.cy(), list.w - 44 * u, u, MUTED);
        int footer = layout.close.cy();
        label(g, selectedId > 0 ? text("selected", selectedId) : text("auto"), map.cx(), footer - 6 * u,
                map.w, u, selectedId > 0 ? GOLD : PEARL);
        label(g, reopen, map.cx(), footer + 6 * u, map.w, u, MUTED);
    }

    private void drawMap(GuiGraphics g) {
        int u = layout.unit;
        Box map = layout.map;
        g.fillGradient(map.x, map.y, map.right(), map.bottom(), 0xFF091A26, 0xFF102E35);
        for (int i = map.x + 12 * u; i < map.right(); i += 12 * u) g.fill(i, map.y, i + 1, map.bottom(), 0x244FAD95);
        for (int i = map.y + 12 * u; i < map.bottom(); i += 12 * u) g.fill(map.x, i, map.right(), i + 1, 0x244FAD95);
        if (terrain != null) terrain.painter.draw(g, image.x, image.y, image.w, image.h);
        outline(g, map, LINE);
        corners(g, map, 5 * u, u, JADE);
        label(g, text(terrain == null ? "relative" : "map"), map.cx(), map.y + 9 * u, map.w - 42 * u, u, JADE);
        label(g, Component.literal("N"), map.right() - 10 * u, map.y + 10 * u, 8 * u, u, GOLD);
        Point focus = null;
        for (Pin pin : pins) {
            if (pin.point.id == (hovered == 0 ? selectedId : hovered)) focus = pin.point;
            Box b = pin.box;
            if (b.contains(pin.x, pin.y)) continue;
            int color = color(pin.point);
            g.fill(pin.x - 2 * u, pin.y - 2 * u, pin.x + 2 * u, pin.y + 2 * u, color);
            g.fill(pin.x, pin.y, b.cx() + 1, pin.y + 1, color);
            g.fill(b.cx(), pin.y, b.cx() + 1, b.cy(), color);
        }
        for (Pin pin : pins) {
            Point p = pin.point;
            Box b = pin.box;
            int color = color(p);
            boolean hot = p.id == hovered || p.id == selectedId;
            g.fill(b.x - u, b.y - u, b.right() + u, b.bottom() + u, INK);
            g.fill(b.x, b.y, b.right(), b.bottom(), hot ? color : p.reserved ? 0xFF462E38 : 0xFF104440);
            outline(g, b, color);
            if (p.id == selectedId) corners(g, b.expand(2 * u), 4 * u, u, GOLD);
            label(g, Component.literal(number(p)), b.cx(), b.cy(), b.w - 3 * u, u, hot ? INK : color);
        }
        Component hint = focus == null ? text(points.isEmpty() ? "search" : "hint")
                : focus.reserved ? text("reserved") : Component.literal("X " + coord(focus.x) + "   Y " + coord(focus.y) + "   Z " + coord(focus.z));
        label(g, hint, map.cx(), map.bottom() - 9 * u, map.w - 12 * u, u, focus == null ? MUTED : color(focus));
    }

    private void label(GuiGraphics g, Component message, int x, int y, int maxWidth, int size, int color) {
        float scale = Math.min(size, (float) maxWidth / Math.max(1, font.width(message)));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawCenteredString(font, message, 0, -font.lineHeight / 2, color);
        g.pose().popPose();
    }

    private static void outline(GuiGraphics g, Box box, int color) { g.renderOutline(box.x, box.y, box.w, box.h, color); }

    private static void corners(GuiGraphics g, Box box, int length, int thick, int color) {
        for (int dx = -1; dx <= 1; dx += 2) for (int dy = -1; dy <= 1; dy += 2) {
            int x = dx > 0 ? box.x : box.right(), y = dy > 0 ? box.y : box.bottom();
            g.fill(x, y, x + dx * length, y + dy * thick, color);
            g.fill(x, y, x + dx * thick, y + dy * length, color);
        }
    }

    private final class Key extends Button {
        private final Box box;
        private final int row;

        Key(Box box, Component text, int row, OnPress action) {
            super(box.x, box.y, box.w, box.h, text, action, DEFAULT_NARRATION);
            this.box = box;
            this.row = row;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float partialTick) {
            int u = layout.unit;
            Point p = pointAt(row);
            boolean hot = active && (isHoveredOrFocused() || p != null && p.id == hovered);
            boolean selected = p != null && p.id == selectedId;
            int edge = selected || hot ? GOLD : p == null && active ? JADE : LINE;
            if (p == null) {
                g.fillGradient(box.x, box.y, box.right(), box.bottom(), active ? 0xFF287B70 : INK, active ? 0xFF15504D : INK);
                label(g, getMessage(), box.cx(), box.cy(), box.w - 4 * u, u, hot ? GOLD : active ? PEARL : LINE);
            } else {
                g.fill(box.x, box.y, box.right(), box.bottom(), selected ? 0xFF4B392A : hot ? 0xFF22514D : 0xFF16293B);
                int split = box.x + 21 * u;
                g.fill(box.x, box.y, split, box.bottom(), selected ? GOLD : p.reserved ? 0xFF462E38 : 0xFF104440);
                label(g, Component.literal(number(p)), box.x + 10 * u, box.cy(), 18 * u, u, selected ? INK : color(p));
                label(g, p.reserved ? text("reserved") : Component.literal(coords(p)), (split + box.right()) / 2,
                        box.cy(), box.w - 25 * u, u, p.reserved || selected ? color(p) : PEARL);
            }
            outline(g, box, edge);
        }
    }

    private record Pin(Point point, int x, int y, Box box) {}

    record Box(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        int cx() { return x + w / 2; }
        int cy() { return y + h / 2; }
        boolean contains(double a, double b) { return a >= x && a < right() && b >= y && b < bottom(); }
        Box expand(int d) { return new Box(x - d, y - d, w + 2 * d, h + 2 * d); }
    }

    record Layout(int unit, Box panel, Box map, Box view, Box list, Box prev, Box next, Box close, int rows) {
        static Layout compute(int width, int height) {
            int u = width >= 900 && height >= 600 ? 2 : 1;
            int margin = Math.min(width, height) / 36;
            int h = Math.min(400 * u, height - 2 * margin), w = Math.min(Math.min(680 * u, 2 * h), width - 2 * margin);
            Box panel = new Box(width - w - margin, margin, w, h);
            int listW = Math.clamp(w / 3, 96 * u, 150 * u);
            Box list = new Box(panel.right() - listW - 8 * u, panel.y + 34 * u, listW, h - 70 * u);
            Box map = new Box(panel.x + 8 * u, list.y, w - listW - 24 * u, list.h);
            Box view = new Box(map.x + 13 * u, map.y + 24 * u, map.w - 26 * u, map.h - 48 * u);
            Box prev = new Box(list.x + 4 * u, list.bottom() - 18 * u, 18 * u, 15 * u);
            Box next = new Box(list.right() - 22 * u, prev.y, prev.w, prev.h);
            Box close = new Box(list.x, list.bottom() + 7 * u, list.w, 22 * u);
            return new Layout(u, panel, map, view, list, prev, next, close,
                    Math.clamp((list.h - 38 * u) / (18 * u), 1, 12));
        }

        Box row(int i) {
            int step = (list.h - 38 * unit) / rows;
            return new Box(list.x + 4 * unit, list.y + 19 * unit + i * step, list.w - 8 * unit, step - 2 * unit);
        }
    }
}
