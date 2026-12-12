package io.wifi.starrailexpress.cca;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SREWorldBlackoutComponentTest {
    @Test
    void computeAverageTicksHandlesEmptyZeroAndExactValues() {
        assertEquals(0, SREWorldBlackoutComponent.BlackoutTimeMath.computeAverageTicks(0L, 0));
        assertEquals(0, SREWorldBlackoutComponent.BlackoutTimeMath.computeAverageTicks(500L, -1));
        assertEquals(200, SREWorldBlackoutComponent.BlackoutTimeMath.computeAverageTicks(600L, 3));
    }

    @Test
    void computeAverageTicksRoundsAndAvoidsIntOverflow() {
        assertEquals(3, SREWorldBlackoutComponent.BlackoutTimeMath.computeAverageTicks(5L, 2));
        assertEquals(3, SREWorldBlackoutComponent.BlackoutTimeMath.computeAverageTicks(8L, 3));
        assertEquals(4, SREWorldBlackoutComponent.BlackoutTimeMath.computeAverageTicks(11L, 3));
        assertEquals(Integer.MAX_VALUE,
                SREWorldBlackoutComponent.BlackoutTimeMath.computeAverageTicks((long) Integer.MAX_VALUE * 4L, 4));
    }
}
