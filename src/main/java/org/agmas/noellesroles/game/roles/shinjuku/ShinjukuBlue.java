package org.agmas.noellesroles.game.roles.shinjuku;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** 苍首次接触后固定在弹道上；吸附、内爆和赫的交汇共用同一中心。 */
record ShinjukuBlue(Vec3 center, int expires, boolean charged) {
    static final int DURATION = 36;
    static final double SPEED = 1.9;

    /** 把对手上一刻的碰撞箱平移到当前坐标系，求相对运动的首次相交时刻，再还原到真实弹道。 */
    static @Nullable Vec3 contact(Vec3 a, Vec3 b, AABB target, Vec3 movement) {
        AABB box = target.inflate(1.0);
        Vec3 start = a.add(movement);
        if (box.contains(start)) return a;
        var hit = box.clip(start, b);
        if (hit.isEmpty()) return box.contains(b) ? b : null;
        double t = start.distanceTo(hit.get()) / start.distanceTo(b);
        return a.lerp(b, t);
    }

    boolean inRange(Vec3 chest) {
        return center.distanceToSqr(chest) < 25;
    }

    /** 远处快速收拢，接近中心时减速，不把人推过中心；保护或新发动的冲刺允许脱离。 */
    @Nullable Vec3 pull(Vec3 chest, boolean protectedOrDashing) {
        if (protectedOrDashing || !inRange(chest)) return null;
        Vec3 delta = center.subtract(chest);
        return delta.scale(.72 / Math.max(1.2, delta.length()));
    }

    boolean intersects(Vec3 a, Vec3 b) {
        Vec3 path = b.subtract(a);
        double length = path.lengthSqr();
        double t = length < 1.0E-9 ? 0 : Math.clamp(center.subtract(a).dot(path) / length, 0.0, 1.0);
        return center.distanceToSqr(a.lerp(b, t)) <= 1.85 * 1.85;
    }
}
