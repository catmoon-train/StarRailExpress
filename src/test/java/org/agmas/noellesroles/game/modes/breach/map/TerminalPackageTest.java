package org.agmas.noellesroles.game.modes.breach.map;

import io.wifi.starrailexpress.mapsystem.MapPackageCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class TerminalPackageTest {
    @Test void bundledArenaIsPrivateAndComplete() throws Exception {
        try (var in = getClass().getResourceAsStream("/breach/aurora_terminal.sremap")) {
            assertNotNull(in);
            var pkg = MapPackageCodec.decode(in.readAllBytes());
            var m = pkg.manifest();
            assertFalse(m.vote.canSelect);
            assertEquals(List.of("breach"), m.gameModes);
            assertEquals(61, m.breachZones.size());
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
            assertEquals(86967, count);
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
            assertEquals(2018, attack);
            assertEquals(2689, defense);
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
                if (i == 1 || i == 3) {
                    assertTrue(gates.isEmpty());
                    continue;
                }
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

    private static Set<BlockPos> reach(Set<BlockPos> walk, BlockPos start) {
        assertTrue(walk.contains(start));
        var seen = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        seen.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            var p = queue.remove();
            for (var next : List.of(p.north(), p.south(), p.east(), p.west())) {
                if (walk.contains(next) && seen.add(next)) queue.add(next);
            }
        }
        return seen;
    }

    private static boolean within(int[] r, BlockPos p) {
        return p.getX() >= r[1] && p.getX() <= r[3] && p.getZ() >= r[2] && p.getZ() <= r[4];
    }

    @Test void shortRoutesRequireMidOrTheirOwnLongLane() throws Exception {
        // 用实际方块重建可走格，独立于部署区和雷达的矩形算法。坐标相对地板中心。
        var payload = AuroraTerminal.read().blocks();
        var origin = new BlockPos(-52, 0, -56);
        var zones = AuroraTerminal.zones(origin);
        var deployment = TerminalDeployment.from(zones);
        assertNotNull(deployment);
        var calls = deployment.callouts();
        var radar = zones.stream().map(MapZone::radar).toList();
        var walk = new HashSet<BlockPos>();
        for (var section : payload.sections) {
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                int i = section.sx*16+x, k = section.sz*16+z;
                if (i >= payload.sizeX || k >= payload.sizeZ) continue;
                var p = origin.offset(i, 1, k);
                boolean open = payload.palette.get(section.paletteIndexAt(x, 1, z)).equals("minecraft:air");
                assertEquals(!open, radar.stream().anyMatch(r -> r[0] == MapZone.WALL && within(r, p)));
                for (int y = 0; y <= (open ? 4 : 3); y++) {
                    boolean air = payload.palette.get(section.paletteIndexAt(x, y, z)).equals("minecraft:air");
                    assertEquals(y > 0 && open, air);
                }
                if (open) walk.add(p);
            }
        }
        var attack = new BlockPos(0, 1, 50);
        var defense = new BlockPos(0, 1, -50);
        var mid = new BlockPos(0, 1, 9);
        assertEquals(walk, reach(walk, attack));
        var closed = new HashSet<>(walk);
        closed.removeIf(p -> radar.stream().anyMatch(r -> r[0] == MapZone.CURTAIN && within(r, p)));
        var south = reach(closed, attack);
        var north = reach(closed, defense);
        var neutral = reach(closed, mid);
        for (var p : walk) {
            var point = Vec3.atBottomCenterOf(p);
            assertEquals(south.contains(p), deployment.contains(true, point));
            assertEquals(north.contains(p), deployment.contains(false, point));
            if (neutral.contains(p)) {
                assertFalse(south.contains(p) || north.contains(p));
                assertEquals(1, calls.stream().filter(r -> within(r, p)).count());
            }
        }
        for (int s : new int[]{-1, 1}) {
            var big = calls.get(s < 0 ? 0 : 4);
            var small = calls.get(s < 0 ? 1 : 3);
            var target = new BlockPos(18*s, 1, 9);
            assertTrue(north.contains(new BlockPos(32*s, 1, -18)));
            assertTrue(within(small, target));
            for (int x = 0; x <= 18; x++) assertTrue(neutral.contains(new BlockPos(x*s, 1, 9)));
            for (int z : new int[]{2, 19}) {
                for (int x = 18; x <= 38; x++) {
                    var p = new BlockPos(x*s, 1, z);
                    assertTrue(neutral.contains(p));
                    assertTrue(within(x < 34 ? small : big, p));
                }
            }
            // 开幕时只切除中路与同侧大路，另一翼、两包点和双方出生区均保留。
            var cut = new HashSet<>(walk);
            cut.removeIf(p -> within(big, p) || within(calls.get(2), p));
            var isolated = reach(cut, target);
            assertFalse(isolated.contains(attack) || isolated.contains(defense));
            for (var p : walk) {
                assertEquals(within(small, p), isolated.contains(p));
                if (isolated.contains(p)) assertTrue(neutral.contains(p));
            }
        }
    }
}
