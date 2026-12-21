package org.agmas.noellesroles.vehicle.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleNetwork;
import org.agmas.noellesroles.vehicle.pump.FuelPump;
import net.minecraft.world.phys.BlockHitResult;

import static org.agmas.noellesroles.vehicle.VehicleEntity.*;

/** 仅空手第一人称响应。服务端仍用与面板相同的座位权限与冷却。 */
public final class CabinInteraction {
    private static boolean held;
    private record Action(int bit, String key) {}
    private static final Action HORN_BUTTON = new Action(HORN, "horn"), CONSOLE = new Action(0, "panel"),
            START = new Action(IGNITION, "ignition"), LAMP = new Action(LIGHTS, "lights");

    private static Action aimed(Minecraft mc, VehicleEntity car) {
        var player = mc.player;
        if (player == null || mc.screen != null || !mc.options.getCameraType().isFirstPerson() || player.isSpectator()
                || !player.getMainHandItem().isEmpty() || car.fuse() > 0) return null;
        if (mc.hitResult instanceof BlockHitResult block && car.level().getBlockState(block.getBlockPos()).is(FuelPump.BLOCK)) return null;
        var model = car.model();
        int seat = car.seat(player);
        if (seat < 0) return null;
        Vec3 eye = car.local(player.getEyePosition());
        Vec3 direction = player.getLookAngle().yRot(car.getYRot() * Mth.DEG_TO_RAD);
        Vec3 to = eye.add(direction.scale(1.5));
        if (seat == 0) {
            Vec3 steering = car.steeringCenter();
            if (hit(eye, to, steering, .18, .16, .08)) return HORN_BUTTON;
            if (hit(eye, to, steering.add(-.20, -.12, .08), .08, .08, .08)) return START;
            if (hit(eye, to, steering.add(.23, .075, .12), .09, .085, .10)) return LAMP;
        }
        if (seat <= 1 && hit(eye, to, new Vec3(0, model.cushion + .43, model.frontSeat + .49), .18, .16, .24)) return CONSOLE;
        int door = model.doorForSeat(seat);
        double side = door % 2 == 0 ? 1 : -1;
        if (door < model.doors() && direction.x * side > .42 && hit(eye, to,
                new Vec3(side * (model.width/2 - .12), model.cushion + .22, model.seat(seat).z), .12, .21, .42)) {
            return new Action(1 << door, "door");
        }
        return null;
    }

    private static boolean hit(Vec3 from, Vec3 to, Vec3 center, double x, double y, double z) {
        return new AABB(center, center).inflate(x, y, z).clip(from, to).isPresent();
    }

    static Component hint(Minecraft mc, VehicleEntity car) {
        Action action = aimed(mc, car);
        return action == null ? null : Component.translatable("vehicle.click", Component.translatable("vehicle." + action.key));
    }

    static void release() { held = false; }
    public static boolean use() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.player.getVehicle() instanceof VehicleEntity car)) return false;
        Action action = aimed(mc, car);
        if (action == null) return false;
        if (!held) {
            held = true;
            if (action == CONSOLE) mc.setScreen(new Cockpit(car, car.seat(mc.player)));
            else ClientPlayNetworking.send(new VehicleNetwork.Drive(Math.max(0, VehicleClient.currentKeys()), action.bit));
        }
        return true;
    }
}
