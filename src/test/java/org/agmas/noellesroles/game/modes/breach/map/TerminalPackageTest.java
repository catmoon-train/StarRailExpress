package org.agmas.noellesroles.game.modes.breach.map;

import io.wifi.starrailexpress.mapsystem.MapBlockPayload;
import io.wifi.starrailexpress.mapsystem.MapPackageCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class TerminalPackageTest {
    private static final String AIR = "minecraft:air";
    private static final BlockPos LOCAL = new BlockPos(-52, 0, -56);

    /** 不依赖游戏方块注册表。按实际段号展开，包含稀疏段中的空气和钟楼的第二个高度段。 */
    private static String[] unpack(MapBlockPayload b) {
        var ids = new String[(int) b.volume()];
        Arrays.fill(ids, AIR);
        for (var section : b.sections) for (int i = 0; i < 4096; i++) {
            int x = section.sx*16+(i&15), z = section.sz*16+((i>>4)&15), y = section.sy*16+(i>>8);
            if (x >= b.sizeX || y >= b.sizeY || z >= b.sizeZ) continue;
            ids[(y*b.sizeZ+z)*b.sizeX+x] = b.palette.get(section.paletteIndexAt(x&15, y&15, z&15));
        }
        return ids;
    }

    private static String tile(String[] ids, int x, int y, int z) {
        return ids[(y*113+z+56)*105+x+52];
    }

    @Test void bundledArenaIsPrivateAndComplete() throws Exception {
        var pkg = AuroraTerminal.read();
        var m = pkg.manifest();
        assertEquals("skyharbor", m.id);
        assertEquals("浮港悬城", m.vote.displayName);
        assertFalse(m.vote.canSelect);
        assertEquals(List.of("breach"), m.gameModes);
        assertTrue(m.breachZones.size() <= MapZone.LIMIT);
        assertEquals(8, m.breachZones.stream().filter(a -> a[0] == MapZone.CURTAIN).count());
        var b = pkg.blocks();
        assertEquals(100000, m.defaultOrigin.x + b.sizeX/2);
        assertEquals(100, m.defaultOrigin.y);
        assertEquals(100000, m.defaultOrigin.z + b.sizeZ/2);
        assertEquals(24, b.sizeY);
        assertTrue(b.blockEntities.isEmpty());
        var ids = unpack(b);
        assertEquals("minecraft:sea_lantern", tile(ids, 0, 23, 0));
        var layout = AuroraTerminal.zones(LOCAL);
        assertEquals(new MapZone(MapZone.BOUNDS, LOCAL, new BlockPos(52, 23, 56)), layout.getFirst());
        assertNull(LegacyTerminal.upgradeFrom(AuroraTerminal.zones(AuroraTerminal.DEFAULT)));
        int glass = 0;
        for (var zone : layout) {
            assertEquals(5, zone.radar().length);
            assertTrue(layout.getFirst().covers(zone.min()) && layout.getFirst().covers(zone.max()));
            if (zone.type() < MapZone.A) continue;
            boolean gate = zone.type() == MapZone.CURTAIN;
            int width = zone.max().getX() - zone.min().getX() + 1;
            if (gate) {
                assertTrue(width == 5 || width == 7);
                assertEquals(zone.min().getZ(), zone.max().getZ());
                assertEquals(4, zone.max().getY() - zone.min().getY() + 1);
                glass += width * 4;
            } else {
                assertEquals(1, zone.min().getY());
                assertEquals(zone.type() <= MapZone.B ? 9 : 21, width);
                assertEquals(9, zone.max().getZ() - zone.min().getZ() + 1);
            }
            for (var p : BlockPos.betweenClosed(zone.min(), zone.max())) {
                int x = p.getX(), z = p.getZ();
                String floor = tile(ids, x, zone.min().getY()-1, z);
                assertNotEquals(AIR, floor);
                assertFalse(floor.endsWith("_slab"));
                assertEquals(AIR, tile(ids, x, p.getY(), z));
                if (gate) assertNotEquals(AIR, tile(ids, x, zone.max().getY()+1, z));
            }
        }
        assertEquals(208, glass);
        assertTrue(glass <= MapZone.MAX_GLASS);
    }

    @Test void closedDeploymentFollowsTheTranslatedArena() throws Exception {
        for (BlockPos origin : List.of(AuroraTerminal.DEFAULT, new BlockPos(-200, 32, -300))) {
            var zones = AuroraTerminal.zones(origin);
            var map = TerminalDeployment.from(zones);
            assertNotNull(map);
            assertNull(TerminalDeployment.from(zones.subList(0, zones.size()-1)));
            var calls = map.callouts();
            assertEquals(5, calls.size());
            for (int i = 0; i < calls.size(); i++) {
                int[] r = calls.get(i);
                assertEquals(5, r.length);
                assertEquals(i, r[0]);
                var gates = zones.stream().filter(g -> g.type() == MapZone.CURTAIN
                        && within(r, g.min()) && within(r, g.max()))
                        .sorted(Comparator.comparingInt(g -> g.min().getZ())).toList();
                assertEquals(i == 1 || i == 3 ? 1 : 2, gates.size());
                if (gates.size() == 2)
                    assertTrue(gates.getLast().min().getZ()-gates.getFirst().min().getZ() >= 24);
                for (int side = 0; side < gates.size(); side++) {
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

    @Test void streetsMatchRadarAndAllRoutesHaveClearance() throws Exception {
        var ids = unpack(AuroraTerminal.read().blocks());
        var zones = AuroraTerminal.zones(LOCAL);
        var deployment = TerminalDeployment.from(zones);
        assertNotNull(deployment);
        var calls = deployment.callouts();
        var radar = zones.stream().map(MapZone::radar).toList();
        var heights = new HashMap<BlockPos, Integer>();
        int voids = 0;
        for (int x = -52; x <= 52; x++) for (int z = -56; z <= 56; z++) {
            var p = new BlockPos(x, 1, z);
            boolean gap = tile(ids, x, 0, z).equals(AIR);
            if (gap) voids++;
            boolean blocked = gap || !tile(ids, x, 3, z).equals(AIR);
            assertEquals(blocked, radar.stream().anyMatch(r -> r[0] == MapZone.WALL && within(r, p)));
            if (blocked) continue;
            int y = 0;
            while (!tile(ids, x, y+1, z).equals(AIR)) y++;
            heights.put(p, y*2 - (tile(ids, x, y, z).endsWith("_slab") ? 1 : 0));
            for (int j = 1; j <= 4; j++) assertEquals(AIR, tile(ids, x, y+j, z));
        }
        assertTrue(voids > 3000);
        assertEquals(Set.of(0, 1, 2, 3, 4), new HashSet<>(heights.values()));
        var walk = heights.keySet();
        for (var p : walk) {
            for (var next : List.of(p.north(), p.south(), p.east(), p.west())) {
                if (walk.contains(next)) assertTrue(Math.abs(heights.get(p)-heights.get(next)) <= 1);
                else for (int y = 0; y <= 3; y++) assertNotEquals(AIR, tile(ids, next.getX(), y, next.getZ()));
            }
        }
        var attack = new BlockPos(0, 1, 50);
        var defense = new BlockPos(0, 1, -50);
        assertEquals(walk, reach(walk, attack));
        var closed = new HashSet<>(walk);
        closed.removeIf(p -> radar.stream().anyMatch(r -> r[0] == MapZone.CURTAIN && within(r, p)));
        var south = reach(closed, attack);
        var north = reach(closed, defense);
        var neutral = reach(closed, new BlockPos(0, 1, 7));
        assertEquals(closed.size(), south.size() + north.size() + neutral.size());
        assertTrue(south.contains(new BlockPos(0, 1, 46)));
        assertTrue(north.contains(new BlockPos(-32, 1, -22)) && north.contains(new BlockPos(33, 1, -22)));
        for (var p : walk) {
            var feet = Vec3.atBottomCenterOf(p).add(0, heights.get(p)*.5, 0);
            assertEquals(south.contains(p), deployment.contains(true, feet));
            assertEquals(north.contains(p), deployment.contains(false, feet));
            if (neutral.contains(p)) assertEquals(1, calls.stream().filter(r -> within(r, p)).count());
        }
        // 任意一翼被封，另一路仍可直入同侧包点，不走回防厅或对侧。
        for (int s : new int[]{-1, 1}) {
            var site = new BlockPos(s < 0 ? -32 : 33, 1, -22);
            for (int lane : new int[]{s < 0 ? 0 : 4, s < 0 ? 1 : 3}) {
                var route = new HashSet<>(walk);
                route.removeIf(p -> p.getZ() < -26 || p.getZ() > 30 || p.getX()*s < -10
                        || p.getZ() < -10 && Math.abs(p.getX()) <= 10 || within(calls.get(lane), p));
                var start = lane == 0 || lane == 4 ? new BlockPos(0, 1, 20) : new BlockPos(s < 0 ? -38 : 39, 1, 28);
                assertTrue(reach(route, start).contains(site));
            }
        }
    }

    @Test void onlyExactDefaultAuroraIsAnUpgradeCandidate() throws Exception {
        // 保留上一版成品作指纹回归样本；正式加载入口不再引用此资源。
        try (var in = getClass().getResourceAsStream("/breach/aurora_terminal.sremap")) {
            assertNotNull(in);
            var pkg = MapPackageCodec.decode(in.readAllBytes());
            var origin = AuroraTerminal.DEFAULT;
            var old = pkg.manifest().breachZones.stream().map(a -> new MapZone(a[0],
                    origin.offset(a[1], a[2], a[3]), origin.offset(a[4], a[5], a[6]))).toList();
            assertEquals(LegacyTerminal.Version.AURORA, LegacyTerminal.upgradeFrom(old));
            assertEquals(LegacyTerminal.OLD_VOLUME, pkg.blocks().volume());
            var digest = MessageDigest.getInstance("SHA-256");
            for (String id : unpack(pkg.blocks())) digest.update((id+"\0").getBytes(StandardCharsets.UTF_8));
            assertEquals(LegacyTerminal.Version.AURORA.blocks, HexFormat.of().formatHex(digest.digest()));
            var shifted = old.stream().map(z -> new MapZone(z.type(), z.min().west(), z.max().west())).toList();
            assertNull(LegacyTerminal.upgradeFrom(shifted));
            assertNotNull(TerminalDeployment.from(shifted));
            var edited = new ArrayList<>(old);
            Collections.swap(edited, 1, 2);
            assertNull(LegacyTerminal.upgradeFrom(edited));
            assertNull(TerminalDeployment.from(edited));
            var data = new BreachData();
            data.active = old;
            data.draft = new ArrayList<>();
            assertThrows(IllegalArgumentException.class, () -> data.install(edited));
            assertNotNull(data.draft);
            data.draft = null;
            data.placed.add(old.getLast().min());
            assertThrows(IllegalArgumentException.class, () -> data.install(edited));
            data.placed.clear();
            data.publish(old);
            assertThrows(IllegalArgumentException.class, () -> data.install(edited));
            assertEquals(old, data.active);
        }
    }
}
