package org.agmas.noellesroles.vehicle.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.network.chat.Component;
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
    static final KeyMapping SEATS = key("change_seat", GLFW.GLFW_KEY_KP_ENTER);
    private static final long EXIT_CONFIRM_MILLIS = 3000L;
    private static boolean shiftHeld;
    private static boolean jumpHeld;
    private static int exitVehicle = -1;
    private static long exitConfirmUntil;
    private static int previousSeat = -1;

    static void requestSeat(VehicleEntity car, int index) {
        ClientPlayNetworking.send(new VehicleNetwork.Crew(car.getId(), index));
    }

    static void leave(VehicleEntity car) {
        resetExit();
        ClientPlayNetworking.send(new VehicleNetwork.Crew(car.getId(), VehicleNetwork.Crew.LEAVE));
    }

    /** 第一次按 Shift 只提醒确认，短时间内再次按下才离开载具。 */
    static void requestShiftExit(VehicleEntity car) {
        shiftHeld = true;
        long now = Util.getMillis();
        if (exitVehicle == car.getId() && now <= exitConfirmUntil) {
            leave(car);
            return;
        }
        exitVehicle = car.getId();
        exitConfirmUntil = now + EXIT_CONFIRM_MILLIS;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.translatable("vehicle.exit.confirm",
                    mc.options.keyShift.getTranslatedKeyMessage()), true);
        }
    }

    private static void resetExit() {
        exitVehicle = -1;
        exitConfirmUntil = 0L;
    }

    static int currentKeys() { return lastKeys; }
    static final KeyMapping DOWN = key("descend", GLFW.GLFW_KEY_KP_DECIMAL),
            SIDE_L = key("strafe_left", GLFW.GLFW_KEY_KP_7), SIDE_R = key("strafe_right", GLFW.GLFW_KEY_KP_9),
            HOLD = key("hover", GLFW.GLFW_KEY_KP_ADD);
    private static final KeyMapping LIGHT = key("lights", GLFW.GLFW_KEY_KP_1), POLICE = key("beacon", GLFW.GLFW_KEY_KP_2),
            ALARM = key("siren", GLFW.GLFW_KEY_KP_3), HONK = key("horn", GLFW.GLFW_KEY_KP_4),
            START = key("ignition", GLFW.GLFW_KEY_KP_5), DOOR = key("door", GLFW.GLFW_KEY_KP_6);
    private static final Map<VehicleEntity, Loop[]> sounds = new HashMap<>();
    private static int lastKeys = -1;

    private static KeyMapping key(String name, int code) { return new KeyMapping("vehicle." + name, code, "vehicle.controls"); }

    private static boolean aboard;

    // 乘客同步包内部会临时清空所有座位。只看整包应用后的状态，避免其他人上下车时打断视角。
    public static void updatePerspective(Minecraft mc) {
        boolean riding = mc.player != null && mc.player.getVehicle() instanceof VehicleEntity;
        if (aboard && !riding && mc.player != null && mc.gameMode != null
                && mc.gameMode.getPlayerMode() == net.minecraft.world.level.GameType.ADVENTURE) {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        }
        aboard = riding;
    }

    private static boolean audible(VehicleEntity car, int bit) {
        return car.active(bit) && (bit != IGNITION || car.model() != VehicleModel.BICYCLE || Math.abs(car.speed()) > .012f);
    }

    public static void register() {
        BoardingHud.register();
        io.wifi.starrailexpress.rules.RoleVisibilityRules.canUseOtherPersonPlayer.add(player -> player.getVehicle() instanceof VehicleEntity);
        PumpClient.register();
        org.agmas.noellesroles.vehicle.track.client.TyreMarks.register();
        EntityRendererRegistry.register(Vehicles.CAR, CarRenderer::new);
        EntityRendererRegistry.register(Vehicles.CARRIAGE, CarRenderer::new);
        net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap.INSTANCE.putBlock(TrainRails.RAIL,
                net.minecraft.client.renderer.RenderType.cutout());
        EntityRendererRegistry.register(Vehicles.SHELL, TankShellRenderer::new);
        TankBlastFx.register();
        MechClient.register();
        io.wifi.starrailexpress.event.client.ClientGameplayEvents.ALLOW_CROSSHAIR_RENDER.register(player -> !MechClient.usingWeapons());
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public ResourceLocation getFabricId() { return Noellesroles.id("road_models"); }
            @Override public void onResourceManagerReload(ResourceManager manager) { CarModel.reload(manager); }
        });
        for (var key : new KeyMapping[]{PANEL, SEATS, LIGHT, POLICE, ALARM, HONK, START, DOOR, DOWN, SIDE_L, SIDE_R, HOLD}) KeyBindingHelper.registerKeyBinding(key);
        ClientPlayNetworking.registerGlobalReceiver(VehicleNetwork.Open.ID, (packet, context) ->
                context.client().setScreen(new VehicleEditor(packet.target(), VehicleSpec.read(packet.spec()))));
        ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof VehicleEntity car && !car.isCarriage()) sounds.put(car, new Loop[3]);
        });
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof VehicleEntity car) sounds.remove(car);
        });
        ClientTickEvents.END_CLIENT_TICK.register(VehicleClient::tick);
        HudRenderCallback.EVENT.register((g, delta) -> Dashboard.draw(g));
    }

    private static void tick(Minecraft mc) {
        updatePerspective(mc);
        sounds.entrySet().removeIf(e -> e.getKey().isRemoved() || e.getKey().level() != mc.level);
        if (mc.player == null) {
            resetExit();
            shiftHeld = jumpHeld = false;
            return;
        }
        for (var e : sounds.entrySet()) {
            VehicleEntity car = e.getKey();
            if (car.distanceToSqr(mc.player) > 48 * 48) continue;
            if (car.mech() != null) MechClient.animate(car);
            for (int i = 0; i < 3; i++) {
                int bit = i == 0 ? IGNITION : i == 1 ? SIREN : GRAVEL;
                Loop loop = e.getValue()[i];
                if (audible(car, bit) && (loop == null || loop.isStopped() || car.tickCount % 40 == 0 && !mc.getSoundManager().isActive(loop))) {
                    loop = new Loop(car, bit);
                    e.getValue()[i] = loop;
                    mc.getSoundManager().play(loop);
                }
            }
        }
        boolean panel = PANEL.consumeClick();
        boolean chooseSeat = SEATS.consumeClick();
        int action = LIGHT.consumeClick() ? LIGHTS : POLICE.consumeClick() ? BEACON : ALARM.consumeClick() ? SIREN :
                HONK.consumeClick() ? HORN : START.consumeClick() ? IGNITION : DOOR.consumeClick() ? 1 : 0;
        boolean hold = HOLD.consumeClick();
        if (!mc.options.keyUse.isDown()) { CabinInteraction.release(); ExteriorInteraction.release(); }
        TankSight.tick(mc);
        MechClient.tick(mc);
        if (!(mc.player.getVehicle() instanceof VehicleEntity car)) {
            lastKeys = previousSeat = -1;
            resetExit();
            shiftHeld = mc.options.keyShift.isDown();
            jumpHeld = mc.options.keyJump.isDown();
            return;
        }
        boolean ready = mc.screen == null && mc.isWindowActive();
        boolean shiftDown = mc.options.keyShift.isDown();
        boolean jumpDown = mc.options.keyJump.isDown();
        boolean shiftPress = ready && shiftDown && !shiftHeld;
        boolean jumpPress = ready && jumpDown && !jumpHeld;
        shiftHeld = shiftDown;
        jumpHeld = jumpDown;
        if (shiftPress) requestShiftExit(car);
        if (jumpPress && car.onDeck(mc.player)) leave(car);
        int seat = car.seat(mc.player);
        if (seat < 0) return;
        var o = mc.options;
        if (seat != previousSeat) {
            previousSeat = seat;
            lastKeys = -1;
            float yaw = car.seatBody(seat).getYRot() + (car.gunner(mc.player) ? car.turretYaw() : 0);
            mc.player.setYRot(yaw);
            mc.player.yRotO = yaw;
            if (car.gunner(mc.player)) mc.player.setXRot(-car.gunPitch());
        }
        if (mc.screen == null && panel) mc.setScreen(new Cockpit(car, seat));
        if (mc.screen == null && chooseSeat) mc.setScreen(new SeatPicker(car));
        boolean focus = mc.screen == null && mc.isWindowActive();
        int keys = !focus ? 0 : (o.keyUp.isDown() ? 1 : 0) | (o.keyDown.isDown() ? 2 : 0)
                | (o.keyLeft.isDown() ? 4 : 0) | (o.keyRight.isDown() ? 8 : 0) | (o.keyJump.isDown() ? 16 : 0);
        if (focus && seat == 0 && (car.model().flying() || car.model() == VehicleModel.AETHER && !car.mechVehicle())) {
            // 读取物理按键，避免与原版疾跑绑定冲突，也不受切换式疾跑状态影响。
            long window = mc.getWindow().getWindow();
            if (DOWN.isDown() || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL)
                    || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_CONTROL)) keys |= 32;
            if (car.model().flying()) {
                if (SIDE_L.isDown()) keys |= 64;
                if (SIDE_R.isDown()) keys |= 128;
                if (hold) action = PARK;
            }
        }
        if (focus && seat == 0 && car.model() == VehicleModel.SUBMARINE) {
            if (DOWN.isDown()) keys |= 32;
            if (hold) action = SURFACE;
        }
        if (!focus) action = 0;
        if (action == 1) action = 1 << car.model().doorForSeat(seat);
        if (action != 0 || (seat == 0 || car.onDeck(mc.player)) && (keys != lastKeys || mc.player.tickCount % 4 == 0)) {
            ClientPlayNetworking.send(new VehicleNetwork.Drive(keys, action));
        }
        lastKeys = keys;
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        private final VehicleEntity car;
        private final int bit;
        Loop(VehicleEntity car, int bit) {
            super(Vehicles.SOUNDS.get(bit == SIREN ? "siren" : bit == GRAVEL ? "gravel" : car.model().engine()), SoundSource.NEUTRAL, RandomSource.create());
            this.car = car;
            this.bit = bit;
            looping = true;
            volume = .08f;
            tick();
        }
        @Override public void tick() {
            var mc = Minecraft.getInstance();
            if (car.isRemoved() || mc.level != car.level() || !audible(car, bit) || mc.player == null || car.distanceToSqr(mc.player) > 2500) {
                stop(); return;
            }
            x = car.getX(); y = car.getY() + .8; z = car.getZ();
            if (bit == SIREN) { volume = .54f; return; }
            if (bit == GRAVEL) {
                float speed = Math.min(1, Math.abs(car.speed()));
                pitch = .7f + .7f * speed;
                volume = .12f + .3f * speed;
                return;
            }
            if (car.model().flying()) {
                pitch = .68f + .42f * car.rotorSpeed();
                volume = .02f + .67f * car.rotorSpeed() * car.rotorSpeed();
                return;
            }
            if (car.model() == VehicleModel.BICYCLE) {
                float ratio = Mth.clamp(Math.abs(car.speed()) * 72 / car.spec().get(SPEED), 0, 1);
                pitch = .65f + ratio * .7f;
                volume = .09f + ratio * .22f;
                return;
            }
            float rpm = DriveTrain.rpm(car.speed(), car.spec().get(SPEED));
            float target = switch (car.model()) {
                case DAYUN, BUS -> .82f + rpm / 5900;
                case KART -> .68f + rpm / 6200;
                default -> Mth.clamp(rpm / 1500, .55f, 1.95f);
            };
            pitch = Mth.lerp(.21f, pitch, target);
            volume = Mth.approach(volume, .31f + .21f * Math.min(1, Math.abs(car.speed())), .025f);
        }
    }
}
