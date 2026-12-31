package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.starrailexpress.content.block.PlaneSmallDoorBlock;
import io.wifi.starrailexpress.content.block.PlaneTrainDoorBlock;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block.TrainDoorBlock;
import io.wifi.starrailexpress.content.block.UpSmallDoorBlock;
import io.wifi.starrailexpress.content.block.UpTrainDoorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntSupplier;
import java.util.stream.IntStream;

import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouRules.*;
import static org.junit.jupiter.api.Assertions.*;

class NianRoarDoorsTest {
    private static final UUID FIRST = new UUID(0, 1), SECOND = new UUID(0, 2), HUNTER = new UUID(0, 3);
    private static final IntSupplier NO_SCAN = () -> fail("开门冷却中不应扫描或切换门");
    private final NianShouRules rules = new NianShouRules(IntStream.rangeClosed(1, 12).mapToObj(i -> new UUID(0, i)).toList());

    private long roar(UUID beast, long start) {
        assertEquals(0, rules.use(beast, Skill.ROAR, start, Skill.ROAR.cooldown));
        long impact = start + ROAR_WINDUP;
        assertEquals(Skill.ROAR, rules.takeStrike(beast, impact));
        return impact;
    }

    @Test void doorsCountFromImpactForSixtyGameSecondsButDamageStillWorksEveryTwelve() {
        assertEquals(240, Skill.ROAR.cooldown);
        assertEquals(6, Skill.ROAR.damage);
        long impact = roar(FIRST, 100);
        assertEquals(new DoorResult(3, 0), rules.roarDoors(FIRST, impact, () -> 3));
        assertEquals(1, rules.use(FIRST, Skill.ROAR, 339, Skill.ROAR.cooldown));
        long next = roar(FIRST, 340);
        assertTrue(rules.allowHit(FIRST, HUNTER, Skill.ROAR, next));
        for (int i = 0; i < 3; i++) {
            assertEquals(new DoorResult(0, 48), rules.roarDoors(FIRST, next, NO_SCAN));
        }
        assertEquals(2, rules.roarDoors(FIRST, impact + 1179, NO_SCAN).remainingSeconds());
        assertEquals(1, rules.roarDoors(FIRST, impact + 1199, NO_SCAN).remainingSeconds());
        assertEquals(new DoorResult(1, 0), rules.roarDoors(FIRST, impact + 1200, () -> 1));
    }

    @Test void interruptedAndEmptyRoarsDoNotSpendDoorCooldownOrShareItBetweenBeasts() {
        assertEquals(0, rules.use(FIRST, Skill.ROAR, 0, Skill.ROAR.cooldown));
        assertTrue(rules.interrupt(FIRST, Skill.SHOT, ROAR_WINDUP - 1));
        assertNull(rules.takeStrike(FIRST, ROAR_WINDUP));
        assertEquals(new DoorResult(2, 0), rules.roarDoors(SECOND, roar(SECOND, 0), () -> 2));
        assertEquals(1, rules.use(FIRST, Skill.ROAR, 239, Skill.ROAR.cooldown));
        assertEquals(new DoorResult(0, 0), rules.roarDoors(FIRST, roar(FIRST, 240), () -> 0));
        assertEquals(new DoorResult(1, 0), rules.roarDoors(FIRST, roar(FIRST, 480), () -> 1));
        assertEquals(new DoorResult(0, 36), rules.roarDoors(SECOND, roar(SECOND, 480), NO_SCAN));
    }

    @Test void onlyPlainDoorTypesAndOrdinaryRoomKeysPass() {
        for (var type : List.of(SmallDoorBlock.class, UpSmallDoorBlock.class, PlaneSmallDoorBlock.class)) {
            assertTrue(NianRoarDoors.ordinary(type, ""));
            assertTrue(NianRoarDoors.ordinary(type, "Room 12"));
            assertFalse(NianRoarDoors.ordinary(type, null));
            for (var key : List.of("locked:", "locked:Room 1", "alarmed:Room 1", "reinforced:Room 1",
                    "reinforced:alarmed:locked:Room 1", "door_figure_lock", "VIP:1", "Room 1:locked:", "Room 0")) {
                assertFalse(NianRoarDoors.ordinary(type, key), key);
            }
        }
        for (var type : List.of(TrainDoorBlock.class, UpTrainDoorBlock.class, PlaneTrainDoorBlock.class)) {
            assertFalse(NianRoarDoors.ordinary(type, ""));
            assertFalse(NianRoarDoors.ordinary(type, "Room 1"));
        }
    }

    @Test void sphereAndFirstCollisionUseBothHalvesButNeverReachPastTheFirstDoorOrWall() {
        BlockPos front = new BlockPos(0, 64, 2), rear = front.south(2), edge = new BlockPos(6, 64, 0);
        BlockPos blocked = new BlockPos(-3, 64, 0), miss = new BlockPos(0, 64, -3);
        var candidates = Set.of(front, rear, edge, edge.above(), blocked, miss);
        var targets = NianRoarDoors.targets(new Vec3(.5, 64, .5), candidates::contains, end -> {
            BlockPos lower = BlockPos.containing(end).below();
            if (lower.equals(miss)) return BlockHitResult.miss(end, Direction.NORTH, lower);
            BlockPos hit = lower.equals(rear) ? front : lower.equals(blocked) ? blocked.east() : lower;
            if (lower.equals(edge)) hit = edge.above();
            return new BlockHitResult(end, Direction.NORTH, hit, false);
        });
        assertEquals(2, targets.size());
        assertEquals(Set.of(front, edge), Set.copyOf(targets));
    }
}
