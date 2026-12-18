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
    /** 每名参赛者保存最近四帧。只选择一个姿态，不能把整段路径都算成命中区。 */
    static final class History {
        private final HitRig[] frames = new HitRig[4];
        private int size;

        void reset() {
            java.util.Arrays.fill(frames, null);
            size = 0;
        }

        void record(HitRig now) {
            if (size > 0 && discontinuous(now)) reset();
            size = Math.min(size+1, frames.length);
            System.arraycopy(frames, 0, frames, 1, size-1);
            frames[0] = now;
        }

        private boolean discontinuous(HitRig now) {
            return now.target != frames[0].target || now.base.distanceToSqr(frames[0].base) > .75*.75;
        }

        HitRig sample(HitRig now, int latencyMs) {
            if (size < 2 || discontinuous(now)) return now;
            // 一刻远端插值加服务端测得的往返时间，最多三刻。冲刺、传送、重生不插值。
            double age = Math.min(size-1, 1 + Math.max(0, latencyMs)/50.0);
            int i = (int)age;
            HitRig recent = frames[i];
            if (i == age) return recent;
            HitRig older = frames[i+1];
            double f = age-i;
            HitRig pose = f < .5 ? recent : older;
            return new HitRig(now.target, recent.base.lerp(older.base, f), pose.rotation, pose.width, pose.height);
        }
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
