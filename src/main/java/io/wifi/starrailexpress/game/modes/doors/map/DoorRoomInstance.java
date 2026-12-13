package io.wifi.starrailexpress.game.modes.doors.map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

import java.util.*;

/**
 * 单个已生成的 Door 模式酒店房间运行时状态。
 */
public final class DoorRoomInstance {
    public final int roomNumber;
    public final DoorRoomPlanner.PlannedRoom plan;
    public final AABB worldBounds;
    public final BlockPos entrySpawnPos;
    public final BlockPos exitDoorLowerPos;
    public final boolean milestone;

    public boolean locked;
    public boolean darkRoom;
    /** 房间生成时是否天生暗房（温室等）：停电到期复电时用于恢复原本明暗。 */
    public final boolean initialDark;
    public boolean darkDrainDoubled;
    public boolean doorOpened;
    public boolean culled;

    public final List<BlockPos> lampPositions = new ArrayList<>();
    public final List<BlockPos> wardrobePositions = new ArrayList<>();
    public final Map<BlockPos, Direction> wardrobeFacings = new HashMap<>();
    public final Map<BlockPos, Set<UUID>> wardrobeOccupants = new HashMap<>();
    public final Map<BlockPos, Long> wardrobeLockedUntil = new HashMap<>();
    public final Map<BlockPos, UUID> ambushingHideKillers = new HashMap<>();
    public final Map<BlockPos, Integer> wardrobeStashCounts = new HashMap<>();
    public final Map<BlockPos, Set<UUID>> wardrobeStashSearchedBy = new HashMap<>();

    public final Set<BlockPos> bedHidePositions = new HashSet<>();
    public final Map<BlockPos, UUID> bedOccupants = new HashMap<>();

    public final Set<BlockPos> drawerPositions = new HashSet<>();
    public final Set<BlockPos> searchedDrawers = new HashSet<>();
    public final Map<BlockPos, Integer> drawerSearchCounts = new HashMap<>();
    public final Map<BlockPos, Set<UUID>> drawerSearchedBy = new HashMap<>();
    public BlockPos keyHintDrawerPos;

    public final List<BlockPos> foodPlatterPositions = new ArrayList<>();
    public final List<BlockPos> drinkTrayPositions = new ArrayList<>();
    public int platterRefillsUsed = 0;
    public final Set<BlockPos> healingSanctuaryPositions = new HashSet<>();
    public long rallyCountdownStartTick = -1L;

    public final Set<BlockPos> puzzleSwitchPositions = new HashSet<>();
    public final Set<BlockPos> activatedPuzzleSwitches = new HashSet<>();

    public final Map<BlockPos, Integer> fakeDoorNumbers = new HashMap<>();
    public final List<BlockPos> elevatorZonePositions = new ArrayList<>();
    public final List<UUID> spawnedEntityIds = new ArrayList<>();
    public UUID doorLabelEntityId;
    public UUID sanctuaryCrystalId;
    public UUID sanctuaryRingId;

    public DoorRoomInstance(
            DoorRoomPlanner.PlannedRoom plan,
            AABB worldBounds,
            BlockPos entrySpawnPos,
            BlockPos exitDoorLowerPos
    ) {
        this.roomNumber = plan.roomNumber();
        this.plan = plan;
        this.worldBounds = worldBounds;
        this.entrySpawnPos = entrySpawnPos;
        this.exitDoorLowerPos = exitDoorLowerPos;
        this.locked = plan.initialLocked();
        this.darkRoom = plan.initialDark();
        this.initialDark = plan.initialDark();
        this.milestone = plan.type() == DoorRoomPlanner.RoomType.RECEPTION_LOBBY
                || plan.type() == DoorRoomPlanner.RoomType.INFIRMARY_OUTPOST
                || plan.type() == DoorRoomPlanner.RoomType.GRAND_LIBRARY
                || plan.type() == DoorRoomPlanner.RoomType.JEFF_SHOP
                || plan.type() == DoorRoomPlanner.RoomType.GUIDING_CHAPEL
                || plan.type() == DoorRoomPlanner.RoomType.ELECTRICAL_ELEVATOR;
    }

    public Set<UUID> getWardrobeOccupantSet(BlockPos basePos) {
        return wardrobeOccupants.computeIfAbsent(basePos, k -> new HashSet<>());
    }

    public void resetDrawerKeyState(BlockPos pos) {
        searchedDrawers.remove(pos);
        drawerSearchCounts.remove(pos);
        drawerSearchedBy.remove(pos);
    }

    public boolean contains(double x, double y, double z) {
        return worldBounds.inflate(0.5).contains(x, y, z);
    }

    public int remainingPuzzleSwitches() {
        return Math.max(0, puzzleSwitchPositions.size() - activatedPuzzleSwitches.size());
    }
}
