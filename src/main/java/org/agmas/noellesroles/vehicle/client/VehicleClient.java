package org.agmas.noellesroles.vehicle.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.vehicle.*;
import org.agmas.noellesroles.vehicle.pump.client.PumpClient;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

import static org.agmas.noellesroles.vehicle.VehicleEntity.*;
import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.SPEED;

public final class VehicleClient {
    static final KeyMapping PANEL = key("panel", GLFW.GLFW_KEY_KP_0);
    private static final KeyMapping LIGHT = key("lights", GLFW.GLFW_KEY_KP_1), POLICE = key("beacon", GLFW.GLFW_KEY_KP_2),
            ALARM = key("siren", GLFW.GLFW_KEY_KP_3), HONK = key("horn", GLFW.GLFW_KEY_KP_4),
            START = key("ignition", GLFW.GLFW_KEY_KP_5), DOOR = key("door", GLFW.GLFW_KEY_KP_6);
    private static final Map<VehicleEntity, Loop[]> sounds = new HashMap<>();
    private static int lastKeys = -1;

    private static KeyMapping key(String name, int code) { return new KeyMapping("vehicle." + name, code, "vehicle.controls"); }

    public static void register() {
        PumpClient.register();
        EntityRendererRegistry.register(Vehicles.CAR, CarRenderer::new);
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public ResourceLocation getFabricId() { return Noellesroles.id("road_models"); }
            @Override public void onResourceManagerReload(ResourceManager manager) { CarModel.reload(manager); }
        });
        for (var key : new KeyMapping[]{PANEL, LIGHT, POLICE, ALARM, HONK, START, DOOR}) KeyBindingHelper.registerKeyBinding(key);
        ClientPlayNetworking.registerGlobalReceiver(VehicleNetwork.Open.ID, (packet, context) ->
                context.client().setScreen(new VehicleEditor(packet.target(), VehicleSpec.read(packet.spec()))));
        ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof VehicleEntity car) sounds.put(car, new Loop[2]);
        });
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof VehicleEntity car) sounds.remove(car);
        });
        ClientTickEvents.END_CLIENT_TICK.register(VehicleClient::tick);
        HudRenderCallback.EVENT.register((g, delta) -> Dashboard.draw(g));
    }

    private static void tick(Minecraft mc) {
        sounds.entrySet().removeIf(e -> e.getKey().isRemoved() || e.getKey().level() != mc.level);
        if (mc.player == null) return;
        for (var e : sounds.entrySet()) {
            VehicleEntity car = e.getKey();
            if (car.distanceToSqr(mc.player) > 48 * 48) continue;
            for (int i = 0; i < 2; i++) {
                int bit = i == 0 ? IGNITION : SIREN;
                Loop loop = e.getValue()[i];
                if (car.active(bit) && (loop == null || loop.isStopped() || car.tickCount % 40 == 0 && !mc.getSoundManager().isActive(loop))) {
                    loop = new Loop(car, bit);
                    e.getValue()[i] = loop;
                    mc.getSoundManager().play(loop);
                }
            }
        }
        boolean panel = PANEL.consumeClick();
        int action = LIGHT.consumeClick() ? LIGHTS : POLICE.consumeClick() ? BEACON : ALARM.consumeClick() ? SIREN :
                HONK.consumeClick() ? HORN : START.consumeClick() ? IGNITION : DOOR.consumeClick() ? 1 : 0;
        if (!(mc.player.getVehicle() instanceof VehicleEntity car)) { lastKeys = -1; return; }
        int seat = car.seat(mc.player);
        if (seat < 0) return;
        var o = mc.options;
        if (lastKeys == -1) {
            mc.player.setYRot(car.getYRot());
            mc.player.yRotO = car.getYRot();
        }
        if (mc.screen == null && panel) mc.setScreen(new Cockpit(car, seat));
        boolean focus = mc.screen == null && mc.isWindowActive();
        int keys = !focus ? 0 : (o.keyUp.isDown() ? 1 : 0) | (o.keyDown.isDown() ? 2 : 0)
                | (o.keyLeft.isDown() ? 4 : 0) | (o.keyRight.isDown() ? 8 : 0) | (o.keyJump.isDown() ? 16 : 0);
        if (!focus) action = 0;
        if (action == 1) action = 1 << (seat == 4 ? 2 : seat);
        if (action != 0 || seat == 0 && (keys != lastKeys || mc.player.tickCount % 4 == 0)) {
            ClientPlayNetworking.send(new VehicleNetwork.Drive(keys, action));
        }
        lastKeys = keys;
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        private final VehicleEntity car;
        private final int bit;
        Loop(VehicleEntity car, int bit) {
            super(Vehicles.SOUNDS.get(bit == SIREN ? "siren" : "engine"), SoundSource.NEUTRAL, RandomSource.create());
            this.car = car;
            this.bit = bit;
            looping = true;
            volume = .08f;
            tick();
        }
        @Override public void tick() {
            var mc = Minecraft.getInstance();
            if (car.isRemoved() || mc.level != car.level() || !car.active(bit) || mc.player == null || car.distanceToSqr(mc.player) > 2500) {
                stop(); return;
            }
            x = car.getX(); y = car.getY() + .8; z = car.getZ();
            if (bit == SIREN) { volume = .54f; return; }
            float rpm = DriveTrain.rpm(car.speed(), car.spec().get(SPEED));
            pitch = Mth.lerp(.21f, pitch, Mth.clamp(rpm / 1500, .55f, 1.95f));
            volume = Mth.approach(volume, .31f + .21f * Math.min(1, Math.abs(car.speed())), .025f);
        }
    }
}
