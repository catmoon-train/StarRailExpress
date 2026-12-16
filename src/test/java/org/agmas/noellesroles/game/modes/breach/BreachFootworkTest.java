package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BreachFootworkTest {
    private final BreachFootwork feet = new BreachFootwork();

    @Test void holdingOrBufferingJumpCannotBounceOnLanding() {
        assertTrue(feet.jumpInput(true,true));
        feet.jumped();
        for (int i=0;i<30;i++) {
            feet.tick(false);
            assertFalse(feet.jumpInput(true,false));
        }
        assertFalse(feet.ready());
        assertFalse(feet.jumpInput(false,false));
        assertFalse(feet.jumpInput(true,false));
        for (int i=1;i<=8;i++) {
            feet.tick(true);
            assertEquals(i>=4,feet.ready());
            assertFalse(feet.jumpInput(true,true));
        }
        assertFalse(feet.jumpInput(false,true));
        assertTrue(feet.jumpInput(true,true));
    }

    @Test void jumpsSlowProgressivelyThenRecoverOnGround() {
        for (double expected : new double[]{1,.8,.6,.4,.4}) {
            assertTrue(feet.ready());
            feet.jumped();
            assertEquals(expected,feet.movement(),1e-6);
            for (int i=0;i<4;i++) feet.tick(true);
        }
        for (int i=4;i<15;i++) feet.tick(true);
        assertEquals(.7,feet.movement(),1e-6);
        for (int i=15;i<20;i++) feet.tick(true);
        feet.jumped();
        assertEquals(1,feet.movement());
    }

    @Test void diagonalInputCannotBypassPenaltyOrAlterVerticalInput() {
        feet.jumped();
        for (int i=0;i<4;i++) feet.tick(true);
        feet.jumped();
        Vec3 input = new Vec3(1,.1,1);
        assertEquals(.8,feet.scaleInput(input).horizontalDistance(),1e-6);
        assertEquals(input.y,feet.scaleInput(input).y);
        feet.reset();
        assertTrue(feet.ready());
        assertSame(input,feet.scaleInput(input));
    }

    @Test void brakingAppliesOnlyToReleaseOrOppositeInput() {
        var forward = new Vec3(0,0,1);
        var velocity = new Vec3(0,-.08,.11);
        assertTrue(BreachFootwork.braking(velocity,Vec3.ZERO,0));
        assertTrue(BreachFootwork.braking(velocity,forward,180));
        assertFalse(BreachFootwork.braking(velocity,forward,0));
        assertFalse(BreachFootwork.braking(velocity,forward,90));
        assertFalse(BreachFootwork.braking(new Vec3(0,.42,.1),Vec3.ZERO,0));
        assertFalse(BreachFootwork.braking(new Vec3(0,0,1.12),Vec3.ZERO,0));
        for (float friction : new float[]{.6f,.8f,.98f}) {
            double q=friction*.91;
            assertEquals(Math.pow(q,1.265),q*BreachFootwork.brakeFactor(friction),1e-8);
        }
    }
}
