package io.wifi.starrailexpress.jiangnan.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class QingxiRedSunGateTest {
    @Test
    void onlyAnAvailableEffectOverridesTheMapPreset() {
        assertFalse(QingxiRedSunGate.requested(false, false));
        assertFalse(QingxiRedSunGate.requested(false, true));
        assertFalse(QingxiRedSunGate.requested(true, false));
        assertTrue(QingxiRedSunGate.requested(true, true));
    }

    @Test
    void anUnobstructedEffectCanRender() {
        assertTrue(QingxiRedSunGate.permits(false, false));
    }

    @Test
    void blackoutAlwaysWins() {
        assertFalse(QingxiRedSunGate.permits(true, false));
        assertFalse(QingxiRedSunGate.permits(true, true));
    }

    @Test
    void competingFilterSuppressesRendering() {
        assertFalse(QingxiRedSunGate.permits(false, true));
    }
}
