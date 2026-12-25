package org.agmas.noellesroles.vehicle.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.vehicle.DriveTrain;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleModel;

import static org.agmas.noellesroles.vehicle.VehicleEntity.*;
import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

final class Dashboard {
    static void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        BoardingHud.draw(g, mc);
        if (mc.player == null || mc.options.hideGui || mc.screen != null) return;
        if (!(mc.player.getVehicle() instanceof VehicleEntity car)) {
            var ext = ExteriorInteraction.hint(mc);
            if (ext != null) g.drawCenteredString(mc.font, ext, g.guiWidth() / 2, g.guiHeight() / 2 + 14, 0x90ffe5);
            return;
        }
        int x = g.guiWidth() - 120, y = g.guiHeight() - (g.guiWidth() < 430 ? 139 : 100);
        var font = mc.font;
        boolean flight = car.model().flying();
        boolean sub = car.model() == VehicleModel.SUBMARINE;
        if (car.mech() != null && car.seat(mc.player) >= 0) {
            MechHud.draw(g, car);
            return;
        }
        if (TankSight.gunner() == car) {
            TankSight.draw(g, car);
            if (TankSight.zoomed()) return;
        }
        boolean armed = org.agmas.noellesroles.vehicle.GunshipControl.operator(car, mc.player);
        if (armed) GunshipSight.draw(g, car);
        var aimed = armed || car.gunner(mc.player) || car.onDeck(mc.player) ? null : CabinInteraction.hint(mc, car);
        if (aimed != null) g.drawCenteredString(font, aimed, g.guiWidth()/2, g.guiHeight()/2 + 14, 0x90ffe5);
        int max = car.spec().get(SPEED);
        int gear = sub ? car.telegraph() : DriveTrain.gear(car.speed(), max);
        int rpm = car.active(IGNITION) ? DriveTrain.rpm(car.speed(), max) : 0;
        g.fillGradient(x - 3, y - 42, x + 115, y + 86, 0xe2192b39, 0xd7081019);
        g.drawString(font, Component.translatable("vehicle." + car.model().id), x, y - 38, 0xa3f4ef, false);
        String seats = car.seatedCount() + "/" + car.spec().get(SEATS);
        g.drawString(font, seats, x + 109 - font.width(seats), y - 38, 0xcfe1ef, false);
        int heading = Math.floorMod(Math.round(car.getYRot()) + 180, 360);
        String compass = new String[]{"N", "NE", "E", "SE", "S", "SW", "W", "NW"}[(heading + 22) / 45 % 8];
        g.drawString(font, compass + " " + heading + "°", x, y - 26, 0xb4d9ff, false);
        String odo = Math.round(car.trip()) + " m";
        g.drawString(font, odo, x + 109 - font.width(odo), y - 26, 0xcfe1ef, false);
        if (sub) {
            hint(g, Component.translatable("vehicle.depth", car.depth(), Math.round(car.climb() * 200) / 10f), x, y-14, 0x9de6ff);
        } else if (flight) {
            g.drawString(font, "Y " + car.getBlockY() + "  V " + Math.round(car.climb() * 200) / 10f + " m/s", x, y-14, 0x9de6ff, false);
        } else {
            String warning = car.active(BOOST) ? "boost" : car.active(SLIPPERY) ? "oil" : car.skidding() ? "skid" : !car.grounded() ? "air" : null;
            if (warning != null) g.drawString(font, Component.translatable("vehicle." + warning), x, y-14, 0xffcc77, false);
            else if (car.usesFuel() && car.spec().get(CONSUMPTION) > 0) g.drawString(font,
                    Component.translatable("vehicle.range", (int)(1000 * car.fuel() / car.spec().get(CONSUMPTION))), x, y-14, 0x78e4aa, false);
            else g.drawString(font, Component.translatable("vehicle.free"), x, y-14, 0x78e4aa, false);
        }
        g.fill(x - 3, y - 4, x + 113, y - 3, car.fuse() > 0 ? 0xffff544f : 0xff65d8c7);
        g.pose().pushPose();
        g.pose().translate(x + 5, y + 6, 0);
        g.pose().scale(2, 2, 1);
        g.drawString(font, Integer.toString(Math.round(Math.abs(car.speed()) * 72)), 0, 0, 0xffffff);
        g.pose().popPose();
        String drive = car.active(PARK) ? "P" : gear < 0 ? "R" : gear == 0 ? "N" : "D" + gear;
        if (flight) drive = car.grounded() ? "GND" : car.active(PARK) ? "HOV" : "AIR";
        if (sub && !car.active(PARK)) drive = gear < 0 ? "R" + (-gear) : gear > 0 ? "F" + gear : "N";
        g.drawString(font, "km/h  " + drive, x + 47, y + 5, 0x8fe9eb);
        if (sub) g.drawString(font, Component.translatable(car.active(SURFACING) ? "vehicle.surface" :
                car.climb() > .01 ? "vehicle.ascending" : car.climb() < -.01 ? "vehicle.diving" : "vehicle.trim"), x + 47, y + 15, 0x86eedb);
        else g.drawString(font, flight ? "RPM " + Math.round(car.rotorSpeed() * 100) + "%" : rpm + " RPM", x + 47, y + 15, 0xa6b9cc);
        for (int i = 0; i < 22; i++) {
            boolean empty = flight ? car.rotorSpeed() <= i / 22f : rpm <= i * 250;
            int color = empty ? 0xff2d4656 : i < 17 || flight ? 0xff67e8c7 : 0xfffc795c;
            g.fill(x + i * 5, y + 27, x + i * 5 + 4, y + 30, color);
        }
        g.drawString(font, "HP " + (int) Math.ceil(car.health()) + "/" + car.spec().get(HEALTH), x + 1, y + 34, 0xe9f4fe, false);
        if (car.usesFuel()) {
            String litres = Math.round(car.fuel() * 10) / 10f + " L";
            g.drawString(font, litres, x + 108 - font.width(litres), y + 34, car.fuel() < car.capacity() * .15 ? 0xff7542 : 0xffdf72, false);
        }
        g.fill(x, y + 45, x + 109, y + 48, 0xff3b4e64);
        g.fill(x, y + 45, x + Math.round(109 * car.health() / car.spec().get(HEALTH)), y + 48, 0xff62b7a0);
        String status = (car.active(SIGNAL_L) ? "< " : "") + (car.active(IGNITION) ? "ON" : "OFF")
                + (car.active(LIGHTS) ? "  H" : "") + (car.active(BEACON) ? "  PD" : "") + (car.active(SIREN) ? "  !" : "")
                + (car.active(15) ? "  [ ]" : "") + (car.active(SIGNAL_R) ? " >" : "");
        g.drawString(font, status, x + 1, y + 51, car.broken() == 0 ? 0x8ddcf2 : 0xff955c, false);
        Component hint = car.fuse() > 0 ? Component.translatable("vehicle.evacuate", (car.fuse() + 19) / 20)
                : Component.translatable("vehicle.hint", VehicleClient.PANEL.getTranslatedKeyMessage());
        hint(g, hint, x + 1, y + 62, car.fuse() > 0 ? 0xff7268 : 0xabbbcb);
        Component change = Component.translatable("vehicle.change_hint", VehicleClient.SEATS.getTranslatedKeyMessage());
        if (sub && car.seat(mc.player) == 0) change = Component.translatable("vehicle.ballast",
                VehicleClient.DOWN.getTranslatedKeyMessage(), VehicleClient.HOLD.getTranslatedKeyMessage());
        hint(g, change, x + 1, y + 74, 0x78e4cf);
    }

    static void hint(GuiGraphics g, Component text, int x, int y, int color) {
        var font = Minecraft.getInstance().font;
        float scale = Math.min(1, 108f / Math.max(1, font.width(text)));
        g.pose().pushPose();
        g.pose().translate(x, y + (1 - scale) * 4, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }
}
