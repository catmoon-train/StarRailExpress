package org.agmas.noellesroles.game.roles.killer.nature_spirit;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 一根竹枪的实际线段。服务端按枪尖扫过的距离判伤，客户端沿同一条线伸缩。 */
public record BambooStrike(Vec3 start, Vec3 end) {
    public static final int WARNING = 10;
    public static final int THRUST = 6;
    public static final int LIFETIME = 30;
    static final double RADIUS = 7.5;

    // 原来每 60 tick 一波；按 7/4 倍频率累计，保留不足一 tick 的余量。
    static int waveAge(int elapsed) {
        return elapsed < 0 ? -1 : elapsed * 7 % 240 / 7;
    }

    /** 从球内一点沿单位方向到球面的距离。 */
    static double reach(Vec3 offset, Vec3 direction) {
        double projection = offset.dot(direction);
        return Math.sqrt(Math.max(0, projection * projection + RADIUS * RADIUS - offset.lengthSqr())) - projection;
    }

    public Vec3 tip(float age) {
        float extension = Mth.clamp((age - WARNING) / THRUST, 0, 1);
        float remaining = Mth.clamp((LIFETIME - age) / 8f, 0, 1);
        return start.lerp(end, Math.min(extension, remaining));
    }

    int damage(AABB box, int age) {
        if (age <= WARNING || age > WARNING + THRUST) return 0;
        Vec3 from = tip(age - 1);
        Vec3 to = tip(age);
        if (box.contains(from) || box.clip(from, to).isPresent()) return 10;
        AABB edge = box.inflate(0.10);
        return edge.contains(from) || edge.clip(from, to).isPresent() ? 8 : 0;
    }
}
