package org.agmas.noellesroles.vehicle;

import io.wifi.starrailexpress.training.TrainingRules;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 货斗以车内相对坐标站立，原版骑乘负责网络跟随；走动不依赖客户端上报的世界坐标。 */
final class VehicleContact {
    private final Map<UUID, Integer> pushedUntil = new HashMap<>();
    private static final double BED = 1.4;
    static final int DECK = 14, END = DECK + 8;

    static int packed(Vec3 p) {
        return (int) Math.round(p.x * 1000) << 16 | ((int) Math.round(p.z * 1000) & 0xffff);
    }

    static Vec3 unpack(int packed) {
        return new Vec3((packed >> 16) / 1000d, BED + .001, (short) packed / 1000d);
    }

    static Vec3 walk(Vec3 from, float yaw, int keys) {
        int x = ((keys & 4) == 0 ? 0 : 1) - ((keys & 8) == 0 ? 0 : 1);
        int z = ((keys & 1) == 0 ? 0 : 1) - ((keys & 2) == 0 ? 0 : 1);
        Vec3 move = new Vec3(x, 0, z).normalize().scale(.115).yRot(-yaw * Mth.DEG_TO_RAD);
        return new Vec3(Mth.clamp(from.x + move.x, -.74, .74), BED + .001, Mth.clamp(from.z + move.z, -3.31, .78));
    }

    static boolean board(VehicleEntity car, ServerPlayer player) {
        if (car.model() != VehicleModel.DAYUN || Math.abs(car.speed()) > .02 || !car.grounded()) return false;
        Vec3 local = car.local(player.position());
        if (local.z > 1.1 || local.z < -7.5 || Math.abs(local.x) > 4.1) return false;
        for (int i = 0; i < 8; i++) {
            double side = (local.x >= 0 ? 1 : -1) * (i % 2 == 0 ? .5 : -.5);
            Vec3 target = car.world(new Vec3(side, BED + .015, -3.04 + (i / 2) * 1.1));
            AABB box = player.getBoundingBox().move(target.subtract(player.position()));
            if (target.distanceToSqr(player.position()) > 20 || !car.level().noCollision(player, box)
                    || !car.level().getEntitiesOfClass(Player.class, box, p -> p != player && !p.isSpectator()).isEmpty()) continue;
            return car.boardDeck(player, car.local(target));
        }
        return false;
    }

    static void capture(VehicleEntity car) {
        if (car.model() != VehicleModel.DAYUN || car.fuse() > 0) return;
        // 从上方直接跳进货斗时也要落在相同的站立乘位上。
        for (ServerPlayer p : car.level().getEntitiesOfClass(ServerPlayer.class, car.getBoundingBox())) {
            if (p.isPassenger() || !p.onGround() || p.isSpectator() || p.getAbilities().flying || !p.isAlive() || p.isShiftKeyDown()) continue;
            Vec3 relative = car.local(p.position());
            if (Math.abs(relative.y - BED) <= .08 && Math.abs(relative.x) <= .76 && relative.z >= -3.33 && relative.z <= .8) {
                car.boardDeck(p, relative);
            }
        }
    }

    void sweep(VehicleEntity car, Vec3 before, float oldYaw) {
        if (car.tickCount % 20 == 0) pushedUntil.values().removeIf(t -> t <= car.tickCount);
        if (car.model().flying() || !car.grounded() || car.speed() < .105f) return;
        ServerPlayer driver = null;
        for (var e : car.getPassengers()) if (e instanceof ServerPlayer p && car.seat(p) == 0) driver = p;
        if (driver == null || driver.isSpectator() || !driver.isAlive()) return;
        double front = car.model().length * .5;
        Vec3 a = before.add(new Vec3(0, 0, front).yRot(-oldYaw * Mth.DEG_TO_RAD));
        Vec3 b = car.world(new Vec3(0, 0, front));
        Vec3 forward = Vec3.directionFromRotation(0, car.getYRot());
        double travel = b.subtract(a).dot(forward);
        if (travel < .065) return;
        double w = car.model().width * .5;
        for (ServerPlayer p : car.level().getEntitiesOfClass(ServerPlayer.class, new AABB(a,b).inflate(w + .5, 2, w + .5))) {
            if (!p.isAlive() || p.isSpectator() || p.isCreative() || p.isPassenger() || p == driver
                    || !TrainingRules.canInteract(driver, p) || pushedUntil.getOrDefault(p.getUUID(), 0) > car.tickCount) continue;
            Vec3 local = car.local(p.position());
            if (local.y > Math.min(car.model().height, 1.38) || p.getBoundingBox().maxY < car.getY() + .15
                    || Math.abs(local.x) > w + .25 || local.z < front - travel - .28 || local.z > front + .33) continue;
            Vec3 bumper = car.world(new Vec3(Mth.clamp(local.x, -w, w), .46, front - .25 - travel));
            if (car.level().clip(new ClipContext(bumper, p.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, car)).getType() == HitResult.Type.BLOCK) continue;
            double force = Mth.clamp(.37 + travel * 1.24, .4, 2.2);
            Vec3 push = new Vec3(Math.copySign(.32 + Math.abs(local.x) * .28, local.x), .19 + force * .13, force)
                    .yRot(-car.getYRot() * Mth.DEG_TO_RAD);
            p.push(push.x, push.y, push.z);
            p.hurtMarked = true;
            pushedUntil.put(p.getUUID(), car.tickCount + 12);
            VehicleRounds.pushed(driver, p);
        }
    }
}
