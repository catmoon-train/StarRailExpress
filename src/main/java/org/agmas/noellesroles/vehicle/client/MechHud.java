package org.agmas.noellesroles.vehicle.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.vehicle.MechControl;
import org.agmas.noellesroles.vehicle.MechWeapon;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleModel;
import org.agmas.noellesroles.vehicle.VehicleSpec;

/** 两侧火控条固定对应实体上的挂点。换座、独乘换手和命中均等服务端确认。 */
final class MechHud {
    private static final int CYAN = 0xff6cedff, AMBER = 0xffffb254, RED = 0xffff6356, WHITE = 0xffe3f5ff;
    private static Component text(String id, Object... args) { return Component.translatable("vehicle.mech." + id, args); }

    static void draw(GuiGraphics g, VehicleEntity car) {
        var mc = Minecraft.getInstance();
        var font = mc.font;
        var mech = car.mech();
        int slot = mech.slot(mc.player), seat = car.seat(mc.player), w = g.guiWidth(), h = g.guiHeight();
        int cx = w/2, cy = h/2, x = w - 129, y = h - 103;
        int accent = car.model() == VehicleModel.AETHER ? CYAN : AMBER;
        String form = car.mechTransforming() ? "fold" : car.mechVehicle() ? "road" : mech.flying() ? "air" : "walk";
        g.fillGradient(x, y, x+121, y+70, 0xeb10242e, 0xc7081018);
        g.fill(x, y, x+2, y+70, accent);
        var title = Component.translatable("vehicle." + car.model().id).append("  /  ").append(text(form));
        Dashboard.hint(g, title, x+7, y+5, accent);
        String speed = Math.round(Math.abs(car.speed()) * 72) + " km/h";
        String power = car.active(VehicleEntity.PARK) ? "P" : !car.active(VehicleEntity.IGNITION) ? "OFF" : car.usesFuel() ? Math.round(car.fuel()) + " L" : "ON";
        g.drawString(font, speed, x+7, y+17, WHITE, false);
        g.drawString(font, power, x+114-font.width(power), y+17, WHITE, false);
        int max = car.spec().get(VehicleSpec.Setting.HEALTH);
        g.drawString(font, "HP  " + Mth.ceil(car.health()) + "/" + max, x+7, y+28, WHITE, false);
        g.drawString(font, car.seatedCount()+"/"+car.spec().get(VehicleSpec.Setting.SEATS), x+92, y+28, WHITE, false);
        bar(g, x+7, y+38, car.health()/max, car.health() < max*.25 ? RED : accent);
        Dashboard.hint(g, Component.translatable("vehicle.hint", VehicleClient.PANEL.getTranslatedKeyMessage()), x+7, y+46, 0xffa4b9c9);
        Dashboard.hint(g, Component.translatable("vehicle.change_hint", VehicleClient.SEATS.getTranslatedKeyMessage()), x+7, y+57, accent);

        weapon(g, car, 0, slot == 0, y);
        weapon(g, car, 1, slot == 1, y+36);
        if (car.fuse() != 0) {
            g.drawCenteredString(font, Component.translatable("vehicle.evacuate", (car.fuse()+19)/20), cx, cy-32, RED);
            return;
        }
        if (car.mechTransforming()) {
            int gap = 12 + (int)(Math.abs(mech.fold()-.5)*50);
            for (int sign = -1; sign <= 1; sign += 2) {
                int u = cx + sign * gap;
                g.fill(u, cy-9, u+sign*2, cy+10, accent);
                g.fill(u, cy-9, u-sign*5, cy-7, accent);
                g.fill(u, cy+8, u-sign*5, cy+10, accent);
            }
            g.drawCenteredString(font, text("fold").copy().append("  " + Math.round(mech.progress()*100) + "%"), cx, cy+13, WHITE);
            bar(g, cx-54, cy+25, mech.progress(), accent);
            return;
        }
        if (seat == 0) {
            Dashboard.hint(g, text("morph_hint", MechClient.MORPH.getTranslatedKeyMessage()), x+7, y-14, accent);
            if (!car.mechVehicle()) {
                Dashboard.hint(g, text("dash_hint", MechClient.BOOST.getTranslatedKeyMessage()), x+7, y-30, accent);
                bar(g, x+7, y-20, 1 - mech.recovery() / (car.model() == VehicleModel.AETHER ? 38f : 32f), accent);
            }
        }
        if (car.seatedCount() == 1) Dashboard.hint(g, text("swap_hint", mc.options.keyUse.getTranslatedKeyMessage()), 14, y-14, WHITE);
        if (car.spec().weapon(slot).capacity > 0) Dashboard.hint(g, text("reload_hint", MechClient.LOAD.getTranslatedKeyMessage()), 14, y-26, WHITE);
        if (car.mechVehicle() && car.spec().weapon(slot) == MechWeapon.SABER) {
            g.drawCenteredString(font, text("stowed"), cx, cy-26, AMBER);
            return;
        }
        var c = mech.channel(slot);
        int kick = Math.round(mech.fire(slot, mc.getTimer().getGameTimeDeltaPartialTick(false)) * 6);
        float yaw = Mth.wrapDegrees(car.getYRot() + c.yaw() - mc.player.getYRot());
        float pitch = c.pitch() - mc.player.getXRot();
        int aimX = cx + Math.round(Mth.clamp(yaw * 2, -50, 50));
        int aimY = cy + Math.round(Mth.clamp(pitch * 2, -34, 34));
        int color = c.reload() > 0 ? RED : Math.abs(yaw) > 5 || Math.abs(pitch) > 5 ? AMBER : accent;
        int gap = 5 + kick - Math.round(3 * mech.charge(slot));
        g.fill(cx-1, cy-1, cx+2, cy+2, 0xb4050a0e);
        g.fill(cx, cy, cx+1, cy+1, WHITE);
        for (int s = -1; s <= 1; s += 2) {
            g.fill(aimX+s*gap, aimY, aimX+s*(gap+7), aimY+1, color);
            g.fill(aimX, aimY+s*gap, aimX+1, aimY+s*(gap+4), color);
            if (c.hitAge(car.tickCount) < 6) for (int k = 4; k < 9; k++) {
                g.fill(cx+s*k, cy-k, cx+s*k+2, cy-k+2, 0xffffe7b4);
                g.fill(cx+s*k, cy+k, cx+s*k+2, cy+k+2, 0xffffe7b4);
            }
        }
    }

    private static void weapon(GuiGraphics g, VehicleEntity car, int slot, boolean active, int y) {
        var weapon = car.spec().weapon(slot);
        var state = car.mech().channel(slot);
        boolean closed = weapon == MechWeapon.SABER && car.mechVehicle();
        boolean charging = state.charge() > 0 && state.charge() < weapon.chargeTicks;
        int accent = closed ? RED : slot == 0 ? CYAN : AMBER;
        int color = active ? accent : 0xff91aab6;
        g.fillGradient(8, y, 129, y+34, active ? 0xf01a3240 : 0xbd101d27, 0xd209121b);
        g.fill(8, y, 8+(active ? 3 : 1), y+34, color);
        var label = Component.literal((slot == 0 ? "L" : "R") + (active ? "  ›  " : "  /  ")).append(text(weapon.id));
        Dashboard.hint(g, label, 15, y+4, color);
        String ammo = weapon.capacity == 0 ? "∞" : state.ammo() + "/" + weapon.capacity;
        Component status = closed ? text("stowed") : state.reload() > 0 ? Component.translatable("vehicle.cabin.reload", (state.reload()+1)/2/10f)
                : charging ? text("charge", Math.round(car.mech().charge(slot)*100)) : Component.literal(ammo + "    ·    " + car.spec().weaponDamage(slot) + " HP");
        Dashboard.hint(g, status, 15, y+16, active ? WHITE : color);
        float progress = closed ? 0 : state.reload() > 0 ? 1 - state.reload() / (float)Math.max(1, weapon.reloadTicks)
                : charging ? car.mech().charge(slot) : 1 - state.cooldown() / (float)Math.max(1, weapon.cooldownTicks);
        bar(g, 15, y+27, progress, color);
    }

    private static void bar(GuiGraphics g, int x, int y, float progress, int color) {
        g.fill(x, y, x+108, y+3, 0xdf34505d);
        g.fill(x, y, x+Math.round(108*Mth.clamp(progress, 0, 1)), y+3, color);
        for (int i = 9; i < 108; i += 9) g.fill(x+i, y, x+i+1, y+3, 0xaa0a1520);
    }
}
