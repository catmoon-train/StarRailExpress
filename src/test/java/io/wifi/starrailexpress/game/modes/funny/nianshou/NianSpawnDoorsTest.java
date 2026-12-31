package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSpawnDoors.Door;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class NianSpawnDoorsTest {
    private static final AABB PLAY = new AABB(-20, 0, -20, 20, 12, 20);
    private static final Vec3 WEST = new Vec3(1, 1, 1), EAST = new Vec3(6, 1, 1);
    private static final Map<Integer, Vec3> ROOMS = Map.of(1, WEST.add(0, -1, 0), 11, EAST.add(0, -1, 0));
    private static final Door WEST_DOOR = new Door(new BlockPos(1, 1, 6), Direction.SOUTH, "Room 1");
    private static final Door SECOND_LEAF = new Door(new BlockPos(2, 1, 6), Direction.NORTH, "Room 1");
    private static final Door EAST_DOOR = new Door(new BlockPos(6, 1, 6), Direction.SOUTH, "Room 11");
    private static final List<Door> DOORS = List.of(WEST_DOOR, SECOND_LEAF, EAST_DOOR);
    private static final NianSpawnSpace.Floor FLOOR = new NianSpawnSpace.Floor() {
        @Override public List<AABB> shapes(int x, int y, int z) {
            return y == 0 ? List.of(new AABB(0, 0, 0, 1, 1, 1)) : List.of();
        }
        @Override public boolean clear(AABB box) {
            // 两间相邻包厢，门所在整行不可穿过；左房间有需要绕行的家具。
            return box.minX >= 0 && box.maxX <= 9 && box.minZ >= 0 && box.maxZ <= 6
                    && (box.maxX <= 4 || box.minX >= 5) && !box.intersects(new AABB(2, 1, 3, 3, 3, 4));
        }
    };

    private static Set<BlockPos> exits(Vec3 landing) {
        var floor = NianSpawnSpace.roomFloor(FLOOR, PLAY, landing, 12);
        return NianSpawnDoors.exits(floor, ROOMS, 11, false, DOORS);
    }

    @Test void finalLandingChoosesItsRoomNotThePinNumberOrNearestDoorAcrossAWall() {
        assertEquals(Set.of(WEST_DOOR.pos(), SECOND_LEAF.pos()), exits(new Vec3(3.0, 1, 1.5)));
        assertEquals(Set.of(EAST_DOOR.pos()), exits(EAST));
        var floor = NianSpawnSpace.roomFloor(FLOOR, PLAY, WEST, 12);
        var neighbor = new Door(new BlockPos(0, 1, 6), Direction.NORTH, "Room 11");
        var upstairs = new Door(WEST_DOOR.pos().above(3), Direction.SOUTH, "Room 1");
        var locked = new Door(WEST_DOOR.pos(), Direction.SOUTH, "reinforced:Room 1");
        assertTrue(NianSpawnDoors.exits(floor, ROOMS, 11, false, List.of(neighbor, upstairs, locked)).isEmpty());
        assertTrue(NianSpawnDoors.exits(floor, Map.of(1, WEST, 2, WEST.add(1, 0, 0)), 2, true, DOORS).isEmpty());
        assertTrue(NianSpawnDoors.exits(floor, Map.of(), 0, false, DOORS).isEmpty());
    }

    @Test void randomTrainUsesFeetAndAnUnnumberedExitMustBeUnambiguous() {
        var floor = NianSpawnSpace.roomFloor(FLOOR, PLAY, WEST, 12);
        var a = new Door(WEST_DOOR.pos(), WEST_DOOR.facing(), "");
        var b = new Door(SECOND_LEAF.pos(), SECOND_LEAF.facing(), "");
        var c = new Door(new BlockPos(0, 1, 6), Direction.NORTH, "");
        assertEquals(Set.of(a.pos()), NianSpawnDoors.exits(floor, Map.of(1, WEST), 1, true, List.of(a)));
        assertEquals(Set.of(a.pos(), b.pos()), NianSpawnDoors.exits(floor, Map.of(1, WEST), 1, true, List.of(b, a)));
        assertTrue(NianSpawnDoors.exits(floor, Map.of(1, WEST), 1, true, List.of(a, b, c)).isEmpty());
        assertEquals(Set.of(WEST_DOOR.pos()), NianSpawnDoors.exits(floor, Map.of(1, WEST), 1, true, List.of(WEST_DOOR, c)));
    }

    @Test void reassignedSpawnOpensOnlyTheFinalRoomAndFirstRoarKeepsItsFullCharge() {
        var lineup = new NianLineup<>(List.of(new UUID(0, 1), new UUID(0, 2)), p -> p,
                NianSettings.DEFAULT, new java.util.Random(1));
        var rules = lineup.rules;
        UUID beast = rules.beasts.getFirst();
        var round = UUID.randomUUID();
        var bookings = new NianSpawnBookings(round);
        bookings.offer(EAST); // 选点 1 号实际在 11 号房。
        bookings.offer(WEST);
        assertTrue(bookings.choose(round, beast, 1, p -> true));
        var occupied = new ArrayList<AABB>();
        var space = new NianSpawnSpace(FLOOR, PLAY, 1.25, 1.8, occupied);
        assertTrue(space.valid(WEST));
        assertTrue(space.valid(EAST));
        var original = bookings.plan(List.of(beast), (id, other) -> space, s -> null);
        assertEquals(EAST, original.get(beast));
        assertEquals(Set.of(EAST_DOOR.pos()), exits(original.get(beast)));
        occupied.add(space.body(EAST));
        var replacement = bookings.plan(List.of(beast), (id, other) -> space, s -> null);
        assertEquals(WEST, replacement.get(beast));
        assertTrue(lineup.tryDeploy(group -> replacement.keySet().containsAll(group)));
        assertEquals(Set.of(WEST_DOOR.pos(), SECOND_LEAF.pos()), exits(replacement.get(beast)));
        assertFalse(lineup.tryDeploy(group -> fail("不能再次部署并开门")));
        assertEquals(NianMovement.NORMAL, rules.movement(beast, 0));
        assertEquals(0, rules.use(beast, NianShouRules.Skill.ROAR, 0, 240));
        assertEquals(NianShouRules.Skill.ROAR, rules.takeStrike(beast, 8));
        assertEquals(1, rules.roarDoors(beast, 8, () -> 1).opened());
    }
}
