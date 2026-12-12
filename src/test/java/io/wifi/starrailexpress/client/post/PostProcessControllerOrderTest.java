package io.wifi.starrailexpress.client.post;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PostProcessControllerOrderTest {
    @Test
    void ordersByStageAndPriorityAndReplacesDuplicateIds() {
        PostProcessPipeline pipeline = new PostProcessPipeline();
        List<String> executed = new ArrayList<>();

        ResourceLocation first = ResourceLocation.fromNamespaceAndPath("test", "b");
        ResourceLocation second = ResourceLocation.fromNamespaceAndPath("test", "a");
        ResourceLocation worldPass = ResourceLocation.fromNamespaceAndPath("test", "world");

        pipeline.register(PostProcessStage.AFTER_LEVEL, 300, first, () -> {
            executed.add("old");
            return true;
        });
        pipeline.register(PostProcessStage.AFTER_LEVEL, 100, second, () -> {
            executed.add("a");
            return true;
        });
        pipeline.register(PostProcessStage.AFTER_LEVEL, 200, first, () -> {
            executed.add("b_replaced");
            return true;
        });
        pipeline.register(PostProcessStage.WORLD_DEPTH, 50, worldPass, () -> {
            executed.add("world");
            return true;
        });

        assertEquals(List.of(second, first), pipeline.orderedIds(PostProcessStage.AFTER_LEVEL));
        assertTrue(pipeline.dispatch(PostProcessStage.AFTER_LEVEL, PostProcessPipeline.EffectRunner::run, null));
        assertEquals(List.of("a", "b_replaced"), executed);

        executed.clear();
        assertTrue(pipeline.dispatch(PostProcessStage.WORLD_DEPTH, PostProcessPipeline.EffectRunner::run, null));
        assertEquals(List.of("world"), executed);
    }

    @Test
    void circuitBreakerIsolatesFailingEffectUntilReloadReset() {
        PostProcessPipeline pipeline = new PostProcessPipeline();
        List<String> executed = new ArrayList<>();
        List<ResourceLocation> failures = new ArrayList<>();

        ResourceLocation brokenId = ResourceLocation.fromNamespaceAndPath("test", "broken");
        ResourceLocation healthyId = ResourceLocation.fromNamespaceAndPath("test", "healthy");

        pipeline.register(PostProcessStage.AFTER_LEVEL, 100, brokenId, () -> {
            throw new IllegalStateException("boom");
        });
        pipeline.register(PostProcessStage.AFTER_LEVEL, 200, healthyId, () -> {
            executed.add("healthy");
            return true;
        });

        assertTrue(pipeline.dispatch(PostProcessStage.AFTER_LEVEL, PostProcessPipeline.EffectRunner::run,
                (id, err) -> failures.add(id)));
        assertEquals(List.of(brokenId), failures);
        assertEquals(List.of("healthy"), executed);

        executed.clear();
        failures.clear();
        // 第二帧应直接跳过已熔断的条目，不再重复触发异常回调
        assertTrue(pipeline.dispatch(PostProcessStage.AFTER_LEVEL, PostProcessPipeline.EffectRunner::run,
                (id, err) -> failures.add(id)));
        assertTrue(failures.isEmpty());
        assertEquals(List.of("healthy"), executed);

        pipeline.resetFailures();
        assertTrue(pipeline.dispatch(PostProcessStage.AFTER_LEVEL, PostProcessPipeline.EffectRunner::run,
                (id, err) -> failures.add(id)));
        assertEquals(List.of(brokenId), failures);
    }

    @Test
    void emptyStageReturnsFalse() {
        PostProcessPipeline pipeline = new PostProcessPipeline();
        assertFalse(pipeline.dispatch(PostProcessStage.WORLD_DEPTH, PostProcessPipeline.EffectRunner::run, null));
    }
}
