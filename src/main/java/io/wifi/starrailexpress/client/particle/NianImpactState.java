package io.wifi.starrailexpress.client.particle;

import io.wifi.starrailexpress.client.cinematic.CinematicSprings;
import io.wifi.starrailexpress.client.model.entity.NianHunterPose;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianCombatFx.Impact;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 本机短反馈以毫秒计时；同时至多保留一枚命中印、两处不同来向和一次镜头回弹。 */
final class NianImpactState {
    private static final int PUNCH_MS = 165;
    final List<Mark> marks = new ArrayList<>(3);
    private Mark punch;
    private long shot = -1, lastHurtSound = -1;

    record Mark(Impact impact, boolean incoming, float angle, long start) {
        float progress(long now) { return (now - start) / (incoming ? 440f : 245f); }
    }

    // 面向 +Z 时右侧为 -X。固定在接触时的相对方位，之后转身不追踪攻击者。
    static float angle(Vec3 direction, float yaw) {
        if (direction.horizontalDistanceSqr() < 1e-8) return 0;
        return (float) Math.IEEEremainder(Math.atan2(-direction.x, direction.z) - Math.toRadians(yaw), Math.TAU);
    }

    void fired(long now) { shot = now; }
    void cancelRecoil() { shot = -1; }

    int recoilAge(long now) {
        long age = now - shot;
        return shot < 0 || age < 0 || age >= NianHunterPose.RECOIL_MS ? -1 : (int) age;
    }

    /** 返回是否播放本次私有重音。多人齐射保留不同方位，不叠加音量和镜头偏移。 */
    boolean contact(Impact impact, boolean incoming, float angle, long now, boolean motion) {
        tick(now);
        var mark = new Mark(impact, incoming, angle, now);
        // 挥爪只保留方向音、普通命中确认和回弹，不在屏幕或准星周围叠爪印。
        if (impact == Impact.SHOT) {
            marks.removeIf(m -> m.incoming == incoming && (!incoming || Math.cos(m.angle - angle) > .75));
            if (incoming) {
                int oldest = marks.size() - 2;
                if (oldest >= 0 && marks.get(oldest).incoming) marks.remove(oldest);
                marks.add(mark);
            } else {
                // 攻击者的印始终在队首，不占受击方位的两个位置。
                marks.addFirst(mark);
            }
        }
        if (incoming && lastHurtSound >= 0 && now - lastHurtSound < 100) return false;
        if (incoming) lastHurtSound = now;
        if (motion && punch == null) punch = mark;
        return true;
    }

    float fov(long now) {
        if (punch == null) return 0;
        float peak = punch.incoming ? 1.35f : punch.impact == Impact.SHOT ? -.95f : -1.6f;
        return CinematicSprings.fovPunch(now - punch.start, PUNCH_MS, peak);
    }

    void tick(long now) {
        if (recoilAge(now) < 0) shot = -1;
        if (punch != null && (now < punch.start || now - punch.start >= PUNCH_MS)) punch = null;
        marks.removeIf(m -> now < m.start || m.progress(now) >= 1);
    }

    boolean empty() { return shot < 0 && punch == null && marks.isEmpty(); }

    void clear() {
        marks.clear();
        punch = null;
        shot = lastHurtSound = -1;
    }
}
