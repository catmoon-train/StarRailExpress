package org.agmas.noellesroles.client.gunfx;

import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.breach.Arsenal;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GunPoseTransitionTest {
    private final GunPoseTransition pose = new GunPoseTransition();

    private void sprint() {
        for (long t = 0; t <= 200; t += 20) pose.update(t, true, false, false, 0);
        assertEquals(1f, pose.run());
    }

    @Test void sprintToWalkCanReverseWithoutSnappingOrDoubleStepping() {
        sprint();
        pose.update(240, false, false, false, 0);
        float mid = pose.run();
        assertTrue(mid > 0 && mid < 1);
        pose.update(240, true, false, false, 0);
        assertEquals(mid, pose.run());
        pose.update(260, true, false, false, 0);
        assertTrue(pose.run() > mid && pose.run() < 1);
        for (int t = 280; t <= 440; t += 20) pose.update(t, false, false, false, 0);
        assertEquals(0f, pose.run());
    }

    @Test void everyGunRaisesOnShotAndReturnsOnlyAfterFiringStops() {
        for (var gun : BiohazardGunSpec.values()) {
            pose.reset();
            sprint();
            pose.onShot(200, gun.fireIntervalTicks);
            pose.update(250, true, false, false, 0);
            assertEquals(.5f, pose.run(), .001f);
            for (int t = 300; t <= 550; t += 50) {
                pose.update(t, true, false, false, 0);
                assertEquals(0f, pose.run(), gun.name());
            }
            for (int t = 600; t <= 1100; t += 50) pose.update(t, true, false, false, 0);
            assertEquals(1f, pose.run(), gun.name());
        }
    }

    @Test void breachAutomaticBurstsNeverDipBetweenRounds() {
        for (var gun : Arsenal.values()) {
            if (!gun.automatic) continue;
            pose.reset();
            sprint();
            int interval = (int) Math.ceil(20 / gun.rate) * 50;
            for (int t = 200; t < 1800; t += 10) {
                if ((t - 200) % interval == 0) pose.onShot(t, gun.model().fireIntervalTicks);
                pose.update(t, true, false, false, 0);
                if (t >= 300) assertEquals(0f, pose.run(), gun.name());
            }
        }
    }

    @Test void crouchAndAimBlendOutWhenReloadStarts() {
        sprint();
        pose.update(250, false, true, false, 0);
        assertTrue(pose.run() > 0 && pose.brace() > 0);
        pose.update(300, false, true, false, 1);
        float brace = pose.brace();
        pose.update(330, true, true, true, 0);
        assertTrue(pose.brace() > 0 && pose.brace() < brace);
        assertTrue(pose.aim() > 0 && pose.aim() < 1);
        for (int t = 340; t <= 600; t += 10) pose.update(t, true, false, true, 0);
        assertEquals(0f, pose.run());
        assertEquals(0f, pose.aim());
    }

    @Test void interruptedActionsFadeFromFrozenFrameWithoutExtendingGameplay() {
        var action = new GunPoseTransition.Action();
        action.start(100, 1000);
        action.cancel(470);
        assertFalse(action.active(470));
        assertEquals(1f, action.weight(470));
        action.cancel(510);
        assertEquals(.37f, action.progress(530));
        assertEquals(.5f, action.weight(530));
        assertEquals(0f, action.weight(590));
        action.start(600, 1000);
        assertEquals(0f, action.weight(1600));
    }
}
