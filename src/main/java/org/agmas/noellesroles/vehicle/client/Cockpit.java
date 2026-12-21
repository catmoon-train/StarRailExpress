package org.agmas.noellesroles.vehicle.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.vehicle.DriveTrain;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.MechControl;
import org.agmas.noellesroles.vehicle.VehicleNetwork;
import org.agmas.noellesroles.vehicle.VehiclePart;

import java.util.ArrayList;
import java.util.List;

import static org.agmas.noellesroles.vehicle.VehicleEntity.*;
import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

final class Cockpit extends VehicleScreen {
    private static final int[] ACTIONS = {IGNITION, PARK, LIGHTS, HORN, SIGNAL_L, SIGNAL_R, BEACON, SIREN};
    private static final String[] NAMES = {"ignition", "park", "lights", "horn", "signal_l", "signal_r", "beacon", "siren"};
    private static final String[] DOORS = {"cabin.fl", "cabin.fr", "cabin.rl", "cabin.rr"};
    private final List<Control> controls = new ArrayList<>();
    private final List<VehiclePart> parts = new ArrayList<>();
    private int side, keysY, keysH, partH;
    private Component detail;
    private PanelButton morph, swap, reload;

    Cockpit(VehicleEntity car, int seat) { super(car, seat, "panel"); }

    @Override protected void init() {
        controls.clear();
        parts.clear();
        for (var part : VehiclePart.values()) if (car.spec().independent(part)) parts.add(part);
        int rows = car.spec().enabled(POLICE) ? 4 : 3;
        int lines = Math.max(1, (parts.size() + 2) / 3);
        frame(452, 104 + rows * 27 + lines * 20);
        side = right - (right - left - 6) / 3;
        keysY = body + 15 + extra;
        // 320×240 下给巡逻车的四排按键和六排部件各自预留最小行高。
        int room = footer - keysY - 27;
        partH = Math.clamp(2 * room / (2 * lines + 3 * rows), 12, 20);
        keysH = room - partH * lines;
        for (int i = 0; i < rows * 2; i++) {
            String label = ACTIONS[i] == PARK && car.model().flying() ? "hover" : NAMES[i];
            control(left, side - 6, rows, i, ACTIONS[i], label);
        }
        for (int i = 0; i < car.model().doors(); i++) {
            control(side, right, car.model().doors() / 2, i, 1 << i, DOORS[i]);
        }
        if (car.mech() != null) {
            morph = mechButton(0, "mech.transform", MechControl.TRANSFORM);
            swap = mechButton(1, "mech.switch", MechControl.SWITCH);
            reload = mechButton(2, "mech.reload", MechControl.RELOAD);
        }
        navigation();
        refresh();
    }

    private void control(int x, int end, int rows, int i, int bit, String label) {
        int gap = 2 + extra / 2, w = (end - x - gap) / 2;
        int y = keysY + (keysH + gap) * (i / 2) / rows;
        int next = keysY + (keysH + gap) * (i / 2 + 1) / rows;
        controls.add(addRenderableWidget(new Control(i % 2 == 0 ? x : end - w, y, w, next - y - gap, bit, label)));
    }

    private boolean allowed(int bit, int index) {
        // 货斗乘员不占驾驶室席位，也没有对应车门。
        if (index < 0 || index >= capacity() || minecraft.player == null
                || minecraft.player.isSpectator() || !minecraft.player.isAlive()) return false;
        if (bit < IGNITION) {
            int door = Integer.numberOfTrailingZeros(bit);
            return door < car.model().doors() && (index == 0 || car.model().doorForSeat(index) == door)
                    && !(car.active(bit) && car.broken(VehiclePart.DOORS[door]));
        }
        if (index != 0 || car.fuse() > 0) return false;
        return switch (bit) {
            case IGNITION -> car.active(bit) || !car.broken(VehiclePart.ROTOR) && (!car.usesFuel() || car.fuel() > 0);
            case BEACON, SIREN -> car.spec().enabled(POLICE) && !car.broken(VehiclePart.BAR);
            default -> true;
        };
    }

    private PanelButton mechButton(int row, String key, int action) {
        int step = (keysH + 2) / 3;
        return addRenderableWidget(new PanelButton(side, keysY + row * step, right - side, step - 2, text(key), b -> {
            if (aboard()) MechClient.send(car, action);
            onClose();
        }));
    }

    private void send(int bit) {
        if (allowed(bit, currentSeat())) ClientPlayNetworking.send(new VehicleNetwork.Drive(0, bit));
    }

    @Override void refresh() {
        if (car.mech() != null) {
            boolean ready = !car.mechTransforming() && car.fuse() == 0 && seat >= 0;
            morph.active = ready && seat == 0;
            swap.active = ready && car.seatedCount() == 1;
            reload.active = ready && car.spec().weapon(car.mech().slot(minecraft.player)).capacity > 0;
        }
        for (var control : controls) {
            control.active = allowed(control.bit, seat);
            control.lit = control.active && car.active(control.bit);
        }
    }

    private final class Control extends PanelButton {
        final int bit;

        Control(int x, int y, int w, int h, int bit, String label) {
            super(x, y, w, h, text(label), b -> send(bit));
            this.bit = bit;
            if (bit < IGNITION || bit == PARK || bit == SIGNAL_L || bit == SIGNAL_R) accent = AMBER;
        }

        @Override void face(GuiGraphics g, int color) {
            int mid = getY() + getHeight() / 2;
            boolean on = car.active(bit);
            if (bit < IGNITION) {
                int door = Integer.numberOfTrailingZeros(bit);
                int x = getX() + getWidth() / 2 - 6, y = mid - 9;
                int edge = on ? AMBER : active ? MUTED : LINE;
                g.fill(x + 2, y, x + 11, y + 1, edge);
                g.fill(x + 1, y + 1, x + 2, y + 4, edge);
                g.fill(x + 10, y + 1, x + 11, y + 4, edge);
                g.fill(x, y + 4, x + 12, y + 9, edge);
                int handle = x + (door % 2 == 0 ? 8 : 1);
                g.fill(handle, y + 5, handle + 3, y + 6, WELL);
                center(g, getMessage().getString(), getX() + 2, mid + 2, getWidth() - 4, color);
                if (isHovered()) {
                    var part = VehiclePart.DOORS[door];
                    detail = car.broken(part) ? text("failure", text(part.key)) : text(part.key).copy()
                            .append(" · ").append(text(on ? "cabin.open" : "cabin.closed"));
                }
            } else {
                lamp(g, getX() + 6, mid - 2, on ? accent : active ? 0xff426178 : LINE);
                center(g, getMessage().getString(), getX() + 13, mid - 4, getWidth() - 17, color);
                if (isHovered() && seat != 0) detail = text("cabin.driver_only");
            }
        }
    }

    private void heading(GuiGraphics g, String key, int x, int end, int y, String status) {
        g.fill(x, y, x + 2, y + 8, MINT);
        String label = fit(text(key).getString(), end - x - 7);
        g.drawString(font, label, x + 6, y, MINT, false);
        String value = fit(status, end - x - font.width(label) - 14);
        g.drawString(font, value, end - font.width(value), y, MUTED, false);
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        super.renderBackground(g, mx, my, delta);
        int y = body + 3 + extra / 2;
        var driver = car.occupant(0);
        String status = driver == null ? text("cabin.no_driver").getString() : role(0).getString() + ": " + name(driver).getString();
        heading(g, "cabin.drive", left, side - 6, y, status);
        if (car.model().doors() > 0) {
            int open = Integer.bitCount(car.flags() & ((1 << car.model().doors()) - 1));
            heading(g, "doors", side, right, y, text("cabin.open").getString() + " " + open + "/" + car.model().doors());
        } else {
            if (car.mech() != null) heading(g, "mech.loadout", side, right, y, "");
            else instruments(g, y);
        }
        int section = keysY + keysH + 4, col = (right - left) / 3;
        g.fill(left, section, right, section + 14, WELL);
        heading(g, "cabin.condition", left + 3, left + col, section + 3, "");
        int split = car.usesFuel() ? right - col : right;
        meter(g, left + col, split - 5, section + 3, "cabin.hp", car.health() / car.spec().get(HEALTH));
        if (car.usesFuel()) meter(g, split, right - 5, section + 3, "cabin.fuel", car.fuel() / car.capacity());
        damage(g, section + 18, mx, my);
    }

    private void instruments(GuiGraphics g, int y) {
        heading(g, tank() ? "turret" : "cabin.motion", side, right, y, "");
        g.fill(side, keysY, right, keysY + keysH, WELL);
        int span = right - side - 8, x = side + 4, step = (keysH - 8) / 3, line = keysY + (step - 8) / 2;
        if (tank()) {
            boolean broken = car.broken(VehiclePart.CANNON);
            boolean empty = seat == 1 && !car.spec().enabled(INFINITE_AMMO)
                    && minecraft.player.getInventory().countItem(org.agmas.noellesroles.vehicle.Vehicles.AMMO) == 0;
            int ticks = car.reloadTicks();
            Component reload = broken ? text("cabin.fault") : ticks > 0 ? text("cabin.reload", (ticks + 1) / 2 / 10f)
                    : empty ? text("no_shell") : text("cabin.ready");
            center(g, text("cabin.yaw", Math.round(car.turretYaw())).getString(), x, line, span, car.broken(VehiclePart.TURRET) ? AMBER : TEXT);
            center(g, text("cabin.pitch", Math.round(car.gunPitch())).getString(), x, line + step, span, TEXT);
            int color = broken || empty || ticks > 0 ? AMBER : MINT;
            center(g, reload.getString(), x, line + step * 2, span, color);
            bar(g, x, keysY + keysH - 7, span, broken ? 0 : 1 - ticks / (float) org.agmas.noellesroles.vehicle.TankControl.RELOAD_TICKS, color);
        } else {
            int rpm = car.active(IGNITION) ? DriveTrain.rpm(car.speed(), car.spec().get(SPEED)) : 0;
            center(g, Math.round(Math.abs(car.speed()) * 72) + " km/h", x, line, span, MINT);
            center(g, Math.round(car.trip()) + " m", x, line + step, span, TEXT);
            center(g, rpm + " RPM", x, line + step * 2, span, MUTED);
            bar(g, x, keysY + keysH - 7, span, rpm / 6000f, MINT);
        }
    }

    private static void bar(GuiGraphics g, int x, int y, int w, float value, int color) {
        g.fill(x, y, x + w, y + 3, LINE);
        g.fill(x, y, x + Math.round(w * Math.clamp(value, 0f, 1f)), y + 3, color);
        for (int i = 1; i < 5; i++) g.fill(x + i * w / 5, y, x + i * w / 5 + 1, y + 3, WELL);
    }

    private void meter(GuiGraphics g, int x, int end, int y, String key, float value) {
        int color = value < .25f ? AMBER : MINT;
        String label = fit(text(key).getString() + " " + Math.round(value * 100) + "%", end - x - 18);
        g.drawString(font, label, x, y, color, false);
        int start = x + font.width(label) + 4;
        bar(g, start, y + 3, end - start, value, color);
    }

    private void damage(GuiGraphics g, int start, int mx, int my) {
        if (parts.isEmpty()) center(g, text("cabin.no_parts").getString(), left, start + 4, right - left, MUTED);
        int step = (right - left + 8) / 3, w = step - 8;
        for (int i = 0; i < parts.size(); i++) {
            var part = parts.get(i);
            int x = left + i % 3 * step, y = start + i / 3 * partH;
            int max = car.spec().limit(part);
            float value = car.remaining(part) / max;
            boolean broken = car.broken(part);
            int color = broken ? 0xffff815e : value < .4f ? AMBER : 0xff50bfae;
            Component label = text(part.key);
            String percent = broken ? "!" : Math.round(value * 100) + "%";
            boolean show = broken || font.width(label) + font.width(percent) + 4 <= w;
            String line = fit(label.getString(), show ? w - font.width(percent) - 4 : w);
            g.drawString(font, line, x, y, value < .4f ? color : TEXT, false);
            if (show) g.drawString(font, percent, x + w - font.width(percent), y, color, false);
            int base = y + 9 + (partH - 12) / 3;
            g.fill(x, base, x + w, base + 2, broken ? 0xff853d32 : LINE);
            g.fill(x, base, x + Math.round(w * value), base + 2, color);
            if (mx >= x && mx < x + w && my >= y && my < y + partH) {
                detail = broken ? text("failure", label) : label.copy().append("  " + (int) Math.ceil(car.remaining(part)) + "/" + max);
            }
        }
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        detail = null;
        super.render(g, mx, my, delta);
        if (detail != null) g.renderTooltip(font, detail, mx, my);
    }
}
