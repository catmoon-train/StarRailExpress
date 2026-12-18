package org.agmas.noellesroles.game.modes.breach;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BreachFireTest {
    private final BreachFire fire = new BreachFire();

    @Test void fractionalCadenceDoesNotLoseFastShotsOrBankTime() {
        for (var gun : new Arsenal[]{Arsenal.ZIP, Arsenal.RIFT, Arsenal.MIST, Arsenal.WHISPER}) {
            fire.reset();
            int count = 0;
            for (int tick=0; tick<400; tick++) {
                if (fire.trigger(gun, tick, false) != null) count++;
                assertNull(fire.trigger(gun, tick, false));
            }
            assertEquals(20*gun.rate, count, 1, gun.name());
            assertEquals(Arsenal.Recoil.ZERO, fire.trigger(gun, 500, false).offset());
            assertNull(fire.trigger(gun, 501, false));
        }
    }

    @Test void rifleAndSidearmHaveIndependentClocksButSwitchingDoesNotSkipBolting() {
        assertNotNull(fire.trigger(Arsenal.ECLIPSE, 1, false));
        fire.lower();
        assertNotNull(fire.trigger(Arsenal.SPARK, 7, false));
        fire.lower();
        assertNull(fire.trigger(Arsenal.ECLIPSE, 13, false));
        assertNotNull(fire.trigger(Arsenal.ECLIPSE, 35, false));
        fire.reset();
        assertNotNull(fire.trigger(Arsenal.ECLIPSE, 1, false));
    }

    @Test void scopeTakesTimeAndReleasingOrLoweringImmediatelyLosesAccuracy() {
        var gun = Arsenal.ECLIPSE;
        fire.aim(true, 12);
        assertFalse(fire.aimed(gun, 15));
        fire.aim(true, 16);
        assertTrue(fire.aimed(gun, 16));
        assertEquals(0, gun.spread(0,true,0,true));
        assertTrue(gun.spread(0,true,0,false) > .05);
        assertTrue(gun.spread(0,true,0,true,false,1) > .05);
        assertFalse(fire.aimed(gun, 23));
        fire.aim(true, 24);
        assertFalse(fire.aimed(gun, 24));
        fire.lower();
        assertFalse(fire.aimed(gun, 28));
    }

    @Test void resumingDuringRecoveryDoesNotSnapToTheOtherSideOfThePattern() {
        int tick = 0, count = 0;
        while (count < 20 && tick < 60) {
            if (fire.trigger(Arsenal.RIFT, tick++, false) != null) count++;
        }
        assertEquals(20, count);
        var resumed = fire.trigger(Arsenal.RIFT, tick+3, false);
        assertTrue(resumed.offset().yaw() < -2);
        assertTrue(Math.abs(resumed.kick().yaw() - resumed.offset().yaw()) <= 1.3f);
    }

    @Test void kickOnlyAppliesAfterShotAndConfirmationDoesNotRestartRecovery() {
        var rifle = Arsenal.RIFT;
        var first = fire.trigger(rifle, 10, false);
        assertEquals(Arsenal.Recoil.ZERO, first.offset());
        assertEquals(first.kick(), fire.offset(11));
        var second = fire.trigger(rifle, 13, false);
        assertEquals(first.kick(), second.offset());
        var recovering = fire.offset(18);
        fire.confirm(rifle, second.chain(), second.kick());
        assertEquals(recovering, fire.offset(18));
        assertEquals(Arsenal.Recoil.ZERO, fire.offset(20));
        fire.aim(true, 21);
        var crouched = fire.trigger(rifle, 24, true);
        assertTrue(crouched.ads());
        assertTrue(Math.abs(crouched.kick().pitch()) < Math.abs(first.kick().pitch()));
        assertTrue(rifle.period(0,true) > rifle.period(0));
        assertTrue(rifle.spread(0,true,8,true,true,0) < rifle.spread(0,true,8,true));
    }
}
