package org.agmas.noellesroles.client.motion;

/** 动作、特效和界面共用的单位曲线。只限制输入，保留回弹的超调。 */
public enum Ease {
    LINEAR, HOLD, SMOOTH, IN_CUBIC, OUT_CUBIC, IN_OUT_CUBIC, OUT_QUINT, OUT_BACK;

    public float apply(float t) {
        if (t >= 1) return 1;
        if (!(t > 0)) return 0;
        float u = 1 - t;
        return switch (this) {
            case LINEAR -> t;
            case HOLD -> 0;
            case SMOOTH -> t * t * (3 - 2 * t);
            case IN_CUBIC -> t * t * t;
            case OUT_CUBIC -> 1 - u * u * u;
            case IN_OUT_CUBIC -> t < .5f ? 4 * t * t * t : 1 - 4 * u * u * u;
            case OUT_QUINT -> 1 - u * u * u * u * u;
            case OUT_BACK -> 1 + u * u * (1.70158f - 2.70158f * u);
        };
    }

    public float between(float start, float end, float time) {
        if (start == end) return time >= end ? 1 : 0;
        return apply((time - start) / (end - start));
    }
}
