package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.ObjIntConsumer;

final class Combat {
    private record Impact(HitRig.Hit hit, int damage) {
        Impact add(Impact next) {
            return new Impact(next.hit.bone() == Arsenal.Bone.HEAD ? next.hit : hit, damage + next.damage);
        }
    }
    static void fire(ServerPlayer player, Operator shooter, int clock, Map<UUID, Operator> roster,
                     Arsenal.Recoil offset, float recovery, java.util.function.BiConsumer<Vec3, Vec3[]> trails,
                     ObjIntConsumer<HitRig.Hit> apply) {
        var level = player.serverLevel();
        var gun = shooter.held;
        Vec3 origin = player.getEyePosition();
        Vec3 look = Vec3.directionFromRotation(Math.clamp(player.getXRot()+offset.pitch()*recovery,-90f,90f),
                player.getYRot()+offset.yaw()*recovery);
        double spread = gun.spread(shooter.speed, player.onGround(), shooter.chain, shooter.aim >= clock);
        List<HitRig> rigs = new ArrayList<>();
        for (var p : level.players()) {
            var op = roster.get(p.getUUID());
            if (op != null && op.online && op.hp > 0 && op.team != shooter.team && !p.isSpectator()) rigs.add(new HitRig(p));
        }
        Map<UUID, Impact> impacts = new LinkedHashMap<>();
        var random = level.random;
        Vec3 marker = null;
        Vec3[] endpoints = new Vec3[gun.pellets];
        for (int i = 0; i < gun.pellets; i++) {
            // 多弹丸保留一颗沿本次准心方向飞行，其余仍按移动和连射状态散布。
            Vec3 dir = look;
            if (gun.pellets == 1 || i != 0) {
                Vec3 noise = new Vec3(random.nextGaussian(),random.nextGaussian(),random.nextGaussian());
                if (noise.lengthSqr() > 4) noise = noise.normalize().scale(2);
                dir = look.add(noise.scale(spread)).normalize();
            }
            var block = level.clip(new ClipContext(origin, origin.add(dir.scale(128)), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player));
            HitRig.Hit first = null;
            for (HitRig rig : rigs) first = rig.nearer(origin, block.getLocation(), first);
            endpoints[i] = first == null ? block.getLocation() : first.point();
            if (first == null) {
                if (marker == null) marker = block.getLocation();
                continue;
            }
            int damage = gun.at(first.distance()).damage(first.bone());
            impacts.merge(first.target().getUUID(), new Impact(first, damage), Impact::add);
        }
        if (marker != null && impacts.isEmpty()) level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                marker.x, marker.y, marker.z, 3, .03, .03, .03, .02);
        // 伤害仍按受击者合并，轨迹则保留每条射线最先遇到的表面。
        trails.accept(org.agmas.noellesroles.client.gunfx.WeaponTrailGeometry.muzzlePoint(player, origin, look), endpoints);
        impacts.values().forEach(impact -> apply.accept(impact.hit, impact.damage));
    }
}
