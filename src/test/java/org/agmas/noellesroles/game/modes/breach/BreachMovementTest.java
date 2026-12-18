package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BreachMovementTest {
    private final BreachMovement motion = new BreachMovement();
    private static final Vec3 FORWARD = new Vec3(0,0,1);

    private double speed(Vec3 input, boolean crouch) {
        Vec3 step = Vec3.ZERO;
        for (int i=0; i<4; i++) step = motion.ground(step, input, 0, .27, crouch);
        return step.horizontalDistance()*20;
    }

    @Test void diagonalDoesNotBypassStanceAndCrouchDoesNotDoubleSlow() {
        Vec3 diagonal = new Vec3(1,0,1);
        assertEquals(5.4, speed(diagonal, false), 1e-5);
        motion.stance(true, 1);
        assertEquals(2.808, speed(diagonal, false), 1e-5);
        assertEquals(2.268, speed(diagonal.scale(.3), true), 1e-5);
        motion.stance(false, .76);
        assertEquals(4.104, speed(FORWARD, false), 1e-5);
    }

    @Test void taggingRefreshesWithoutStackingAndCannotLeakBetweenRounds() {
        motion.tag(.65);
        motion.tag(.55);
        assertEquals(1.89, speed(FORWARD, false), 1e-5);
        for (int i=0;i<8;i++) motion.tick(true);
        assertEquals(5.4, speed(FORWARD, false), 1e-5);
        motion.tag(.7);
        motion.reset();
        assertEquals(5.4, speed(FORWARD, false), 1e-5);
    }

    @Test void rifleStrafesAtFullSpeedAndStopsWithinTwoTicks() {
        Vec3 step = Vec3.ZERO;
        for (int i=0; i<3; i++) step = motion.ground(step, FORWARD, 90, .27, false);
        assertEquals(-.27, step.x, 1e-5);
        Vec3 release = motion.ground(step, Vec3.ZERO, 90, .27, false);
        Vec3 reverse = motion.ground(step, FORWARD, -90, .27, false);
        assertTrue(release.horizontalDistance() < .1);
        assertEquals(0, motion.ground(release, Vec3.ZERO, 90, .27, false).horizontalDistance(), 1e-7);
        assertTrue(reverse.horizontalDistance() < .05);
        assertTrue(motion.ground(reverse, FORWARD, -90, .27, false).x > 0);
    }
}
