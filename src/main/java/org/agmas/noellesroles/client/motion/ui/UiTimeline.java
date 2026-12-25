package org.agmas.noellesroles.client.motion.ui;

import io.wifi.starrailexpress.client.ui.SRETheme;
import org.agmas.noellesroles.client.motion.FloatTrack;

import java.util.function.IntConsumer;

/** 一次编排、任意跳转。轨道只给表现属性赋值，不在采样回调里触发游戏事件。 */
public final class UiTimeline {
    @FunctionalInterface
    public interface Channel { void set(float value); }

    private final float duration;
    private final Channel sampler;

    private UiTimeline(float duration, Channel sampler) {
        this.duration = duration;
        this.sampler = sampler;
    }

    public static UiTimeline track(FloatTrack track, Channel output) {
        return new UiTimeline(track.duration(), time -> output.set(track.sample(time)));
    }

    /** 用标量权重驱动 ARGB 四个通道，回弹超调也不会串色。 */
    public static UiTimeline color(FloatTrack weight, int from, int to, IntConsumer output) {
        return track(weight, t -> output.accept(SRETheme.blendColors(from, to, Math.clamp(t, 0f, 1f))));
    }

    public static UiTimeline sequence(UiTimeline... clips) { return group(clips, true, 0); }
    public static UiTimeline parallel(UiTimeline... clips) { return stagger(0, clips); }

    /** 后一轨比前一轨晚 gap 开始，可重叠。 */
    public static UiTimeline stagger(float gap, UiTimeline... clips) {
        if (gap < 0 || !Float.isFinite(gap)) throw new IllegalArgumentException("错峰间隔须为非负有限数");
        return group(clips, false, gap);
    }

    private static UiTimeline group(UiTimeline[] source, boolean serial, float gap) {
        var clips = source.clone();
        float[] starts = new float[clips.length];
        float end = 0;
        for (int i = 0; i < clips.length; i++) {
            starts[i] = serial ? end : i * gap;
            end = Math.max(end, starts[i] + clips[i].duration);
        }
        return new UiTimeline(end, time -> {
            // 先倒序复位未来轨道，避免循环残留；同一属性由已开始的最后一轨决定。
            int count = clips.length;
            while (count > 0 && starts[count - 1] > time) clips[--count].sample(0);
            for (int i = 0; i < count; i++) clips[i].sample(time - starts[i]);
        });
    }

    public float duration() { return duration; }
    public void sample(float time) { sampler.set(Math.clamp(time, 0f, duration)); }
    public void loop(float time) { sample(duration > 0 ? time % duration : 0); }
}
