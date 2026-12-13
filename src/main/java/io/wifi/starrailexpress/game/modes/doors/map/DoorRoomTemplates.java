package io.wifi.starrailexpress.game.modes.doors.map;
import io.wifi.utils.SreI18n;

import com.mojang.math.Transformation;
import io.wifi.starrailexpress.content.block.CabinetBlock;
import io.wifi.starrailexpress.content.block.FacingLightBlock;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block.ToggleableFacingLightBlock;
import io.wifi.starrailexpress.content.block_entity.BeveragePlateBlockEntity;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.game.modes.doors.DoorScalingProfile;
import io.wifi.starrailexpress.game.modes.doors.economy.DoorJeffShopManager;
import io.wifi.starrailexpress.index.TMMBlocks;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.Filterable;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.content.block.scene.TreadmillMachineBlock;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;
import java.util.function.Consumer;

/**
 * 将 PlannedRoom 编译为分 tick 放置指令列表与房间附属元数据（随玩家档位动态调整家具与机关密度）。
 */
public final class DoorRoomTemplates {
    public record BlockPlacement(BlockPos pos, BlockState state) {
    }

    public record CompiledRoom(
            DoorRoomInstance instance,
            List<BlockPlacement> placements,
            List<Consumer<ServerLevel>> postTasks
    ) {
    }

    private DoorRoomTemplates() {
    }

    public static CompiledRoom compile(BlockPos baseOrigin, DoorRoomPlanner.PlannedRoom plan, long seed) {
        return compile(baseOrigin, plan, seed, DoorScalingProfile.forPlayerCount(12));
    }

    public static CompiledRoom compile(BlockPos baseOrigin, DoorRoomPlanner.PlannedRoom plan,
                                       long seed, DoorScalingProfile profile) {
        DoorScalingProfile safeProfile = profile != null ? profile : DoorScalingProfile.forPlayerCount(12);
        Random rng = new Random(seed ^ (plan.roomNumber() * 0x9E3779B97F4A7C15L));
        int ox = baseOrigin.getX();
        int oy = baseOrigin.getY();
        int oz = baseOrigin.getZ();

        int minX = ox + plan.minX();
        int maxX = ox + plan.maxX();
        int minY = oy + plan.minY();
        int maxY = oy + plan.maxY();
        int minZ = oz + plan.minZ();
        int maxZ = oz + plan.maxZ();

        int entryX = ox + plan.entryLocalX();
        int exitX = ox + plan.exitLocalX();
        BlockPos entrySpawn = new BlockPos(entryX, minY + 1, minZ + 2);
        BlockPos exitDoorLower = new BlockPos(exitX, minY + 1, maxZ);

        DoorRoomInstance room = new DoorRoomInstance(
                plan,
                new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1),
                entrySpawn,
                exitDoorLower
        );

        List<BlockPlacement> list = new ArrayList<>(1800);
        List<Consumer<ServerLevel>> postTasks = new ArrayList<>();

        boolean isGreenhouse = plan.type() == DoorRoomPlanner.RoomType.GREENHOUSE_DARK;
        boolean isSanctuary = plan.type() == DoorRoomPlanner.RoomType.INFIRMARY_OUTPOST
                || plan.type() == DoorRoomPlanner.RoomType.GUIDING_CHAPEL;

        BlockState wallMain = isGreenhouse ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState()
                : (isSanctuary ? Blocks.QUARTZ_BRICKS.defaultBlockState() : TMMBlocks.MAHOGANY_PLANKS.defaultBlockState());
        BlockState wallBase = isGreenhouse ? Blocks.STONE_BRICKS.defaultBlockState() : TMMBlocks.SMOOTH_EBONY.defaultBlockState();
        BlockState floorEdge = isGreenhouse ? Blocks.PODZOL.defaultBlockState() : TMMBlocks.MAHOGANY_HERRINGBONE.defaultBlockState();
        BlockState carpet = isGreenhouse ? Blocks.GRASS_BLOCK.defaultBlockState()
                : (isSanctuary ? TMMBlocks.BLUE_MOQUETTE.defaultBlockState() : TMMBlocks.RED_MOQUETTE.defaultBlockState());
        BlockState ceiling = isGreenhouse ? TMMBlocks.HULL_GLASS.defaultBlockState() : TMMBlocks.DARK_MARBLE.defaultBlockState();
        BlockState pillar = isGreenhouse ? Blocks.DARK_OAK_LOG.defaultBlockState() : TMMBlocks.DARK_MARBLE.defaultBlockState();

        // 1. 房间外壳与地板/天花板
        int pathHalf = safeProfile.pathHalfWidth();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                boolean borderX = (x == minX || x == maxX);
                boolean borderZ = (z == minZ || z == maxZ);

                boolean onPath = isPathTile(x, z, entryX, exitX, minZ, maxZ, pathHalf);
                list.add(new BlockPlacement(new BlockPos(x, minY, z), onPath ? carpet : floorEdge));
                list.add(new BlockPlacement(new BlockPos(x, maxY, z), ceiling));

                for (int y = minY + 1; y < maxY; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (borderX || borderZ) {
                        boolean isCorner = borderX && borderZ;
                        BlockState wState = isCorner ? pillar : (y == minY + 1 ? wallBase : wallMain);
                        list.add(new BlockPlacement(pos, wState));
                    } else {
                        list.add(new BlockPlacement(pos, Blocks.AIR.defaultBlockState()));
                    }
                }
            }
        }

        // 2. 入口开口（房间 > 0 时打通 minZ 墙与前房间出口门对齐）
        if (plan.roomNumber() > 0) {
            list.add(new BlockPlacement(new BlockPos(entryX, minY + 1, minZ), Blocks.AIR.defaultBlockState()));
            list.add(new BlockPlacement(new BlockPos(entryX, minY + 2, minZ), Blocks.AIR.defaultBlockState()));
            list.add(new BlockPlacement(new BlockPos(entryX - 1, minY + 1, minZ), pillar));
            list.add(new BlockPlacement(new BlockPos(entryX - 1, minY + 2, minZ), pillar));
            list.add(new BlockPlacement(new BlockPos(entryX + 1, minY + 1, minZ), pillar));
            list.add(new BlockPlacement(new BlockPos(entryX + 1, minY + 2, minZ), pillar));
        }

        // 3. 出口门框与主木门（第 100 关改为铁质逃生电梯门）
        list.add(new BlockPlacement(new BlockPos(exitX - 1, minY + 1, maxZ), pillar));
        list.add(new BlockPlacement(new BlockPos(exitX - 1, minY + 2, maxZ), pillar));
        list.add(new BlockPlacement(new BlockPos(exitX + 1, minY + 1, maxZ), pillar));
        list.add(new BlockPlacement(new BlockPos(exitX + 1, minY + 2, maxZ), pillar));
        list.add(new BlockPlacement(new BlockPos(exitX, minY + 3, maxZ), TMMBlocks.DARK_MARBLE.defaultBlockState()));

        if (plan.roomNumber() < DoorRoomPlanner.TOTAL_DOORS) {
            BlockState doorBase = TMMBlocks.SMALL_WOOD_DOOR.defaultBlockState()
                    .setValue(SmallDoorBlock.FACING, Direction.SOUTH)
                    .setValue(SmallDoorBlock.OPEN, false)
                    .setValue(SmallDoorBlock.POWERED, false);
            list.add(new BlockPlacement(exitDoorLower, doorBase.setValue(SmallDoorBlock.HALF, DoubleBlockHalf.LOWER)));
            list.add(new BlockPlacement(exitDoorLower.above(), doorBase.setValue(SmallDoorBlock.HALF, DoubleBlockHalf.UPPER)));
            postTasks.add(level -> {
                if (level.getBlockEntity(exitDoorLower) instanceof SmallDoorBlockEntity sbe) {
                    sbe.setOpen(false);
                    sbe.setKeyName(room.locked ? ("door_" + (room.roomNumber + 1)) : "");
                }
                spawnDoorPlaque(level, room, exitDoorLower);
            });
        } else {
            BlockState elevatorDoor = TMMBlocks.ANTHRACITE_STEEL_DOOR.defaultBlockState()
                    .setValue(SmallDoorBlock.FACING, Direction.SOUTH)
                    .setValue(SmallDoorBlock.OPEN, false)
                    .setValue(SmallDoorBlock.POWERED, false);
            list.add(new BlockPlacement(exitDoorLower, elevatorDoor.setValue(SmallDoorBlock.HALF, DoubleBlockHalf.LOWER)));
            list.add(new BlockPlacement(exitDoorLower.above(), elevatorDoor.setValue(SmallDoorBlock.HALF, DoubleBlockHalf.UPPER)));
            postTasks.add(level -> {
                if (level.getBlockEntity(exitDoorLower) instanceof SmallDoorBlockEntity sbe) {
                    sbe.setOpen(false);
                    sbe.setKeyName("door_elevator_100");
                }
                spawnDoorPlaque(level, room, exitDoorLower);
            });
        }

        // 4. 照明灯具（温室不放电源灯，其余房放可控灯具）
        if (!isGreenhouse) {
            boolean lit = !room.darkRoom;
            int midZ = (minZ + maxZ) / 2;
            int centerX = ox + plan.centerX();
            placeLamp(list, room, new BlockPos(centerX, maxY - 1, midZ), Direction.DOWN, lit);
            if (maxZ - minZ >= 12) {
                placeLamp(list, room, new BlockPos(centerX, maxY - 1, minZ + 3), Direction.DOWN, lit);
                placeLamp(list, room, new BlockPos(centerX, maxY - 1, maxZ - 3), Direction.DOWN, lit);
            }
            placeWallLamp(list, room, new BlockPos(minX + 1, minY + 3, midZ), Direction.EAST, lit);
            placeWallLamp(list, room, new BlockPos(maxX - 1, minY + 3, midZ), Direction.WEST, lit);
        }

        // 5. 地面占位追踪表（保证入口、出口、主通路与 L 型隔断绝不被家具堵死）
        Set<BlockPos> occupiedFloor = new HashSet<>();
        int floorY = minY + 1;
        for (int z = minZ; z <= maxZ; z++) {
            for (int dx = -1; dx <= 1; dx++) {
                occupiedFloor.add(new BlockPos(entryX + dx, floorY, minZ + 1));
                occupiedFloor.add(new BlockPos(entryX + dx, floorY, minZ + 2));
                occupiedFloor.add(new BlockPos(exitX + dx, floorY, maxZ - 1));
                occupiedFloor.add(new BlockPos(exitX + dx, floorY, maxZ - 2));
            }
            occupiedFloor.add(new BlockPos(entryX, floorY, z));
            occupiedFloor.add(new BlockPos(exitX, floorY, z));
        }

        // L 型通道内部隔断墙
        if (plan.type() == DoorRoomPlanner.RoomType.L_CORNER_LEFT
                || plan.type() == DoorRoomPlanner.RoomType.L_CORNER_RIGHT) {
            int barrierZ = (minZ + maxZ) / 2;
            for (int x = minX + 1; x <= maxX - 1; x++) {
                boolean openGap = plan.type() == DoorRoomPlanner.RoomType.L_CORNER_LEFT
                        ? (x <= minX + 3)
                        : (x >= maxX - 3);
                for (int dz = -1; dz <= 1; dz++) {
                    occupiedFloor.add(new BlockPos(x, floorY, barrierZ + dz));
                }
                if (!openGap) {
                    for (int y = minY + 1; y < maxY; y++) {
                        list.add(new BlockPlacement(new BlockPos(x, y, barrierZ), wallMain));
                    }
                }
            }
        }

        // 6. 按房间类型填充核心内容
        switch (plan.type()) {
            case RECEPTION_LOBBY ->
                    populateReceptionLobby(list, postTasks, room, occupiedFloor, minX, maxX, minY, minZ, maxZ, safeProfile);
            case INFIRMARY_OUTPOST ->
                    populateSanctuaryOutpost(list, postTasks, room, occupiedFloor, minX, maxX, minY, minZ, maxZ, safeProfile, true);
            case GRAND_LIBRARY ->
                    populateGrandLibrary(list, postTasks, room, occupiedFloor, minX, maxX, minY, minZ, maxZ, safeProfile);
            case JEFF_SHOP ->
                    populateJeffShop(list, postTasks, room, occupiedFloor, minX, maxX, minY, minZ, maxZ, safeProfile);
            case GUIDING_CHAPEL ->
                    populateSanctuaryOutpost(list, postTasks, room, occupiedFloor, minX, maxX, minY, minZ, maxZ, safeProfile, false);
            case ELECTRICAL_ELEVATOR ->
                    populateElectricalRoom(list, postTasks, room, occupiedFloor, minX, maxX, minY, minZ, maxZ, safeProfile);
            case GREENHOUSE_DARK ->
                    populateGreenhouse(list, postTasks, room, occupiedFloor, minX, maxX, minY, minZ, maxZ, safeProfile, rng);
            default ->
                    populateNormalHotelRoom(list, postTasks, room, occupiedFloor, ox + plan.centerX(), minX, maxX, minY, minZ, maxZ, safeProfile, rng);
        }

        return new CompiledRoom(room, list, postTasks);
    }

    private static boolean isPathTile(int x, int z, int entryX, int exitX, int minZ, int maxZ, int pathHalf) {
        int midZ = (minZ + maxZ) / 2;
        if (z <= midZ && Math.abs(x - entryX) <= pathHalf) return true;
        if (z >= midZ && Math.abs(x - exitX) <= pathHalf) return true;
        if (Math.abs(z - midZ) <= Math.max(0, pathHalf - 1)
                && x >= Math.min(entryX, exitX) - pathHalf
                && x <= Math.max(entryX, exitX) + pathHalf) {
            return true;
        }
        return false;
    }

    private static void placeLamp(List<BlockPlacement> list, DoorRoomInstance room, BlockPos pos, Direction facing, boolean lit) {
        BlockState state = TMMBlocks.TRIMMED_LANTERN.defaultBlockState()
                .setValue(FacingLightBlock.FACING, facing)
                .setValue(FacingLightBlock.ACTIVE, lit)
                .setValue(ToggleableFacingLightBlock.LIT, lit);
        list.add(new BlockPlacement(pos, state));
        room.lampPositions.add(pos);
    }

    private static void placeWallLamp(List<BlockPlacement> list, DoorRoomInstance room, BlockPos pos, Direction facing, boolean lit) {
        BlockState state = TMMBlocks.WALL_LAMP.defaultBlockState()
                .setValue(FacingLightBlock.FACING, facing)
                .setValue(FacingLightBlock.ACTIVE, lit)
                .setValue(ToggleableFacingLightBlock.LIT, lit);
        list.add(new BlockPlacement(pos, state));
        room.lampPositions.add(pos);
    }

    private static void spawnDoorPlaque(ServerLevel level, DoorRoomInstance room, BlockPos doorLowerPos) {
        int displayNum = Math.min(DoorRoomPlanner.TOTAL_DOORS, room.roomNumber + 1);
        Display.TextDisplay display = EntityType.TEXT_DISPLAY.create(level);
        if (display != null) {
            display.setPos(doorLowerPos.getX() + 0.5, doorLowerPos.getY() + 2.42, doorLowerPos.getZ() - 0.52);
            display.setText(Component.literal(String.format("§e§l%04d", displayNum)));
            display.setBillboardConstraints(Display.BillboardConstraints.FIXED);
            display.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new Quaternionf().rotationY((float) Math.PI),
                    new Vector3f(1.0f, 1.0f, 1.0f),
                    new Quaternionf()));
            level.addFreshEntity(display);
            room.doorLabelEntityId = display.getUUID();
            room.spawnedEntityIds.add(display.getUUID());
        }
    }

    private static void spawnSanctuaryBeaconRig(ServerLevel level, DoorRoomInstance room, double cx, double cy, double cz) {
        Display.BlockDisplay core = EntityType.BLOCK_DISPLAY.create(level);
        if (core != null) {
            core.setPos(cx, cy, cz);
            core.setBlockState(Blocks.SEA_LANTERN.defaultBlockState());
            core.setBrightnessOverride(Brightness.FULL_BRIGHT);
            core.setTransformationInterpolationDuration(8);
            core.setGlowColorOverride(0x66F2FF);
            core.setGlowingTag(true);
            Quaternionf rot = new Quaternionf().rotateX(0.62f).rotateZ(0.62f);
            Vector3f half = new Vector3f(-0.26f, -0.26f, -0.26f);
            rot.transform(half);
            core.setTransformation(new Transformation(half, rot, new Vector3f(0.52f, 0.52f, 0.52f), new Quaternionf()));
            level.addFreshEntity(core);
            room.sanctuaryCrystalId = core.getUUID();
            room.spawnedEntityIds.add(core.getUUID());
        }
        Display.BlockDisplay ring = EntityType.BLOCK_DISPLAY.create(level);
        if (ring != null) {
            ring.setPos(cx, cy, cz);
            ring.setBlockState(Blocks.GOLD_BLOCK.defaultBlockState());
            ring.setBrightnessOverride(Brightness.FULL_BRIGHT);
            ring.setTransformationInterpolationDuration(8);
            Quaternionf rot = new Quaternionf().rotateX(0.35f);
            Vector3f half = new Vector3f(-0.46f, -0.06f, -0.46f);
            rot.transform(half);
            ring.setTransformation(new Transformation(half, rot, new Vector3f(0.92f, 0.12f, 0.92f), new Quaternionf()));
            level.addFreshEntity(ring);
            room.sanctuaryRingId = ring.getUUID();
            room.spawnedEntityIds.add(ring.getUUID());
        }
    }

    private static void populateReceptionLobby(List<BlockPlacement> list, List<Consumer<ServerLevel>> postTasks,
                                               DoorRoomInstance room, Set<BlockPos> occupied,
                                               int minX, int maxX, int minY, int minZ, int maxZ,
                                               DoorScalingProfile profile) {
        int floorY = minY + 1;
        int shopX = minX + 2;
        for (int dz = 4; dz <= 10; dz += 2) {
            BlockPos base = new BlockPos(shopX, floorY, minZ + dz);
            occupied.add(base);
            list.add(new BlockPlacement(base, TMMBlocks.BAR_TABLE.defaultBlockState()));
        }
        postTasks.add(level -> DoorJeffShopManager.spawnPreRunShop(level, room, shopX, floorY + 1, minZ + 4));

        tryPlaceCabinet(list, room, occupied, new BlockPos(maxX - 1, floorY, minZ + 4), Direction.WEST, true);
        tryPlaceCabinet(list, room, occupied, new BlockPos(maxX - 1, floorY, minZ + 6), Direction.WEST, true);
        tryPlaceWardrobe(list, postTasks, room, occupied, new BlockPos(maxX - 1, floorY, minZ + 9), Direction.WEST);
        if (profile.wardrobesMin() >= 3) {
            tryPlaceWardrobe(list, postTasks, room, occupied, new BlockPos(maxX - 1, floorY, maxZ - 3), Direction.WEST);
        }
        tryPlaceFoodPlatter(list, postTasks, room, occupied, new BlockPos(maxX - 2, floorY, minZ + 2), false);
        tryPlaceDrinkTray(list, postTasks, room, occupied, new BlockPos(maxX - 3, floorY, minZ + 2));
    }

    /**
     * 第 25 关医疗前哨站 / 第 75 关圣光礼拜堂：中央 3×3 圣光恢复区 + 侧翼商店 + 多餐盘与躲藏衣柜。
     */
    private static void populateSanctuaryOutpost(List<BlockPlacement> list, List<Consumer<ServerLevel>> postTasks,
                                                 DoorRoomInstance room, Set<BlockPos> occupied,
                                                 int minX, int maxX, int minY, int minZ, int maxZ,
                                                 DoorScalingProfile profile, boolean isOutpost25) {
        int floorY = minY + 1;
        int shopX = minX + 2;
        int shopEndDz = isOutpost25 ? 10 : 12;
        for (int dz = 4; dz <= shopEndDz; dz += 2) {
            BlockPos base = new BlockPos(shopX, floorY, minZ + dz);
            occupied.add(base);
            list.add(new BlockPlacement(base, TMMBlocks.BAR_TABLE.defaultBlockState()));
        }
        if (isOutpost25) {
            postTasks.add(level -> DoorJeffShopManager.spawnOutpostShop(level, room, shopX, floorY + 1, minZ + 4));
        } else {
            postTasks.add(level -> DoorJeffShopManager.spawnChapelShop(level, room, shopX, floorY + 1, minZ + 4));
        }

        // 中央 3×3 圣光休整平台 + 悬浮引导圣晶棱塔构装体
        int centerX = (minX + maxX) / 2;
        int centerZ = (minZ + maxZ) / 2;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos floorPos = new BlockPos(centerX + dx, minY, centerZ + dz);
                list.add(new BlockPlacement(floorPos, (dx == 0 && dz == 0)
                        ? Blocks.SEA_LANTERN.defaultBlockState()
                        : Blocks.GOLD_BLOCK.defaultBlockState()));
                room.healingSanctuaryPositions.add(floorPos.above());
                occupied.add(floorPos.above());
            }
        }
        postTasks.add(level -> spawnSanctuaryBeaconRig(level, room, centerX + 0.5, floorY + 2.1, centerZ + 0.5));

        tryPlaceFoodPlatter(list, postTasks, room, occupied, new BlockPos(maxX - 2, floorY, minZ + 4), true);
        tryPlaceDrinkTray(list, postTasks, room, occupied, new BlockPos(maxX - 2, floorY, minZ + 6));
        if (profile.playerCount() >= 18) {
            tryPlaceFoodPlatter(list, postTasks, room, occupied, new BlockPos(maxX - 2, floorY, maxZ - 5), true);
            tryPlaceDrinkTray(list, postTasks, room, occupied, new BlockPos(maxX - 2, floorY, maxZ - 3));
        }

        int placedWardrobes = 0;
        for (int z = minZ + 3; z <= maxZ - 3 && placedWardrobes < Math.max(2, profile.wardrobesMin() / 2 + 1); z += 3) {
            if (tryPlaceWardrobe(list, postTasks, room, occupied, new BlockPos(maxX - 1, floorY, z), Direction.WEST)) {
                placedWardrobes++;
            }
        }
    }

    private static void populateGrandLibrary(List<BlockPlacement> list, List<Consumer<ServerLevel>> postTasks,
                                             DoorRoomInstance room, Set<BlockPos> occupied,
                                             int minX, int maxX, int minY, int minZ, int maxZ,
                                             DoorScalingProfile profile) {
        int floorY = minY + 1;
        for (int z = minZ + 3; z <= maxZ - 3; z += 4) {
            for (int side : new int[]{minX + 2, maxX - 2}) {
                occupied.add(new BlockPos(side, floorY, z));
                for (int dy = 0; dy < 3; dy++) {
                    list.add(new BlockPlacement(new BlockPos(side, floorY + dy, z),
                            TMMBlocks.MAHOGANY_BOOKSHELF.defaultBlockState()));
                }
            }
        }

        // 随档位扩展密码电闸数量（4 / 5 / 6 / 8）
        List<BlockPos> candidates = List.of(
                new BlockPos(minX + 1, floorY + 1, minZ + 4),
                new BlockPos(maxX - 1, floorY + 1, minZ + 4),
                new BlockPos(minX + 1, floorY + 1, maxZ - 4),
                new BlockPos(maxX - 1, floorY + 1, maxZ - 4),
                new BlockPos(minX + 1, floorY + 1, (minZ + maxZ) / 2 - 2),
                new BlockPos(maxX - 1, floorY + 1, (minZ + maxZ) / 2 + 2),
                new BlockPos(minX + 1, floorY + 1, (minZ + maxZ) / 2 + 2),
                new BlockPos(maxX - 1, floorY + 1, (minZ + maxZ) / 2 - 2)
        );
        int switchCount = Math.min(candidates.size(), Math.max(4, profile.librarySwitches()));
        for (int i = 0; i < switchCount; i++) {
            BlockPos p = candidates.get(i);
            Direction face = (i % 2 == 0) ? Direction.EAST : Direction.WEST;
            list.add(new BlockPlacement(p, Blocks.LEVER.defaultBlockState()
                    .setValue(LeverBlock.FACE, AttachFace.WALL)
                    .setValue(LeverBlock.FACING, face)
                    .setValue(LeverBlock.POWERED, false)));
            room.puzzleSwitchPositions.add(p);
        }

        // 沿左右墙放置足量衣柜躲避 Figure
        int desired = Math.max(2, profile.wardrobesMin());
        int placed = 0;
        for (int z = minZ + 3; z <= maxZ - 3 && placed < desired; z += 3) {
            if (tryPlaceWardrobe(list, postTasks, room, occupied, new BlockPos(minX + 1, floorY, z), Direction.EAST)) {
                placed++;
            }
            if (placed < desired && tryPlaceWardrobe(list, postTasks, room, occupied, new BlockPos(maxX - 1, floorY, z), Direction.WEST)) {
                placed++;
            }
        }
    }

    private static void populateJeffShop(List<BlockPlacement> list, List<Consumer<ServerLevel>> postTasks,
                                         DoorRoomInstance room, Set<BlockPos> occupied,
                                         int minX, int maxX, int minY, int minZ, int maxZ,
                                         DoorScalingProfile profile) {
        int floorY = minY + 1;
        int counterX = minX + 2;
        for (int z = minZ + 3; z <= minZ + 12; z++) {
            BlockPos cPos = new BlockPos(counterX, floorY, z);
            occupied.add(cPos);
            list.add(new BlockPlacement(cPos, TMMBlocks.MAHOGANY_PLANKS.defaultBlockState()));
        }
        postTasks.add(level -> DoorJeffShopManager.spawnJeffShop(level, room, counterX, floorY + 1, minZ + 3));

        tryPlaceFoodPlatter(list, postTasks, room, occupied, new BlockPos(maxX - 2, floorY, minZ + 4), true);
        tryPlaceDrinkTray(list, postTasks, room, occupied, new BlockPos(maxX - 2, floorY, minZ + 6));
        if (profile.playerCount() >= 18) {
            tryPlaceFoodPlatter(list, postTasks, room, occupied, new BlockPos(maxX - 2, floorY, maxZ - 5), true);
            tryPlaceDrinkTray(list, postTasks, room, occupied, new BlockPos(maxX - 2, floorY, maxZ - 3));
        }
        tryPlaceWardrobe(list, postTasks, room, occupied, new BlockPos(maxX - 1, floorY, minZ + 9), Direction.WEST);
        if (profile.wardrobesMin() >= 3) {
            tryPlaceWardrobe(list, postTasks, room, occupied, new BlockPos(maxX - 1, floorY, maxZ - 4), Direction.WEST);
        }
    }

    private static void populateElectricalRoom(List<BlockPlacement> list, List<Consumer<ServerLevel>> postTasks,
                                               DoorRoomInstance room, Set<BlockPos> occupied,
                                               int minX, int maxX, int minY, int minZ, int maxZ,
                                               DoorScalingProfile profile) {
        int floorY = minY + 1;
        int midZ = (minZ + maxZ) / 2;
        List<BlockPos> breakers = List.of(
                new BlockPos(minX + 1, floorY + 1, minZ + 4),
                new BlockPos(maxX - 1, floorY + 1, minZ + 4),
                new BlockPos(minX + 1, floorY + 1, midZ),
                new BlockPos(maxX - 1, floorY + 1, midZ),
                new BlockPos(minX + 1, floorY + 1, maxZ - 4),
                new BlockPos(maxX - 1, floorY + 1, maxZ - 4)
        );
        int breakerCount = Math.min(breakers.size(), Math.max(3, profile.electricalSwitches()));
        for (int i = 0; i < breakerCount; i++) {
            BlockPos p = breakers.get(i);
            Direction face = (i % 2 == 0) ? Direction.EAST : Direction.WEST;
            list.add(new BlockPlacement(p, Blocks.LEVER.defaultBlockState()
                    .setValue(LeverBlock.FACE, AttachFace.WALL)
                    .setValue(LeverBlock.FACING, face)
                    .setValue(LeverBlock.POWERED, false)));
            room.puzzleSwitchPositions.add(p);
        }

        // 12/24/32 人采用更大的 5×5 逃生电梯撤离轿厢平台
        int ex = room.exitDoorLowerPos.getX();
        int r = profile.elevatorPadRadius();
        int ez = Math.max(minZ + r + 2, maxZ - r - 1);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int px = Math.max(minX + 1, Math.min(maxX - 1, ex + dx));
                int pz = Math.max(minZ + 1, Math.min(maxZ - 1, ez + dz));
                BlockPos pad = new BlockPos(px, minY, pz);
                list.add(new BlockPlacement(pad, (dx == 0 && dz == 0)
                        ? Blocks.GOLD_BLOCK.defaultBlockState()
                        : Blocks.EMERALD_BLOCK.defaultBlockState()));
                room.elevatorZonePositions.add(pad.above());
                occupied.add(pad.above());
            }
        }

        int wDesired = Math.max(2, profile.wardrobesMin() / 2 + 1);
        int wPlaced = 0;
        for (int z = minZ + 3; z <= maxZ - 3 && wPlaced < wDesired; z += 3) {
            if (tryPlaceWardrobe(list, postTasks, room, occupied, new BlockPos(maxX - 1, floorY, z), Direction.WEST)) {
                wPlaced++;
            }
            if (wPlaced < wDesired && tryPlaceWardrobe(list, postTasks, room, occupied, new BlockPos(minX + 1, floorY, z), Direction.EAST)) {
                wPlaced++;
            }
        }
    }

    private static void populateGreenhouse(List<BlockPlacement> list, List<Consumer<ServerLevel>> postTasks,
                                           DoorRoomInstance room, Set<BlockPos> occupied,
                                           int minX, int maxX, int minY, int minZ, int maxZ,
                                           DoorScalingProfile profile, Random rng) {
        int floorY = minY + 1;
        int wTarget = Math.max(2, profile.wardrobesMin());
        int placedW = 0;
        for (int z = minZ + 3; z <= maxZ - 3 && placedW < wTarget; z += 3) {
            if (tryPlaceWardrobe(list, postTasks, room, occupied, new BlockPos(minX + 1, floorY, z), Direction.EAST)) placedW++;
            if (placedW < wTarget && tryPlaceWardrobe(list, postTasks, room, occupied, new BlockPos(maxX - 1, floorY, z), Direction.WEST)) placedW++;
        }

        int dTarget = Math.max(2, profile.drawersMin() / 2 + 1);
        int placedD = 0;
        for (int z = minZ + 4; z <= maxZ - 3 && placedD < dTarget; z += 3) {
            if (tryPlaceCabinet(list, room, occupied, new BlockPos(minX + 1, floorY, z), Direction.EAST, false)) placedD++;
            if (placedD < dTarget && tryPlaceCabinet(list, room, occupied, new BlockPos(maxX - 1, floorY, z), Direction.WEST, false)) placedD++;
        }

        if (rng.nextFloat() < 0.65f || profile.playerCount() >= 18) {
            tryPlaceDrinkTray(list, postTasks, room, occupied, new BlockPos(maxX - 2, floorY, minZ + 3));
        }
    }

    private static void populateNormalHotelRoom(List<BlockPlacement> list, List<Consumer<ServerLevel>> postTasks,
                                                DoorRoomInstance room, Set<BlockPos> occupied, int centerX,
                                                int minX, int maxX, int minY, int minZ, int maxZ,
                                                DoorScalingProfile profile, Random rng) {
        int floorY = minY + 1;
        int midZ = (minZ + maxZ) / 2;

        // 1. 沿两侧贴墙点位分布足量高大躲藏衣柜
        List<BlockPos> wallSlots = new ArrayList<>();
        for (int z = minZ + 3; z <= maxZ - 3; z += 2) {
            wallSlots.add(new BlockPos(minX + 1, floorY, z));
            wallSlots.add(new BlockPos(maxX - 1, floorY, z));
        }
        Collections.shuffle(wallSlots, rng);

        int wardrobeTarget = profile.wardrobesMin()
                + rng.nextInt(Math.max(1, profile.wardrobesMax() - profile.wardrobesMin() + 1));
        if (room.darkRoom) {
            wardrobeTarget = Math.max(wardrobeTarget, profile.wardrobesMax());
        }
        int slotIdx = 0;
        int wardrobesPlaced = 0;
        while (slotIdx < wallSlots.size() && wardrobesPlaced < wardrobeTarget) {
            BlockPos wp = wallSlots.get(slotIdx++);
            Direction face = wp.getX() < centerX ? Direction.EAST : Direction.WEST;
            if (tryPlaceWardrobe(list, postTasks, room, occupied, wp, face)) {
                wardrobesPlaced++;
            }
        }

        // 2. 沿剩余侧墙位放可搜刮抽屉/储物柜（上锁房指定一个必出钥匙）
        int drawerTarget = profile.drawersMin()
                + rng.nextInt(Math.max(1, profile.drawersMax() - profile.drawersMin() + 1));
        int drawersPlaced = 0;
        while (slotIdx < wallSlots.size() && drawersPlaced < drawerTarget) {
            BlockPos dp = wallSlots.get(slotIdx++);
            Direction face = dp.getX() < centerX ? Direction.EAST : Direction.WEST;
            if (tryPlaceCabinet(list, room, occupied, dp, face, rng.nextBoolean())) {
                drawersPlaced++;
                if (room.locked && room.keyHintDrawerPos == null) {
                    room.keyHintDrawerPos = dp;
                }
            }
        }
        if (room.locked && room.keyHintDrawerPos == null) {
            // 兜底确保上锁房必定有一个抽屉藏有对应门牌钥匙
            for (int z = minZ + 3; z <= maxZ - 3; z++) {
                BlockPos fallback = new BlockPos(minX + 1, floorY, z);
                if (tryPlaceCabinet(list, room, occupied, fallback, Direction.EAST, true)) {
                    room.keyHintDrawerPos = fallback;
                    break;
                }
            }
        }

        // 3. 铺设多张可钻床底/休息的双格床铺（先放床，确保 24/32 人局每房具备充裕备用躲藏点）
        List<BlockPos> interiorCandidates = buildInteriorCandidateList(centerX, minX, maxX, floorY, minZ, maxZ, midZ, rng);
        int bedTarget = profile.bedsPerRoom();
        int bedsPlaced = 0;
        for (BlockPos bp : interiorCandidates) {
            if (bedsPlaced >= bedTarget) break;
            Direction dir = (bp.getZ() >= maxZ - 4) ? Direction.NORTH : Direction.SOUTH;
            if (tryPlaceBed(list, room, occupied, bp, dir)) {
                bedsPlaced++;
            }
        }

        // 4. 在室内不重叠候选中放置任务方块（24/32人保底齐备 跑步机 + 食物盘 + 饮料盘）
        int tasksTarget = profile.taskSpots();
        int tasksPlaced = 0;
        boolean placedTreadmill = false;
        boolean placedFood = false;
        boolean placedDrink = false;

        for (BlockPos sp : interiorCandidates) {
            if (tasksPlaced >= tasksTarget) break;
            if (occupied.contains(sp)) continue;

            if (!placedTreadmill) {
                Direction tDir = (sp.getZ() >= maxZ - 4) ? Direction.NORTH : Direction.SOUTH;
                if (tryPlaceTreadmill(list, occupied, sp, tDir)) {
                    placedTreadmill = true;
                    tasksPlaced++;
                    continue;
                }
            }
            if (!placedFood) {
                if (tryPlaceFoodPlatter(list, postTasks, room, occupied, sp, true)) {
                    placedFood = true;
                    tasksPlaced++;
                    continue;
                }
            }
            if (!placedDrink) {
                if (tryPlaceDrinkTray(list, postTasks, room, occupied, sp)) {
                    placedDrink = true;
                    tasksPlaced++;
                    continue;
                }
            }

            int pick = rng.nextInt(8);
            boolean ok = switch (pick) {
                case 0, 1 -> tryPlaceFoodPlatter(list, postTasks, room, occupied, sp, true);
                case 2, 3 -> tryPlaceDrinkTray(list, postTasks, room, occupied, sp);
                case 4 -> tryPlaceTreadmill(list, occupied, sp, Direction.SOUTH);
                case 5 -> tryPlaceSingleDecor(list, occupied, sp, TMMBlocks.RED_LEATHER_COUCH.defaultBlockState());
                case 6 -> tryPlaceSingleDecor(list, occupied, sp, TMMBlocks.LIGHT_TOILET.defaultBlockState());
                default -> tryPlaceLectern(list, postTasks, occupied, sp, sp.getX() < centerX ? Direction.EAST : Direction.WEST);
            };
            if (ok) {
                tasksPlaced++;
            }
        }

        if (rng.nextFloat() < 0.40f) {
            for (BlockPos sp : interiorCandidates) {
                if (tryPlaceSingleDecor(list, occupied, sp, Blocks.NOTE_BLOCK.defaultBlockState())) {
                    break;
                }
            }
        }
        if (rng.nextFloat() < 0.40f) {
            list.add(new BlockPlacement(new BlockPos(centerX, minY + 4, midZ),
                    TMMBlocks.STAINLESS_STEEL_SPRINKLER.defaultBlockState()));
        }
    }

    private static List<BlockPos> buildInteriorCandidateList(int centerX, int minX, int maxX,
                                                            int floorY, int minZ, int maxZ,
                                                            int midZ, Random rng) {
        List<BlockPos> candidates = new ArrayList<>();
        for (int x = minX + 2; x <= maxX - 2; x += 2) {
            for (int z = minZ + 3; z <= maxZ - 3; z += 2) {
                if (Math.abs(x - centerX) <= 1 && Math.abs(z - midZ) <= 1) continue;
                candidates.add(new BlockPos(x, floorY, z));
            }
        }
        Collections.shuffle(candidates, rng);
        return candidates;
    }

    private static boolean tryPlaceWardrobe(List<BlockPlacement> list, List<Consumer<ServerLevel>> postTasks,
                                            DoorRoomInstance room, Set<BlockPos> occupied,
                                            BlockPos pos, Direction facing) {
        if (occupied.contains(pos)) return false;
        occupied.add(pos);
        // 原版 DoorBlock 关门门板位于 FACING 反侧边缘，设成 facing.getOpposite() 让门板贴走廊侧并留出中空内腔
        BlockState doorState = Blocks.DARK_OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, facing.getOpposite())
                .setValue(DoorBlock.OPEN, false)
                .setValue(DoorBlock.POWERED, false)
                .setValue(DoorBlock.HINGE, DoorHingeSide.LEFT);
        list.add(new BlockPlacement(pos, doorState.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER)));
        list.add(new BlockPlacement(pos.above(), doorState.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER)));
        room.wardrobePositions.add(pos);
        room.wardrobeFacings.put(pos, facing);
        postTasks.add(level -> spawnWardrobeFrameDisplays(level, room, pos, facing));
        return true;
    }

    private static void spawnWardrobeFrameDisplays(ServerLevel level, DoorRoomInstance room,
                                                 BlockPos pos, Direction roomFacing) {
        BlockState frameMat = TMMBlocks.SMOOTH_EBONY.defaultBlockState();
        Direction sideDir = roomFacing.getClockWise();
        float sx = Math.abs(sideDir.getStepX()) > 0 ? 0.08f : 0.86f;
        float sz = Math.abs(sideDir.getStepZ()) > 0 ? 0.08f : 0.86f;
        double cx = pos.getX() + 0.5 - roomFacing.getStepX() * 0.07;
        double cz = pos.getZ() + 0.5 - roomFacing.getStepZ() * 0.07;
        for (int sign : new int[]{-1, 1}) {
            double px = cx + sideDir.getStepX() * 0.46 * sign - sx * 0.5;
            double pz = cz + sideDir.getStepZ() * 0.46 * sign - sz * 0.5;
            spawnStaticBoxDisplay(level, room, frameMat, px, pos.getY(), pz, sx, 2.0f, sz);
        }
        spawnStaticBoxDisplay(level, room, frameMat,
                pos.getX() + 0.01, pos.getY() + 1.98, pos.getZ() + 0.01,
                0.98f, 0.10f, 0.98f);
    }

    private static void spawnStaticBoxDisplay(ServerLevel level, DoorRoomInstance room, BlockState state,
                                              double x, double y, double z, float sx, float sy, float sz) {
        Display.BlockDisplay disp = EntityType.BLOCK_DISPLAY.create(level);
        if (disp == null) return;
        disp.setPos(x, y, z);
        disp.setBlockState(state);
        disp.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                new Quaternionf(),
                new Vector3f(sx, sy, sz),
                new Quaternionf()));
        level.addFreshEntity(disp);
        room.spawnedEntityIds.add(disp.getUUID());
    }

    private static boolean tryPlaceCabinet(List<BlockPlacement> list, DoorRoomInstance room,
                                           Set<BlockPos> occupied, BlockPos pos, Direction facing, boolean mahogany) {
        if (occupied.contains(pos)) return false;
        occupied.add(pos);
        BlockState state = (mahogany ? TMMBlocks.MAHOGANY_CABINET : TMMBlocks.BUBINGA_CABINET).defaultBlockState()
                .setValue(CabinetBlock.FACING, facing)
                .setValue(CabinetBlock.OPEN, false);
        list.add(new BlockPlacement(pos, state));
        room.drawerPositions.add(pos);
        return true;
    }

    private static boolean tryPlaceTreadmill(List<BlockPlacement> list, Set<BlockPos> occupied,
                                             BlockPos footPos, Direction facing) {
        BlockPos headPos = footPos.relative(facing);
        if (occupied.contains(footPos) || occupied.contains(headPos)) return false;
        occupied.add(footPos);
        occupied.add(headPos);
        BlockState base = ModSceneBlocks.TREADMILL.defaultBlockState().setValue(TreadmillMachineBlock.FACING, facing);
        list.add(new BlockPlacement(footPos, base.setValue(TreadmillMachineBlock.PART, BedPart.FOOT)));
        list.add(new BlockPlacement(headPos, base.setValue(TreadmillMachineBlock.PART, BedPart.HEAD)));
        return true;
    }

    private static boolean tryPlaceBed(List<BlockPlacement> list, DoorRoomInstance room, Set<BlockPos> occupied,
                                       BlockPos footPos, Direction facing) {
        BlockPos headPos = footPos.relative(facing);
        if (occupied.contains(footPos) || occupied.contains(headPos)) return false;
        occupied.add(footPos);
        occupied.add(headPos);
        BlockState base = TMMBlocks.RED_TRIMMED_BED.defaultBlockState().setValue(BedBlock.FACING, facing);
        list.add(new BlockPlacement(footPos, base.setValue(BedBlock.PART, BedPart.FOOT)));
        list.add(new BlockPlacement(headPos, base.setValue(BedBlock.PART, BedPart.HEAD)));
        room.bedHidePositions.add(footPos);
        room.bedHidePositions.add(headPos);
        return true;
    }

    private static boolean tryPlaceSingleDecor(List<BlockPlacement> list, Set<BlockPos> occupied,
                                               BlockPos pos, BlockState state) {
        if (occupied.contains(pos)) return false;
        occupied.add(pos);
        list.add(new BlockPlacement(pos, state));
        return true;
    }

    private static boolean tryPlaceFoodPlatter(List<BlockPlacement> list, List<Consumer<ServerLevel>> postTasks,
                                               DoorRoomInstance room, Set<BlockPos> occupied,
                                               BlockPos basePos, boolean withTable) {
        if (occupied.contains(basePos)) return false;
        occupied.add(basePos);
        BlockPos platterPos = withTable ? basePos.above() : basePos;
        if (withTable) {
            list.add(new BlockPlacement(basePos, TMMBlocks.COFFEE_TABLE.defaultBlockState()));
        }
        list.add(new BlockPlacement(platterPos, TMMBlocks.FOOD_PLATTER.defaultBlockState()));
        room.foodPlatterPositions.add(platterPos);
        postTasks.add(level -> {
            if (level.getBlockEntity(platterPos) instanceof BeveragePlateBlockEntity plate) {
                refillFoodPlate(plate);
            }
        });
        return true;
    }

    private static boolean tryPlaceDrinkTray(List<BlockPlacement> list, List<Consumer<ServerLevel>> postTasks,
                                             DoorRoomInstance room, Set<BlockPos> occupied, BlockPos basePos) {
        if (occupied.contains(basePos)) return false;
        occupied.add(basePos);
        list.add(new BlockPlacement(basePos, TMMBlocks.COFFEE_TABLE.defaultBlockState()));
        BlockPos trayPos = basePos.above();
        list.add(new BlockPlacement(trayPos, TMMBlocks.DRINK_TRAY.defaultBlockState()));
        room.drinkTrayPositions.add(trayPos);
        postTasks.add(level -> {
            if (level.getBlockEntity(trayPos) instanceof BeveragePlateBlockEntity plate) {
                refillDrinkPlate(plate);
            }
        });
        return true;
    }

    public static void refillFoodPlate(BeveragePlateBlockEntity plate) {
        plate.setDrink(false);
        plate.clearItems();
        plate.addItem(new ItemStack(Items.COOKED_BEEF));
        plate.addItem(new ItemStack(Items.BREAD));
        plate.addItem(new ItemStack(Items.COOKIE));
    }

    public static void refillDrinkPlate(BeveragePlateBlockEntity plate) {
        plate.setDrink(true);
        plate.clearItems();
        plate.addItem(new ItemStack(TMMItems.OLD_FASHIONED));
        plate.addItem(new ItemStack(TMMItems.MOJITO));
        plate.addItem(new ItemStack(TMMItems.CHAMPAGNE));
    }

    private static boolean tryPlaceLectern(List<BlockPlacement> list, List<Consumer<ServerLevel>> postTasks,
                                           Set<BlockPos> occupied, BlockPos pos, Direction facing) {
        if (occupied.contains(pos)) return false;
        occupied.add(pos);
        list.add(new BlockPlacement(pos, Blocks.LECTERN.defaultBlockState()
                .setValue(LecternBlock.FACING, facing)
                .setValue(LecternBlock.HAS_BOOK, true)));
        postTasks.add(level -> {
            if (level.getBlockEntity(pos) instanceof LecternBlockEntity lectern) {
                ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
                book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                        Filterable.passThrough(SreI18n.tr("sre.auto.6ff8a8371f29")),
                        "Guiding Light",
                        0,
                        List.of(Filterable.passThrough(Component.literal(SreI18n.tr("sre.auto.f3b470c709d7")))),
                        true));
                lectern.setBook(book);
            }
        });
        return true;
    }
}
