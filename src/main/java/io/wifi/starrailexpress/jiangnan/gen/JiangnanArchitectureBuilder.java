package io.wifi.starrailexpress.jiangnan.gen;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.api.AreasSettingUtils;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.content.block.*;
import io.wifi.starrailexpress.index.TMMBlocks;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import io.wifi.starrailexpress.jiangnan.block.*;
import io.wifi.starrailexpress.jiangnan.gen.JiangnanTownPlanner.Cell;
import io.wifi.starrailexpress.jiangnan.gen.JiangnanTownPlanner.TownPlan;
import io.wifi.starrailexpress.mapsystem.BlockStateSerializer;
import io.wifi.starrailexpress.mapsystem.MapBlockPayload;
import io.wifi.starrailexpress.mapsystem.MapPackageCodec;
import io.wifi.starrailexpress.mapsystem.MapPackageManifest;
import io.wifi.starrailexpress.skybox.SkyboxType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.agmas.noellesroles.content.block.VendingMachinesBlock;
import org.agmas.noellesroles.content.block.scene.TransportPointBlock;
import org.agmas.noellesroles.init.ModBlocks;
import org.agmas.noellesroles.init.ModSceneBlocks;

import java.util.*;

/** 将纯逻辑 TownPlan 编译为标准 .sremap 地图包（含局部坐标清单、稀疏段方块与完整 BE NBT）。 */
public final class JiangnanArchitectureBuilder {

    public static final BlockPos DEFAULT_WORLD_ORIGIN = new BlockPos(2000, 52, 2000);

    private JiangnanArchitectureBuilder() {
    }

    public static MapPackageCodec.MapPackage compile(TownPlan plan, HolderLookup.Provider registryLookup) {
        Map<Cell, BlockState> stateTable = buildStateTable();
        Map<BlockState, String> encodedCache = new IdentityHashMap<>();
        MapBlockPayload.Builder payloadBuilder = new MapBlockPayload.Builder(plan.width, plan.height, plan.depth);

        List<MapPackageManifest.IntPos> resetPoints = new ArrayList<>();
        List<MapPackageManifest.TaskPointEntry> taskPoints = new ArrayList<>();
        Set<String> availableMinigames = new LinkedHashSet<>();

        Map<Long, JiangnanTownPlanner.DoorData> doorByPos = new HashMap<>();
        for (JiangnanTownPlanner.DoorData d : plan.doors) {
            doorByPos.put(packPos(d.x(), d.y(), d.z()), d);
        }
        Map<Long, JiangnanTownPlanner.PlatterData> platterByPos = new HashMap<>();
        for (JiangnanTownPlanner.PlatterData p : plan.platters) {
            platterByPos.put(packPos(p.x(), p.y(), p.z()), p);
        }
        Map<Long, JiangnanTownPlanner.MinigameData> minigameByPos = new HashMap<>();
        for (JiangnanTownPlanner.MinigameData m : plan.minigames) {
            minigameByPos.put(packPos(m.x(), m.y(), m.z()), m);
        }

        for (int x = 0; x < plan.width; x++) {
            for (int y = 0; y < plan.height; y++) {
                for (int z = 0; z < plan.depth; z++) {
                    Cell cell = plan.get(x, y, z);
                    if (cell == Cell.AIR) {
                        continue;
                    }
                    BlockState actualState = resolveState(cell, x, y, z, stateTable);
                    String spec = encodedCache.computeIfAbsent(actualState, BlockStateSerializer::encode);
                    payloadBuilder.setBlock(x, y, z, spec);

                    long key = packPos(x, y, z);
                    if (cell == Cell.ROOM_DOOR_LOWER) {
                        JiangnanTownPlanner.DoorData door = doorByPos.get(key);
                        if (door != null) {
                            CompoundTag tag = new CompoundTag();
                            tag.putString("id", "trainmurdermystery:small_wood_door");
                            tag.putBoolean("open", false);
                            tag.putBoolean("blasted", false);
                            tag.putInt("closeCountdown", 0);
                            tag.putInt("jammedTime", 0);
                            tag.putLong("tamperedTime", -1L);
                            tag.putByte("tamperedTool", (byte) 0);
                            tag.putString("keyName", "Room " + door.roomId());
                            payloadBuilder.addBlockEntity(x, y, z, tag);
                            resetPoints.add(new MapPackageManifest.IntPos(x, y, z));
                            taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 7, "Room " + door.roomId(), false));
                        }
                    } else if (cell == Cell.FOOD_PLATTER || cell == Cell.DRINK_PLATTER
                            || cell == Cell.BRUSH_PLATTER || cell == Cell.SHEARS_PLATTER) {
                        JiangnanTownPlanner.PlatterData platter = platterByPos.get(key);
                        String itemKind = platter != null ? platter.itemKind() : "food";
                        payloadBuilder.addBlockEntity(x, y, z, buildPlatterTag(itemKind, registryLookup));
                        resetPoints.add(new MapPackageManifest.IntPos(x, y, z));
                        int tType = switch (itemKind) {
                            case "drink" -> 2;
                            case "brush" -> 17;
                            case "shears" -> 21;
                            default -> 1;
                        };
                        taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, tType, "", false));
                    } else if (cell == Cell.MINIGAME_QUEST) {
                        JiangnanTownPlanner.MinigameData mg = minigameByPos.get(key);
                        String mgId = mg != null ? mg.minigameId() : "cooking";
                        CompoundTag tag = new CompoundTag();
                        tag.putString("id", "trainmurdermystery:minigame_quest");
                        tag.putString("MinigameId", mgId);
                        tag.putInt("MarkerColor", 0xFFD700);
                        tag.putBoolean("IsTaskMarker", true);
                        tag.putBoolean("IsSabotageTrigger", false);
                        tag.putInt("SabotageDuration", 60);
                        tag.putInt("SabotageCooldown", 300);
                        tag.putLong("LastSabotageTime", 0L);
                        payloadBuilder.addBlockEntity(x, y, z, tag);
                        availableMinigames.add(mgId);
                        taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 14, mgId, false));
                    } else {
                        if (actualState.hasBlockEntity() && actualState.getBlock() instanceof EntityBlock eb) {
                            BlockEntity defaultBe = eb.newBlockEntity(BlockPos.ZERO, actualState);
                            if (defaultBe != null) {
                                payloadBuilder.addBlockEntity(x, y, z, defaultBe.saveWithId(registryLookup));
                            }
                        }
                        collectResetAndTaskPoints(cell, x, y, z, resetPoints, taskPoints);
                    }
                }
            }
        }

        MapPackageManifest manifest = buildManifest(plan, resetPoints, taskPoints, availableMinigames);
        MapBlockPayload blocks = payloadBuilder.build();
        return new MapPackageCodec.MapPackage(manifest, blocks, "");
    }

    private static MapPackageManifest buildManifest(TownPlan plan,
            List<MapPackageManifest.IntPos> resetPoints,
            List<MapPackageManifest.TaskPointEntry> taskPoints,
            Set<String> availableMinigames) {
        MapPackageManifest m = new MapPackageManifest();
        m.schemaVersion = MapPackageManifest.CURRENT_SCHEMA;
        m.id = "jiangnan_town";
        m.coordinateSpace = MapPackageManifest.CoordinateSpace.LOCAL;
        m.defaultOrigin = new MapPackageManifest.IntPos(
                DEFAULT_WORLD_ORIGIN.getX(), DEFAULT_WORLD_ORIGIN.getY(), DEFAULT_WORLD_ORIGIN.getZ());
        m.blockSize = new MapPackageManifest.IntPos(plan.width, plan.height, plan.depth);
        m.updatedAtEpochMs = System.currentTimeMillis();
        m.author = "StarRailExpress Procedural";

        m.vote.displayName = SreI18n.tr("sre.auto.c4179348cd15");
        m.vote.description = SreI18n.tr("sre.auto.211548528827");
        m.vote.color = "0xFF6EC6A8";
        m.vote.minCount = 6;
        m.vote.maxCount = 36;
        m.vote.canSelect = true;

        m.spectatorSpawnPos = new MapPackageManifest.OrientedPos(plan.meetingX + 0.5, plan.meetingY + 12.0, plan.meetingZ + 0.5, 0f, 25f);
        m.playAreaOffset = new MapPackageManifest.Vec3Data(0, 0, 0);
        m.playArea = new MapPackageManifest.BoxData(0, 0, 0, plan.width - 1, plan.height - 1, plan.depth - 1);
        m.resetPasteArea = new MapPackageManifest.BoxData(0, 0, 0, plan.width - 1, plan.height - 1, plan.depth - 1);
        m.resetTemplateArea = new MapPackageManifest.BoxData(0, 0, 0, 0, 0, 0);

        m.roomCount = 32;
        for (JiangnanTownPlanner.RoomSpec room : plan.rooms) {
            m.roomPositions.put(room.roomId(),
                    new MapPackageManifest.Vec3Data(room.spawnX() + 0.5, room.spawnY(), room.spawnZ() + 0.5));
        }

        m.resetPoints.addAll(resetPoints);
        m.taskPoints.addAll(taskPoints);
        m.availableMinigameIds.addAll(availableMinigames);
        for (JiangnanTownPlanner.WaypointSpec wp : plan.waypoints) {
            m.waypoints.add(new MapPackageManifest.WaypointEntry(wp.name(), wp.x(), wp.y(), wp.z(), wp.color()));
        }

        AreasSettings s = m.settings;
        s.noReset = false;
        s.canJump = true;
        s.canSimpleSwim = true;
        s.canUnderWater = true;
        s.allowInDeepWater = true;
        s.enableOxygenDrowning = false;

        s.worldShaderPreset = AreasSettings.WorldShaderPreset.JIANGNAN_INK_SHANSHUI;
        s.worldShaderStrength = 0.92f;
        s.landscapeHorizonPreset = AreasSettings.LandscapeHorizonPreset.JIANGNAN_MISTY_MOUNTAINS;
        s.skyboxEnabled = true;
        s.skyboxType = SkyboxType.JIANGNAN_SHANSHUI;
        s.fogEnabled = true;
        s.fogEnd = 118.0f;
        s.fogColor = "#DCE2DF";
        s.time = 6000;

        s.haveOutsideSound = true;
        s.sceneOutsideSound = AreasSettings.BackgroundAmbienceSound.flower_sea;
        s.outdoorSoundVolume = 0.5f;
        s.sceneInsideSound = AreasSettings.BackgroundAmbienceSound.flower_sea;
        s.indoorSoundVolume = 0.2f;

        s.meetingEnabled = true;
        s.bodyMeetingEnabled = true;
        s.bellMeetingEnabled = true;
        s.meetingVoteEnabled = true;
        s.meetingDiscussSeconds = 60;
        s.meetingVoteTimeSeconds = 30;
        s.meetingCooldownSeconds = 75;
        s.meetingStartCooldown = 25;
        s.bellMeetingStartCooldown = 90;
        s.bellMeetingCooldown = 100;
        s.meetingPosition = new AreasSettingUtils.StoreableVec3(plan.meetingX + 0.5, plan.meetingY, plan.meetingZ + 0.5);
        s.meetingChairScanBox = new AreasSettingUtils.StoreableAABB(-15, -3, -15, 15, 4, 15);

        s.minigameQuestEnabled = true;
        s.minigameInMoodTasks = true;
        s.enableSceneTask.addAll(List.of(
                "BREW_TEA", "DYE_CLOTH", "WRITE_SCROLL", "DRAW_WELL_WATER", "STRIKE_GONG",
                "TRANSPORT", "CLEAN_DUST", "PRUNE_BUSH", "BREATHE", "PRAY", "LIGHT_STOVE", "HARVEST_CROP"));
        s.customMapFeatures.addAll(List.of(
                AreasSettingUtils.MapSpecialFeatures.BIGMAP,
                AreasSettingUtils.MapSpecialFeatures.CAN_JUMP,
                AreasSettingUtils.MapSpecialFeatures.MEETING,
                AreasSettingUtils.MapSpecialFeatures.MEETING_VOTE,
                AreasSettingUtils.MapSpecialFeatures.MINIGAME_QUEST));
        return m.ensureDefaults();
    }

    private static void collectResetAndTaskPoints(Cell cell, int x, int y, int z,
            List<MapPackageManifest.IntPos> resetPoints,
            List<MapPackageManifest.TaskPointEntry> taskPoints) {
        switch (cell) {
            case PALACE_LANTERN, STONE_LANTERN, CULVERT_HATCH_FLOOR, LATTICE_DOOR_NS, LATTICE_DOOR_EW ->
                    resetPoints.add(new MapPackageManifest.IntPos(x, y, z));
            case BED_HEAD -> {
                resetPoints.add(new MapPackageManifest.IntPos(x, y, z));
                taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 4, "", false));
            }
            case SPRINKLER -> {
                resetPoints.add(new MapPackageManifest.IntPos(x, y, z));
                taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 3, "", false));
            }
            case TOILET -> {
                resetPoints.add(new MapPackageManifest.IntPos(x, y, z));
                taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 8, "", false));
            }
            case TAISHI_CHAIR, DRUM_STOOL ->
                    taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 9, "", false));
            case EXERCISE_MAT -> taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 5, "", false));
            case LECTERN -> {
                resetPoints.add(new MapPackageManifest.IntPos(x, y, z));
                taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 6, "", false));
            }
            case NOTE_BLOCK -> taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 10, "", false));
            case VENDING_LOWER -> taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 11, "", false));
            case SUPPLY_CRATE -> taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 12, "", false));
            case STOVE_SCENE -> taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 16, "", false));
            case DUST_SCENE -> taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 17, "", false));
            case TRANSPORT_START -> taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 18, "", false));
            case TRANSPORT_END -> taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 19, "", false));
            case STATUE_SCENE -> taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 20, "", false));
            case BUSH_SCENE -> taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 21, "", false));
            case CROP_SCENE -> taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 22, "", false));
            case BRONZE_BELL -> {
                resetPoints.add(new MapPackageManifest.IntPos(x, y, z));
                taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 24, "", false));
            }
            case TEA_STOVE -> {
                resetPoints.add(new MapPackageManifest.IntPos(x, y, z));
                taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 31, "", false));
            }
            case DYE_RACK -> {
                resetPoints.add(new MapPackageManifest.IntPos(x, y, z));
                taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 32, "", false));
            }
            case CALLIGRAPHY_DESK -> {
                resetPoints.add(new MapPackageManifest.IntPos(x, y, z));
                taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 33, "", false));
            }
            case WELL_WINCH -> {
                resetPoints.add(new MapPackageManifest.IntPos(x, y, z));
                taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 34, "", false));
            }
            case OPERA_GONG -> {
                resetPoints.add(new MapPackageManifest.IntPos(x, y, z));
                taskPoints.add(new MapPackageManifest.TaskPointEntry(x, y, z, 35, "", false));
            }
            default -> {
            }
        }
    }

    private static CompoundTag buildPlatterTag(String itemKind, HolderLookup.Provider registryLookup) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "trainmurdermystery:beverage_plate");
        CompoundTag items = new CompoundTag();
        ItemStack stack = switch (itemKind) {
            case "drink" -> new ItemStack(TMMItems.OLD_FASHIONED, 4);
            case "brush" -> new ItemStack(Items.BRUSH, 2);
            case "shears" -> new ItemStack(Items.SHEARS, 2);
            default -> new ItemStack(Items.COOKED_CHICKEN, 4);
        };
        items.put("Item0", stack.save(registryLookup));
        tag.put("Items", items);
        tag.putBoolean("Drink", "drink".equals(itemKind));
        return tag;
    }

    private static BlockState resolveState(Cell cell, int x, int y, int z, Map<Cell, BlockState> table) {
        if (cell == Cell.COBBLE_STREET && ((x * 3 + z * 5) & 7) == 0) {
            return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        }
        if (cell == Cell.FLAGSTONE_PATH) {
            int pattern = Math.floorMod(x * 13 + z * 23, 17);
            if (pattern == 0) return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
            if (pattern <= 2) return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
        }
        if (cell == Cell.TAIHU_ROCK) {
            int variant = Math.floorMod(x * 7 + z * 13, 3);
            return JiangnanBlocks.TAIHU_ROCK.defaultBlockState().setValue(JiangnanTaihuRockBlock.VARIANT, variant);
        }
        return table.getOrDefault(cell, Blocks.AIR.defaultBlockState());
    }

    private static Map<Cell, BlockState> buildStateTable() {
        Map<Cell, BlockState> m = new EnumMap<>(Cell.class);
        m.put(Cell.STONE_GROUND, Blocks.STONE.defaultBlockState());
        m.put(Cell.COBBLE_STREET, Blocks.COBBLESTONE.defaultBlockState());
        m.put(Cell.FLAGSTONE_PATH, Blocks.STONE_BRICKS.defaultBlockState());
        m.put(Cell.WATER, Blocks.WATER.defaultBlockState());
        m.put(Cell.WHITE_WALL, Blocks.CALCITE.defaultBlockState());
        m.put(Cell.DARK_TIMBER, Blocks.DARK_OAK_LOG.defaultBlockState());
        m.put(Cell.DARK_ROOF, Blocks.DEEPSLATE_TILES.defaultBlockState());
        m.put(Cell.PLANK_FLOOR, Blocks.SPRUCE_PLANKS.defaultBlockState());
        m.put(Cell.BRICK_WALL, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
        m.put(Cell.GLASS_PANE, Blocks.WHITE_STAINED_GLASS_PANE.defaultBlockState());
        m.put(Cell.LADDER_N, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
        m.put(Cell.LADDER_S, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH));
        m.put(Cell.CURVED_EAVE_N, JiangnanBlocks.CURVED_EAVE.defaultBlockState().setValue(JiangnanCurvedEaveBlock.FACING, Direction.NORTH));
        m.put(Cell.CURVED_EAVE_S, JiangnanBlocks.CURVED_EAVE.defaultBlockState().setValue(JiangnanCurvedEaveBlock.FACING, Direction.SOUTH));
        m.put(Cell.CURVED_EAVE_E, JiangnanBlocks.CURVED_EAVE.defaultBlockState().setValue(JiangnanCurvedEaveBlock.FACING, Direction.EAST));
        m.put(Cell.CURVED_EAVE_W, JiangnanBlocks.CURVED_EAVE.defaultBlockState().setValue(JiangnanCurvedEaveBlock.FACING, Direction.WEST));
        m.put(Cell.CURVED_EAVE_CORNER, JiangnanBlocks.CURVED_EAVE.defaultBlockState()
                .setValue(JiangnanCurvedEaveBlock.SHAPE, JiangnanCurvedEaveBlock.EaveShape.OUTER_CORNER));
        m.put(Cell.PAVILION_ROOF, JiangnanBlocks.PAVILION_ROOF.defaultBlockState());
        m.put(Cell.BRIDGE_TRIM_EW, JiangnanBlocks.ARCH_BRIDGE_TRIM.defaultBlockState()
                .setValue(JiangnanArchBridgeTrimBlock.FACING, Direction.EAST)
                .setValue(JiangnanArchBridgeTrimBlock.PART, JiangnanArchBridgeTrimBlock.BridgePart.MID_SPAN));
        m.put(Cell.BRIDGE_TRIM_NS, JiangnanBlocks.ARCH_BRIDGE_TRIM.defaultBlockState()
                .setValue(JiangnanArchBridgeTrimBlock.FACING, Direction.NORTH)
                .setValue(JiangnanArchBridgeTrimBlock.PART, JiangnanArchBridgeTrimBlock.BridgePart.MID_SPAN));
        m.put(Cell.BRIDGE_PILLAR, JiangnanBlocks.ARCH_BRIDGE_TRIM.defaultBlockState()
                .setValue(JiangnanArchBridgeTrimBlock.PART, JiangnanArchBridgeTrimBlock.BridgePart.DRUM_PILLAR));
        m.put(Cell.LATTICE_DOOR_NS, JiangnanBlocks.LATTICE_PANEL.defaultBlockState().setValue(JiangnanLatticePanelBlock.FACING, Direction.NORTH));
        m.put(Cell.LATTICE_DOOR_EW, JiangnanBlocks.LATTICE_PANEL.defaultBlockState().setValue(JiangnanLatticePanelBlock.FACING, Direction.EAST));
        m.put(Cell.WILLOW, JiangnanBlocks.WILLOW_CANOPY.defaultBlockState());
        m.put(Cell.BAMBOO, JiangnanBlocks.BAMBOO_CLUSTER.defaultBlockState());
        m.put(Cell.TAIHU_ROCK, JiangnanBlocks.TAIHU_ROCK.defaultBlockState());
        m.put(Cell.LOTUS_POND, JiangnanBlocks.LOTUS_POND.defaultBlockState());
        m.put(Cell.BRONZE_BELL, JiangnanBlocks.BRONZE_BELL.defaultBlockState());
        m.put(Cell.TAISHI_CHAIR, JiangnanBlocks.TAISHI_CHAIR.defaultBlockState());
        m.put(Cell.DRUM_STOOL, JiangnanBlocks.DRUM_STOOL.defaultBlockState());
        m.put(Cell.CULVERT_HATCH_FLOOR, JiangnanBlocks.CULVERT_HATCH.defaultBlockState()
                .setValue(JiangnanCulvertHatchBlock.FACE, AttachFace.FLOOR));
        m.put(Cell.PALACE_LANTERN, JiangnanBlocks.PALACE_LANTERN.defaultBlockState());
        m.put(Cell.STONE_LANTERN, JiangnanBlocks.STONE_LANTERN.defaultBlockState());
        m.put(Cell.TEA_STOVE, JiangnanBlocks.TEA_STOVE.defaultBlockState());
        m.put(Cell.DYE_RACK, JiangnanBlocks.DYE_RACK.defaultBlockState());
        m.put(Cell.CALLIGRAPHY_DESK, JiangnanBlocks.CALLIGRAPHY_DESK.defaultBlockState());
        m.put(Cell.WELL_WINCH, JiangnanBlocks.WELL_WINCH.defaultBlockState());
        m.put(Cell.OPERA_GONG, JiangnanBlocks.OPERA_GONG.defaultBlockState());
        m.put(Cell.ROOM_DOOR_LOWER, TMMBlocks.SMALL_WOOD_DOOR.defaultBlockState()
                .setValue(SmallDoorBlock.FACING, Direction.SOUTH)
                .setValue(SmallDoorBlock.HALF, DoubleBlockHalf.LOWER));
        m.put(Cell.ROOM_DOOR_UPPER, TMMBlocks.SMALL_WOOD_DOOR.defaultBlockState()
                .setValue(SmallDoorBlock.FACING, Direction.SOUTH)
                .setValue(SmallDoorBlock.HALF, DoubleBlockHalf.UPPER));
        m.put(Cell.BED_HEAD, TMMBlocks.WHITE_TRIMMED_BED.defaultBlockState()
                .setValue(TrimmedBedBlock.FACING, Direction.EAST)
                .setValue(TrimmedBedBlock.PART, BedPart.HEAD));
        m.put(Cell.BED_FOOT, TMMBlocks.WHITE_TRIMMED_BED.defaultBlockState()
                .setValue(TrimmedBedBlock.FACING, Direction.EAST)
                .setValue(TrimmedBedBlock.PART, BedPart.FOOT));
        m.put(Cell.TOILET, TMMBlocks.TOILET_CHAIR.defaultBlockState());
        m.put(Cell.SPRINKLER, TMMBlocks.STAINLESS_STEEL_SPRINKLER.defaultBlockState()
                .setValue(SprinklerBlock.FACE, AttachFace.CEILING));
        m.put(Cell.FOOD_PLATTER, TMMBlocks.FOOD_PLATTER.defaultBlockState());
        m.put(Cell.DRINK_PLATTER, TMMBlocks.FOOD_PLATTER.defaultBlockState());
        m.put(Cell.BRUSH_PLATTER, TMMBlocks.FOOD_PLATTER.defaultBlockState());
        m.put(Cell.SHEARS_PLATTER, TMMBlocks.FOOD_PLATTER.defaultBlockState());
        m.put(Cell.LECTERN, Blocks.LECTERN.defaultBlockState());
        m.put(Cell.NOTE_BLOCK, Blocks.NOTE_BLOCK.defaultBlockState());
        m.put(Cell.EXERCISE_MAT, Blocks.BLACK_CONCRETE.defaultBlockState());
        m.put(Cell.VENDING_LOWER, ModBlocks.VENDING_MACHINES_BLOCK.defaultBlockState()
                .setValue(VendingMachinesBlock.HALF, DoubleBlockHalf.LOWER));
        m.put(Cell.VENDING_UPPER, ModBlocks.VENDING_MACHINES_BLOCK.defaultBlockState()
                .setValue(VendingMachinesBlock.HALF, DoubleBlockHalf.UPPER));
        m.put(Cell.SUPPLY_CRATE, ModBlocks.SUPPLY_CRATE_BLOCK.defaultBlockState());
        m.put(Cell.MINIGAME_QUEST, TMMBlocks.MINIGAME_QUEST_BLOCK.defaultBlockState());
        m.put(Cell.STOVE_SCENE, ModSceneBlocks.STOVE.defaultBlockState());
        m.put(Cell.DUST_SCENE, ModSceneBlocks.DUST.defaultBlockState());
        m.put(Cell.TRANSPORT_START, ModSceneBlocks.TRANSPORT_POINT.defaultBlockState()
                .setValue(TransportPointBlock.END, false));
        m.put(Cell.TRANSPORT_END, ModSceneBlocks.TRANSPORT_POINT.defaultBlockState()
                .setValue(TransportPointBlock.END, true));
        m.put(Cell.STATUE_SCENE, ModSceneBlocks.STATUE.defaultBlockState());
        m.put(Cell.BUSH_SCENE, ModSceneBlocks.BUSH.defaultBlockState());
        m.put(Cell.CROP_SCENE, ModSceneBlocks.CROP.defaultBlockState());
        m.put(Cell.BARRIER_WATER_EDGE, Blocks.BARRIER.defaultBlockState());
        return m;
    }

    private static long packPos(int x, int y, int z) {
        return BlockPos.asLong(x, y, z);
    }
}
