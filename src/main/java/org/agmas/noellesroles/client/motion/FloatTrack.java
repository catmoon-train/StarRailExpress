package org.agmas.noellesroles.client.motion;

import java.util.Arrays;
import java.util.Objects;

/** 不可变标量轨道；关键帧用绝对时刻，单位由调用方决定。构建一次，正放、倒放和跳转均无游标。 */
public final class FloatTrack {
    private record Key(float at, float value, Ease ease) {}
    private final Key[] keys;

    public FloatTrack(float initial) {
        if (!Float.isFinite(initial)) throw new IllegalArgumentException("初始值必须为有限数");
        keys = new Key[]{new Key(0, initial, Ease.LINEAR)};
    }

    private FloatTrack(Key[] keys) { this.keys = keys; }

    public FloatTrack to(float at, float value, Ease ease) {
        if (!Float.isFinite(at) || at <= duration() || !Float.isFinite(value)) {
            throw new IllegalArgumentException("需要递增的时刻和有限的关键帧值");
        }
        Key[] next = Arrays.copyOf(keys, keys.length + 1);
        next[keys.length] = new Key(at, value, Objects.requireNonNull(ease));
        return new FloatTrack(next);
    }

    public float duration() { return keys[keys.length - 1].at; }

    public float sample(float time) {
        if (!(time > 0)) return keys[0].value;
        for (int i = 1; i < keys.length; i++) {
            Key b = keys[i];
            if (time >= b.at) continue;
            Key a = keys[i - 1];
            return a.value + (b.value - a.value) * b.ease.between(a.at, b.at, time);
        }
        return keys[keys.length - 1].value;
    }
}
