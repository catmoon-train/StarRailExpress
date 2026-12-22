package org.agmas.noellesroles.content.entity;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BambooRidePathTest {
    @Test
    void angledThrowsKeepEachRiderAtTheirOwnFeetHeight() {
        for (double pitch : new double[] {-90, -45, 0, 45, 90}) {
            Vec3 seat = new Vec3(1, 65, 2).add(Vec3.directionFromRotation((float) pitch, 30).scale(12));
            for (double y : new double[] {64.0625, 64.5}) {
                Vec3 rider = BambooRidePath.atHeight(seat, y);
                assertEquals(new Vec3(seat.x, y, seat.z), rider);
                assertEquals(rider, BambooRidePath.atHeight(rider, y));
            }
        }
    }

    @Test
    void horizontalSweepChecksLowObstaclesBetweenTicksWithoutTouchingTheFloor() {
        Vec3 feet = new Vec3(0, 64, 0);
        AABB body = new AABB(-0.3, 64, -0.3, 0.3, 65.8, 0.3);
        Vec3 target = BambooRidePath.atHeight(new Vec3(0, 69, 2.04), feet.y);
        AABB path = BambooRidePath.sweep(body, feet, target);
        assertTrue(path.intersects(new AABB(-1, 64, 1, 1, 64.5, 1.1)));
        assertFalse(path.intersects(new AABB(-1, 63, -1, 1, 64, 3)));
        assertFalse(path.intersects(new AABB(-1, 66, -1, 1, 67, 3)));
    }
}
