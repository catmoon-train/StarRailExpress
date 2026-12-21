package org.agmas.noellesroles.vehicle.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.vehicle.TankControl;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleNetwork;
import org.agmas.noellesroles.vehicle.VehiclePart;
import org.agmas.noellesroles.vehicle.VehicleSpec;
import org.agmas.noellesroles.vehicle.Vehicles;
import org.jetbrains.annotations.Nullable;

/** 炮手的专用输入和火控指示。绿色表示方向已经对正，不代表弹道一定命中。 */
public final class TankSight {
    private static final TankOptics OPTICS = new TankOptics();
    private static boolean zoom, held;
    private static VehicleEntity current;

    public static @Nullable VehicleEntity gunner() {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        return p != null && !p.isSpectator() && p.isAlive() && p.getVehicle() instanceof VehicleEntity car
                && car.gunner(p) && car.fuse() == 0 ? car : null;
    }

    static void tick(Minecraft mc) {
        VehicleEntity car = gunner();
        if (current != car || !mc.options.getCameraType().isFirstPerson()) zoom = false;
        current = car;
        if (car != null) io.wifi.starrailexpress.client.gui.ScopeOverlayRenderer.forceClose();
        if (!mc.options.keyUse.isDown() || car == null) held = false;
        if (zoomed()) OPTICS.update(car);
    }
    public static boolean zoomed() {
        var mc = Minecraft.getInstance();
        return zoom && mc.screen == null && mc.getCameraEntity() == mc.player && mc.options.getCameraType().isFirstPerson()
                && current != null && current == gunner();
    }
    public static double scopedFov(double fov) { return OPTICS.zoom(fov); }

    public static boolean attack() {
        var car = gunner();
        if (car == null) return false;
        if (Minecraft.getInstance().screen == null && car.reloadTicks() == 0) {
            ClientPlayNetworking.send(new VehicleNetwork.Crew(car.getId(), VehicleNetwork.Crew.FIRE));
        }
        return true;
    }
    public static boolean optics() {
        if (gunner() == null) return false;
        if (!held && Minecraft.getInstance().options.getCameraType().isFirstPerson()) zoom = !zoom;
        held = true;
        return true;
    }

    static void draw(GuiGraphics g, VehicleEntity car) {
        var mc = Minecraft.getInstance();
        int cx = g.guiWidth()/2, cy = g.guiHeight()/2;
        boolean scope = zoomed();
        int ticks = car.reloadTicks();
        boolean broken = car.broken(VehiclePart.CANNON);
        boolean infinite = car.spec().enabled(VehicleSpec.Setting.INFINITE_AMMO);
        int count = mc.player.getInventory().countItem(Vehicles.AMMO);
        float dx = Mth.wrapDegrees(car.getYRot() + car.turretYaw() - mc.player.getYRot());
        float dy = -car.gunPitch() - mc.player.getXRot();
        boolean aligned = Math.abs(dx) < 1.5f && Math.abs(dy) < 1.5f;
        boolean blocked = scope && OPTICS.blocked();
        boolean ready = !broken && !blocked && ticks == 0 && (infinite || count > 0);
        int color = !ready ? 0xffff866e : aligned ? 0xff75ffca : 0xffffc069;
        Component label = broken ? Component.translatable("vehicle.cabin.fault") : ticks > 0
                ? Component.translatable("vehicle.cabin.reload", (ticks+1)/2/10f) : blocked ? Component.translatable("vehicle.gun_blocked")
                : !ready ? Component.translatable("vehicle.no_shell")
                : Component.translatable(aligned ? "vehicle.cabin.ready" : "vehicle.traversing");
        Component ammo = Component.translatable("vehicle.shell_count", infinite ? "∞" : count);
        int width = broken ? 0 : Math.round(108 * (1 - ticks/(float) TankControl.RELOAD_TICKS));
        if (scope) {
            OPTICS.draw(g, car, color);
            g.drawCenteredString(mc.font, ammo.copy().append("   /   ").append(label), cx, g.guiHeight()-14, color);
            g.fill(cx-54, g.guiHeight()-4, cx+54, g.guiHeight()-2, 0xff334b54);
            g.fill(cx-54, g.guiHeight()-4, cx-54+width, g.guiHeight()-2, color);
            Dashboard.hint(g, Component.translatable("vehicle.change_hint", VehicleClient.SEATS.getTranslatedKeyMessage()), 5, 5, 0xff78e4cf);
            return;
        }
        int x = cx + Math.round(Mth.clamp(dx * 2, -52, 52));
        int y = cy + Math.round(Mth.clamp(dy * 2, -35, 35));
        for (int sign = -1; sign <= 1; sign += 2) {
            g.fill(x + sign*5, y, x + sign*13, y+1, color);
            g.fill(x, y + sign*5, x+1, y + sign*13, color);
        }
        int left = 10, top = g.guiHeight() - 102;
        g.fillGradient(left, top, left + 122, top + 53, 0xec111f27, 0xe0081118);
        g.fill(left, top, left+2, top+53, color);
        g.drawString(mc.font, ammo, left+7, top+5, 0xffe6f3fa, false);
        g.drawString(mc.font, label, left+7, top+17, color, false);
        g.fill(left+7, top+29, left+115, top+32, 0xff334b54);
        g.fill(left+7, top+29, left+7+width, top+32, color);
        Dashboard.hint(g, Component.translatable("vehicle.gunner_help", mc.options.keyAttack.getTranslatedKeyMessage(),
                mc.options.keyUse.getTranslatedKeyMessage()), left+7, top+38, 0xff95b9c6);
    }
}
