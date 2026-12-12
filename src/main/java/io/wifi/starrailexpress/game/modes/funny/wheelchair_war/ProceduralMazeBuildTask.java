package io.wifi.starrailexpress.game.modes.funny.wheelchair_war;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 分 tick 清空目标区域并构建轮椅大战程序化 3D 迷宫地图。
 */
public final class ProceduralMazeBuildTask extends ServerTaskInfoClasses.ServerTaskInfo {
    private static final int BLOCKS_PER_TICK = 4500;

    private final ServerLevel world;
    private final AreasWorldComponent areas;
    private final GameMode gameMode;
    private final int startTime;
    private final BlockPos origin;
    private final ProceduralMazeGenerator.GeneratedMaze maze;
    private final int totalBlocks;

    private boolean entitiesCleared = false;
    private int cursor = 0;
    private int lastReportedPercent = -1;

    public ProceduralMazeBuildTask(ServerLevel world, AreasWorldComponent areas, GameMode gameMode, int startTime) {
        this.world = world;
        this.areas = areas;
        this.gameMode = gameMode;
        this.startTime = startTime;
        this.origin = resolveOrigin(areas);
        this.maze = ProceduralMazeGenerator.generate(new Random(world.random.nextLong()));
        this.totalBlocks = maze.sizeX * maze.sizeY * maze.sizeZ;
    }

    private static BlockPos resolveOrigin(AreasWorldComponent areas) {
        AABB play = areas.getPlayArea();
        if (play != null && (play.getXsize() > 1 || play.getZsize() > 1)) {
            int cx = (int) Math.floor((play.minX + play.maxX) * 0.5);
            int cz = (int) Math.floor((play.minZ + play.maxZ) * 0.5);
            int minY = Math.max(-50, Math.min(200, (int) Math.floor(play.minY)));
            return new BlockPos(
                    cx - ProceduralMazeGenerator.DEFAULT_SIZE_X / 2,
                    minY,
                    cz - ProceduralMazeGenerator.DEFAULT_SIZE_Z / 2
            );
        }
        return new BlockPos(-ProceduralMazeGenerator.DEFAULT_SIZE_X / 2, 64, -ProceduralMazeGenerator.DEFAULT_SIZE_Z / 2);
    }

    @Override
    public boolean onTick(MinecraftServer server) {
        if (cancelled) {
            return true;
        }
        if (!entitiesCleared) {
            AABB box = new AABB(
                    origin.getX(), origin.getY(), origin.getZ(),
                    origin.getX() + maze.sizeX, origin.getY() + maze.sizeY, origin.getZ() + maze.sizeZ
            );
            for (Entity entity : world.getEntities((Entity) null, box, e -> !(e instanceof Player))) {
                entity.discard();
            }
            entitiesCleared = true;
            SRE.LOGGER.info("轮椅大战程序化地图生成开始：origin={} size={}x{}x{}",
                    origin, maze.sizeX, maze.sizeY, maze.sizeZ);
        }

        int processed = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        while (cursor < totalBlocks && processed < BLOCKS_PER_TICK) {
            int idx = cursor++;
            int x = idx % maze.sizeX;
            int rem = idx / maze.sizeX;
            int z = rem % maze.sizeZ;
            int y = rem / maze.sizeZ;

            pos.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
            BlockState targetState = toBlockState(maze.get(x, y, z));
            BlockEntity existingBe = world.getBlockEntity(pos);
            if (existingBe != null) {
                Clearable.tryClear(existingBe);
                world.removeBlockEntity(pos);
            }
            world.setBlock(pos, targetState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            processed++;
        }

        int percent = Math.min(100, (int) ((cursor * 100L) / Math.max(1, totalBlocks)));
        if (percent != lastReportedPercent && (percent % 10 == 0 || percent == 100)) {
            lastReportedPercent = percent;
            Component msg = Component.translatable("message.sre.wheelchair_war.generating_map", percent)
                    .withStyle(ChatFormatting.AQUA);
            for (ServerPlayer player : world.players()) {
                player.displayClientMessage(msg, true);
            }
        }

        if (cursor >= totalBlocks) {
            finishBuild();
            return true;
        }
        return false;
    }

    private void finishBuild() {
        List<BlockPos> chestPositions = new ArrayList<>();
        for (var p : maze.normalChests) {
            chestPositions.add(origin.offset(p.x(), p.y(), p.z()));
        }
        List<BlockPos> vaultPositions = new ArrayList<>();
        for (var p : maze.vaults) {
            vaultPositions.add(origin.offset(p.x(), p.y(), p.z()));
        }
        List<BlockPos> spawns = new ArrayList<>();
        for (var p : maze.spawnPoints) {
            spawns.add(origin.offset(p.x(), p.y(), p.z()));
        }
        List<BlockPos> extractions = new ArrayList<>();
        for (var p : maze.extractionPoints) {
            extractions.add(origin.offset(p.x(), p.y(), p.z()));
        }

        WheelchairWarRuinManager.initRound(world, chestPositions, vaultPositions);
        if (gameMode instanceof SREWheelchairWarGameMode warMode) {
            AABB bounds = new AABB(
                    origin.getX(), origin.getY(), origin.getZ(),
                    origin.getX() + maze.sizeX, origin.getY() + maze.sizeY, origin.getZ() + maze.sizeZ
            );
            warMode.onProceduralMapBuilt(bounds, spawns, extractions);
        }
        areas.setPlayArea(new AABB(
                origin.getX() + 1, origin.getY() + 1, origin.getZ() + 1,
                origin.getX() + maze.sizeX - 1, origin.getY() + maze.sizeY - 1, origin.getZ() + maze.sizeZ - 1
        ));
        areas.sync();
        GameUtils.trueStartGame(world, gameMode, startTime);
    }

    private static BlockState toBlockState(ProceduralMazeGenerator.CellType cell) {
        return switch (cell) {
            case BARRIER -> Blocks.BARRIER.defaultBlockState();
            case AIR -> Blocks.AIR.defaultBlockState();
            case WALL -> Blocks.DEEPSLATE_BRICKS.defaultBlockState();
            case FLOOR -> Blocks.SMOOTH_STONE.defaultBlockState();
            case WATER -> Blocks.WATER.defaultBlockState();
            case LAVA -> Blocks.LAVA.defaultBlockState();
            case RUIN_WALL -> Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
            case RUIN_FLOOR -> Blocks.STONE_BRICKS.defaultBlockState();
            case CHEST -> Blocks.BARREL.defaultBlockState();
            case VAULT -> Blocks.VAULT.defaultBlockState();
            case EXTRACTION_BASE -> Blocks.EMERALD_BLOCK.defaultBlockState();
            case EXTRACTION_BEACON -> Blocks.BEACON.defaultBlockState();
            case LIGHT -> Blocks.SEA_LANTERN.defaultBlockState();
        };
    }
}
