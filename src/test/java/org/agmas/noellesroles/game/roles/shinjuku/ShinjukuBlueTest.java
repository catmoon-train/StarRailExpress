package org.agmas.noellesroles.game.roles.shinjuku;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShinjukuBlueTest {
    private static final AABB TARGET = new AABB(-.3, 0, 9.7, .3, 1.8, 10.3);
    private static final Vec3 FROM = new Vec3(0, 1.62, 0);

    @Test void crossingBothEndsInOneTickStopsAtTheNearFaceNotTheRangeLimit() {
        Vec3 hit = ShinjukuBlue.contact(FROM, FROM.add(0, 0, 24), TARGET, Vec3.ZERO);
        assertNotNull(hit);
        assertEquals(8.7, hit.z, 1e-6);
        assertEquals(FROM.y, hit.y);
        assertEquals(hit, ShinjukuBlue.contact(hit, hit, TARGET, Vec3.ZERO));
    }

    @Test void crossingDashIsSweptRelativeToTheOrbButTheAnchorStaysOnItsRealPath() {
        Vec3 a = FROM.add(0, 0, 9), b = FROM.add(0, 0, 10.8);
        AABB moved = TARGET.move(2, 0, 0);
        assertNull(ShinjukuBlue.contact(a, b, moved, Vec3.ZERO));
        Vec3 hit = ShinjukuBlue.contact(a, b, moved, new Vec3(4, 0, 0));
        assertNotNull(hit);
        assertEquals(0, hit.x);
        assertTrue(hit.z > a.z && hit.z < b.z);
    }

    @Test void lowAimAndGlancingHitWorkWhileAMissOrWallClippedSegmentDoesNot() {
        Vec3 end = ShinjukuMotion.orbEnd(FROM, new Vec3(0, -.8, .6), 0, 44, 0, 16);
        assertNotNull(ShinjukuBlue.contact(FROM, end, TARGET.move(1.29, 0, 0), Vec3.ZERO));
        assertNull(ShinjukuBlue.contact(FROM, end, TARGET.move(1.31, 0, 0), Vec3.ZERO));
        assertNull(ShinjukuBlue.contact(FROM, FROM.add(0, 0, 8), TARGET, Vec3.ZERO));
    }

    @Test void pullConvergesWithoutOvershootAndAllowsEscape() {
        var well = new ShinjukuBlue(new Vec3(0, 1.5, 9), 36, false);
        Vec3 target = new Vec3(1, 1, 13);
        assertNull(well.pull(target, true));
        assertNull(well.pull(well.center().add(0, 0, 5), false));
        for (int i = 0; i < 12; i++) {
            Vec3 delta = well.center().subtract(target);
            Vec3 force = well.pull(target, false);
            assertNotNull(force);
            assertTrue(force.length() <= .720001 && force.length() < delta.length());
            assertTrue(delta.dot(force) > 0);
            target = target.add(force);
        }
        assertTrue(target.distanceTo(well.center()) < .01);
        assertEquals(Vec3.ZERO, well.pull(well.center(), false));
    }

    @Test void redMustCrossTheActiveCenterAndBlueExpiresBeforeTheNextCast() {
        var well = new ShinjukuBlue(new Vec3(1.8, 1.62, 10), 36, true);
        assertFalse(well.intersects(FROM, FROM.add(0, 0, 9)));
        assertTrue(well.intersects(FROM.add(0, 0, 9), FROM.add(0, 0, 11)));
        assertFalse(well.intersects(FROM.add(0, 0, 11), FROM.add(0, 0, 44)));
        double travel = Math.ceil(ShinjukuTechniques.range(16, true) / ShinjukuBlue.SPEED);
        assertTrue(travel + ShinjukuBlue.DURATION <= ShinjukuTechniques.cooldown(16));
    }
}
