package io.wifi.starrailexpress.network.traffic;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class TrafficOptimizationCoreTest {

    @AfterEach
    void cleanup() {
        TrafficOptimization.resetForTest();
    }

    @Test
    void disabledMasterSwitchRestoresPreOptimizationDefaultsAndDisablesMetering() {
        TrafficOptimization.applySnapshot(
                false,
                16, 16, 8,
                20, 20, 20,
                20, 20, 30,
                6, 6, 1000,
                32, 60, 1, 4);

        assertFalse(TrafficOptimization.enabled());
        assertFalse(TrafficOptimization.isMeteringActive());
        assertEquals(64, TrafficOptimization.broadcastRange());
        assertEquals(64, TrafficOptimization.particleRange());
        assertEquals(0, TrafficOptimization.particleSendRange());
        assertEquals(0, TrafficOptimization.actionBarIntervalTicks());
        assertEquals(0, TrafficOptimization.titleIntervalTicks());
        assertEquals(0, TrafficOptimization.subtitleIntervalTicks());
        assertEquals(0, TrafficOptimization.ccaSyncIntervalTicks());
        assertEquals(0, TrafficOptimization.statsSyncIntervalTicks());
        assertEquals(512, TrafficOptimization.chunkPreviewLimit());
        assertEquals(2, TrafficOptimization.settlementFragmentsPerTick());
        assertEquals(1, TrafficOptimization.particleFrequencyDivisor());
        assertFalse(TrafficOptimization.guard().shouldDrop(TrafficPriority.P2_DECORATIVE));
    }

    @Test
    void trafficFxRespectsBaseIntervalEvenWhenDivisorIsOne() {
        TrafficOptimization.resetForTest();
        // divisor = 1, baseInterval = 2：只在偶数 tick 放行（不再因 divisor <= 1 而每 tick 放行）
        assertTrue(TrafficFx.allowContinuousFx(0L, 2));
        assertFalse(TrafficFx.allowContinuousFx(1L, 2));
        assertTrue(TrafficFx.allowContinuousFx(2L, 2));

        // 开启优化且 divisor = 3, baseInterval = 2：每 6 tick 放行一次
        TrafficOptimization.applySnapshot(true, 64, 64, 0, 0, 0, 0, 0, 0, 10, 0, 0, 0, 128, 10, 2, 3);
        assertTrue(TrafficFx.allowContinuousFx(0L, 2));
        assertFalse(TrafficFx.allowContinuousFx(2L, 2));
        assertFalse(TrafficFx.allowContinuousFx(4L, 2));
        assertTrue(TrafficFx.allowContinuousFx(6L, 2));
    }

    @Test
    void outboundMeterTracksSlidingWindowAndBudgetGuardOnlyDropsDecorative() {
        AtomicLong clock = new AtomicLong(100L);
        var meter = new OutboundTrafficMeter(clock::get);

        // 5 秒窗口内记录 500_000 bytes => 500_000 * 8 / 5000 = 800 Kbps
        meter.record(500_000L, 10);
        assertEquals(800L, meter.currentKbps());
        assertEquals(10L, meter.currentPackets());

        // 前进 5 秒，旧桶移出 5 秒窗口
        clock.set(105L);
        assertEquals(0L, meter.currentKbps());
        assertEquals(0L, meter.currentPackets());

        // 验证预算守护：仅对 P2_DECORATIVE 生效，P0/P1 永不丢弃
        TrafficOptimization.applySnapshot(true, 64, 64, 0, 0, 0, 0, 0, 0, 10, 0, 0, 500, 128, 10, 2, 1);
        assertTrue(TrafficOptimization.isMeteringActive());
        TrafficOptimization.meter().record(400_000L, 1); // 400_000 * 8 / 5000 = 640 Kbps >= 500 Kbps
        var guard = TrafficOptimization.guard();
        assertTrue(guard.overBudget());
        assertFalse(guard.shouldDrop(TrafficPriority.P0_GAMEPLAY));
        assertFalse(guard.shouldDrop(TrafficPriority.P1_INFORMATION));
        assertTrue(guard.shouldDrop(TrafficPriority.P2_DECORATIVE));
    }
}
