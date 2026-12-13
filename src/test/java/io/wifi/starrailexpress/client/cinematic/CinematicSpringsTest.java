package io.wifi.starrailexpress.client.cinematic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CinematicSpringsTest {
    private static final float EPS = 1e-6f;

    @Test
    void landingDipStartsAndEndsAtZeroAndDipsNegative() {
        assertEquals(0f, CinematicSprings.landingDip(-1L, 1.0f), EPS);
        assertEquals(0f, CinematicSprings.landingDip(0L, 1.0f), EPS);
        assertEquals(0f, CinematicSprings.landingDip(CinematicSprings.LANDING_DURATION_MS, 1.0f), EPS);
        assertEquals(0f, CinematicSprings.landingDip(500L, 1.0f), EPS);

        float peakDip = CinematicSprings.landingDip(75L, 1.0f);
        assertTrue(peakDip < -0.10f && peakDip >= -0.141f, "Expected dip near -0.14, got " + peakDip);
    }

    @Test
    void fovPunchReachesSignedPeakAndReturnsToZero() {
        assertEquals(0f, CinematicSprings.fovPunch(0L, 150L, -3.2f), EPS);
        assertEquals(0f, CinematicSprings.fovPunch(150L, 150L, -3.2f), EPS);

        float peak = CinematicSprings.fovPunch(33L, 150L, -3.2f);
        assertTrue(peak < -2.8f && peak >= -3.21f, "Expected FOV contraction peak near -3.2, got " + peak);

        float gunPeak = CinematicSprings.fovPunch(29L, 130L, 2.4f);
        assertTrue(gunPeak > 2.0f && gunPeak <= 2.41f, "Expected gun FOV expansion near +2.4, got " + gunPeak);
    }

    @Test
    void rollImpulseStartsEndsAtZeroAndRespectsSign() {
        assertEquals(0f, CinematicSprings.rollImpulse(0L, 160L, 1.8f), EPS);
        assertEquals(0f, CinematicSprings.rollImpulse(160L, 160L, 1.8f), EPS);

        float pos = CinematicSprings.rollImpulse(48L, 160L, 1.8f);
        float neg = CinematicSprings.rollImpulse(48L, 160L, -1.8f);
        assertTrue(pos > 1.4f && pos < 1.9f, "Expected positive roll peak near 1.8, got " + pos);
        assertEquals(-pos, neg, 1e-4f);
    }

    @Test
    void slashFlashAndCrimsonVignetteRespectBounds() {
        assertEquals(0f, CinematicSprings.slashFlashAlpha(0L), EPS);
        assertEquals(0f, CinematicSprings.slashFlashAlpha(CinematicSprings.SLASH_FLASH_DURATION_MS), EPS);
        assertTrue(CinematicSprings.slashFlashAlpha(18L) > 0.95f);

        assertEquals(0f, CinematicSprings.crimsonVignetteAlpha(0L, 580L), EPS);
        assertEquals(0f, CinematicSprings.crimsonVignetteAlpha(580L, 580L), EPS);
        assertTrue(CinematicSprings.crimsonVignetteAlpha(70L, 580L) > 0.9f);
    }

    @Test
    void finisherLetterboxAndHandPushHoldAndReleaseCleanly() {
        assertEquals(0f, CinematicSprings.finisherLetterboxRatio(0L, 1100L), EPS);
        assertEquals(0f, CinematicSprings.finisherLetterboxRatio(1100L, 1100L), EPS);
        assertEquals(0.078f, CinematicSprings.finisherLetterboxRatio(500L, 1100L), 1e-4f);

        assertEquals(0f, CinematicSprings.handInteractPush(0L), EPS);
        assertEquals(0f, CinematicSprings.handInteractPush(CinematicSprings.HAND_INTERACT_DURATION_MS), EPS);
        assertTrue(CinematicSprings.handInteractPush(95L) > 0.98f);
    }

    @Test
    void blackoutTripFlickerHasDoubleSurgeAndSettlesToZero() {
        assertEquals(1.0f, CinematicSprings.blackoutTripFlicker(-1L), EPS);
        assertEquals(0.0f, CinematicSprings.blackoutTripFlicker(CinematicSprings.BLACKOUT_TRIP_DURATION_MS), EPS);
        assertEquals(0.0f, CinematicSprings.blackoutTripFlicker(1500L), EPS);

        float firstDip = CinematicSprings.blackoutTripFlicker(88L);
        float surge = CinematicSprings.blackoutTripFlicker(180L);
        float secondDip = CinematicSprings.blackoutTripFlicker(295L);
        assertTrue(firstDip < 0.25f, "Expected first voltage dip < 0.25, got " + firstDip);
        assertTrue(surge > 0.95f, "Expected arc surge > 0.95, got " + surge);
        assertTrue(secondDip < 0.15f, "Expected second voltage drop < 0.15, got " + secondDip);
    }

    @Test
    void emergencyBeaconPulseStaysWithinSafeBounds() {
        for (long t = 0L; t <= 2400L; t += 45L) {
            float p0 = CinematicSprings.emergencyBeaconPulse(t, 0);
            float p1 = CinematicSprings.emergencyBeaconPulse(t, 1);
            assertTrue(p0 >= 0.14f && p0 <= 1.01f, "Pulse out of range: " + p0);
            assertTrue(p1 >= 0.14f && p1 <= 1.01f, "Staggered pulse out of range: " + p1);
        }
    }

    @Test
    void blackoutVisionDarkeningExemptsKillersAndSpectatorsExceptDuringPreview() {
        assertTrue(CinematicSprings.shouldExemptBlackoutVisionDarkening(true, false, false, 0));
        assertTrue(CinematicSprings.shouldExemptBlackoutVisionDarkening(false, true, false, 0));
        assertTrue(CinematicSprings.shouldExemptBlackoutVisionDarkening(false, false, true, 0));
        assertFalse(CinematicSprings.shouldExemptBlackoutVisionDarkening(false, false, false, 0));
        assertFalse(CinematicSprings.shouldExemptBlackoutVisionDarkening(true, true, true, 12));
    }

    @Test
    void landingParticlesRequireAtLeastSixBlocksFall() {
        assertFalse(CinematicSprings.shouldSpawnLandingParticles(0.0));
        assertFalse(CinematicSprings.shouldSpawnLandingParticles(1.25));
        assertFalse(CinematicSprings.shouldSpawnLandingParticles(5.99));
        assertFalse(CinematicSprings.shouldSpawnLandingParticles(Double.NaN));
        assertTrue(CinematicSprings.shouldSpawnLandingParticles(6.0));
        assertTrue(CinematicSprings.shouldSpawnLandingParticles(9.5));
    }
}
