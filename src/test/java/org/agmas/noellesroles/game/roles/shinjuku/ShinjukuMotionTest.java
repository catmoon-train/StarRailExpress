package org.agmas.noellesroles.game.roles.shinjuku;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShinjukuMotionTest {
    @Test void aimingAtFeetNeverBurrowsOrCutsShortTheStreetShot() {
        Vec3 eye = new Vec3(-8, 291.62, 12);
        for (int kind : new int[]{16, 17, 18}) for (double range : new double[]{20, 40, 100}) {
            for (double pitch : new double[]{.03, .5, 1.0}) {
                Vec3 look = new Vec3(0, -pitch, Math.sqrt(1-pitch*pitch));
                Vec3 end = ShinjukuMotion.orbEnd(eye, look, 0, range, 290, kind);
                assertTrue(end.y >= 291.1 && end.y < eye.y);
                assertEquals(range, end.distanceTo(eye), 1e-6);
                assertTrue(end.z > eye.z);
            }
        }
    }

    @Test void highGroundRetainsDownwardAimAndRisingShotsAreUnchanged() {
        Vec3 from = new Vec3(0, 11.6, 0);
        Vec3 end = ShinjukuMotion.orbEnd(from, new Vec3(.6, -.8, 0), -90, 40, 0, 16);
        assertEquals(8.7, end.x, 1e-5);
        assertEquals(1.12, end.y, 1e-5);
        var up = new Vec3(0, .6, .8);
        assertEquals(from.add(up.scale(20)), ShinjukuMotion.orbEnd(from, up, 0, 20, 0, 17));
    }

    @Test void movementIsHorizontalNormalizedAndBounded() {
        Vec3 right = ShinjukuMotion.direction(0, ShinjukuNet.direction(false,false,false,true));
        assertEquals(-1, right.x, 1e-7);
        Vec3 pos = new Vec3(-13, 4, 0);
        assertEquals(1, ShinjukuMotion.room(pos,right,14), 1e-7);
        assertEquals(27, ShinjukuMotion.room(pos,right.reverse(),14),1e-7);
        for (int i=8; i<=16; i++) {
            Vec3 d = ShinjukuMotion.direction(75, i);
            assertEquals(1, d.length(), 1e-7); assertEquals(0,d.y,1e-7);
        }
    }

    @Test void pursuitOnlyClosesVisibleFrontalGapsAndNeverCrossesTheTarget() {
        Vec3 facing = new Vec3(0,0,1);
        Vec3 opponent = new Vec3(1.6,.4,5.7);
        Vec3 approach = ShinjukuMotion.pursuit(facing, opponent);
        assertTrue(approach.x > 0 && approach.x < .18);
        assertEquals(0, approach.y, 1e-7);
        assertEquals(1, approach.length(), 1e-7);
        for (int kind = 1; kind <= 5; kind++) {
            double chase = ShinjukuMotion.followThrough(kind, facing, opponent, true);
            assertTrue(chase > ShinjukuMotion.followThrough(kind, facing, opponent, false));
            assertTrue(chase <= 4);
            assertEquals(0, ShinjukuMotion.followThrough(kind, facing, facing.scale(.9), true));
        }
        for (var missed : new Vec3[]{new Vec3(4,0,1), facing.reverse(), new Vec3(0,3,2), facing.scale(9)}) {
            assertFalse(ShinjukuMotion.inFront(facing, missed));
            assertEquals(facing, ShinjukuMotion.pursuit(facing, missed));
        }
    }

    @Test void meleePushesAwayWithDifferentLiftAndGuardReducesIt() {
        Vec3 facing = ShinjukuMotion.forward(90), target = new Vec3(-2,-1,.5);
        double previous = 0;
        for (int kind = 1; kind <= 5; kind++) {
            Vec3 hit = ShinjukuMotion.recoil(kind, target, facing, false);
            Vec3 guard = ShinjukuMotion.recoil(kind, target, facing, true);
            assertTrue(hit.dot(facing) > 0 && hit.y > 0);
            assertTrue(hit.horizontalDistance() > previous);
            assertTrue(guard.length() < hit.length() * .3);
            previous = hit.horizontalDistance();
        }
        assertTrue(ShinjukuMotion.recoil(3, target, facing, false).y > .24);
        assertTrue(ShinjukuMotion.recoil(1, Vec3.ZERO, facing, false).dot(facing) > .3);
    }

    @Test void steeringIsBoundedAndTheSixPulsesSpendOnlyTheTravelBudget() {
        Vec3 forward = new Vec3(0,0,1), side = new Vec3(1,0,0);
        for (boolean red : new boolean[]{true,false}) {
            Vec3 turn = ShinjukuMotion.steer(forward,side,red);
            assertEquals(red ? 10 : 17, Math.toDegrees(Math.atan2(turn.x,turn.z)), .01);
            assertEquals(1,turn.length(),1e-6);
            double left = ShinjukuMotion.dashRange(red, forward, side.scale(5));
            assertEquals(red ? 8.4 : 9.6, left);
            double last = 3.9;
            for (int tick=6; tick>0; tick--) {
                double speed = ShinjukuMotion.dashSpeed(left, tick, red);
                assertTrue(speed > 0 && speed < last);
                left -= speed;
                last = speed;
            }
            assertEquals(0,left,1e-8);
        }
        assertEquals(3.75,ShinjukuMotion.dashRange(true,forward,forward.scale(5)));
        assertEquals(8.75,ShinjukuMotion.dashRange(true,forward,forward.scale(10)),1e-7);
        assertEquals(11.6,ShinjukuMotion.dashRange(true,forward,forward.scale(20)),1e-7);
        assertEquals(9.6,ShinjukuMotion.dashRange(false,forward,forward.scale(5)));
    }

    @Test void tripleDashAndParryRespectRecoveryAndChargeCap() {
        for (boolean sukuna : new boolean[]{true,false}) {
            var steps = new ShinjukuMotion.Steps(sukuna);
            int interval = sukuna ? 7 : 6, refill = sukuna ? 32 : 35;
            assertTrue(steps.spend(0));
            assertFalse(steps.spend(interval-1));
            assertTrue(steps.spend(interval));
            assertTrue(steps.spend(2*interval));
            assertFalse(steps.spend(3*interval));
            steps.tick(refill-1); assertEquals(0,steps.charges());
            steps.tick(refill); assertEquals(1,steps.charges());
            steps.tick(2*refill); assertEquals(2,steps.charges());
            steps.parry(); steps.parry();
            assertEquals(3,steps.charges());
        }
    }
}
