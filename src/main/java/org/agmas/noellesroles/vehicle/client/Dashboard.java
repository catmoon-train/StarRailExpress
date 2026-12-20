package org.agmas.noellesroles.vehicle.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.vehicle.DriveTrain;
import org.agmas.noellesroles.vehicle.VehicleEntity;

import static org.agmas.noellesroles.vehicle.VehicleEntity.*;
import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

final class Dashboard {
    static void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen != null || !(mc.player.getVehicle() instanceof VehicleEntity car)) return;
        int x = g.guiWidth() - 118, y = g.guiHeight() - (g.guiWidth() < 430 ? 128 : 86);
        var font = mc.font;
        int max = car.spec().get(SPEED);
        int gear = DriveTrain.gear(car.speed(), max);
        int rpm = car.active(IGNITION) ? DriveTrain.rpm(car.speed(), max) : 0;
        g.fillGradient(x - 3, y - 4, x + 113, y + 73, 0xe2192b39, 0xd7081019);
        g.fill(x - 3, y - 4, x + 113, y - 3, car.fuse() > 0 ? 0xffff544f : 0xff65d8c7);
        g.pose().pushPose();
        g.pose().translate(x + 5, y + 6, 0);
        g.pose().scale(2, 2, 1);
        g.drawString(font, Integer.toString(Math.round(Math.abs(car.speed()) * 72)), 0, 0, 0xffffff);
        g.pose().popPose();
        String drive = car.active(PARK) ? "P" : gear < 0 ? "R" : gear == 0 ? "N" : "D" + gear;
        g.drawString(font, "km/h  " + drive, x + 47, y + 5, 0x8fe9eb);
        g.drawString(font, rpm + " RPM", x + 47, y + 15, 0xa6b9cc);
        for (int i = 0; i < 22; i++) {
            int color = rpm <= i * 250 ? 0xff2d4656 : i < 17 ? 0xff67e8c7 : 0xfffc795c;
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
        g.drawString(font, hint, x + 1, y + 62, car.fuse() > 0 ? 0xff7268 : 0xabbbcb, false);
    }
}
