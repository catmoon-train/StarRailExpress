package org.agmas.noellesroles.vehicle;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.agmas.noellesroles.vehicle.VehicleImpact.Surface.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class VehicleImpactTest {
    @Test void scalesAfterModelCapsAndTuning() {
        var drive = new DriveTrain();
        var sedan = new VehicleSpec();
        assertEquals(0, drive.crashDamage(sedan, 27 / 72d));
        assertEquals(12, drive.crashDamage(sedan, 50 / 72d), .0001);
        sedan.set(VehicleSpec.Setting.IMPACT, 150);
        assertEquals(18, drive.crashDamage(sedan, 50 / 72d), .0001);
        assertEquals(.8, drive.crashDamage(new VehicleSpec(VehicleModel.BASTION), 2), .0001);
    }

    @Test void onlyRubberOrFastKartWallsReflect() {
        Vec3 incoming = new Vec3(.8, -.08, .5);
        var wall = new VehicleImpact(WALL, WALL, CLEAR, true);
        var bumper = new VehicleImpact(RUBBER, CLEAR, CLEAR, false);
        for (var model : VehicleModel.values()) {
            var result = bumper.resolve(model, incoming);
            assertEquals(0, result.lostSpeed());
            assertEquals(-.56, result.velocity().x, .0001);
            assertEquals(.5, result.velocity().z);
        }
        assertEquals(.8, wall.resolve(VehicleModel.SEDAN, incoming).lostSpeed());
        assertEquals(0, wall.resolve(VehicleModel.KART, incoming).lostSpeed());
        assertEquals(0, wall.resolve(VehicleModel.KART, new Vec3(.1, 0, 0)).velocity().x);
        assertEquals(.8, new VehicleImpact(VEHICLE, WALL, CLEAR, true).resolve(VehicleModel.KART, incoming).lostSpeed());
        var floor = new VehicleImpact(CLEAR, RUBBER, CLEAR, true);
        assertEquals(0, floor.resolve(VehicleModel.SEDAN, incoming).velocity().y);
        assertEquals(.7, floor.resolve(VehicleModel.SEDAN, new Vec3(0, -1, 0)).velocity().y);
    }
}
