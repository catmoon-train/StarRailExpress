package org.agmas.noellesroles.vehicle.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleModel;
import org.agmas.noellesroles.vehicle.VehicleSpec;

import java.util.UUID;

/** 驾驶面板和座位图共用的仪表框、席位信息与操作栏。 */
abstract class VehicleScreen extends Screen {
    static final int TEXT = 0xffe2f0f8, MUTED = 0xff9ab2c5, DIM = 0xff748a9b;
    static final int MINT = 0xff67efd0, AMBER = 0xffffbf63, LINE = 0xff324858, WELL = 0xff0b151f;
    final VehicleEntity car;
    int seat, left, right, body, footer, extra;
    private int top, bottom;

    VehicleScreen(VehicleEntity car, int seat, String title) {
        super(text(title));
        this.car = car;
        this.seat = seat;
    }

    static Component text(String key, Object... args) { return Component.translatable("vehicle." + key, args); }
    static String number(int index) { return (index < 9 ? "0" : "") + (index + 1); }
    int capacity() { return car.spec().get(VehicleSpec.Setting.SEATS); }
    boolean tank() { return car.model() == VehicleModel.TANK; }
    boolean aboard() { return minecraft.player != null && minecraft.player.getVehicle() == car && !car.isRemoved(); }
    int currentSeat() { return aboard() ? car.seat(minecraft.player) : -1; }

    Component role(int index) {
        if (index == 0) return text(car.model().flying() ? "cabin.pilot" : "cabin.driver");
        return text((tank() || car.mech() != null || car.model() == VehicleModel.GUNSHIP) && index == 1 ? "cabin.gunner" : "cabin.passenger");
    }

    Component name(UUID id) {
        if (id == null) return text("cabin.empty");
        var player = car.level().getPlayerByUUID(id);
        if (player != null) return player.getName();
        var info = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(id);
        return info == null ? text("cabin.taken") : Component.literal(info.getProfile().getName());
    }

    void frame(int maxWidth, int maxHeight) {
        int w = Math.min(width - 12, maxWidth), h = Math.min(height - 10, maxHeight);
        left = (width - w) / 2 + 8;
        right = left + w - 16;
        top = (height - h) / 2;
        bottom = top + h;
        extra = Math.clamp((h - 230) / 16, 0, 4);
        body = top + 24 + extra;
        footer = bottom - 24 - extra;
        seat = currentSeat();
    }

    void navigation() {
        boolean picker = this instanceof SeatPicker;
        int side = (right - left - 66) / 2, h = 18 + extra;
        Component label = text(picker ? "panel" : "cabin.swap");
        var mapping = picker ? VehicleClient.PANEL : VehicleClient.SEATS;
        Component hint = label.copy().append("  [").append(mapping.getTranslatedKeyMessage()).append("]");
        var swap = addRenderableWidget(new PanelButton(left, footer, side, h, label, b -> page(!picker)));
        swap.lit = true;
        if (!mapping.isUnbound() && font.width(hint) <= side - 10) swap.setMessage(hint);
        else if (!mapping.isUnbound()) swap.setTooltip(Tooltip.create(hint));
        addRenderableWidget(new PanelButton(left + side + 4, footer, right - left - 2 * side - 8, h,
                text("done"), b -> onClose()));
        var exit = addRenderableWidget(new PanelButton(right - side, footer, side, h, text("cabin.leave"), b -> {
            // 不依赖门、落地状态或座位表同步，卡在机舱内时仍可离开。
            if (aboard()) VehicleClient.leave(car);
            onClose();
        }));
        exit.lit = true;
        exit.accent = AMBER;
    }

    private void page(boolean seats) {
        if (!aboard() || seats == (this instanceof SeatPicker)) onClose();
        else minecraft.setScreen(seats ? new SeatPicker(car) : new Cockpit(car, currentSeat()));
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (VehicleClient.SEATS.matches(key, scan)) page(true);
        else if (VehicleClient.PANEL.matches(key, scan)) page(false);
        else if (minecraft.options.keyShift.matches(key, scan)) {
            if (aboard()) VehicleClient.requestShiftExit(car);
            onClose();
        }
        else return super.keyPressed(key, scan, modifiers);
        return true;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void tick() {
        if (!aboard()) { onClose(); return; }
        seat = currentSeat();
        refresh();
    }

    abstract void refresh();

    String fit(String line, int width) {
        if (font.width(line) <= width) return line;
        int available = width - font.width("…");
        return available < 0 ? "" : font.plainSubstrByWidth(line, available) + "…";
    }

    void center(GuiGraphics g, String line, int x, int y, int w, int color) {
        String label = fit(line, w);
        g.drawString(font, label, x + (w - font.width(label)) / 2, y, color, false);
    }

    static void lamp(GuiGraphics g, int x, int y, int color) {
        g.fill(x - 1, y - 1, x + 5, y + 5, WELL);
        g.fill(x, y, x + 4, y + 4, color);
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        int x = left - 8, end = right + 8;
        g.fillGradient(0, 0, width, height, 0x55020810, 0x99020810);
        g.fill(x + 2, top + 3, end + 2, bottom + 3, 0x80020810);
        g.fillGradient(x, top, end, bottom, 0xff192b3a, 0xff0c151f);
        g.fillGradient(x + 1, top + 1, end - 1, body - 3, 0xff294557, 0xff1b3040);
        g.renderOutline(x, top, end - x, bottom - top, 0xff486173);
        g.fill(x + 1, body - 3, end - 1, body - 2, LINE);
        g.fill(left, footer - 4, right, footer - 3, LINE);

        int y = top + 7 + extra / 2, color = car.fuse() > 0 ? AMBER : MINT;
        g.fill(left, top, left + 40, top + 2, color);
        for (int i = 0; i < 3; i++) g.fill(left + i * 4, y + 5 - i * 3, left + i * 4 + 2, y + 8, color);
        String load = car.seatedCount() + "/" + capacity();
        int divider = right - font.width(load) - 7;
        g.drawString(font, load, divider + 7, y, TEXT, false);
        g.fill(divider, y - 2, divider + 1, y + 10, 0xff496579);
        String badge = seat < 0 ? "--" : seat >= capacity() ? text("cabin.deck").getString()
                : number(seat) + "  " + role(seat).getString();
        int badgeX = divider - 7 - font.width(badge);
        g.drawString(font, badge, badgeX, y, MINT, false);
        int start = left + 16, room = badgeX - start - 9;
        if (car.fuse() > 0) {
            g.drawString(font, fit(text("evacuate", (car.fuse() + 19) / 20).getString(), room), start, y, AMBER, false);
        } else {
            String heading = fit(title.getString(), room);
            g.drawString(font, heading, start, y, TEXT, false);
            String model = text(car.model().id).getString();
            int offset = font.width(heading) + 9;
            g.drawString(font, fit(model, room - offset), start + offset, y, MUTED, false);
        }
    }

    /** 保留原版按钮的键盘导航、旁白和点击音效，仅替换外观。 */
    class PanelButton extends Button {
        int accent = MINT;
        boolean lit;

        PanelButton(int x, int y, int w, int h, Component label, OnPress action) {
            super(x, y, w, h, label, action, DEFAULT_NARRATION);
        }

        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            int x = getX(), y = getY(), end = x + getWidth(), base = y + getHeight();
            boolean hot = active && isHoveredOrFocused();
            int edge = hot ? accent : lit ? (accent == AMBER ? 0xff966f42 : 0xff348779) : active ? 0xff415c70 : LINE;
            int shade = lit || hot ? (accent == AMBER ? 0xff4b3523 : 0xff164240) : active ? 0xff203548 : 0xff15212d;
            g.fill(x + 1, y, end - 1, base, edge);
            g.fill(x, y + 1, end, base - 1, edge);
            g.fillGradient(x + 1, y + 1, end - 1, base - 1, shade, WELL);
            if (hot) g.fill(x + 1, y + 1, end - 1, base - 1, (accent & 0xffffff) | 0x30000000);
            if (active && isFocused()) {
                g.fill(x + 1, y, x + 7, y + 2, TEXT);
                g.fill(end - 7, base - 2, end - 1, base, TEXT);
            }
            face(g, lit || hot ? accent : active ? TEXT : DIM);
        }

        void face(GuiGraphics g, int color) {
            center(g, getMessage().getString(), getX() + 4, getY() + (getHeight() - 8) / 2, getWidth() - 8, color);
        }
    }
}
