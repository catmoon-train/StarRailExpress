package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.vehicle.VehicleGunfire;
import java.util.*;
import java.util.function.ObjIntConsumer;

final class Combat {
    private record Impact(HitRig.Hit hit, int damage) {
        Impact add(Impact next) {
            return new Impact(next.hit.bone() == Arsenal.Bone.HEAD ? next.hit : hit, damage + next.damage);
        }
    }
    static void fire(ServerPlayer player, Operator shooter, BreachFire.Shot shot, Map<UUID, Operator> roster,
                     BreachDevices devices, java.util.function.BiConsumer<Vec3, Vec3[]> trails,
                     ObjIntConsumer<HitRig.Hit> apply) {
        var level = player.serverLevel();
        var gun = shooter.held;
        Vec3 origin = player.getEyePosition();
        var offset = shot.offset();
        Vec3 look = Vec3.directionFromRotation(Math.clamp(player.getXRot()+offset.pitch(),-90f,90f),
                player.getYRot()+offset.yaw());
        double spread = gun.spread(shooter.shotSpeed(player), player.onGround(), shot.chain(), shot.ads(),
                player.isShiftKeyDown(), BreachMovement.of(player).landing());
        Vec3 right = Vec3.directionFromRotation(0, player.getYRot()+offset.yaw()+90);
        Vec3 up = right.cross(look).normalize();
        List<HitRig> rigs = new ArrayList<>();
        int latency = player.connection.latency();
        for (var p : level.players()) {
            var op = roster.get(p.getUUID());
            if (op == null || !op.online || op.hp <= 0 || op.team == shooter.team || p.isSpectator()) continue;
            var current = new HitRig(p);
            rigs.add(origin.distanceToSqr(p.getEyePosition()) <= 2.25 ? current : op.poses.sample(current, latency));
        }
        Map<UUID, Impact> impacts = new LinkedHashMap<>();
        var random = level.random;
        double rotation = random.nextDouble() * 2 * Math.PI;
        Vec3 marker = null;
        Vec3[] endpoints = new Vec3[gun.pellets];
        List<VehicleGunfire.Hit> vehicleHits = new ArrayList<>();
        for (int i = 0; i < gun.pellets; i++) {
            // 正交圆锥，不再让三维噪声改变远近方向。霰弹分层铺开，只有稳枪时保留中心弹。
            double radius = gun.pellets == 1 ? Math.sqrt(random.nextDouble())
                    : i == 0 ? 0 : Math.sqrt((i-random.nextDouble()*.65)/(gun.pellets-1));
            double angle = rotation + i*2.399963229728653;
            if (i == 0 && gun.pellets > 1) {
                radius = random.nextDouble() * Math.max(0, spread - gun.spread(0,true,0,shot.ads())) / spread;
            }
            Vec3 dir = look.add(right.scale(Math.cos(angle)*radius*spread))
                    .add(up.scale(Math.sin(angle)*radius*spread)).normalize();
            var block = level.clip(new ClipContext(origin, origin.add(dir.scale(128)), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player));
            HitRig.Hit first = null;
            // 屏障与方块共同限定射程，墙前的目标仍参与最近命中判定。
            Vec3 end = block.getLocation();
            double wall = devices.hitBarrier(origin, dir, origin.distanceTo(end), shooter.team);
            if (Double.isFinite(wall)) end = origin.add(dir.scale(wall));
            for (HitRig rig : rigs) first = rig.nearer(origin, end, first);
            endpoints[i] = first == null ? end : first.point();
            var car = VehicleGunfire.clip(player, origin, endpoints[i]);
            if (car != null) {
                vehicleHits.add(car);
                endpoints[i] = car.point();
                if (marker == null) marker = car.point();
                continue;
            }
            if (first == null) {
                if (marker == null) marker = end;
                continue;
            }
            int damage = gun.at(first.distance()).damage(first.bone());
            impacts.merge(first.target().getUUID(), new Impact(first, damage), Impact::add);
        }
        // 同一枪的弹丸全部判完再扣车损，避免先命中的弹丸毁车后余弹穿到车后。
        for (var hit : vehicleHits) {
            float damage = gun.at(origin.distanceTo(hit.point())).body() * VehicleGunfire.HANDGUN / Arsenal.SPARK.at(0).body();
            hit.damage(player, damage);
        }
        if (marker != null && impacts.isEmpty()) level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                marker.x, marker.y, marker.z, 3, .03, .03, .03, .02);
        // 伤害仍按受击者合并，轨迹则保留每条射线最先遇到的表面。
        trails.accept(org.agmas.noellesroles.client.gunfx.WeaponTrailGeometry.muzzlePoint(player, origin, look), endpoints);
        impacts.values().forEach(impact -> apply.accept(impact.hit, impact.damage));
    }
}
