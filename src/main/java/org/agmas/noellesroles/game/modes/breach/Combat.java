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
                     ObjIntConsumer<HitRig.Hit> apply) {
        var level = player.serverLevel();
        var gun = shooter.held;
        Vec3 origin = player.getEyePosition(), look = player.getLookAngle();
        double spread = gun.spread(shooter.speed, player.onGround(), shooter.chain, shooter.aim >= clock);
        List<HitRig> rigs = new ArrayList<>();
        for (var p : level.players()) {
            var op = roster.get(p.getUUID());
            if (op != null && op.online && op.hp > 0 && op.team != shooter.team && !p.isSpectator()) rigs.add(new HitRig(p));
        }
        Map<UUID, Impact> impacts = new LinkedHashMap<>();
        var random = level.random;
        Vec3 marker = null;
        for (int i = 0; i < gun.pellets; i++) {
            Vec3 dir = look.add(random.nextGaussian() * spread, random.nextGaussian() * spread,
                    random.nextGaussian() * spread).normalize();
            var block = level.clip(new ClipContext(origin, origin.add(dir.scale(128)), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player));
            HitRig.Hit first = null;
            for (HitRig rig : rigs) first = rig.nearer(origin, block.getLocation(), first);
            if (first == null) {
                if (marker == null) marker = block.getLocation();
                continue;
            }
            int damage = gun.at(first.distance()).damage(first.bone());
            impacts.merge(first.target().getUUID(), new Impact(first, damage), Impact::add);
        }
        if (marker != null && impacts.isEmpty()) level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                marker.x, marker.y, marker.z, 3, .03, .03, .03, .02);
        // 散射也只发送一条真实轨迹，优先选择已确认的命中点。
        Vec3 endpoint = impacts.isEmpty() ? marker : impacts.values().iterator().next().hit.point();
        if (endpoint != null) org.agmas.noellesroles.client.gunfx.GunTracers.toPoint(player, endpoint);
        impacts.values().forEach(impact -> apply.accept(impact.hit, impact.damage));
    }
}
