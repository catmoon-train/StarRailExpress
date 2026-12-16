package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.breach.Arsenal.Bone;

/** 玩家局部坐标系，以当前姿态碰撞箱的宽高为单位。 */
record HitRig(ServerPlayer target, Vec3 base, float rotation, double width, double height) {
    private static final double CONTACT_RANGE = 1.5;
    private static final double HEAD_HALF = .41 * BreachNet.HEAD_SCALE;
    private static final double HEAD_TOP = .749 + .251 * BreachNet.HEAD_SCALE;
    private record Part(Bone bone, AABB box) {}
    private static final Part[] PARTS = {
            new Part(Bone.HEAD, new AABB(-HEAD_HALF, .749, -HEAD_HALF, HEAD_HALF, HEAD_TOP, HEAD_HALF)),
            new Part(Bone.CHEST, new AABB(-.4, .375, -.24, .4, .749, .24)),
            new Part(Bone.LEFT_ARM, new AABB(.4, .375, -.23, .76, .749, .23)),
            new Part(Bone.RIGHT_ARM, new AABB(-.76, .375, -.23, -.4, .749, .23)),
            new Part(Bone.LEFT_LEG, new AABB(0, 0, -.21, .4, .375, .21)),
            new Part(Bone.RIGHT_LEG, new AABB(-.4, 0, -.21, 0, .375, .21))
    };
    HitRig(ServerPlayer p) {
        this(p, p.position(), (float)Math.toRadians(p.yBodyRot), p.getBbWidth(), p.getBbHeight());
    }
    record Hit(ServerPlayer target, Bone bone, double distance, Vec3 point) {}
    private Vec3 local(Vec3 point) {
        return point.subtract(base).yRot(rotation).multiply(1 / width, 1 / height, 1 / width);
    }
    Hit nearer(Vec3 start, Vec3 end, Hit previous) {
        Vec3 a = local(start), b = local(end);
        boolean exact = false;
        for (Part part : PARTS) {
            var point = part.box.clip(a, b);
            if (point.isEmpty() && !part.box.contains(a)) continue;
            exact = true;
            double distance = point.orElse(a).subtract(a).multiply(width, height, width).length();
            if (previous == null || distance < previous.distance) {
                Vec3 worldPoint = point.orElse(a).multiply(width, height, width).yRot(-rotation).add(base);
                previous = new Hit(target, part.bone, distance, worldPoint);
            }
        }
        // 贴身时视线可能从头盔与肩膀的空隙掠过。仅在精细判定全部落空时，
        // 用当前姿态的实体宽高补判近处身体，不扩大爆头范围，也不延长墙体截断的线段。
        if (!exact && start.distanceToSqr(base.x, start.y, base.z) <= CONTACT_RANGE*CONTACT_RANGE) {
            double half = width*.5;
            var bounds = new AABB(base.x-half,base.y,base.z-half,base.x+half,base.y+height,base.z+half);
            Vec3 point = bounds.contains(start) ? start : bounds.clip(start,end).orElse(null);
            if (point == null) return previous;
            double distance = start.distanceTo(point);
            if (distance <= CONTACT_RANGE && (previous == null || distance < previous.distance)) {
                double side = local(point).x;
                Bone bone = point.y >= base.y + height*.375 ? Bone.CHEST : side < 0 ? Bone.RIGHT_LEG : Bone.LEFT_LEG;
                return new Hit(target, bone, distance, point);
            }
        }
        return previous;
    }
}
