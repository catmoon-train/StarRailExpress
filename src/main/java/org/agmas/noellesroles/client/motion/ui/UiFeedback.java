package org.agmas.noellesroles.client.motion.ui;

import io.wifi.starrailexpress.client.ui.SRETheme;
import org.agmas.noellesroles.client.motion.Ease;
import org.agmas.noellesroles.client.motion.FloatTrack;

/** 每个控件独立持有；键盘和鼠标可以共用 hit，按住拖出时仍可保持按下态。 */
public final class UiFeedback {
    public record State(float hover, float press, float hit) {
        public float emphasis() { return Math.max(Math.max(hover, press), hit); }
        public int tint(int normal, int highlighted) {
            return SRETheme.blendColors(normal, highlighted, emphasis());
        }
    }

    private static final FloatTrack HIT = new FloatTrack(1).to(.20f, 0, Ease.SMOOTH);
    private final UiTransition hover = new UiTransition(.12f, .16f, Ease.SMOOTH);
    private final UiTransition press = new UiTransition(.06f, .1f, Ease.OUT_CUBIC);
    private float hitAt = Float.NEGATIVE_INFINITY;
    private boolean pending;

    public void hit() { pending = true; }

    public State sample(float seconds, boolean hovered, boolean held, boolean reduced) {
        if (pending) hitAt = seconds;
        pending = false;
        if (reduced) hitAt = Float.NEGATIVE_INFINITY;
        return new State(hover.sample(seconds, hovered, reduced), press.sample(seconds, held, reduced),
                HIT.sample(seconds - hitAt));
    }
}
