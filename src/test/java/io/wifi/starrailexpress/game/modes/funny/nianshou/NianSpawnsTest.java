package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.netty.buffer.Unpooled;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSpawns.Request;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSpawns.Site;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSpawns.Snapshot;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class NianSpawnsTest {
    private final UUID round = UUID.randomUUID(), a = UUID.randomUUID(), b = UUID.randomUUID();
    private final Vec3 west = new Vec3(-8, 1, 0), east = new Vec3(8, 1, 0), middle = new Vec3(0, 1, 0);
    private final NianSpawnBookings map = new NianSpawnBookings(round);
    private final List<AABB> obstacles = new ArrayList<>();

    private NianSpawnSpace space(UUID owner, Collection<Vec3> reserved) {
        var occupied = new ArrayList<AABB>();
        var field = new NianSpawnSpace.Floor() {
            public List<AABB> shapes(int x, int y, int z) {
                return y == 0 ? List.of(new AABB(0, 0, 0, 1, 1, 1)) : List.of();
            }
            public boolean clear(AABB box) { return obstacles.stream().noneMatch(box::intersects); }
        };
        var space = new NianSpawnSpace(field, new AABB(-20, 0, -20, 20, 8, 20), 1.25, 1.8, occupied);
        for (Vec3 point : reserved) occupied.add(space.body(point).inflate(.1));
        return space;
    }

    private record Login(UUID id) {}

    @Test void roomShuffleAndReservationsKeepTheOriginalDrawWaitingUntilOneGroupDeployment() {
        var players = new ArrayList<>(List.of(new Login(a), new Login(b), new Login(UUID.randomUUID()), new Login(UUID.randomUUID())));
        var settings = new NianSettings(0, 30, NianGunDamage.DEFAULT, 5, List.of(new NianSettings.Band(4, 4, 2, 410, 42)));
        var lineup = new NianLineup<>(players, Login::id, settings, new Random(8));
        var beasts = lineup.rules.beasts;
        assertEquals(2, beasts.size());
        assertEquals(410, lineup.rules.maxBeastHealth);
        assertEquals(42, lineup.rules.hunterHealth);
        Collections.reverse(players);
        for (Login player : players) {
            assertEquals(beasts.contains(player.id()) ? NianLineup.Stage.WAITING : NianLineup.Stage.PLAYING, lineup.stage(player));
        }
        map.offer(west);
        map.offer(east);
        assertTrue(map.choose(round, beasts.getLast(), 1, west::equals));
        assertFalse(lineup.deployed());
        assertEquals(NianShouRules.Outcome.PLAYING, lineup.rules.outcome(false));
        assertTrue(lineup.tryDeploy(group -> {
            assertEquals(beasts, group.stream().map(Login::id).toList());
            assertEquals(Map.of(beasts.getLast(), west, beasts.getFirst(), east), map.plan(beasts, this::space, s -> fail()));
            for (Login player : group) assertEquals(NianLineup.Stage.WAITING, lineup.stage(player));
            return true;
        }));
        for (Login player : players) assertEquals(NianLineup.Stage.PLAYING, lineup.stage(player));
        var killed = lineup.original(beasts.getFirst());
        lineup.rules.onZero(killed.id()).run();
        assertEquals(NianLineup.Stage.OUT, lineup.stage(killed));
        assertFalse(lineup.tryDeploy(group -> fail("阵亡不能触发二次部署")));
    }

    @Test void aReplacementLoginOrRetiredBeastNeverInheritsWaitingOrFightingRights() {
        var players = List.of(new Login(a), new Login(b));
        var lineup = new NianLineup<>(players, Login::id, NianSettings.DEFAULT, new Random(3));
        var beast = lineup.original(lineup.rules.beasts.getFirst());
        var replacement = new Login(beast.id());
        assertEquals(NianLineup.Stage.WAITING, lineup.stage(beast));
        assertEquals(NianLineup.Stage.OUT, lineup.stage(null));
        assertEquals(NianLineup.Stage.OUT, lineup.stage(new Login(UUID.randomUUID())));
        assertEquals(NianLineup.Stage.OUT, lineup.stage(replacement));
        lineup.retire(beast.id());
        assertEquals(NianLineup.Stage.OUT, lineup.stage(beast));
        assertEquals(NianLineup.Stage.OUT, lineup.stage(replacement));
        assertFalse(lineup.tryDeploy(group -> fail("无人待部署时不能重抽或复活")));
        assertEquals(NianShouRules.Outcome.DEFEATED, lineup.rules.outcome(false));
    }

    @Test void failedPlacementAndExceptionsNeverOpenCombatOrCountWaitingBeastsAsAbsent() {
        var players = List.of(new Login(a), new Login(b));
        var lineup = new NianLineup<>(players, Login::id, NianSettings.DEFAULT, new Random(13));
        var beast = lineup.original(lineup.rules.beasts.getFirst());
        assertFalse(lineup.tryDeploy(group -> false));
        assertThrows(IllegalStateException.class, () -> lineup.tryDeploy(group -> { throw new IllegalStateException(); }));
        assertFalse(lineup.deployed());
        assertEquals(NianLineup.Stage.WAITING, lineup.stage(beast));
        lineup.retire(beast.id().equals(a) ? b : a);
        assertEquals(NianShouRules.Outcome.ELIMINATED, lineup.rules.outcome(false));
        lineup.retire(beast.id());
        assertEquals(NianShouRules.Outcome.EMPTY, lineup.rules.outcome(false));
    }

    @Test void onlyCurrentOfferedIdsCanBeReservedAndChangingNeverDropsTheOldPickOnFailure() {
        map.offer(west);
        map.offer(west.add(.5, 0, 0));
        map.offer(east);
        map.offer(middle);
        assertEquals(3, map.sites.size());
        assertFalse(map.choose(UUID.randomUUID(), a, 1, p -> fail()));
        for (int id : new int[]{-1, 0, 4, Integer.MAX_VALUE}) assertFalse(map.choose(round, a, id, p -> fail()));
        assertTrue(map.choose(round, a, 1, west::equals));
        assertTrue(map.choose(round, b, 2, east::equals));
        assertTrue(map.taken(a, 2));
        assertFalse(map.taken(a, 1));
        assertEquals(List.of(east), map.others(a));
        assertFalse(map.choose(round, a, 2, p -> fail()));
        assertFalse(map.choose(round, a, 3, p -> false));
        assertEquals(1, map.selected(a));
        assertTrue(map.choose(round, a, 3, middle::equals));
        assertTrue(map.choose(round, b, 1, west::equals));
        map.retain(List.of(a));
        assertFalse(map.taken(a, 1));
        map.discard(3);
        assertEquals(0, map.selected(a));
        map.offer(middle);
        assertFalse(map.choose(round, a, 3, p -> true));
        assertTrue(map.choose(round, a, 4, middle::equals));
    }

    @Test void timeoutCannotStealAnotherReservationAndInvalidPicksAreRechecked() {
        map.offer(west);
        map.offer(middle);
        map.offer(east);
        assertTrue(map.choose(round, b, 1, p -> true));
        var order = List.of(a, b);
        assertEquals(Map.of(a, east, b, west), map.plan(order, this::space, s -> fail()));
        assertTrue(map.choose(round, a, 2, p -> true));
        assertEquals(Map.of(a, middle, b, west), map.plan(order, this::space, s -> fail()));
        obstacles.add(space(a, List.of()).body(middle));
        assertEquals(Map.of(a, east, b, west), map.plan(order, this::space, s -> fail()));
        obstacles.add(space(a, List.of()).body(east));
        assertTrue(map.plan(order, this::space, s -> null).isEmpty(), "禁止第一人先传、第二人无处可去");
    }

    @Test void noSafetyPeriodStillRequiresValidatedNonOverlappingEmergencySites() {
        var order = List.of(a, b);
        assertTrue(map.plan(order, this::space, s -> s.find(middle)).isEmpty());
        assertEquals(Map.of(a, middle, b, east), map.plan(order, this::space,
                s -> s.valid(middle) ? middle : s.find(east)));
    }

    @Test void packetsPreserveExactGridLinesHalfSlabsAndRoundScopedClose() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var state = new Snapshot(round, 457, 1, List.of(new Site(1, west, false),
                    new Site(300, new Vec3(14.5, 64.5, -31), true)));
            var close = new Snapshot(round, 0, 0, List.of());
            Snapshot.CODEC.encode(buffer, state);
            Snapshot.CODEC.encode(buffer, close);
            assertEquals(state, Snapshot.CODEC.decode(buffer));
            assertEquals(close, Snapshot.CODEC.decode(buffer));
            for (int id : new int[]{0, 300}) {
                var request = new Request(round, id);
                Request.CODEC.encode(buffer, request);
                assertEquals(request, Request.CODEC.decode(buffer));
            }
            assertEquals(0, buffer.readableBytes());
            for (int size : new int[]{-1, 33, Integer.MAX_VALUE}) {
                buffer.writeUUID(round);
                buffer.writeVarInt(500);
                buffer.writeVarInt(0);
                buffer.writeVarInt(size);
                assertThrows(IllegalArgumentException.class, () -> Snapshot.CODEC.decode(buffer));
            }
        } finally { buffer.release(); }
    }
}
