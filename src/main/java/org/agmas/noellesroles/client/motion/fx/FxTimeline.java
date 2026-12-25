package org.agmas.noellesroles.client.motion.fx;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/** 特效的寿命只在逻辑刻推进。满载先淘汰最低优先级中的最早实例。 */
public final class FxTimeline<T> implements Iterable<FxTimeline.Entry<T>> {
    public static final class Entry<T> {
        private final T value;
        private final int duration, priority;
        private int ticks;

        private Entry(T value, int duration, int priority) {
            this.value = value;
            this.duration = duration;
            this.priority = priority;
        }

        public T value() { return value; }
        public double age(double partial) { return ticks + Math.clamp(partial, 0, 1); }
        public double progress(double partial) { return age(partial) / duration; }
    }

    private final List<Entry<T>> live = new ArrayList<>();
    private final int limit;

    public FxTimeline(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("特效容量必须大于零");
        limit = capacity;
    }

    public void add(T value, int duration, int priority) {
        Objects.requireNonNull(value);
        if (duration <= 0) return;
        if (live.size() == limit) {
            int oldest = 0;
            for (int i = 1; i < limit; i++) if (live.get(i).priority < live.get(oldest).priority) oldest = i;
            if (live.get(oldest).priority > priority) return;
            live.remove(oldest);
        }
        live.add(new Entry<>(value, duration, priority));
    }

    public void tick() { live.removeIf(e -> ++e.ticks >= e.duration); }
    public void removeIf(Predicate<T> test) { live.removeIf(e -> test.test(e.value)); }
    public void clear() { live.clear(); }
    public int size() { return live.size(); }
    public boolean isEmpty() { return live.isEmpty(); }
    public Entry<T> get(int index) { return live.get(index); }
    @Override public Iterator<Entry<T>> iterator() { return live.iterator(); }
}
