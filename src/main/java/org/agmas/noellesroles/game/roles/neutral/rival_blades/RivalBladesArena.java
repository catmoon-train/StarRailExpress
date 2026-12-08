package org.agmas.noellesroles.game.roles.neutral.rival_blades;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 谋杀系模式的临时双刃斗场，与地图使用同一维度。 */
public final class RivalBladesArena {
    public static final int SIZE = RivalBladesArenaLayout.SIZE;
    public static final int HEIGHT = RivalBladesArenaLayout.HEIGHT;
    private static final int UPDATE = Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS;
    private static final TicketType<UUID> TICKET = TicketType.create("sre_rival_blades", Comparator.<UUID>naturalOrder());
    private static final Map<ServerLevel, RivalBladesArena> ACTIVE = new HashMap<>();

    private final ServerLevel level;
    private final BlockPos origin;
    private final AABB bounds;
    private final UUID ticket = UUID.randomUUID();
    private final List<ChunkPos> chunks = new ArrayList<>();
    private final Map<UUID, ReturnPos> entrants = new HashMap<>();

    private record ReturnPos(Vec3 pos, float yaw, float pitch) { }

    private RivalBladesArena(ServerLevel level, BlockPos origin) {
        this.level = level;
        this.origin = origin;
        bounds = new AABB(origin.getX(), origin.getY(), origin.getZ(),
                origin.getX() + SIZE, origin.getY() + HEIGHT, origin.getZ() + SIZE);
        ChunkPos.rangeClosed(new ChunkPos(origin), new ChunkPos(farCorner(origin))).forEach(chunks::add);
    }

    static void register() {
        ServerTickEvents.END_WORLD_TICK.register(RivalBladesArena::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (ServerLevel level : server.getAllLevels()) closeRound(level);
        });
    }

    public static @Nullable BlockPos activeOrigin(ServerLevel level) {
        RivalBladesArena arena = ACTIVE.get(level);
        return arena == null ? null : arena.origin;
    }

    public static boolean contains(ServerLevel level, Vec3 pos) {
        RivalBladesArena arena = ACTIVE.get(level);
        return arena != null && arena.bounds.contains(pos);
    }

    /** 当前决斗者在场内不走列车地图的高度、禁用方块等环境判定。 */
    public static boolean protectsFighter(ServerPlayer player) {
        RivalBladesArena arena = ACTIVE.get(player.serverLevel());
        return arena != null && arena.entrants.containsKey(player.getUUID()) && arena.bounds.contains(player.position())
                && RivalBladesRole.isDueling(player);
    }

    static void enterPair(ServerPlayer first, ServerPlayer second) {
        ServerLevel level = first.serverLevel();
        var game = SREGameWorldComponent.KEY.get(level);
        if (second.serverLevel() != level || !game.isRunning() || !(game.getGameMode() instanceof SREMurderGameMode)
                || !RivalBladesRole.isDuelRival(first, second)
                || !GameUtils.isPlayerAliveAndSurvival(first) || !GameUtils.isPlayerAliveAndSurvival(second)) return;

        RivalBladesArena arena = ACTIVE.get(level);
        if (arena == null) {
            BlockPos origin = findOrigin(level);
            if (origin == null) {
                SRE.LOGGER.warn("对立双刃：找不到可用的空场地，使用地图原位置进行对决");
                return;
            }
            arena = new RivalBladesArena(level, origin);
            arena.build();
            ACTIVE.put(level, arena);
            RivalBladesArenaViewer.onArenaOpened(level);
        }
        arena.enter(first);
        arena.enter(second);
    }

    private void enter(ServerPlayer player) {
        entrants.putIfAbsent(player.getUUID(), new ReturnPos(player.position(), player.getYRot(), player.getXRot()));
        if (!bounds.contains(player.position())) teleportToSide(player);
    }

    /** 亡命徒恢复完角色和地图快照后，确保既有决斗仍在原场地。 */
    public static void restoreAfterRefugee(ServerLevel level) {
        RivalBladesArena arena = ACTIVE.get(level);
        if (arena == null) return;
        for (ServerPlayer player : level.players()) {
            if (!arena.bounds.contains(player.position()) && GameUtils.isPlayerAliveAndSurvival(player)) {
                returnToDuel(player, level);
            }
        }
    }

    static boolean returnToDuel(ServerPlayer player, @Nullable ServerLevel level) {
        RivalBladesArena arena = ACTIVE.get(level);
        if (arena == null || !arena.entrants.containsKey(player.getUUID()) || !RivalBladesRole.isDueling(player)) {
            return false;
        }
        arena.teleportToSide(player);
        return true;
    }

    static void leaveWinner(ServerPlayer player) {
        RivalBladesArena arena = ACTIVE.get(player.serverLevel());
        if (arena != null && arena.entrants.containsKey(player.getUUID())) arena.returnToRoom(player);
    }

    private void teleportToSide(ServerPlayer player) {
        var data = RoleData.getNullable(RivalBladesRoleData.class, player);
        int side = data == null ? 0 : data.side;
        Vec3 spawn = Vec3.atBottomCenterOf(origin.offset(RivalBladesArenaLayout.spawnX(side),
                RivalBladesArenaLayout.SPAWN_Y, RivalBladesArenaLayout.SPAWN_Z));
        teleport(player, spawn, side == 1 ? 90 : -90, 0);
    }

    private void returnToRoom(ServerPlayer player) {
        if (GameUtils.getPlayerRoomSpawnPos(player) != null) {
            resetMovement(player);
            GameUtils.teleportBackToRoom(player);
        } else {
            ReturnPos saved = entrants.get(player.getUUID());
            if (saved != null) teleport(player, saved.pos(), saved.yaw(), saved.pitch());
        }
    }

    private void teleport(ServerPlayer player, Vec3 pos, float yaw, float pitch) {
        resetMovement(player);
        player.teleportTo(level, pos.x(), pos.y(), pos.z(), Set.of(), yaw, pitch);
    }

    private static void resetMovement(ServerPlayer player) {
        player.stopRiding();
        player.stopSleeping();
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        player.hurtMarked = true;
    }

    private static void tick(ServerLevel level) {
        RivalBladesArena arena = ACTIVE.get(level);
        if (arena == null) return;
        var game = SREGameWorldComponent.KEY.get(level);
        if (!game.isRunning()) {
            closeRound(level);
            return;
        }
        boolean hasDuel = false;
        for (ServerPlayer player : level.players()) {
            if (!arena.entrants.containsKey(player.getUUID())) continue;
            if (!RivalBladesRole.isDueling(player)) {
                if (!player.isSpectator() && arena.bounds.contains(player.position())) arena.returnToRoom(player);
                continue;
            }
            var data = RoleData.getNullable(RivalBladesRoleData.class, player);
            if (data == null) continue;
            if (data.refugee.pending()) {
                hasDuel = true;
            } else if (GameUtils.isPlayerAliveAndSurvival(player)) {
                hasDuel = true;
                if (!arena.bounds.contains(player.position())) arena.teleportToSide(player);
            }
        }
        if (!hasDuel) arena.close();
    }

    static void closeRound(ServerLevel level) {
        RivalBladesArena arena = ACTIVE.get(level);
        if (arena != null) arena.close();
    }

    private void close() {
        RivalBladesArenaViewer.onArenaClosed(level);
        ACTIVE.remove(level);
        for (ServerPlayer player : level.players()) {
            if (bounds.contains(player.position()) && entrants.containsKey(player.getUUID())) returnToRoom(player);
        }
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, bounds)) item.discard();
        // 只清理创建前已经确认全为空气的范围。
        for (BlockPos pos : BlockPos.betweenClosed(origin, farCorner(origin))) {
            if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), UPDATE);
        }
        for (ChunkPos chunk : chunks) level.getChunkSource().removeRegionTicket(TICKET, chunk, 2, ticket);
    }

    private static @Nullable BlockPos findOrigin(ServerLevel level) {
        int y = Math.min(280, level.getMaxBuildHeight() - HEIGHT);
        if (y < level.getMinBuildHeight()) return null;
        AABB map = AreasWorldComponent.KEY.get(level).getPlayArea();
        // 与其他领域错开；多档候选同时兼容缩小的世界边界。
        for (int distance : new int[]{24064, 4096, 1024, 512}) {
            for (int i = 0; i < 4; i++) {
                int x = (i - 2) * 64;
                for (int z : new int[]{-distance, distance}) {
                    BlockPos origin = new BlockPos(x, y, z);
                    BlockPos far = farCorner(origin);
                    if (!level.getWorldBorder().isWithinBounds(origin) || !level.getWorldBorder().isWithinBounds(far)
                            || (map != null && map.inflate(64, 0, 64).intersects(
                                    origin.getX(), map.minY, origin.getZ(), far.getX() + 1, map.maxY, far.getZ() + 1))) {
                        continue;
                    }
                    boolean empty = true;
                    for (BlockPos pos : BlockPos.betweenClosed(origin, far)) {
                        if (!level.getBlockState(pos).isAir()) {
                            empty = false;
                            break;
                        }
                    }
                    if (empty) return origin;
                }
            }
        }
        return null;
    }

    private static BlockPos farCorner(BlockPos origin) {
        return origin.offset(SIZE - 1, HEIGHT - 1, SIZE - 1);
    }

    private void build() {
        for (ChunkPos chunk : chunks) level.getChunkSource().addRegionTicket(TICKET, chunk, 2, ticket);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < SIZE; x++) for (int z = 0; z < SIZE; z++) for (int y = 0; y < HEIGHT; y++) {
            var tile = RivalBladesArenaLayout.tile(x, y, z);
            if (tile != RivalBladesArenaLayout.Tile.AIR) {
                level.setBlock(pos.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z), block(tile), UPDATE);
            }
        }
    }

    private static BlockState block(RivalBladesArenaLayout.Tile tile) {
        if (tile == RivalBladesArenaLayout.Tile.SOUL_LANTERN) {
            return Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
        }
        Block material = switch (tile) {
            case AIR -> Blocks.AIR;
            case BLACKSTONE -> Blocks.POLISHED_BLACKSTONE;
            case BRICKS -> Blocks.POLISHED_BLACKSTONE_BRICKS;
            case CRACKED_BRICKS -> Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS;
            case BASALT -> Blocks.POLISHED_BASALT;
            case NETHER_BRICKS -> Blocks.NETHER_BRICKS;
            case RED_BRICKS -> Blocks.RED_NETHER_BRICKS;
            case RED_TERRACOTTA -> Blocks.RED_TERRACOTTA;
            case CYAN_TERRACOTTA -> Blocks.CYAN_TERRACOTTA;
            case GILDED_BLACKSTONE -> Blocks.GILDED_BLACKSTONE;
            case MAGMA -> Blocks.MAGMA_BLOCK;
            case RED_GLASS -> Blocks.RED_STAINED_GLASS;
            case SHROOMLIGHT -> Blocks.SHROOMLIGHT;
            case CHAIN -> Blocks.CHAIN;
            case SOUL_LANTERN -> throw new AssertionError(tile);
        };
        return material.defaultBlockState();
    }
}
