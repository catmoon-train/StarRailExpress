package org.agmas.noellesroles.vehicle.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleNetwork;
import org.agmas.noellesroles.vehicle.VehiclePart;
import org.agmas.noellesroles.vehicle.VehicleSpec;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.agmas.noellesroles.vehicle.VehicleEntity.*;

final class Cockpit extends Screen {
    private static final int[] ACTIONS = {IGNITION, PARK, HORN, SIGNAL_L, LIGHTS, SIGNAL_R, 1, 2, 4, 8, BEACON, SIREN};
    private static final String[] NAMES = {"ignition", "park", "horn", "signal_l", "lights", "signal_r", "door_fl", "door_fr", "door_rl", "door_rr", "beacon", "siren"};
    private final VehicleEntity car;
    private final int seat;
    private final Map<Integer, Button> controls = new LinkedHashMap<>();

    Cockpit(VehicleEntity car, int seat) {
        super(Component.translatable("vehicle.panel"));
        this.car = car;
        this.seat = seat;
    }

    @Override protected void init() {
        controls.clear();
        for (int i = 0; i < ACTIONS.length; i++) {
            int action = ACTIONS[i];
            String label = action == PARK && car.model().flying() ? "hover" : NAMES[i];
            var button = Button.builder(Component.translatable("vehicle." + label),
                    b -> ClientPlayNetworking.send(new VehicleNetwork.Drive(0, action)))
                    .bounds(width / 2 - 143 + i % 3 * 96, height / 2 - 77 + i / 3 * 21, 92, 18).build();
            button.active = (seat == 0 || action == 1 << car.model().doorForSeat(seat))
                    && (action >= 16 || Integer.numberOfTrailingZeros(action) < car.model().doors())
                    && (i < 10 || car.spec().enabled(VehicleSpec.Setting.POLICE) && !car.broken(VehiclePart.BAR));
            controls.put(action, addRenderableWidget(button));
        }
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (VehicleClient.PANEL.matches(key, scan) || minecraft.options.keyShift.matches(key, scan)) {
            onClose(); return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
    @Override public void tick() {
        if (car.fuse() > 0 || minecraft.player == null || minecraft.player.getVehicle() != car) onClose();
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        int x = width / 2, y = height / 2;
        g.fillGradient(x - 151, y - 103, x + 151, y + 103, 0xf4203444, 0xf40b141f);
        g.drawCenteredString(font, Component.translatable("vehicle." + car.model().id).append("   /   ").append(title)
                .append("   " + car.getPassengers().size() + "/" + car.spec().get(VehicleSpec.Setting.SEATS)), x, y - 94, 0x82f6e3);
        controls.forEach((bit, b) -> {
            if (car.active(bit)) g.fill(b.getX(), b.getY() + 18, b.getX() + b.getWidth(), b.getY() + 20, 0xff63ffcc);
        });
        int i = 0;
        for (VehiclePart part : VehiclePart.values()) {
            if (!car.spec().independent(part)) continue;
            int px = x - 142 + i % 3 * 96, py = y + 13 + i / 3 * 14;
            g.drawString(font, Component.translatable("vehicle." + part.key), px, py, car.broken(part) ? 0xff7561 : 0xc6dbe9, false);
            float fraction = car.remaining(part) / car.spec().limit(part);
            g.fill(px, py + 9, px + 87, py + 11, 0xff47282c);
            g.fill(px, py + 9, px + Math.round(87 * fraction), py + 11, fraction < .4 ? 0xffffb04f : 0xff52c4ac);
            i++;
        }
    }
}
