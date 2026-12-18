package org.agmas.noellesroles.wheelchair;

/** 归一化地面动力。标准轮、纯人力的稳态速度约为 1，时间单位为游戏刻。 */
public final class DrivePhysics {
    private DrivePhysics() {}

    public static final float MANUAL_POWER = 1f;

    // 等载荷近似。只有驱动轮提供牵引，所有接地轮都承担车重并产生滚阻。
    public static float traction(float drivenGrip, int contacts) {
        return contacts == 0 ? 0 : .16f * drivenGrip / contacts;
    }

    private static float resistance(float speed, float rolling) {
        return rolling + .062f * speed * speed;
    }

    // 低速受附着力限制，高速受功率限制。起步时给分母设置下限。
    private static float acceleration(float speed, float power, float traction, float rolling) {
        return Math.min(traction, .08f * power / Math.max(.5f, speed)) - resistance(speed, rolling);
    }

    // 轮组转动惯量只影响起步、滑行和制动，稳态速度仍由牵引和阻力平衡决定。
    public static float advance(float speed, float power, float traction, float rolling, float inertia) {
        return Math.max(0, speed + acceleration(speed, power, traction, rolling) / inertia);
    }

    /** 编辑器假设所有轮子均在平地接触，求牵引与阻力平衡点。 */
    public static float estimate(float power, float traction, float rolling) {
        if (acceleration(0, power, traction, rolling) <= 0) return 0;
        float low = 0, high = 4;
        for (int i = 0; i < 14; i++) {
            float mid = (low + high) * .5f;
            if (acceleration(mid, power, traction, rolling) > 0) low = mid;
            else high = mid;
        }
        return low;
    }
}
