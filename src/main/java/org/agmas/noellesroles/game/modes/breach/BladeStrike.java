package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import java.util.Map;
import java.util.UUID;

/** 只在前摇结束的服务端帧判定，不接受客户端目标或伤害。 */
record BladeStrike(HitRig.Hit hit, int damage) {
    static int points(boolean heavy, double facing) {
        return !heavy ? 34 : facing < -.5 ? BreachNet.MAX_HP : 50;
    }

    static BladeStrike resolve(ServerPlayer actor, Operator source, Map<UUID, Operator> roster) {
        var level = actor.serverLevel();
        Vec3 eye = actor.getEyePosition();
        Vec3 end = level.clip(new ClipContext(eye, eye.add(actor.getLookAngle().scale(2.6)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, actor)).getLocation();
        HitRig.Hit nearest = null;
        for (var player : level.players()) {
            var op = roster.get(player.getUUID());
            if (op == null || !op.online || op.hp <= 0 || op.team == source.team
                    || !player.isAlive() || player.isSpectator()) continue;
            var box = player.getBoundingBox().inflate(.09);
            var point = box.contains(eye) ? eye : box.clip(eye, end).orElse(null);
            if (point == null || !actor.hasLineOfSight(player)) continue;
            double distance = point.distanceTo(eye);
            if (nearest == null || distance < nearest.distance()) nearest = new HitRig.Hit(player, Arsenal.Bone.CHEST, distance, point);
        }
        if (nearest == null) return null;
        var target = nearest.target();
        var facing = Vec3.directionFromRotation(0, target.getYRot());
        var offset = actor.position().subtract(target.position()).multiply(1,0,1).normalize();
        return new BladeStrike(nearest, points(source.heavy, facing.dot(offset)));
    }
}
