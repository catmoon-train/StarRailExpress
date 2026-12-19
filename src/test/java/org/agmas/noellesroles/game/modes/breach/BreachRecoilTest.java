package org.agmas.noellesroles.game.modes.breach;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BreachRecoilTest {
    @Test void firstShotAndSettledAimHaveNoOffset() {
        for (Arsenal gun : Arsenal.values()) {
            assertEquals(Arsenal.Recoil.ZERO, gun.recoil(0));
            for (int shots : new int[]{1, 4, 10, 17, 32, 100}) {
                assertEquals(shots, gun.recoveredChain(shots, 0));
                assertEquals(0, gun.recoveredChain(shots, 20));
                float previous = 1;
                for (int t = 0; t <= 80; t++) {
                    float k = gun.recovery(shots, t*.25);
                    assertTrue(k >= 0 && k <= previous);
                    previous = k;
                }
                assertEquals(0f, previous);
            }
        }
    }

    @Test void sustainedFireClimbsThenSwingsBothWaysWithoutRandomDrift() {
        for (Arsenal gun : Arsenal.values()) {
            if (!gun.automatic) continue;
            for (int i = 1; i <= 10; i++) {
                assertTrue(gun.recoil(i).pitch() < gun.recoil(i-1).pitch());
                assertEquals(i, gun.recoveredChain(i, (int)Math.ceil(gun.period(i))));
            }
            assertTrue(gun.recoil(12).yaw() > 2);
            assertTrue(gun.recoil(20).yaw() < -2);
            assertEquals(gun.recoil(12), gun.recoil(27));
            assertEquals(gun.recoil(10).pitch(), gun.recoil(100).pitch());
        }
    }

    @Test void firstBurstFitsAHeadToChestPullAndCounterStrafeSettles() {
        for (var gun : new Arsenal[]{Arsenal.MIST, Arsenal.RIFT}) {
            assertTrue(Math.abs(gun.recoil(2).pitch()) < .65, gun.name());
            assertTrue(Math.abs(gun.recoil(2).yaw()) < .1);
            assertTrue(Math.abs(gun.recoil(10).pitch()) < 6);
            assertEquals(gun.spread(0,true,0,false), gun.spread(.04,true,0,false));
            double run = BreachMovement.BLADE_SPEED * gun.kind.movement;
            assertTrue(gun.spread(run,true,0,false) > gun.spread(run * BreachMovement.WALK,true,0,false)*3);
            assertEquals(0, gun.recovery(2, 7));
        }
    }

    @Test void sustainedSpreadIsLimitedButMovementStillMatters() {
        var rifle = Arsenal.MIST;
        double still = rifle.spread(0, true, 0, false);
        double burst = rifle.spread(0, true, 25, false);
        assertEquals(still, rifle.spread(0, true, 2, false));
        assertTrue(rifle.spread(0, true, 3, false) > still);
        assertTrue(Math.abs(rifle.recoil(3).pitch()) < .8);
        assertEquals(0, rifle.recovery(2, Math.ceil(rifle.period(2, true)) + 3));
        assertTrue(still < .0005 && still < burst && burst < .005);
        assertTrue(rifle.spread(0,true,25,true) < burst);
        assertTrue(rifle.spread(.18,true,0,false) > burst);
        assertTrue(rifle.spread(0,false,0,false) > rifle.spread(.18,true,0,false));
    }
}
