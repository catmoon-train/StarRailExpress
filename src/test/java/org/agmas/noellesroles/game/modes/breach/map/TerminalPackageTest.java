package org.agmas.noellesroles.game.modes.breach.map;

import io.wifi.starrailexpress.mapsystem.MapPackageCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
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
            assertEquals(65, m.breachZones.size());
            assertEquals(10, m.breachZones.stream().filter(a -> a[0] == 6).count());
            var b = pkg.blocks();
            assertEquals(100000, m.defaultOrigin.x + b.sizeX/2);
            assertEquals(100, m.defaultOrigin.y);
            assertEquals(100000, m.defaultOrigin.z + b.sizeZ/2);
            int count = 0;
            for (var section : b.sections) for (int i=0;i<4096;i++) {
                int index = section.paletteIndexAt(i&15,i>>8,(i>>4)&15);
                if (!b.palette.get(index).equals("minecraft:air")) count++;
            }
            assertEquals(81883, count);
        }
    }

    @Test void closedDeploymentFollowsTheTranslatedArena() throws Exception {
        for (BlockPos origin : List.of(AuroraTerminal.DEFAULT, new BlockPos(-200, 32, -300))) {
            var zones = AuroraTerminal.zones(origin);
            var map = TerminalDeployment.from(zones);
            assertNotNull(map);
            assertNull(TerminalDeployment.from(zones.subList(0, zones.size()-1)));
            int attack = 0, defense = 0;
            for (int x = 0; x < 105; x++) for (int z = 0; z < 113; z++) {
                var p = Vec3.atBottomCenterOf(origin.offset(x, 1, z));
                if (map.contains(true, p)) {
                    attack++;
                    assertFalse(map.contains(false, p));
                }
                if (map.contains(false, p)) defense++;
            }
            assertEquals(2510, attack);
            assertEquals(2738, defense);
            for (var zone : zones) {
                if (zone.type() == MapZone.A || zone.type() == MapZone.B) {
                    for (var p : BlockPos.betweenClosed(zone.min(), zone.max()))
                        assertTrue(map.contains(false, Vec3.atBottomCenterOf(p)));
                }
            }
            var calls = map.callouts();
            assertEquals(5, calls.size());
            for (int i = 0; i < calls.size(); i++) {
                int[] r = calls.get(i);
                assertEquals(i, r[0]);
                var gates = zones.stream().filter(g -> g.type() == MapZone.CURTAIN
                        && g.min().getX() >= r[1] && g.max().getX() <= r[3]
                        && g.min().getZ() >= r[2] && g.max().getZ() <= r[4])
                        .sorted(java.util.Comparator.comparingInt(g -> g.min().getZ())).toList();
                assertEquals(2, gates.size());
                assertTrue(gates.getLast().min().getZ()-gates.getFirst().min().getZ() >= 24);
                for (int side = 0; side < 2; side++) {
                    var gate = gates.get(side);
                    for (var pos : BlockPos.betweenClosed(gate.min(), gate.max())) {
                        var p = Vec3.atBottomCenterOf(pos);
                        int dir = side == 0 ? -1 : 1;
                        assertTrue(map.contains(side == 1, p.add(0, 0, dir)));
                        assertFalse(map.contains(side == 1, p));
                        assertFalse(map.contains(side == 1, p.add(0, 0, -dir)));
                    }
                }
            }
        }
    }
}
