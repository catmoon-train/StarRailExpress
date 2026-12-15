package io.wifi.starrailexpress.jiangnan.client;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class QingxiRedSunGateTest {
    @Test
    void onlyAnEmptyRegularMarkerEnablesTheSave(@TempDir Path root) throws IOException {
        Path marker = root.resolve("qingxi_red_sun.enabled");
        assertFalse(QingxiRedSunGate.marked(root));
        Files.createDirectory(marker);
        assertFalse(QingxiRedSunGate.marked(root));
        Files.delete(marker);
        Files.createFile(marker);
        assertTrue(QingxiRedSunGate.marked(root));
        Files.writeString(marker, "1");
        assertFalse(QingxiRedSunGate.marked(root));
    }

    @Test
    void anyIncompatibleStateBlocksRendering() {
        for (int mask = 0; mask < 512; mask++) {
            var gate = new QingxiRedSunGate((mask & 1) == 0, (mask & 2) != 0,
                    (mask & 4) == 0, (mask & 8) == 0, (mask & 16) == 0 ? null : "jiangnan",
                    (mask & 32) != 0, (mask & 64) != 0, (mask & 128) != 0, (mask & 256) != 0);
            assertEquals(mask == 0, gate.permits(0, 64, 0), "state mask " + mask);
        }
    }

    @Test
    void cameraBoundsAreHalfOpen() {
        var gate = new QingxiRedSunGate(true, false, true, true, " ", false, false, false, false);
        assertTrue(gate.permits(-192, 0, -192));
        assertTrue(gate.permits(191.999, 159.999, 191.999));
        assertFalse(gate.permits(-192.001, 0, 0));
        assertFalse(gate.permits(192, 0, 0));
        assertFalse(gate.permits(0, -0.001, 0));
        assertFalse(gate.permits(0, 160, 0));
        assertFalse(gate.permits(0, 0, -192.001));
        assertFalse(gate.permits(0, 0, 192));
    }
}
