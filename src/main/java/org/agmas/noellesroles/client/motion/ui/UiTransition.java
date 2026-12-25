package org.agmas.noellesroles.client.motion.ui;

import org.agmas.noellesroles.client.motion.Ease;

/** 可中断的双向过渡。反转时保留线性相位，沿原曲线折返，即使有回弹也不跳帧。 */
public final class UiTransition {
    private final float enter, exit;
    private final Ease ease;
    private boolean active;
    private float anchor, changedAt;

    public UiTransition(float enter, float exit, Ease ease) {
        if (!(enter > 0 && exit > 0 && Float.isFinite(enter) && Float.isFinite(exit))) {
            throw new IllegalArgumentException("过渡时长必须为有限正数");
        }
        this.enter = enter;
        this.exit = exit;
        this.ease = ease;
    }

    /** 传入单调时刻及当前目标状态；减动时直接到达端点。 */
    public float sample(float time, boolean target, boolean reduced) {
        float elapsed = Math.max(0, time - changedAt);
        float phase = Math.clamp(anchor + (active ? elapsed / enter : -elapsed / exit), 0f, 1f);
        if (active != target || reduced) {
            active = target;
            changedAt = time;
            if (reduced) phase = active ? 1 : 0;
            anchor = phase;
        }
        return ease.apply(phase);
    }
}
