package org.agmas.noellesroles.client.gunfx;

/** 只控制持枪姿势。按渲染时间推进，开火、开镜判定和移动仍使用原来的时序。 */
public final class GunPoseTransition {
    private long lastFrameMs;
    private long readyUntilMs;
    private float runPhase;
    private float bracePhase;
    private float aim;

    public void onShot(long now, int intervalTicks) {
        // 覆盖连发间隔和拉栓动作，不让慢速武器一直锁到下次可以射击。
        readyUntilMs = now + Math.clamp(intervalTicks * 50L + 100, 360L, 650L);
    }

    public void reset() {
        lastFrameMs = readyUntilMs = 0;
        runPhase = bracePhase = aim = 0;
    }

    public float update(long now, boolean running, boolean crouching, boolean busy, float ads) {
        long elapsed = now - lastFrameMs;
        if (elapsed > 500) runPhase = bracePhase = aim = 0;
        float ms = Math.clamp(elapsed, 0L, 50L);
        lastFrameMs = now;
        boolean firing = now < readyUntilMs;
        boolean run = running && !crouching && !busy && !firing && ads == 0;
        float raiseMs = firing || busy || ads > 0 ? 100f : 150f;
        runPhase = Math.clamp(runPhase + (run ? ms / 180f : -ms / raiseMs), 0f, 1f);
        bracePhase = Math.clamp(bracePhase + (crouching && !busy ? ms : -ms) / 150f, 0f, 1f);
        // 换弹等操作会立即清空逻辑瞄准状态，枪身仍需从瞄准位置退回。
        aim = Math.max(ads, aim - ms / 110f);
        return ms / 1000f;
    }

    public float run() { return smooth(runPhase); }
    public float brace() { return smooth(bracePhase); }
    public float aim() { return aim; }

    private static float smooth(float x) { return x * x * (3 - 2 * x); }

    /** 中断时冻结当前关键帧并淡出，而不是倒播整段换弹或检视。 */
    public static final class Action {
        private long start;
        private long duration;
        private long end;

        public void start(long now, long durationMs) {
            start = now;
            duration = durationMs;
            end = start + duration;
        }

        public void clear() { duration = 0; }
        public boolean active(long now) { return duration > 0 && now >= start && now < end; }

        public void cancel(long now) {
            if (active(now)) end = now;
        }

        public float weight(long now) {
            if (active(now)) return 1f;
            if (duration == 0 || end == start + duration || now < end) return 0f;
            return smooth(Math.max(0f, 1f - (now - end) / 120f));
        }

        public float progress(long now) {
            return weight(now) > 0 ? (float) (Math.min(now, end) - start) / duration : 0f;
        }
    }
}
