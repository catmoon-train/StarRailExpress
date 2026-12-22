package org.agmas.noellesroles.vehicle.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.vehicle.GunshipControl;
import org.agmas.noellesroles.vehicle.VehicleEntity;

/** 中心点表示视线，活动标记表示服务端炮架转向；超出射界时变为琥珀色。 */
final class GunshipSight {
    static void draw(GuiGraphics g, VehicleEntity car) {
        var mc = Minecraft.getInstance();
        var weapon = GunshipControl.weapon(car);
        int ammo = GunshipControl.ammo(car), ticks = car.reloadTicks();
        int x = 9, y = g.guiHeight() - 101, cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        float yaw = Mth.wrapDegrees(car.getYRot() + car.turretYaw() - mc.player.getYRot());
        float pitch = -car.gunPitch() - mc.player.getXRot();
        int accent = ammo == 0 ? 0xffff7264 : Math.abs(yaw) > 4 || Math.abs(pitch) > 4 ? 0xffffb856 : 0xff75ffe0;
        int u = cx + Math.round(Mth.clamp(yaw * 2, -48, 48));
        int v = cy + Math.round(Mth.clamp(pitch * 2, -36, 36));
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xfff4ffff);
        for (int s = -1; s <= 1; s += 2) {
            g.fill(u + s * 4, v, u + s * 12, v + 1, accent);
            g.fill(u, v + s * 4, u + 1, v + s * 8, accent);
        }
        g.fillGradient(x, y, x + 125, y + 44, 0xe3122933, 0xc5041118);
        g.fill(x, y, x + 2, y + 44, accent);
        String counter = ammo == 0 ? Math.ceil(ticks / 2.0) / 10 + " s" : ammo + "/" + weapon.capacity;
        g.drawString(mc.font, Component.translatable(weapon.key), x + 7, y + 5, accent, false);
        g.drawString(mc.font, counter, x + 119 - mc.font.width(counter), y + 5, 0xffeaffff, false);
        g.fill(x + 7, y + 16, x + 119, y + 18, 0xff38535a);
        int duration = ammo == 0 ? weapon.reload : weapon.interval;
        g.fill(x + 7, y + 16, x + 119 - Math.round(112f * Math.min(ticks, duration) / duration), y + 18, accent);
        Dashboard.hint(g, Component.translatable("vehicle.gunship.controls", mc.options.keyAttack.getTranslatedKeyMessage(),
                mc.options.keyUse.getTranslatedKeyMessage()), x + 7, y + 21, 0xffeaffff);
        Dashboard.hint(g, Component.translatable("vehicle.mech.reload_hint", MechClient.LOAD.getTranslatedKeyMessage()), x + 7, y + 32, 0xff89cad7);
    }
}
