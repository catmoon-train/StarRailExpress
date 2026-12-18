package org.agmas.noellesroles.wheelchair.client;

import net.minecraft.util.Mth;

/** 普通座位的相对观察角。车头和鼠标输入分别处理，网络修正不会吃掉鼠标增量。 */
public final class ChairViewLock {
    private static final float LIMIT = 30f;
    private static final float ENTRY_SECONDS = .15f;
    // 正常转向上限为每刻 32 度，给同步修正留下余量。
    private static final float FOLLOW_SPEED = 720f;

    private final float entryOffset;
    private float heading;
    private float relative;
    private float elapsed;

    public ChairViewLock(float vehicleYaw, float viewYaw) {
        float initial = Mth.wrapDegrees(viewYaw - vehicleYaw);
        heading = viewYaw - initial;
        relative = Mth.clamp(initial, -LIMIT, LIMIT);
        entryOffset = initial - relative;
    }

    public float advance(float vehicleYaw, float mouseDelta, float seconds) {
        // 使用最短角差跨越 ±180°，对突发修正限速，正常转向直接跟随渲染中的车头。
        float step = FOLLOW_SPEED * seconds;
        heading += Mth.clamp(Mth.wrapDegrees(vehicleYaw - heading), -step, step);
        relative = Mth.clamp(relative + mouseDelta, -LIMIT, LIMIT);
        elapsed = Math.min(ENTRY_SECONDS, elapsed + seconds);
        float t = elapsed / ENTRY_SECONDS;
        float blend = t * t * (3 - 2 * t);
        return heading + relative + entryOffset * (1 - blend);
    }
}
