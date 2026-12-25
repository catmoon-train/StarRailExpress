package org.agmas.noellesroles.client.motion.fx;

/** 每次绘制一份，限制的是装饰采样，不截断主刃、预警边界或受击位置。 */
public final class FxBudget {
    private int remaining;

    public FxBudget(int count) { remaining = Math.max(0, count); }

    public int take(int requested, double distance) {
        if (requested <= 0 || !(distance < 96)) return 0;
        int stride = distance > 48 ? 4 : distance > 24 ? 2 : 1;
        int n = Math.min(remaining, 1 + (requested - 1) / stride);
        remaining -= n;
        return n;
    }
}
