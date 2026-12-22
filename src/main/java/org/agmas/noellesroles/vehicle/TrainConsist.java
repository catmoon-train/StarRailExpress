package org.agmas.noellesroles.vehicle;

import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.training.TrainingRules;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.vehicle.VehicleImpact.Surface;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 只有车头存档、驱动和承载乘员。各节独立同步位置、受击和碰撞，转弯不使用整列外包围。 */
final class TrainConsist {
    private final VehicleEntity head;
    private final VehicleEntity[] cars;
    private final Map<UUID, Integer> lastContact = new HashMap<>();
    private TrainPath path;
    Set<BlockPos> track = Set.of();

    TrainConsist(VehicleEntity head, int count) {
        this.head = head;
        cars = new VehicleEntity[count];
        path = new TrainPath(head.position(), head.getYRot(), count);
    }

    void save(CompoundTag data) { path.save(data); }
    void load(CompoundTag data) { path.load(data); }

    static boolean fits(VehicleEntity car, VehicleSpec spec) {
        if (spec.carriages() == 0) return true;
        var line = new TrainPath(car.position(), car.getYRot(), spec.carriages());
        for (int i = 1; i <= spec.carriages(); i++) {
            Vec3 at = line.at(TrainPath.SPACING * i);
            if (!car.level().hasChunkAt(BlockPos.containing(at))
                    || VehicleCollision.trainObstruction(car, at, car.getYRot()) != Surface.CLEAR) return false;
        }
        return true;
    }

    void clear(ServerLevel level) {
        var old = track;
        track = Set.of();
        TrainRails.release(level, old, track);
        for (var car : cars) if (car != null && !car.isRemoved()) car.discard();
    }

    private void assemble(ServerLevel level) {
        boolean changed = false;
        for (int i = 0; i < cars.length; i++) {
            if (cars[i] != null && cars[i].isAlive()) continue;
            double d = TrainPath.SPACING * (i + 1);
            Vec3 point = path.at(d);
            if (!level.hasChunkAt(BlockPos.containing(point))) continue;
            var car = new VehicleEntity(Vehicles.CARRIAGE, level);
            car.moveTo(point.x, point.y, point.z, path.yaw(d), 0);
            car.configure(head.spec());
            car.engineCar = head;
            car.section = i + 1;
            if (level.addFreshEntity(car)) {
                cars[i] = car;
                changed = true;
            }
        }
        if (changed) head.linkCars(cars);
    }

    VehicleEntity nearest(Vec3 point) {
        VehicleEntity best = head;
        for (var car : cars) if (car != null && car.isAlive() && car.distanceToSqr(point) < best.distanceToSqr(point)) best = car;
        return best;
    }

    Vec3 reverse(double speed, double lift) {
        Vec3 delta = path.at(-speed).subtract(head.position());
        return new Vec3(delta.x, lift, delta.z);
    }
    float reverseTurn(double speed) { return Mth.wrapDegrees(path.yaw(-speed) - head.getYRot()); }

    VehicleImpact follow(ServerLevel level, Vec3 before, float yaw, float speed, VehicleImpact hit) {
        if (before.distanceToSqr(path.at(0)) > 1) {
            clear(level);
            path = new TrainPath(before, yaw, cars.length);
        }
        assemble(level);
        if (head.tickCount % 20 == 0) lastContact.values().removeIf(t -> head.tickCount - t > 24);
        boolean moved = before.distanceToSqr(head.position()) > 1e-10;
        if (moved) {
            var next = new TrainPath(path);
            next.move(head.position(), speed < 0);
            for (int i = 0; i < cars.length; i++) {
                double d = TrainPath.SPACING * (i + 1);
                Vec3 end = next.at(d);
                Surface surface = level.hasChunkAt(BlockPos.containing(end))
                        ? VehicleCollision.trainObstruction(head, end, next.yaw(d)) : Surface.WALL;
                if (surface != Surface.CLEAR) {
                    // 任意一节被挡都撤回本步，不能让车头把后面的车厢拖进墙里。
                    head.setYRot(yaw);
                    head.setPos(before);
                    head.setBoundingBox(VehicleCollision.bounds(head));
                    head.horizontalCollision = true;
                    return new VehicleImpact(surface, hit.y(), surface, hit.grounded());
                }
            }
            path = next;
        }
        ServerPlayer driver = null;
        for (var rider : head.getPassengers()) if (rider instanceof ServerPlayer p && head.seat(p) == 0) driver = p;
        if (moved) sweep(level, driver, head, before);
        for (int i = 0; i < cars.length; i++) {
            var car = cars[i];
            if (car == null || !car.isAlive()) continue;
            Vec3 old = car.position();
            double d = TrainPath.SPACING * (i + 1);
            if (moved) car.follow(path.at(d), path.yaw(d));
            car.copyTrainState(speed);
            if (moved) sweep(level, driver, car, old);
        }
        if (moved || head.tickCount % 20 == 1) {
            var old = track;
            track = TrainRails.lay(level, path, cars.length);
            TrainRails.release(level, old, track);
        }
        return hit;
    }

    private void sweep(ServerLevel level, ServerPlayer driver, VehicleEntity part, Vec3 before) {
        Vec3 delta = part.position().subtract(before);
        double speed = delta.horizontalDistance();
        if (driver == null || speed < .105 || speed > 3.5) return;
        var area = part.getBoundingBox().expandTowards(delta.reverse()).inflate(.35);
        for (var p : level.getEntitiesOfClass(ServerPlayer.class, area)) {
            if (p.isPassenger() || p.isSpectator() || p.isCreative() || !p.isAlive()
                    || !TrainingRules.canInteract(driver, p) || !GameUtils.isPlayerAliveAndSurvival(p)) continue;
            Vec3 local = part.local(p.position());
            if (Math.abs(local.x) > 1.5 || Math.abs(local.z) > 2.8 || local.y >= 3.3 || p.getBoundingBox().maxY <= part.getY()) continue;
            Vec3 target = p.getBoundingBox().getCenter();
            if (level.clip(new ClipContext(part.position().add(0, 1, 0), target,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, part)).getType() == HitResult.Type.BLOCK) continue;
            Integer last = lastContact.put(p.getUUID(), head.tickCount);
            if (last != null && head.tickCount - last <= 24) continue;
            var bio = BiohazardSessions.active(level);
            if (bio != null && bio.isTransforming(p.getUUID())) continue;
            Vec3 push = new Vec3(Math.copySign(.72, local.x), .32, 0).yRot(-part.getYRot() * Mth.DEG_TO_RAD).add(delta.scale(.7));
            p.push(push.x, push.y, push.z);
            p.hurtMarked = true;
            int amount = TrainPath.damage(speed);
            var reason = GameConstants.DeathReasons.FELL_OUT_OF_TRAIN;
            if (bio != null) bio.applyVirtualDamage(p, driver, amount, reason, false, false);
            else DreamHealthComponent.KEY.get(p).hurt(driver, amount, reason);
        }
    }
}
