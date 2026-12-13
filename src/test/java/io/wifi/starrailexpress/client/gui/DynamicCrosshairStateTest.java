package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.client.gui.DynamicCrosshairState.TargetKind;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DynamicCrosshairStateTest {
    @Test
    void dampedExpansionAndSprintAlphaRespondSmoothly() {
        DynamicCrosshairState state = new DynamicCrosshairState();
        long now = 1_000_000_000L;

        for (int i = 0; i < 20; i++) {
            now += 16_000_000L;
            state.update(0.016f, TargetKind.INTERACTABLE, true, now);
        }
        assertTrue(state.getExpand() > 0.85f && state.getExpand() <= 1.05f,
                "Expected damped interact expand near 1.0, got " + state.getExpand());
        assertTrue(state.getTargetWeight() > 0.90f);
        assertTrue(state.getSprintAlphaFactor() < 0.60f);

        for (int i = 0; i < 40; i++) {
            now += 16_000_000L;
            state.update(0.016f, TargetKind.NONE, false, now);
        }
        assertTrue(state.getExpand() < 0.05f);
        assertTrue(state.getSprintAlphaFactor() > 0.95f);
    }

    @Test
    void hitmarkerAndKillConfirmFollowExactDecayWindows() {
        DynamicCrosshairState state = new DynamicCrosshairState();
        long t0 = 5_000_000_000L;
        state.triggerHit(false, t0);
        state.update(0.016f, TargetKind.COMBAT, false, t0 + 30_000_000L);
        assertTrue(state.getHitFlash() > 0.3f);
        assertEquals(0.0f, state.getKillFlash(), 1e-6f);

        state.update(0.016f, TargetKind.COMBAT, false, t0 + 90_000_000L);
        assertEquals(0.0f, state.getHitFlash(), 1e-6f);
        assertFalse(state.isHitActive());

        long t1 = 10_000_000_000L;
        state.triggerHit(true, t1);
        state.update(0.016f, TargetKind.NONE, false, t1 + 100_000_000L);
        assertEquals(0.0f, state.getHitFlash(), 1e-6f);
        assertTrue(state.getKillFlash() > 0.05f && state.isHitActive());

        state.update(0.016f, TargetKind.NONE, false, t1 + 150_000_000L);
        assertFalse(state.isHitActive());

        state.triggerHit(true, t1 + 200_000_000L);
        state.reset();
        assertEquals(0.0f, state.getExpand(), 1e-6f);
        assertEquals(1.0f, state.getSprintAlphaFactor(), 1e-6f);
        assertFalse(state.isHitActive());
    }

    @Test
    void lowFpsAndFrameSpikesNeverOscillateOrProduceNaN() {
        float[] dts = { 0.05f, 0.04f, 1.0f / 30.0f };
        for (float dt : dts) {
            DynamicCrosshairState state = new DynamicCrosshairState();
            long now = 1_000_000_000L;
            float prev = 0.0f;
            for (int i = 0; i < 500; i++) {
                now += Math.round(dt * 1_000_000_000.0f);
                state.update(dt, TargetKind.INTERACTABLE, false, now);
                float cur = state.getExpand();
                assertTrue(Float.isFinite(cur), "Expand became non-finite at dt=" + dt + " frame=" + i);
                assertTrue(cur >= prev - 1e-5f,
                        "Expand oscillated backward at dt=" + dt + " frame=" + i + ": " + prev + " -> " + cur);
                assertTrue(cur <= 1.001f, "Expand overshot at dt=" + dt + " frame=" + i + ": " + cur);
                prev = cur;
            }
            assertEquals(1.0f, state.getExpand(), 0.01f);
        }

        DynamicCrosshairState jitterState = new DynamicCrosshairState();
        long now = 2_000_000_000L;
        for (int i = 0; i < 200; i++) {
            float dt = (i % 3 == 0) ? 0.05f : 0.016f;
            now += Math.round(dt * 1_000_000_000.0f);
            jitterState.update(dt, TargetKind.INTERACTABLE, (i % 5 == 0), now);
            assertTrue(Float.isFinite(jitterState.getExpand()));
            assertTrue(Float.isFinite(jitterState.getTargetWeight()));
            assertTrue(Float.isFinite(jitterState.getSprintAlphaFactor()));
        }
        assertEquals(1.0f, jitterState.getExpand(), 0.01f);
    }
}
