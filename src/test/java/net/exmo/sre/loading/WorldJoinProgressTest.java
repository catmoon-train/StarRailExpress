package net.exmo.sre.loading;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldJoinProgressTest {
    @Test
    void antiVoidGuardHoldsBackdropUntilCenterChunkLoads() {
        assertTrue(WorldJoinProgressHud.computeChunkReadiness(25, 25, false) <= 0.18f);
        assertEquals(1.0f, WorldJoinProgressHud.computeChunkReadiness(25, 25, true), 1e-6f);

        assertEquals(1.0f, WorldJoinProgressHud.computeBackdropAlpha(0.18f, 500L, false), 1e-6f);
        assertEquals(0.0f, WorldJoinProgressHud.computeBackdropAlpha(0.88f, 500L, true), 1e-6f);

        float mid = WorldJoinProgressHud.computeBackdropAlpha(0.54f, 500L, true);
        assertTrue(mid > 0.35f && mid < 0.65f, "Expected smooth mid fade, got " + mid);
    }

    @Test
    void progressAdvancesMonotonicallyTowardTargetAndFinish() {
        float p = 0.05f;
        for (int i = 0; i < 20; i++) {
            float next = WorldJoinProgressHud.advanceProgress(p, 0.65f, 0.016f, false);
            assertTrue(next >= p && next <= 0.65f);
            p = next;
        }
        assertTrue(p > 0.50f);

        for (int i = 0; i < 60; i++) {
            p = WorldJoinProgressHud.advanceProgress(p, 0.65f, 0.016f, true);
        }
        assertEquals(1.0f, p, 1e-5f);
    }
}
