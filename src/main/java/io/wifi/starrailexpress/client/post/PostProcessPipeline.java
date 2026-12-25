package io.wifi.starrailexpress.client.post;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/** 纯优先级调度与异常熔断内核，脱离 GL 依赖以支持直接单元测试。 */
final class PostProcessPipeline {
    private final Map<PostProcessStage, List<Entry>> entriesByStage = new EnumMap<>(PostProcessStage.class);
    private final AtomicInteger sequence = new AtomicInteger();

    PostProcessPipeline() {
        for (PostProcessStage stage : PostProcessStage.values()) {
            entriesByStage.put(stage, new ArrayList<>());
        }
    }

    synchronized void register(PostProcessStage stage, int priority, ResourceLocation id, EffectRunner runner) {
        List<Entry> list = new ArrayList<>(entriesByStage.get(stage));
        list.removeIf(e -> e.id.equals(id));
        list.add(new Entry(priority, sequence.getAndIncrement(), id, runner));
        list.sort(Comparator.comparingInt((Entry e) -> e.priority).thenComparingInt(e -> e.order));
        entriesByStage.put(stage, List.copyOf(list));
    }

    boolean dispatch(PostProcessStage stage, EffectInvocation invocation, BiConsumer<ResourceLocation, Throwable> onFailure) {
        List<Entry> snapshot;
        synchronized (this) {
            snapshot = entriesByStage.get(stage);
        }
        boolean ranAny = false;
        for (Entry entry : snapshot) {
            if (entry.failed) {
                continue;
            }
            try {
                ranAny |= invocation.run(entry.runner);
            } catch (Throwable error) {
                entry.failed = true;
                if (onFailure != null) {
                    onFailure.accept(entry.id, error);
                }
            }
        }
        return ranAny;
    }

    synchronized void resetFailures() {
        for (List<Entry> list : entriesByStage.values()) {
            for (Entry entry : list) {
                entry.failed = false;
            }
        }
    }

    synchronized List<ResourceLocation> orderedIds(PostProcessStage stage) {
        List<Entry> list = entriesByStage.get(stage);
        List<ResourceLocation> ids = new ArrayList<>(list.size());
        for (Entry e : list) {
            ids.add(e.id);
        }
        return ids;
    }

    @FunctionalInterface
    interface EffectRunner {
        boolean run() throws Exception;
    }

    @FunctionalInterface
    interface EffectInvocation {
        boolean run(EffectRunner runner) throws Exception;
    }

    private static final class Entry {
        final int priority;
        final int order;
        final ResourceLocation id;
        final EffectRunner runner;
        volatile boolean failed;

        Entry(int priority, int order, ResourceLocation id, EffectRunner runner) {
            this.priority = priority;
            this.order = order;
            this.id = id;
            this.runner = runner;
        }
    }
}
