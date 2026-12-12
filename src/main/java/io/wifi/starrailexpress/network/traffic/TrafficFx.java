package io.wifi.starrailexpress.network.traffic;

/** 高频持续粒子的频率门控：同时尊重调用方原本的 baseInterval 与配置频率除数。 */
public final class TrafficFx {

    private TrafficFx() {
    }

    public static boolean allowContinuousFx(long localCounter, int baseInterval) {
        if (pausedByBudget()) {
            return false;
        }
        int divisor = Math.max(1, TrafficOptimization.particleFrequencyDivisor());
        int effective = Math.max(1, baseInterval) * divisor;
        return Math.floorMod(localCounter, effective) == 0L;
    }

    public static boolean pausedByBudget() {
        return TrafficOptimization.guard().shouldDrop(TrafficPriority.P2_DECORATIVE);
    }
}
