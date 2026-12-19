package io.wifi.starrailexpress.game.modes.doors.map;

import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses;
import io.wifi.starrailexpress.game.modes.ProceduralMapPlacement;
import io.wifi.starrailexpress.game.modes.doors.DoorScalingProfile;
import io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * 开局异步分 tick 按人数档位预建程序化酒店前端，随后启动 Door 模式对局。
 */
public final class DoorProceduralBuildTask extends ServerTaskInfoClasses.ServerTaskInfo {
    private static final int BLOCKS_PER_TICK = 6000;
    private static final int DEFAULT_MODE_TICKS = 25 * 60 * 20;
    /** 酒店运行期可能覆盖到的 X 半宽 / Z 深度上界（101 间房 × 每间最宽 23 格 + 左右摆幅）。 */
    private static final int HOTEL_HALF_WIDTH = 28;
    private static final int HOTEL_DEPTH = 2500;

    private final ServerLevel world;
    private final AreasWorldComponent areas;
    private final GameMode gameMode;
    private final int startTime;
    private final DoorMapManager mapManager;
    private final DoorScalingProfile scalingProfile;

    private final List<DoorRoomTemplates.CompiledRoom> initialRooms = new ArrayList<>();
    private final int totalBlocks;
    private int roomIdx = 0;
    private int placementIdx = 0;
    private int processedTotal = 0;
    private int lastPercent = -1;

    // 房间落成前先把房间包围盒清空：程序化酒店现在固定落在很远的负 X 坐标带，那里可能是山体/水域，
    // 残留地形会卡在房间内部挡路。
    private boolean clearingRoom = false;
    private int clearedRoomIdx = -1;
    private int clearMinX, clearMinY, clearMinZ;
    private int clearMaxX, clearMaxY, clearMaxZ;
    private int clearCursorX, clearCursorY, clearCursorZ;

    public DoorProceduralBuildTask(ServerLevel world, AreasWorldComponent areas, SREDoorGameMode gameMode, int startTime) {
        this.world = world;
        this.areas = areas;
        this.gameMode = gameMode;
        this.scalingProfile = gameMode.resolveOpeningScalingProfile(world);
        // 仅在标准默认时长开局时，为 24/32 人大局自适应追加对局分钟数
        this.startTime = (startTime == DEFAULT_MODE_TICKS)
                ? startTime + scalingProfile.extraRoundMinutes() * 60 * 20
                : startTime;
        BlockPos origin = SREDoorGameMode.PROCEDURAL_ORIGIN;
        ProceduralMapPlacement.requireValidBox(
                origin.offset(-HOTEL_HALF_WIDTH, 0, 0),
                HOTEL_HALF_WIDTH * 2 + 1,
                HOTEL_DEPTH,
                "诡门酒店程序化楼层");
        this.mapManager = new DoorMapManager(origin, world.random.nextLong(), scalingProfile);
        gameMode.applyDoorMapContext(world, areas, this.mapManager);

        int count = 0;
        for (int i = 0; i <= scalingProfile.preBuildAhead(); i++) {
            DoorRoomTemplates.CompiledRoom compiled = mapManager.compileRoom(i);
            if (compiled != null) {
                initialRooms.add(compiled);
                count += compiled.placements().size();
            }
        }
        this.totalBlocks = Math.max(1, count);
    }

    @Override
    public boolean onTick(MinecraftServer server) {
        if (cancelled) {
            return true;
        }
        int budget = BLOCKS_PER_TICK;
        while (roomIdx < initialRooms.size() && budget > 0) {
            DoorRoomTemplates.CompiledRoom compiled = initialRooms.get(roomIdx);
            if (!clearingRoom && clearedRoomIdx != roomIdx) {
                beginRoomClear(compiled);
                clearedRoomIdx = roomIdx;
            }
            if (clearingRoom) {
                budget = clearRoomVolume(budget);
                if (clearingRoom) {
                    break;
                }
                continue;
            }
            List<DoorRoomTemplates.BlockPlacement> placements = compiled.placements();
            while (placementIdx < placements.size() && budget > 0) {
                var bp = placements.get(placementIdx++);
                BlockEntity be = world.getBlockEntity(bp.pos());
                if (be != null) {
                    Clearable.tryClear(be);
                    world.removeBlockEntity(bp.pos());
                }
                world.setBlock(bp.pos(), bp.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                budget--;
                processedTotal++;
            }
            if (placementIdx >= placements.size()) {
                for (var post : compiled.postTasks()) {
                    post.accept(world);
                }
                mapManager.registerBuiltRoom(compiled.instance());
                roomIdx++;
                placementIdx = 0;
            }
        }

        int percent = Math.min(100, (int) ((processedTotal * 100L) / totalBlocks));
        if (percent != lastPercent && (percent % 20 == 0 || percent == 100)) {
            lastPercent = percent;
            Component msg = Component.translatable("message.sre.door_mode.generating_map", percent)
                    .withStyle(ChatFormatting.GOLD);
            for (ServerPlayer player : world.players()) {
                player.displayClientMessage(msg, true);
            }
        }

        if (roomIdx >= initialRooms.size()) {
            areas.setPlayArea(mapManager.computeActivePlayArea());
            // 接待大厅已落成，把房间 / 复活锚点钉到酒店真实出生点
            DoorMapConfig.applyDoorSpawnAnchor(areas, mapManager.resolveSpawnPoint());
            GameUtils.trueStartGame(world, gameMode, startTime);
            return true;
        }
        return false;
    }

    private void beginRoomClear(DoorRoomTemplates.CompiledRoom compiled) {
        AABB box = compiled.instance().worldBounds;
        clearMinX = (int) Math.floor(box.minX);
        clearMinY = (int) Math.floor(box.minY);
        clearMinZ = (int) Math.floor(box.minZ);
        clearMaxX = (int) Math.ceil(box.maxX) - 1;
        clearMaxY = (int) Math.ceil(box.maxY) - 1;
        clearMaxZ = (int) Math.ceil(box.maxZ) - 1;
        clearCursorX = clearMinX;
        clearCursorY = clearMinY;
        clearCursorZ = clearMinZ;
        clearingRoom = true;
    }

    /** 按当前 tick 预算清空房间包围盒，返回剩余预算。 */
    private int clearRoomVolume(int budget) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        while (budget > 0) {
            pos.set(clearCursorX, clearCursorY, clearCursorZ);
            BlockEntity be = world.getBlockEntity(pos);
            if (be != null) {
                Clearable.tryClear(be);
                world.removeBlockEntity(pos);
            }
            world.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            budget--;
            if (++clearCursorZ > clearMaxZ) {
                clearCursorZ = clearMinZ;
                if (++clearCursorX > clearMaxX) {
                    clearCursorX = clearMinX;
                    if (++clearCursorY > clearMaxY) {
                        clearingRoom = false;
                        return budget;
                    }
                }
            }
        }
        return budget;
    }
}
