package org.agmas.noellesroles.vehicle;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.SEATS;

class TrainPathTest {
    @Test void sixCarriagesAndOldCompactCards() {
        var train = new VehicleSpec(VehicleModel.TRAIN);
        assertEquals(6, train.carriages());
        assertEquals(14, train.get(SEATS));
        train.carriages(3);
        assertEquals(8, train.get(SEATS));
        assertEquals(3, VehicleSpec.read(train.save()).carriages());
        var old = new net.minecraft.nbt.CompoundTag();
        int[] values = new int[22];
        values[21] = 67;
        old.putIntArray("v1", values);
        assertEquals(67, VehicleSpec.read(old).limit(VehiclePart.TYRE_FL));
    }

    @Test void trainFollowsItsOwnBendAndBacksUpOnIt() {
        var path = new TrainPath(Vec3.ZERO, 0, 6);
        assertEquals(-33.9, path.at(6 * TrainPath.SPACING).z, .001);
        for (int i = 1; i <= 20; i++) path.move(new Vec3(0, 0, i * .5), false);
        for (int i = 1; i <= 14; i++) path.move(new Vec3(i * .5, 0, 10), false);
        assertEquals(1.35, path.at(TrainPath.SPACING).x, .001);
        assertEquals(5.7, path.at(2 * TrainPath.SPACING).z, .001);
        path.move(new Vec3(6, 0, 10), true);
        assertEquals(.35, path.at(TrainPath.SPACING).x, .001);
        assertEquals(5, TrainPath.damage(.11));
        assertEquals(40, TrainPath.damage(1.5));
    }

    @Test void shortReverseInvalidatesArcLengthsAndSurvivesSaving() {
        var path = new TrainPath(Vec3.ZERO, 0, 3);
        path.move(new Vec3(0, 0, .8), false);
        path.move(new Vec3(0, 0, 1.1), false);
        path.move(new Vec3(0, 0, .92), true);
        assertEquals(.42, path.at(.5).z, .0001);
        var saved = new net.minecraft.nbt.CompoundTag();
        path.save(saved);
        var restored = new TrainPath(new Vec3(0, 0, .92), 90, 3);
        restored.load(saved);
        assertEquals(-16.03, restored.at(3 * TrainPath.SPACING).z, .001);
    }
}
