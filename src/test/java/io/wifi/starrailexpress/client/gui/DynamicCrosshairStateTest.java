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
}
