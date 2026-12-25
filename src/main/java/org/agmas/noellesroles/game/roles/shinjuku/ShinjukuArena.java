package org.agmas.noellesroles.game.roles.shinjuku;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.ProceduralMapPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.utils.EntityClearUtils;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.agmas.noellesroles.game.roles.shinjuku.ShinjukuLayout.*;

/** 同维度、仅本次决斗使用的街区。由决斗方在服务端线程依次调用入场、救援、离场和拆场。 */
public final class ShinjukuArena {
    private static final TicketType<UUID> TICKET = TicketType.create("sre_shinjuku", Comparator.<UUID>naturalOrder());
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final BlockState[] PALETTE = Arrays.stream(Tile.values()).map(ShinjukuArena::state).toArray(BlockState[]::new);

    /** 登记过的落点带（最小角）：主落点与负 Z 备用落点，坐标见 {@link ProceduralMapPlacement}。 */
    private static final BlockPos[] BANDS = {
            ProceduralMapPlacement.SHINJUKU_ARENA_ORIGIN, ProceduralMapPlacement.SHINJUKU_ARENA_SOUTH_ORIGIN
    };
    private final ServerLevel level;
    private final BlockPos floor;
    private final Vec3 center;
    private final AABB bounds;
    private final UUID ticket = UUID.randomUUID();
    private final Map<UUID, ReturnPos> entrants = new HashMap<>();
    private final Map<UUID, Vec3> lastGround = new HashMap<>();
    private boolean closed;

    private record ReturnPos(Vec3 pos, float yaw) { }

    private ShinjukuArena(ServerLevel level, BlockPos floor) {
        this.level = level;
        this.floor = floor;
        center = Vec3.atBottomCenterOf(floor.above());
        bounds = new AABB(floor.getX() - EXTENT, floor.getY(), floor.getZ() - EXTENT,
                floor.getX() + EXTENT + 1, floor.getY() + HEIGHT, floor.getZ() + EXTENT + 1);
    }

    public static @Nullable ShinjukuArena open(ServerLevel level) {
        BlockPos floor = findFloor(level);
        if (floor == null) return null;
        ShinjukuArena arena = new ShinjukuArena(level, floor);
        // 街区占 13×13 区块，观战客户端另需一圈光照邻区。
        level.getChunkSource().addRegionTicket(TICKET, new ChunkPos(floor), CHUNK_RADIUS + 1, arena.ticket);
        boolean built = false;
        try {
            // 开局清场：与收场同一口径，先清掉同坐标上一局残留的尸体与掉落物，再搭场。
            arena.clearLeftovers();
            built = arena.write(false);
            return built ? arena : null;
        } finally {
            if (!built) arena.close();
        }
    }

    /**
     * 落点只取 {@link ProceduralMapPlacement} 登记过的坐标带（很远的负 X、Z 避开 ±5000），
     * 不再按游玩区中心推导；世界边界或既有建筑挡住时换备用带，两条带都不可用就本次不开场。
     */
    private static @Nullable BlockPos findFloor(ServerLevel level) {
        int y = Math.floorDiv(level.getMaxBuildHeight() - HEIGHT, 16) * 16;
        if (y < level.getMinBuildHeight()) return null;
        var areas = AreasWorldComponent.KEY.get(level);
        for (BlockPos corner : BANDS) {
            ProceduralMapPlacement.requireValidBox(corner, EXTENT * 2 + 1, EXTENT * 2 + 1, "新宿决战场");
            BlockPos floor = new BlockPos(corner.getX() + EXTENT, y, corner.getZ() + EXTENT);
            int margin = EXTENT + 1;
            if (!level.getWorldBorder().isWithinBounds(floor.offset(-margin, 0, -margin))
                    || !level.getWorldBorder().isWithinBounds(floor.offset(margin, 0, margin))) continue;
            // 兜底：登记带若与其它区域相交（正常不会发生），换带而不是覆盖。
            if (near(floor, areas.getPlayArea()) || near(floor, areas.getReadyArea()) || near(floor, areas.getSceneArea())
                    || near(floor, areas.getResetPasteArea()) || near(floor, areas.getResetTemplateArea())) continue;
            if (empty(level, floor)) return floor;
        }
        return null;
    }

    private static boolean near(BlockPos pos, @Nullable AABB box) {
        return box != null && nearMap(pos.getX(), pos.getZ(), box.minX, box.minZ, box.maxX, box.maxZ);
    }

    /** 逐段验证整块空区，不覆盖地图建筑。 */
    private static boolean empty(ServerLevel level, BlockPos origin) {
        ChunkPos middle = new ChunkPos(origin);
        int bottom = level.getSectionIndex(origin.getY());
        for (ChunkPos pos : ChunkPos.rangeClosed(middle, CHUNK_RADIUS).toList()) {
            var chunk = level.getChunk(pos.x, pos.z);
            for (int section = bottom; section < bottom + HEIGHT / 16; section++) {
                if (!chunk.getSection(section).hasOnlyAir()) return false;
            }
        }
        return true;
    }

    /** 每个位置只写最终状态；空白处不写，方块变化由原版按区块段批量同步。 */
    private boolean write(boolean erase) {
        var pos = new BlockPos.MutableBlockPos();
        for (int x = -EXTENT; x <= EXTENT; x++) for (int z = -EXTENT; z <= EXTENT; z++) {
            int wx = floor.getX() + x, wz = floor.getZ() + z;
            var chunk = erase ? level.getChunk(wx >> 4, wz >> 4) : null;
            // 先放屋面、最后拆屋面，避免高楼每写一层都改变天光高度。
            int highest = top(x, z);
            for (int step = 0; step <= highest; step++) {
                int y = erase ? step : highest - step;
                Tile target = erase ? Tile.AIR : tile(x, y, z);
                if (!erase && target == Tile.AIR) continue;
                pos.set(wx, floor.getY() + y, wz);
                if (chunk != null && chunk.getBlockState(pos).isAir()) continue;
                if (!level.setBlock(pos, PALETTE[target.ordinal()], FLAGS) && !erase) return false;
            }
        }
        return true;
    }

    BlockPos corner() { return floor.offset(-EXTENT, 0, -EXTENT); }

    public Vec3 center() {
        return center;
    }

    public boolean contains(Vec3 pos) {
        return !closed && inside(pos.x - center.x, pos.y - center.y, pos.z - center.z);
    }

    /** 该位置是否在本场街区的完整占位内（含楼体与天际线），供统一领域判定与观战钳制使用。 */
    public boolean covers(Vec3 pos) {
        return !closed && bounds.contains(pos);
    }

    /**
     * 域内尸体自动清除区：登记坐标带里的整块街区（外扩两格），与愚者开会区、游记放逐区同一口径。
     *
     * <p>供 {@code PlayerBodyEntity#tick()} 与 {@code BodyCleanupZones} 共用。新宿街区只可能出现在
     * 登记带内，因此不必等一场决斗结束才判断；判定改动时必须与上述两处同步。</p>
     */
    public static boolean inCorpseCleanupZone(double x, double z) {
        for (BlockPos corner : BANDS) {
            if (x > corner.getX() - 2 && x < corner.getX() + EXTENT * 2 + 3
                    && z > corner.getZ() - 2 && z < corner.getZ() + EXTENT * 2 + 3) return true;
        }
        return false;
    }

    public void enter(ServerPlayer p, boolean sukuna) {
        if (closed || p.serverLevel() != level) return;
        if (!bounds.contains(p.position())) {
            entrants.putIfAbsent(p.getUUID(), new ReturnPos(p.position(), p.getYRot()));
        }
        Vec3 spawn = center.add(spawnX(sukuna), 0, 0);
        lastGround.put(p.getUUID(), spawn);
        teleport(p, spawn, sukuna ? -90 : 90, 0);
    }

    /** 逐刻消除楼层落差带来的原版摔伤；出界优先回上一个可靠落脚点，不重置视角。 */
    public void rescue(ServerPlayer p, boolean sukuna) {
        if (closed) return;
        p.fallDistance = 0;
        if (p.serverLevel() == level && contains(p.position()) && !p.isInWall()) {
            if (p.onGround() && p.position().subtract(center).horizontalDistanceSqr() < (RADIUS-1) * (RADIUS-1)) {
                lastGround.put(p.getUUID(), p.position());
            }
            return;
        }
        Vec3 safe = lastGround.get(p.getUUID());
        if (safe == null || !ShinjukuCorridor.canLand(level, safe)) safe = center.add(spawnX(sukuna), 0, 0);
        teleport(p, safe, p.getYRot(), p.getXRot());
    }

    /** 死亡镜头和遗体出生高度都读取败者当前位置，必须先返车，不能等遗体入场再跨区搬运。 */
    @Nullable ShinjukuCorridor.Landing returnForDeath(ServerPlayer p) {
        ReturnPos saved = entrants.get(p.getUUID());
        var landing = ShinjukuCorridor.locate(level, p, saved == null ? null : saved.pos(), true, null);
        if (landing == null) {
            for (ReturnPos other : entrants.values()) {
                Vec3 feet = ShinjukuCorridor.atDeath(level, other.pos());
                if (feet != null) {
                    landing = new ShinjukuCorridor.Landing(p.getUUID(), feet, null);
                    break;
                }
            }
        }
        if (landing == null) return null;
        teleport(p, landing.feet(), saved == null ? p.getYRot() : saved.yaw(), 0);
        entrants.remove(p.getUUID());
        lastGround.remove(p.getUUID());
        return landing;
    }

    void leave(ServerPlayer p, boolean random, @Nullable Vec3 reserved) {
        lastGround.remove(p.getUUID());
        ReturnPos saved = entrants.remove(p.getUUID());
        // 败者在死亡前已经返车，不能再次随机或把旁观镜头拉回战场。
        if (saved == null && !inCorpseCleanupZone(p.getX(), p.getZ())) return;
        returnToTrain(p, saved == null ? null : saved.pos(), random, reserved);
    }

    static void returnToTrain(ServerPlayer p, @Nullable Vec3 entry, boolean random, @Nullable Vec3 reserved) {
        ServerLevel level = p.serverLevel();
        if (random && reserved == null && ShinjukuCorridor.standardRoomsSafe(p)) {
            resetMovement(p);
            GameUtils.teleportToRandomRoom(p);
            return;
        }
        var landing = ShinjukuCorridor.locate(level, p, entry, random, reserved);
        Vec3 target = landing == null ? reserved : landing.feet();
        if (target == null) return;
        Vec3 home = GameUtils.getPlayerRoomSpawnPos(p);
        resetMovement(p);
        if (home != null && target.equals(home.add(0, 1, 0))) {
            GameUtils.teleportBackToRoom(p);
        } else {
            // 过滤了坏房间或需要避开遗体，不允许通用随机传送再次抽到被排除的房号。
            p.teleportTo(target.x, target.y, target.z);
        }
    }

    private void teleport(ServerPlayer p, Vec3 pos, float yaw, float pitch) {
        resetMovement(p);
        p.teleportTo(level, pos.x, pos.y, pos.z, Set.of(), yaw, pitch);
    }

    private static void resetMovement(ServerPlayer p) {
        p.stopRiding();
        p.stopSleeping();
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
        p.hurtMarked = true;
    }

    /** 轨迹直接切窗，贴地的斩击也在脚下留下断续焦痕。只改本场原装材质，不调用破坏/掉落事件。 */
    public void scar(Vec3 from, Vec3 to) {
        if (!contains(from)) return;
        Vec3 delta = to.subtract(from);
        double length = delta.length();
        if (!Double.isFinite(length) || length < 1.0E-5) return;
        Vec3 direction = delta.scale(1 / length);
        double reach = Math.min(length + 0.02, 2 * RADIUS + HEIGHT);
        int changed = 0;
        BlockPos previous = null;
        for (int i = 0; i <= Math.ceil(reach * 3) && changed < 28; i++) {
            Vec3 sample = from.add(direction.scale(Math.min(i / 3.0, reach)));
            BlockPos pos = BlockPos.containing(sample);
            if (pos.equals(previous)) continue;
            previous = pos;
            int x = pos.getX() - floor.getX(), y = pos.getY() - floor.getY(), z = pos.getZ() - floor.getZ();
            if (x * x + z * z > RADIUS * RADIUS || y < 0 || y >= HEIGHT) break;
            Tile hit = tile(x, y, z);
            if (hit != Tile.AIR) {
                if (cut(pos, hit)) changed++;
                if (changed < 28 && hit.cut() == Tile.AIR && cut(pos.above(), tile(x, y + 1, z))) changed++;
            } else if (i % 5 < 2) {
                for (int drop = 1; drop <= 2; drop++) {
                    Tile below = tile(x, y - drop, z);
                    if (below == Tile.AIR) continue;
                    if (cut(pos.below(drop), below)) changed++;
                    break;
                }
            }
        }
    }

    private boolean cut(BlockPos pos, Tile tile) {
        Tile result = tile.cut();
        return tile != result && level.getBlockState(pos) == PALETTE[tile.ordinal()]
                && level.setBlock(pos, PALETTE[result.ordinal()], FLAGS);
    }

    /** 调用方先送走参战者和需保留的遗体。本方法不裁决胜负，也不改动玩家状态。 */
    public void close() {
        if (closed) return;
        closed = true;
        entrants.clear();
        lastGround.clear();
        try {
            clearLeftovers();
            write(true);
        } finally {
            level.getChunkSource().removeRegionTicket(TICKET, new ChunkPos(floor), CHUNK_RADIUS + 1, ticket);
        }
    }

    /**
     * 清掉场地范围内残留的实体：域内不保留尸体（与愚者开会区同一口径），掉落物与投掷物一并移除。
     *
     * <p>开局搭场前与收场拆场前各调用一次。判定复用全局清场口径
     * {@link EntityClearUtils#shouldClearOnReset}，只会命中上一局残留实体，不会动到玩家本体；
     * 判定范围外扩两格，避免贴墙或落在场地边缘的尸体与掉落物漏掉。</p>
     */
    private void clearLeftovers() {
        for (Entity entity : level.getEntitiesOfClass(Entity.class, bounds.inflate(2.0D),
                EntityClearUtils::shouldClearOnReset)) {
            if (!entity.isRemoved()) entity.discard();
        }
    }

    private static BlockState state(Tile tile) {
        if (tile == Tile.STEP_EAST || tile == Tile.STEP_WEST) {
            return Blocks.POLISHED_ANDESITE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,
                    tile == Tile.STEP_EAST ? Direction.EAST : Direction.WEST);
        }
        Block block = switch (tile) {
            case AIR -> Blocks.AIR;
            case BARRIER -> Blocks.BARRIER;
            case ROAD -> Blocks.GRAY_CONCRETE;
            case PATCH -> Blocks.CYAN_TERRACOTTA;
            case CURB -> Blocks.POLISHED_ANDESITE;
            case PAVING -> Blocks.SMOOTH_STONE;
            case WHITE -> Blocks.WHITE_CONCRETE;
            case YELLOW -> Blocks.YELLOW_CONCRETE;
            case ORANGE -> Blocks.ORANGE_CONCRETE;
            case DARK -> Blocks.BLACK_CONCRETE;
            case STEEL -> Blocks.IRON_BLOCK;
            case CONCRETE -> Blocks.LIGHT_GRAY_CONCRETE;
            case STRUT -> Blocks.POLISHED_BASALT;
            case TILES -> Blocks.DEEPSLATE_TILES;
            case RUBBLE -> Blocks.CRACKED_STONE_BRICKS;
            case COPPER -> Blocks.WAXED_EXPOSED_CUT_COPPER;
            case RED -> Blocks.RED_CONCRETE;
            case BLUE -> Blocks.BLUE_TERRACOTTA;
            case TEAL -> Blocks.CYAN_CONCRETE;
            case PINK -> Blocks.MAGENTA_CONCRETE;
            case WINDOW -> Blocks.LIGHT_BLUE_STAINED_GLASS;
            case TINT -> Blocks.GRAY_STAINED_GLASS;
            case WARM -> Blocks.OCHRE_FROGLIGHT;
            case COLD -> Blocks.SEA_LANTERN;
            case BEACON -> Blocks.PEARLESCENT_FROGLIGHT;
            case LOUVER -> Blocks.CHISELED_DEEPSLATE;
            case POST -> Blocks.IRON_BARS;
            case SCAR -> Blocks.CRACKED_DEEPSLATE_TILES;
            case STEP_EAST, STEP_WEST -> throw new AssertionError(tile);
        };
        return block.defaultBlockState();
    }
}
