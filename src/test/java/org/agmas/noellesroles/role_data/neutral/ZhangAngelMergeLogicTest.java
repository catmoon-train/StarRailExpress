package org.agmas.noellesroles.role_data.neutral;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ZhangAngelMergeLogicTest {

    @Test
    void constantsMatchSpecification() {
        assertEquals(300, ZhangAngelRoleData.MERGE_DURATION_TICKS);
        assertEquals(30, ZhangAngelRoleData.MERGE_COOLDOWN_SECONDS);
        assertEquals(4, ZhangAngelRoleData.MANUAL_TOGGLE_INTERVAL_TICKS);
        assertEquals(10, ZhangAngelRoleData.MANUAL_TOGGLES_PER_CHARGE);
    }

    @Test
    void manualToggleRespectsPointTwoSecondCooldown() {
        assertTrue(ZhangAngelRoleData.canToggleNow(100L, 0L));
        assertFalse(ZhangAngelRoleData.canToggleNow(100L, 100L));
        assertFalse(ZhangAngelRoleData.canToggleNow(103L, 100L));
        assertTrue(ZhangAngelRoleData.canToggleNow(104L, 100L));
        assertTrue(ZhangAngelRoleData.canToggleNow(120L, 100L));
    }

    @Test
    void manualTogglesGrantOneChargeEveryTenPressesWithoutOverflow() {
        int swallows = 0;
        int toggles = 0;

        for (int i = 1; i <= 9; i++) {
            int[] next = ZhangAngelRoleData.applyManualToggleCharge(
                    swallows, toggles,
                    ZhangAngelRoleData.SWALLOW_NEEDED,
                    ZhangAngelRoleData.MANUAL_TOGGLES_PER_CHARGE);
            swallows = next[0];
            toggles = next[1];
            assertEquals(0, swallows);
            assertEquals(i, toggles);
        }

        int[] tenth = ZhangAngelRoleData.applyManualToggleCharge(
                swallows, toggles,
                ZhangAngelRoleData.SWALLOW_NEEDED,
                ZhangAngelRoleData.MANUAL_TOGGLES_PER_CHARGE);
        assertEquals(1, tenth[0]);
        assertEquals(0, tenth[1]);

        int[] capped = ZhangAngelRoleData.applyManualToggleCharge(
                ZhangAngelRoleData.SWALLOW_NEEDED, 4,
                ZhangAngelRoleData.SWALLOW_NEEDED,
                ZhangAngelRoleData.MANUAL_TOGGLES_PER_CHARGE);
        assertEquals(ZhangAngelRoleData.SWALLOW_NEEDED, capped[0]);
        assertEquals(4, capped[1]);
    }
}
