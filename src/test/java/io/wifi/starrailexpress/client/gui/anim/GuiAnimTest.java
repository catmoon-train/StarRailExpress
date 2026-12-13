package io.wifi.starrailexpress.client.gui.anim;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuiAnimTest {

    @BeforeEach
    void setUp() {
        GuiAnim.resetForTest();
    }

    @AfterEach
    void tearDown() {
        GuiAnim.resetForTest();
    }

    @Test
    void frameDeltaSecondsIsSharedAcrossWidgetsInSameFrame() {
        long t0 = 1_000_000_000L;
        GuiAnim.beginFrame(t0);
        assertEquals(0.016f, GuiAnim.frameDeltaSeconds(), 1e-6f);

        long frameIntervalNanos = 8_333_333L;
        GuiAnim.beginFrame(t0 + frameIntervalNanos);
        float expectedDt = frameIntervalNanos / 1_000_000_000f;

        float firstProgress = GuiAnim.toggle(0f, true, 12f, GuiAnim.frameDeltaSeconds());
        float lastProgress = firstProgress;
        for (int i = 1; i < 25; i++) {
            assertEquals(expectedDt, GuiAnim.frameDeltaSeconds(), 1e-6f);
            assertEquals(expectedDt, GuiAnim.currentDelta(), 1e-6f);
            lastProgress = GuiAnim.toggle(0f, true, 12f, GuiAnim.frameDeltaSeconds());
        }

        assertEquals(firstProgress, lastProgress, 1e-6f);
        assertTrue(lastProgress > 0.05f, "同帧后续按钮应获得一致且明显的悬停动画增量");
    }

    @Test
    void beginFrameClampsLargeAndNegativeDeltas() {
        long t0 = 5_000_000_000L;
        GuiAnim.beginFrame(t0);

        GuiAnim.beginFrame(t0 + 500_000_000L);
        assertEquals(0.05f, GuiAnim.frameDeltaSeconds(), 1e-6f);

        GuiAnim.beginFrame(t0 + 400_000_000L);
        assertEquals(0f, GuiAnim.frameDeltaSeconds(), 1e-6f);
    }

    @Test
    void fallbackWithoutBeginFrameRemainsBounded() {
        float first = GuiAnim.frameDeltaSeconds();
        float second = GuiAnim.frameDeltaSeconds();

        assertTrue(first >= 0f && first <= 0.05f);
        assertTrue(second >= 0f && second <= 0.05f);
    }
}
