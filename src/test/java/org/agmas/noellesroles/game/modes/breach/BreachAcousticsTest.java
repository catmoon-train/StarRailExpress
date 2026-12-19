package org.agmas.noellesroles.game.modes.breach;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.agmas.noellesroles.game.modes.breach.BreachAcoustics.Contact.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class BreachAcousticsTest {
    private final BreachAcoustics feet = new BreachAcoustics();
    private static final double RUN = .27;

    @BeforeEach void spawn() { move(0); }

    private BreachAcoustics.Contact move(double travel) {
        return feet.sample(travel, travel, RUN, 64, true, false);
    }

    @Test void countsGroundDistanceAndKeepsTheRemainderAcrossSteps() {
        int steps = 0;
        for (int i = 0; i < 50; i++) if (move(RUN) == STEP) steps++;
        assertEquals(8, steps);
        for (int i = 0; i < 30; i++) assertEquals(NONE, move(0));
        for (int i = 0; i < 6; i++) assertEquals(NONE, move(RUN));
        assertEquals(STEP, move(RUN));
    }

    @Test void bladeAndRifleUseRealDistanceWithoutRevealingSilentMovement() {
        for (double speed : new double[]{4.75 / 20, 3.8 / 20}) {
            feet.reset();
            spawn();
            int steps = 0;
            for (int i = 0; i < 80; i++) {
                if (feet.sample(speed, speed, speed, 64, true, false) == STEP) steps++;
            }
            assertEquals(speed > .2 ? 11 : 9, steps);
            double quiet = speed * BreachMovement.WALK;
            for (int i = 0; i < 40; i++) {
                assertEquals(NONE, feet.sample(quiet * 2, quiet, speed, 64, true, false));
            }
            assertEquals(NONE, feet.sample(speed, speed, speed, 64, true, true));
        }
    }

    @Test void noLeakOnCrouchWalkOrBatchedSilentMoves() {
        for (int i = 0; i < 6; i++) move(RUN);
        assertEquals(NONE, move(.55*RUN));
        for (int i = 0; i < 40; i++) {
            double walk = RUN*BreachMovement.WALK;
            assertEquals(NONE, feet.sample(walk*3, walk, RUN, 64, true, false));
            assertEquals(NONE, feet.sample(RUN, RUN, RUN, 64, true, true));
        }
        assertEquals(NONE, move(RUN));
    }

    @Test void landingIsOneContactEvenWithoutHorizontalMovement() {
        for (double y : new double[]{64.4, 65, 65.2, 64.8, 64.3})
            assertEquals(NONE, feet.sample(0, 0, RUN, y, false, false));
        assertEquals(LAND, move(0));
        assertEquals(NONE, move(0));
        for (double y : new double[]{64.2, 64.5, 64.3})
            assertEquals(NONE, feet.sample(RUN, RUN, RUN, y, false, false));
        assertEquals(NONE, move(RUN));
    }

    @Test void silentApproachAndCrouchedLandingStaySilent() {
        move(RUN*BreachMovement.WALK);
        for (int i = 0; i < 5; i++) feet.sample(.12, .12, RUN, 65, false, false);
        assertEquals(NONE, move(.12));
        move(RUN);
        for (int i = 0; i < 5; i++) feet.sample(RUN, RUN, RUN, 65, false, false);
        assertEquals(NONE, feet.sample(RUN, RUN, RUN, 64, true, true));
        assertEquals(NONE, move(0));
    }

    @Test void teleportsAndResetDiscardPendingTravelAndAirTime() {
        for (int i = 0; i < 6; i++) move(RUN);
        assertEquals(NONE, move(16));
        assertEquals(NONE, move(RUN));
        for (int i = 0; i < 5; i++) feet.sample(0, 0, RUN, 65, false, false);
        assertEquals(NONE, feet.sample(0, 0, RUN, 42, true, false));
        feet.reset();
        assertEquals(NONE, move(RUN));
        for (int i = 0; i < 5; i++) feet.sample(0, 0, RUN, 65, false, false);
        feet.reset();
        assertEquals(NONE, move(0));
    }
}
