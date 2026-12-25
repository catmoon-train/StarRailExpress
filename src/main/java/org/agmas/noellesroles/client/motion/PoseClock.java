package org.agmas.noellesroles.client.motion;

/** 两刻一个快照。短间隔补帧，断流停在预测上限；切实体、重放或切招立即重置。 */
public final class PoseClock {
    private int actor, action, lastAge, stamp;
    private float sampled;
    private boolean active;

    public void reset() { active = false; }

    public float sample(int id, int kind, int age, int tick, float partial) {
        if (!active || actor != id || action != kind || lastAge > age || tick < stamp) {
            active = true;
            actor = id;
            action = kind;
            sampled = age;
            stamp = tick;
        } else if (age != lastAge) {
            stamp = tick;
        }
        lastAge = age;
        sampled = Math.max(sampled, age + Math.min(2, tick - stamp + Math.clamp(partial, 0f, 1f)));
        return sampled;
    }
}
