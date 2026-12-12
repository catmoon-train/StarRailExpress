package io.wifi.starrailexpress.client.cinematic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpectatorCameraDirectorTest {
    @Test
    void whipPanInterpolatesOnlyWithinMaxDistanceAndSnapsBeyond() {
        assertEquals(0.0f, SpectatorCameraDirector.computeWhipPanFactor(0L, 280L, 12.0), 1e-6f);
        float mid = SpectatorCameraDirector.computeWhipPanFactor(140L, 280L, 12.0);
        assertTrue(mid > 0.7f && mid < 1.0f, "Expected ease-out progress near 0.9, got " + mid);
        assertEquals(1.0f, SpectatorCameraDirector.computeWhipPanFactor(280L, 280L, 12.0), 1e-6f);

        assertEquals(1.0f, SpectatorCameraDirector.computeWhipPanFactor(
                10L, 280L, SpectatorCameraDirector.MAX_WHIP_PAN_DISTANCE + 0.1), 1e-6f);
    }

    @Test
    void axisDampingAndSprintFovConvergeCleanly() {
        double val = 0.0;
        for (int i = 0; i < 30; i++) {
            double next = SpectatorCameraDirector.dampAxis(val, 10.0, 18.0f, 0.016f);
            assertTrue(next >= val && next <= 10.0);
            val = next;
        }
        assertTrue(val > 9.9);

        float fov = 0.0f;
        for (int i = 0; i < 40; i++) {
            fov = SpectatorCameraDirector.computeSprintFovOffset(fov, true, 0.016f);
        }
        assertTrue(fov > 2.1f && fov <= 2.21f);

        for (int i = 0; i < 80; i++) {
            fov = SpectatorCameraDirector.computeSprintFovOffset(fov, false, 0.016f);
        }
        assertEquals(0.0f, fov, 0.02f);
    }
}
