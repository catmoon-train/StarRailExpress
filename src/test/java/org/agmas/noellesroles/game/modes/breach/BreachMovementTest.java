package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BreachMovementTest {
    private final BreachMovement motion = new BreachMovement();
    private static final Vec3 FORWARD = new Vec3(0, 0, 1);
    private static final double RUN = BreachMovement.BLADE_SPEED * Arsenal.Kind.RIFLE.movement;

    private double speed(Vec3 input, boolean crouch) {
        Vec3 step = Vec3.ZERO;
        for (int i=0; i<6; i++) step = motion.ground(step, input, 0, RUN, crouch);
        return step.horizontalDistance()*20;
    }

    @Test void diagonalDoesNotBypassStanceAndCrouchDoesNotDoubleSlow() {
        Vec3 diagonal = new Vec3(1,0,1);
        assertEquals(3.8, speed(diagonal, false), 1e-5);
        motion.stance(true, 1);
        assertEquals(1.976, speed(diagonal, false), 1e-5);
        assertEquals(1.596, speed(diagonal.scale(.3), true), 1e-5);
        motion.stance(false, .76);
        assertEquals(2.888, speed(FORWARD, false), 1e-5);
    }

    @Test void taggingRefreshesWithoutStackingAndCannotLeakBetweenRounds() {
        motion.tag(.65);
        motion.tag(.55);
        assertEquals(1.33, speed(FORWARD, false), 1e-5);
        for (int i=0;i<8;i++) motion.tick(true);
        assertEquals(3.8, speed(FORWARD, false), 1e-5);
        motion.tag(.7);
        motion.reset();
        assertEquals(3.8, speed(FORWARD, false), 1e-5);
    }

    @Test void strafeEasesInAndStopsWithoutResidualDrift() {
        Vec3 step = Vec3.ZERO;
        for (int i=0; i<6; i++) {
            Vec3 next = motion.ground(step, FORWARD, 90, RUN, false);
            assertTrue(next.x < step.x);
            step = next;
        }
        assertEquals(-RUN, step.x, 1e-6);
        Vec3 first = motion.ground(step, Vec3.ZERO, 90, RUN, false);
        Vec3 second = motion.ground(first, Vec3.ZERO, 90, RUN, false);
        assertTrue(first.x > step.x && first.x < second.x && second.x < 0);
        assertEquals(Vec3.ZERO, motion.ground(second, Vec3.ZERO, 90, RUN, false));
    }

    @Test void reverseBrakesButCornerBlendsAndStunStopsImmediately() {
        Vec3 run = FORWARD.scale(RUN);
        Vec3 turn = motion.ground(run, FORWARD, 90, RUN, false);
        assertTrue(turn.x < 0 && turn.z > 0 && turn.horizontalDistance() <= RUN);
        Vec3 brake = motion.ground(run, FORWARD, 180, RUN, false);
        assertTrue(brake.z > 0 && brake.z < RUN);
        assertEquals(Vec3.ZERO, motion.ground(brake, FORWARD, 180, RUN, false));
        assertTrue(motion.ground(Vec3.ZERO, FORWARD, 180, RUN, false).z < 0);
        motion.controls(1, true);
        assertEquals(Vec3.ZERO, motion.ground(run, FORWARD, 0, RUN, false));
    }
}
