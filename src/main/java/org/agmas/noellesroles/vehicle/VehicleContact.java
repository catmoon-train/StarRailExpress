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

/** 货斗中的玩家不是骑乘实体，保留走动、跳跃和独立视角。 */
final class VehicleContact {
    private final Map<UUID, Integer> pushedUntil = new HashMap<>();
    private static final double BED = 1.4;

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
            player.teleportTo(target.x, target.y, target.z);
            player.resetFallDistance();
            return true;
        }
        return false;
    }

    static void carry(VehicleEntity car, Vec3 before, float oldYaw) {
        if (car.model() != VehicleModel.DAYUN || before.distanceToSqr(car.position()) > 12) return;
        if (before.equals(car.position()) && oldYaw == car.getYRot()) return;
        AABB area = new AABB(before, before).inflate(4.5, 3, 4.5);
        for (Player p : car.level().getEntitiesOfClass(Player.class, area)) {
            if (p.isPassenger() || p.isSpectator() || p.getAbilities().flying || !p.isAlive()) continue;
            if (car.level().isClientSide && !p.isLocalPlayer()) continue;
            Vec3 relative = p.position().subtract(before).yRot(oldYaw * Mth.DEG_TO_RAD);
            if (Math.abs(relative.y - BED) > .095 || Math.abs(relative.x) > 1.06 || relative.z < -3.65 || relative.z > 1.12
                    || p.getDeltaMovement().y > .12) continue;
            Vec3 target = car.world(new Vec3(relative.x, BED + .001, relative.z));
            Vec3 shift = target.subtract(p.position());
            if (!car.level().noBlockCollision(p, p.getBoundingBox().expandTowards(shift))) continue;
            p.setPos(target);
            p.resetFallDistance();
            p.setOnGround(true);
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
