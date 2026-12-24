package org.agmas.noellesroles.game.roles.shinjuku.client;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ShinjukuMonitorTest {
    @Test void bothShouldersFollowTheCorrectActorEvenAfterTheySwapSides() {
        Vec3 a = new Vec3(-116.5, 289, 40.5), b = a.add(24, 0, 0);
        for (Vec3 red : new Vec3[]{a, b}) {
            Vec3 blue = red == a ? b : a;
            var wide = ShinjukuMonitor.shot(0, red, blue);
            var left = ShinjukuMonitor.shot(1, red, blue);
            var right = ShinjukuMonitor.shot(2, red, blue);
            var high = ShinjukuMonitor.shot(3, red, blue);
            assertEquals(4, Set.of(wide.target(), left.target(), right.target(), high.target()).size());
            assertEquals(blue.add(0, 1.3, 0), left.focus());
            assertEquals(red.add(0, 1.3, 0), right.focus());
            assertTrue(left.target().subtract(red).dot(blue.subtract(red)) < 0);
            assertTrue(right.target().subtract(blue).dot(red.subtract(blue)) < 0);
            assertEquals(wide.focus(), high.focus());
            assertTrue(high.target().y > wide.target().y);
        }
    }

    @Test void overlappingActorsStillHaveFourDistinctCameraPositions() {
        var feet = new Vec3(8.5, 289, -7.5);
        var positions = new java.util.HashSet<Vec3>();
        for (int angle = 0; angle < 4; angle++) {
            var shot = ShinjukuMonitor.shot(angle, feet, feet);
            assertTrue(shot.focus().distanceToSqr(shot.target()) > 1);
            assertTrue(positions.add(shot.target()));
        }
    }
}
