package org.agmas.noellesroles.game.roles.shinjuku;

import io.wifi.starrailexpress.game.modes.ProceduralMapPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.agmas.noellesroles.game.roles.shinjuku.ShinjukuPassage.*;
import static org.junit.jupiter.api.Assertions.*;

class ShinjukuPassageTest {
    @Test
    void pairedDoorsAreMatchedByExactRoomEvenWhenReinforced() {
        assertTrue(matches("Room 1", 1));
        assertTrue(matches("locked:alarmed:reinforced:Room 11", 11));
        assertFalse(matches("Room 11", 1));
        assertFalse(matches("other:Room 1", 1));
        assertFalse(matches("Room 1", null));
        assertFalse(matches(null, 1));
    }

    @Test
    void doorHingeNeverSelectsTheBedroomInsteadOfTheCorridor() {
        for (int sign : new int[]{1, -1}) {
            Spot found = outside(3 * sign, (n, l) -> Math.abs(n) == 1 ? 64.0625 : Double.NaN);
            assertEquals(new Spot(-sign, 0, 64.0625), found);
            assertNull(outside(3 * sign, (n, l) -> n == sign ? 64 : Double.NaN));
        }
    }

    @Test
    void bendsAndHalfStepsAreAllowedButWallsDropsAndTinyPocketsAreNot() {
        assertNull(outside(-1, (n, l) -> n == 1 && Math.abs(l) <= 1 ? 64 : Double.NaN));
        assertNull(outside(-1, (n, l) -> Math.abs(l) >= 2 || n >= 2 ? 63 : 64));
        Spot found = outside(-1, (n, l) -> {
            if (n == 1 && l == 1) return 64;
            if (n == 2 && l >= 1) return 64.5;
            return Double.NaN;
        });
        assertEquals(new Spot(1, 1, 64), found);
    }

    @Test
    void onlyRoomOnSameSideOfDoorCanBePried() {
        Floor corridor = (x,z) -> x==1 ? Double.NaN : 67;
        assertFalse(sharesRoom(3, 0, corridor));
        assertTrue(sharesRoom(-3, 0, corridor));
        assertTrue(sharesRoom(3, 0, (x,z) -> x==1 && z!=2 ? Double.NaN : 67));
        assertFalse(sharesRoom(3, 0, (x,z) -> x>=1 ? 68 : 67));
        assertFalse(sharesRoom(13, 0, (x,z) -> 67));
        assertFalse(sharesRoom(0, 0, (x,z) -> Double.NaN));
    }

    @Test void missingRoomUsesTheSavedTrainFloorNotTheArenaHeight() {
        var train = new AABB(-20, 60, -100, 20, 77, 100);
        var entry = new Vec3(-2.1, 65.0625, 28.9);
        var expected = new Vec3(-2.5, 65.0625, 28.5);
        var arena = new Vec3(8.5, 289, -727.5);
        for (Vec3 missing : new Vec3[]{null, arena}) {
            Vec3 feet = ShinjukuCorridor.atAnchor(train, missing, entry, pos -> {
                if (pos.equals(BlockPos.containing(arena))) return arena;
                return pos.equals(BlockPos.containing(entry)) ? expected : null;
            });
            assertEquals(expected, feet);
        }
        assertNull(ShinjukuCorridor.atAnchor(train, null, null, pos -> arena));
        assertNull(ShinjukuCorridor.atAnchor(train, arena, entry, pos -> arena));
    }

    @Test void nearbySafeRoomFloorWinsOverTheSavedEntryAndKeepsFractionalHeight() {
        var room = new Vec3(12.5, 64, -10.5);
        var entry = new Vec3(-1.5, 72, 18.5);
        var floor = BlockPos.containing(room).east();
        var expected = Vec3.atBottomCenterOf(floor).add(0, .5, 0);
        assertEquals(expected, ShinjukuCorridor.atAnchor(null, room, entry, pos -> {
            if (pos.equals(floor)) return expected;
            return pos.equals(BlockPos.containing(entry)) ? entry : null;
        }));
    }

    @Test void onlyConfiguredRoomsWithSupportInsideTheTrainAreEligible() {
        var train = new AABB(0, 60, -10, 18, 68, 10);
        var anchors = new HashMap<Integer, Vec3>();
        for (int id = 0; id <= 7; id++) anchors.put(id, new Vec3(id + .5, 64, 3.5));
        anchors.put(3, null);
        anchors.put(4, new Vec3(100.5, 64, 3.5));
        anchors.put(5, new Vec3(5.5, 66, 3.5));
        var rooms = ShinjukuCorridor.safeRooms(train, anchors, 6, floor -> {
            if (floor.getX() == 2 || floor.getY() != 64) return null;
            return Vec3.atBottomCenterOf(floor).add(0, floor.getX() == 6 ? .5 : 1, 0);
        });
        assertEquals(Map.of(1, new Vec3(1.5, 65, 3.5), 6, new Vec3(6.5, 64.5, 3.5)), rooms);
        assertFalse(ShinjukuCorridor.inTrain(train, new Vec3(.2, 62, 0)));
        assertFalse(ShinjukuCorridor.inTrain(train, new Vec3(2, 66.5, 0)));
        assertFalse(ShinjukuCorridor.inTrain(train, new Vec3(Double.NaN, 64, 0)));
        assertNull(ShinjukuCorridor.atAnchor(train, anchors.get(1), null, floor -> new Vec3(1.5, 66, 3.5)));
        assertNull(ShinjukuCorridor.atAnchor(train, anchors.get(1), null, floor -> new Vec3(1.5, 62, 3.5)));
    }

    @Test void neitherShinjukuBandCanBecomeAReturnPositionEvenWithoutAreaMetadata() {
        for (var corner : new BlockPos[]{ProceduralMapPlacement.SHINJUKU_ARENA_ORIGIN,
                ProceduralMapPlacement.SHINJUKU_ARENA_SOUTH_ORIGIN}) {
            var arena = Vec3.atCenterOf(corner.offset(102, 1, 102));
            assertFalse(ShinjukuCorridor.inTrain(null, arena));
            assertNull(ShinjukuCorridor.atAnchor(null, arena, arena, floor -> fail("不应加载新宿地板")));
        }
    }

    @Test void randomRoomsExcludeOwnAndBodyUnlessThereIsNoAlternative() {
        var first = new Vec3(1, 65, 0);
        var second = new Vec3(8, 65, 0);
        var third = new Vec3(15, 65, 0);
        var rooms = Map.of(1, first, 2, second, 3, third);
        assertEquals(1, ShinjukuCorridor.chooseRoom(rooms, 1, false, null, n -> fail()));
        assertEquals(Set.of(2, 3), Set.of(ShinjukuCorridor.chooseRoom(rooms, 1, true, null, n -> 0),
                ShinjukuCorridor.chooseRoom(rooms, 1, true, null, n -> n - 1)));
        assertEquals(3, ShinjukuCorridor.chooseRoom(rooms, 1, true, second, n -> 0));
        assertEquals(1, ShinjukuCorridor.chooseRoom(Map.of(1, first, 2, second), 1, true, second, n -> 0));
        assertEquals(1, ShinjukuCorridor.chooseRoom(Map.of(1, first), null, true, first, n -> 0));
        assertNull(ShinjukuCorridor.chooseRoom(Map.of(), null, true, null, n -> fail()));
    }
}
