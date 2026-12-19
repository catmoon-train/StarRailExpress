package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class BreachDevicesTest {
    @Test void barrierStopsOnlyEnemyShotsWithinLineAndHeight() {
        var devices = new BreachDevices();
        devices.add(BreachDevices.Kind.BARRIER, 0, UUID.randomUUID(), new Vec3(0, 0, 0), new Vec3(0, 0, 4), 300);
        Vec3 from = new Vec3(-2, 1.5, 2), dir = new Vec3(1, 0, 0);
        assertEquals(2.0, devices.hitBarrier(from, dir, 100, 1), 1e-6);
        assertTrue(devices.hitBarrier(from, dir, 100, 0) == Double.POSITIVE_INFINITY);
        assertTrue(devices.hitBarrier(new Vec3(-2, 4, 2), dir, 100, 1) == Double.POSITIVE_INFINITY);
        assertTrue(devices.hitBarrier(new Vec3(-2, 1.5, 5), dir, 100, 1) == Double.POSITIVE_INFINITY);
        assertTrue(devices.hitBarrier(from, dir, 1, 1) == Double.POSITIVE_INFINITY);
    }

    @Test void devicesRoundTripAndExpireOrRemoveWithOwner() {
        var devices = new BreachDevices();
        UUID owner = UUID.randomUUID();
        devices.add(BreachDevices.Kind.TETHER, 1, owner, new Vec3(10, 20, 30), new Vec3(16, 20, 30), 40);
        devices.add(BreachDevices.Kind.SENSOR, 0, UUID.randomUUID(), new Vec3(5, 1, 2), new Vec3(5, 1, 2), 80);
        var state = new CompoundTag();
        state.put("devices", devices.write());
        var views = BreachDevices.read(state);
        assertEquals(2, views.size());
        var tether = views.get(0);
        assertEquals(BreachDevices.Kind.TETHER, tether.kind());
        assertEquals(10, tether.a().x, 1e-9);
        assertEquals(16, tether.b().x, 1e-9);
        assertEquals(40, tether.life());
        assertEquals(2.0, BreachDevices.distanceToSegmentXZ(new Vec3(12, 0, 32), new Vec3(10, 0, 30), new Vec3(16, 0, 30)), 1e-6);
        devices.removeOwner(owner);
        assertEquals(1, devices.active().size());
        devices.tick();
        assertEquals(79, devices.active().getFirst().life);
        assertTrue(BreachDevices.read(new CompoundTag()).isEmpty());
    }

    @Test void wardCleanupRunsExactlyOnceOnEveryRemovalPath() {
        var devices = new BreachDevices();
        var owner = UUID.randomUUID();
        int[] count = {0};
        for (int i = 0; i < 4; i++) {
            devices.add(BreachDevices.Kind.WARD, 1, owner, Vec3.ZERO, Vec3.ZERO, 1).cleanup = () -> count[0]++;
            switch (i) {
                case 0 -> devices.tick();
                case 1 -> devices.removeOwner(owner);
                case 2 -> devices.removeEnemyInRange(0, Vec3.ZERO, 9);
                case 3 -> devices.clear();
            }
            assertTrue(devices.isEmpty());
            devices.clear();
            assertEquals(i + 1, count[0]);
        }
    }

    @Test void enemyNearbyDevicesCanBeDismantledWithoutTouchingOwn() {
        var devices = new BreachDevices();
        UUID id = UUID.randomUUID();
        devices.add(BreachDevices.Kind.SENSOR, 0, id, Vec3.ZERO, Vec3.ZERO, 80);
        devices.add(BreachDevices.Kind.SENSOR, 1, id, new Vec3(20, 0, 20), new Vec3(20, 0, 20), 80);
        devices.add(BreachDevices.Kind.SENSOR, 1, id, new Vec3(1, 0, 1), new Vec3(1, 0, 1), 80);
        devices.removeEnemyInRange(0, Vec3.ZERO, 9);
        assertEquals(2, devices.active().size());
        assertEquals(0, devices.active().getFirst().team);
    }
}
