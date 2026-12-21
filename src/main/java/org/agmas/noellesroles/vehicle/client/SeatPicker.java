package org.agmas.noellesroles.vehicle.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleModel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;

/** 俯视座舱。位置来自模型，按钮与换座请求始终使用原席位编号。 */
final class SeatPicker extends VehicleScreen {
    private static final int SELF = 0xffa6d6ff;
    private final List<SeatButton> seats = new ArrayList<>();
    private int nose, tail, inset;
    private int pending = -1, waitTicks, retryTicks;

    SeatPicker(VehicleEntity car) { super(car, -1, "cabin.swap"); }

    @Override protected void init() {
        seats.clear();
        var rows = new TreeMap<Double, List<Integer>>(Comparator.reverseOrder());
        for (int i = 0; i < capacity(); i++) {
            rows.computeIfAbsent(car.model().seat(i).z, z -> new ArrayList<>()).add(i);
        }
        frame(388, 141 + 42 * rows.size());
        inset = car.model() == VehicleModel.KART ? 52 : 10;
        nose = body + 15 + extra;
        tail = footer - 19 - extra;
        int start = nose + 14 + extra, room = tail - 6 - extra - start;
        int gap = Math.clamp(room / (8 * rows.size()), 2, 5);
        // 七排巴士在最小窗口也给驾驶位保留独立的身份行。
        int first = (room + gap) / rows.size() - gap < 23 ? 9 : 0;
        int step = room + gap - first, rowIndex = 0;
        for (var row : rows.values()) {
            row.sort(Comparator.comparingDouble(i -> -car.model().seat(i).x));
            int y = start + rowIndex * step / rows.size() + (rowIndex == 0 ? 0 : first);
            int bottom = start + (++rowIndex) * step / rows.size() + first - gap;
            int startX = left + inset + 9, roomX = right - left - 2 * (inset + 9);
            int cols = car.model() == VehicleModel.KART ? 1 : Math.max(2, row.size());
            int w = (roomX - (cols - 1) * (cols == 3 ? 4 : 10)) / cols;
            for (int i : row) {
                double x = car.model().seat(i).x;
                // +X 为车左；五座轿车的 05 号位在 03、04 之间，坦克炮手在右后方。
                int dx = x > 0 ? 0 : x < 0 ? roomX - w : (roomX - w) / 2;
                seats.add(addRenderableWidget(new SeatButton(startX + dx, y, w, bottom - y, i)));
            }
        }
        navigation();
        updateSeats();
    }

    private boolean canSwitch(int current) {
        return current >= 0 && car.fuse() == 0 && minecraft.player != null
                && minecraft.player.isAlive() && !minecraft.player.isSpectator();
    }

    private void request(int index) {
        int current = currentSeat();
        if (pending >= 0 || !canSwitch(current) || index == current) return;
        if (car.occupant(index) == null) {
            pending = index;
            waitTicks = 60;
            retryTicks = 0;
            VehicleClient.requestSeat(car, index);
        } else {
            retryTicks = 50;
        }
        updateSeats();
    }

    @Override void refresh() {
        if (retryTicks > 0) retryTicks--;
        if (pending >= 0) {
            // 不预测换座成功。其他人抢先入座或请求超时后，重新开放所有空位。
            if (seat == pending) { onClose(); return; }
            UUID rider = car.occupant(pending);
            if ((rider != null && !rider.equals(minecraft.player.getUUID())) || --waitTicks <= 0) {
                pending = -1;
                retryTicks = 50;
            }
        }
        updateSeats();
    }

    private void updateSeats() {
        boolean enabled = pending < 0 && canSwitch(seat);
        for (var button : seats) {
            int index = button.index;
            UUID rider = car.occupant(index);
            button.mine = index == seat;
            button.active = enabled && !button.mine && rider == null;
            button.lit = button.active || pending == index;
            button.accent = pending == index ? AMBER : MINT;
            button.caption = role(index).getString() + (button.mine ? " · " + text("cabin.you").getString() : "");
            button.rider = name(rider).getString();
            button.setMessage(Component.literal(number(index) + "  " + button.caption + "  /  " + button.rider));
        }
    }

    private final class SeatButton extends PanelButton {
        final int index;
        boolean mine;
        String caption, rider;

        SeatButton(int x, int y, int w, int h, int index) {
            super(x, y, w, h, Component.empty(), b -> request(index));
            this.index = index;
        }

        @Override void face(GuiGraphics g, int color) {
            int x = getX(), mid = getY() + getHeight() / 2;
            if (mine) g.fill(x + 1, getY() + 1, x + getWidth() - 1, getY() + getHeight() - 1, SELF);
            int ink = mine ? WELL : lit ? color : MUTED;
            // 座垫编号、两侧扶手和椅背。
            g.fill(x + 4, mid - 3, x + 6, mid + 4, ink);
            g.fill(x + 20, mid - 3, x + 22, mid + 4, ink);
            g.fill(x + 6, mid + 4, x + 20, mid + 6, ink);
            center(g, number(index), x + 6, mid - 5, 14, ink);
            int start = x + 26, w = getWidth() - 30;
            boolean twoLines = getHeight() >= 23;
            if (twoLines) g.drawString(font, fit(caption, w), start, mid - 9, ink, false);
            g.drawString(font, fit(rider, w), start, mid + (twoLines ? 1 : -4), active ? TEXT : ink, false);
        }
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        super.renderBackground(g, mx, my, delta);
        int w = (right - left) / 3;
        legend(g, left, w, "cabin.empty", MINT);
        legend(g, left + w, w, "cabin.you", SELF);
        legend(g, left + 2 * w, w, "cabin.taken", MUTED);
        hull(g, left + inset, right - inset);
        Component status;
        if (car.fuse() > 0) status = text("cabin.leave");
        else if (pending >= 0) status = text("cabin.waiting", number(pending));
        else if (retryTicks > 0) status = text("cabin.retry");
        else {
            status = car.seatedCount() < capacity() ? text("cabin.choose") : text("full");
            for (var button : seats) {
                if (mx >= button.getX() && mx < button.getX() + button.getWidth()
                        && my >= button.getY() && my < button.getY() + button.getHeight()) {
                    status = button.getMessage();
                    break;
                }
            }
        }
        center(g, status.getString(), left, footer - 15 - extra / 2, right - left,
                pending >= 0 || retryTicks > 0 || car.fuse() > 0 ? AMBER : TEXT);
    }

    private void legend(GuiGraphics g, int x, int w, String key, int color) {
        String label = fit(text(key).getString(), w - 14);
        int start = x + (w - font.width(label) - 10) / 2, y = body + 2 + extra / 2;
        lamp(g, start, y + 2, color);
        g.drawString(font, label, start + 10, y, color, false);
    }

    private void hull(GuiGraphics g, int x, int end) {
        g.fill(x + 6, nose, end - 6, tail, 0xff4e6576);
        g.fill(x, nose + 6, end, tail - 4, 0xff4e6576);
        g.fill(x + 3, nose + 3, end - 3, tail - 2, 0xff4e6576);
        g.fill(x + 3, nose + 7, end - 3, tail - 5, WELL);
        g.fillGradient(x + 17, nose + 1, end - 17, nose + 13 + extra, 0xff345669, WELL);
        int mid = (x + end) / 2;
        center(g, text("cabin.front").getString(), mid - 32, nose + 3 + extra / 2, 64, TEXT);
        for (int side : new int[]{x, end - 1}) {
            int sign = side == x ? 1 : -1;
            int axle = side - sign * 4;
            g.fill(side + sign * 6, nose + 2, side + sign * 15, nose + 5, 0xffb4f9ff);
            g.fill(side + sign * 7, tail - 4, side + sign * 20, tail - 2, 0xffed875c);
            if (tank() || car.model().flying()) {
                g.fill(axle - 2, nose + 8, axle + 3, tail - 6, LINE);
                if (tank()) for (int y = nose + 9; y < tail - 8; y += 5) g.fill(axle - 3, y, axle + 4, y + 2, DIM);
            } else {
                g.fill(axle - 2, nose + 14, axle + 3, nose + 31, LINE);
                g.fill(axle - 2, tail - 23, axle + 3, tail - 6, LINE);
                if (car.model() == VehicleModel.DAYUN) g.fill(axle - 2, tail - 42, axle + 3, tail - 25, LINE);
            }
            int arrow = mid - sign * 34;
            for (int i = 0; i < 4; i++) {
                int y = nose + 4 + i + extra / 2;
                g.fill(arrow - i, y, arrow + i + 1, y + 1, MINT);
            }
        }
    }
}
