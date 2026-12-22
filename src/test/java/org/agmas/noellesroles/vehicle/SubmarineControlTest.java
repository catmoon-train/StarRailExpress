package org.agmas.noellesroles.vehicle;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.agmas.noellesroles.vehicle.DriveTrain.*;

class SubmarineControlTest {
    @Test void telegraphKeepsOrderAndBallastHoldsDepth() {
        var helm = new SubmarineControl();
        var drive = new DriveTrain();
        var spec = new VehicleSpec(VehicleModel.SUBMARINE);
        helm.step(drive, spec, FORWARD | 32, true, 0, 0);
        assertEquals(1, helm.gear());
        assertTrue(helm.vertical() < 0);
        for (int i = 0; i < 20; i++) helm.step(drive, spec, 0, true, 3, 0);
        assertEquals(1, helm.gear());
        assertTrue(drive.speed > .1);
        assertEquals(0, helm.vertical());
        assertTrue(helm.step(drive, spec, RIGHT, true, 3, 0) > 0);
        helm.surface();
        helm.step(drive, spec, 32, true, 3, 0);
        assertEquals(0, helm.gear());
        assertTrue(helm.vertical() > 0);
        helm.step(drive, spec, HANDBRAKE, true, 0, 0);
        assertFalse(helm.emergency());
        assertEquals(0, helm.vertical());
        helm.step(drive, spec, FORWARD, true, Double.NaN, 0);
        assertEquals(0, helm.gear());
        assertTrue(helm.vertical() < 0);
    }
}
