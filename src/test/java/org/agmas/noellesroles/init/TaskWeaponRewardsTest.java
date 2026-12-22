package org.agmas.noellesroles.init;

import org.agmas.noellesroles.init.TaskWeaponRewards.Progress;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TaskWeaponRewardsTest {
    @Test
    void firstTaskWinBlocksBothLaterTriggers() {
        Progress progress = new Progress();
        assertTrue(progress.complete(() -> true));
        assertFalse(progress.complete(() -> fail("不应重复抽取")));
        assertFalse(progress.tick());
    }

    @Test
    void firstMissGuaranteesSecondTaskWithoutAnotherRoll() {
        Progress progress = new Progress();
        assertFalse(progress.complete(() -> false));
        assertTrue(progress.complete(() -> fail("保底不应抽取")));
        assertFalse(progress.complete(() -> true));
    }

    @Test
    void fallbackAtTwoMinutesWithZeroOrOneTaskAndNoDuplicateGrant() {
        for (boolean firstMiss : new boolean[]{false, true}) {
            Progress progress = new Progress();
            for (int tick = 1; tick < 2400; tick++) {
                if (firstMiss && tick == 1200) assertFalse(progress.complete(() -> false));
                assertFalse(progress.tick());
            }
            assertTrue(progress.tick());
            assertFalse(progress.complete(() -> fail("到时已领取")));
            assertFalse(progress.tick());
        }
    }

    @Test
    void taskOnFinalTickWinsOnlyOnce() {
        Progress progress = new Progress();
        for (int tick = 1; tick < 2400; tick++) assertFalse(progress.tick());
        assertTrue(progress.complete(() -> true));
        assertFalse(progress.tick());
    }
}
