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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.EntityClearUtils;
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
    /**
     * 对立双刃竞技场的领域标记等级：amplifier 6 = 游戏内 7 级。
     *
     * <p>规范（见 {@link ModEffects#DOMAIN_MARK}）：一个领域只占一个等级，同等级不指代多个领域。
     * 0~5 已分别归愚者开会、咒术师角斗场、冒险家游记、吞月、水中镜、轮盘决斗所有，
     * 竞技场按顺序取下一个未占用等级，禁止复用。
     */
    static final int DOMAIN_MARK_LEVEL = 6;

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

    /**
     * 通用领域判定（{@code ModEffects.isInAnyDomain}）用的服务端权威成员记录：
     * 是参赛者、仍在对决且人在场地范围内。
     */
    public static boolean inDomain(UUID id) {
        for (RivalBladesArena arena : ACTIVE.values()) {
            if (!arena.entrants.containsKey(id)) continue;
            ServerPlayer player = arena.level.getServer().getPlayerList().getPlayer(id);
            if (player != null && player.serverLevel() == arena.level && RivalBladesRole.isDueling(player)
                    && arena.bounds.contains(player.position())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 同步竞技场的领域标记：在场内挂上竞技场等级（amplifier {@link #DOMAIN_MARK_LEVEL}），
     * 离场立刻清除。只处理竞技场自己那一级，其它领域的标记一律不碰。
     */
    private void syncDomainMark(ServerPlayer player, boolean inside) {
        if (inside) {
            if (ModEffects.getDomainMarkLevel(player) != DOMAIN_MARK_LEVEL) {
                player.addEffect(new MobEffectInstance(ModEffects.DOMAIN_MARK, -1, DOMAIN_MARK_LEVEL,
                        false, false, false));
            }
            return;
        }
        if (ModEffects.getDomainMarkLevel(player) == DOMAIN_MARK_LEVEL) {
            player.removeEffect(ModEffects.DOMAIN_MARK);
        }
    }

    /** 场地不存在时的兜底清理：只清竞技场等级，避免残留标记把玩家永久判成「在领域内」。 */
    private static void clearStaleMarks(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            if (ModEffects.getDomainMarkLevel(player) == DOMAIN_MARK_LEVEL) {
                player.removeEffect(ModEffects.DOMAIN_MARK);
            }
        }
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
        if (!bounds.contains(player.position())) {
            teleportToSide(player);
        } else if (RivalBladesRole.isDueling(player)) {
            syncDomainMark(player, true);
        }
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
        // 送入场内即挂上竞技场领域标记，与传送同一 tick，不留「在场内但无标记」的空窗。
        syncDomainMark(player, true);
    }

    private void returnToRoom(ServerPlayer player) {
        // 离开竞技场领域：立刻清除竞技场那一级的领域标记。
        syncDomainMark(player, false);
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
        if (arena == null) {
            // 场地已关闭：兜底清理竞技场等级的领域标记（跨维度、掉线重连等没走到即时清理的路径）。
            if (level.getGameTime() % 20 == 0) clearStaleMarks(level);
            return;
        }
        var game = SREGameWorldComponent.KEY.get(level);
        if (!game.isRunning()) {
            closeRound(level);
            return;
        }
        boolean hasDuel = false;
        for (ServerPlayer player : level.players()) {
            if (!arena.entrants.containsKey(player.getUUID())) {
                arena.syncDomainMark(player, false);
                continue;
            }
            if (!RivalBladesRole.isDueling(player)) {
                arena.syncDomainMark(player, false);
                if (!player.isSpectator() && arena.bounds.contains(player.position())) arena.returnToRoom(player);
                continue;
            }
            var data = RoleData.getNullable(RivalBladesRoleData.class, player);
            if (data == null) {
                arena.syncDomainMark(player, false);
                continue;
            }
            if (data.refugee.pending()) {
                // 亡命徒挂起期间玩家不在场内，领域标记按实际所在位置同步。
                arena.syncDomainMark(player, arena.bounds.contains(player.position()));
                hasDuel = true;
            } else if (GameUtils.isPlayerAliveAndSurvival(player)) {
                hasDuel = true;
                if (!arena.bounds.contains(player.position())) arena.teleportToSide(player);
                arena.syncDomainMark(player, arena.bounds.contains(player.position()));
            } else {
                arena.syncDomainMark(player, false);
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
        // 场地已不存在：所有参赛者（含不在场内、跨维度的）立刻清掉竞技场领域标记。
        for (UUID id : entrants.keySet()) {
            ServerPlayer entrant = level.getServer().getPlayerList().getPlayer(id);
            if (entrant != null) syncDomainMark(entrant, false);
        }
        for (ServerPlayer player : level.players()) {
            if (bounds.contains(player.position()) && entrants.containsKey(player.getUUID())) returnToRoom(player);
        }
        // 收场清场：本局在斗场内阵亡留下的尸体、掉落物（含投掷物等残留实体）一并移除。
        clearLeftovers();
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
        // 开局清场：上一局收场只清了方块与掉落物，尸体仍留在原地，而这里选中的是全空气区域，
        // 会复用同一坐标，因此搭场前先把范围里残留的尸体与掉落物移除。
        clearLeftovers();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < SIZE; x++) for (int z = 0; z < SIZE; z++) for (int y = 0; y < HEIGHT; y++) {
            var tile = RivalBladesArenaLayout.tile(x, y, z);
            if (tile != RivalBladesArenaLayout.Tile.AIR) {
                level.setBlock(pos.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z), block(tile), UPDATE);
            }
        }
    }

    /**
     * 清掉竞技场范围内残留的尸体与掉落物（含投掷物等上一局遗留实体）。
     *
     * <p>开局建场与收场拆除都会调用：
     * <ul>
     * <li>开局：上一局的位置已被清成空气，{@link #findOrigin} 会复用同一坐标，
     * 必须先清掉上一局留在原地的尸体 / 掉落物；</li>
     * <li>收场：本局在斗场内阵亡留下的尸体与掉落物不能跟着斗场一起留在虚空里。</li>
     * </ul>
     * 判定复用全局清场口径（{@link EntityClearUtils#shouldClearOnReset}），只会命中上一局残留实体，
     * 不会动到玩家本体。</p>
     */
    private void clearLeftovers() {
        // 略微外扩，避免贴墙或落在场地边缘的尸体与掉落物漏掉。
        for (Entity entity : level.getEntitiesOfClass(Entity.class, bounds.inflate(2.0D),
                EntityClearUtils::shouldClearOnReset)) {
            if (!entity.isRemoved()) entity.discard();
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
