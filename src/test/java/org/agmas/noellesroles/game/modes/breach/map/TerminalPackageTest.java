package org.agmas.noellesroles.game.modes.breach.map;

import io.wifi.starrailexpress.mapsystem.MapPackageCodec;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class TerminalPackageTest {
    @Test void bundledArenaIsPrivateAndComplete() throws Exception {
        try (var in = getClass().getResourceAsStream("/breach/aurora_terminal.sremap")) {
            assertNotNull(in);
            var pkg = MapPackageCodec.decode(in.readAllBytes());
            var m = pkg.manifest();
            assertFalse(m.vote.canSelect);
            assertEquals(List.of("breach"), m.gameModes);
            assertEquals(128, m.breachZones.size());
            assertEquals(6, m.breachZones.stream().filter(a -> a[0] == 6).count());
            var b = pkg.blocks();
            assertEquals(100000, m.defaultOrigin.x + b.sizeX/2);
            assertEquals(100, m.defaultOrigin.y);
            assertEquals(100000, m.defaultOrigin.z + b.sizeZ/2);
            int count = 0;
            for (var section : b.sections) for (int i=0;i<4096;i++) {
                int index = section.paletteIndexAt(i&15,i>>8,(i>>4)&15);
                if (!b.palette.get(index).equals("minecraft:air")) count++;
            }
            assertEquals(35511, count);
        }
    }
}
