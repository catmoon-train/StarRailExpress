package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.GameStartSpawnScatter;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** 只保留局内搜索游标；每次复核重新读取区块、边界、禁站配置和玩家，不缓存安全结论。 */
final class NianSpawnScan {
    private static final int MAX_ROOTS = 64;
    private static final int COLUMNS_PER_TICK = 8, EMERGENCY_COLUMNS = 4 * (9 + 4 * 3);
    private static final long SCAN_NS = 1_500_000L;
    private static final int[][] CENTERS = {{0, 0}, {-1, 0}, {1, 0}, {0, -1}, {0, 1},
            {-1, -1}, {-1, 1}, {1, -1}, {1, 1}};
    private static final int[][] OFFSETS = {{0, 0}, {4, 0}, {-4, 0}, {0, 4}, {0, -4},
            {2, 0}, {-2, 0}, {0, 2}, {0, -2}, {4, 4}, {-4, 4}, {4, -4}, {-4, -4},
            {6, 0}, {-6, 0}, {0, 6}, {0, -6}, {2, 2}, {2, -2}, {-2, 2}, {-2, -2}};

    private final ServerLevel level;
    private final ArrayDeque<Vec3> pending = new ArrayDeque<>();
    private final ArrayDeque<Anchor> roots = new ArrayDeque<>();
    private long budgetTick = Long.MIN_VALUE;
    private int columns, corrected;

    NianSpawnScan(ServerLevel level) { this.level = level; }

    /** 覆盖方块中心、两条格线及交点。两格净宽的走廊只有格线中心容得下年兽。 */
    static Vec3 hint(Vec3 anchor, int index) {
        if (index < CENTERS.length) return anchor.add(CENTERS[index][0] * .5, 0, CENTERS[index][1] * .5);
        // 同一圈的四个方向轮流试，优先横跨走廊的格线。零安全期也不能把预算全花在东侧墙上。
        int n = index - CENTERS.length;
        int[] offset = OFFSETS[1 + n / (4 * CENTERS.length) * 4 + n % 4];
        int[] half = CENTERS[n / 4 % CENTERS.length];
        boolean alongX = offset[1] == 0;
        return anchor.add(offset[0] + half[alongX ? 1 : 0] * .5, 0, offset[1] + half[alongX ? 0 : 1] * .5);
    }

    private record Anchor(Vec3 feet, int index) {}

    private void seed(World world) {
        var starts = new LinkedHashSet<Vec3>();
        var areas = world.areas;
        AABB area = world.play;
        if (area == null) return;
        for (ServerPlayer beast : world.beasts) {
            if (starts.size() >= MAX_ROOTS / 2) break;
            // 待部署年兽可自由旁观，镜头飞到的位置不能成为选点或超时补点的锚点。
            if (!beast.isSpectator() && area.contains(beast.position())) starts.add(beast.position());
        }
        for (ServerPlayer p : level.players()) {
            if (starts.size() >= MAX_ROOTS / 2) break;
            if (p.isAlive() && !p.isSpectator() && !p.isCreative() && area.contains(p.position())) starts.add(p.position());
        }
        // 随机列车已经把房间修正到脚点，旧地图存的是脚下方块位置。
        for (var entry : areas.getRoomPositions().entrySet()) {
            if (starts.size() >= MAX_ROOTS) break;
            Integer id = entry.getKey();
            if (id == null || id < 1 || id > areas.getRoomCount() || entry.getValue() == null) continue;
            Vec3 pos = entry.getValue().add(0, areas.areasSettings.randomTrain ? 0 : 1, 0);
            if (area.contains(pos)) starts.add(pos);
        }
        pending.addAll(starts);
    }

    /** 常规每刻最多修正一个锚点、试八列。零安全期或复核全部失效时共用有上限的应急预算。 */
    Vec3 search(World world, NianSpawnSpace space, Predicate<Vec3> accept, boolean emergency) {
        if (budgetTick != level.getGameTime()) {
            budgetTick = level.getGameTime();
            corrected = columns = 0;
        }
        long until = System.nanoTime() + SCAN_NS;
        if (pending.isEmpty() && roots.isEmpty()) seed(world);
        while (!pending.isEmpty() && corrected < (emergency ? 4 : 1)) {
            corrected++;
            Vec3 raw = pending.removeFirst();
            // 引擎的 5×5 纠偏也会查询相邻方块的碰撞形状，预留外圈，不能由它隐式取区块。
            if (!world.loaded(raw.x - 5, raw.z - 5, raw.x + 5, raw.z + 5)) continue;
            Vec3 base = GameStartSpawnScatter.nearestRoomSpawn(level, raw, world.play);
            if (base != null && roots.stream().noneMatch(r -> r.feet.equals(base))) roots.addFirst(new Anchor(base, 0));
        }
        while (!roots.isEmpty() && columns < (emergency ? EMERGENCY_COLUMNS : COLUMNS_PER_TICK)) {
            if (!emergency && System.nanoTime() >= until) break;
            columns++;
            Anchor root = roots.removeFirst();
            Vec3 column = hint(root.feet, root.index);
            if (root.index + 1 < CENTERS.length * OFFSETS.length) roots.addLast(new Anchor(root.feet, root.index + 1));
            if (!accept.test(column)) continue;
            Vec3 pos = space.find(column);
            if (pos != null && accept.test(pos)) return pos;
        }
        return null;
    }

    static final class World implements NianSpawnSpace.Floor {
        private final ServerLevel level;
        private final AreasWorldComponent areas;
        private final AABB play;
        private final Set<ResourceLocation> banned = new HashSet<>();
        private final List<ServerPlayer> beasts;
        private final double width, height;

        World(ServerLevel level, Collection<ServerPlayer> beasts) {
            this.level = level;
            this.beasts = List.copyOf(beasts);
            this.areas = AreasWorldComponent.KEY.get(level);
            this.play = areas.getPlayArea();
            if (areas.areasSettings.bannedBlock != null) {
                for (var ban : areas.areasSettings.bannedBlock) {
                    if (ban == null || ban.blockId() == null) continue;
                    ResourceLocation id = ResourceLocation.tryParse(ban.blockId());
                    if (id != null) banned.add(id);
                }
            }
            double w = 1.25, h = 1.8;
            for (var beast : beasts) {
                var dimensions = beast.getDimensions(Pose.STANDING);
                w = Math.max(w, Math.max(dimensions.width(), beast.getBbWidth()));
                h = Math.max(h, Math.max(dimensions.height(), beast.getBbHeight()));
            }
            this.width = w;
            this.height = h;
        }

        NianSpawnSpace space(ServerPlayer self, Collection<Vec3> reservations) {
            List<AABB> occupied = new ArrayList<>();
            var space = new NianSpawnSpace(this, play, width, height, occupied);
            for (ServerPlayer p : level.players()) {
                if (p == self || !p.isAlive() || p.isSpectator()) continue;
                AABB body = beasts.contains(p) ? space.body(p.position()) : p.getBoundingBox();
                occupied.add(body.inflate(.1));
            }
            for (Vec3 rest : reservations) occupied.add(space.body(rest).inflate(.1));
            return space;
        }

        private boolean loaded(double minX, double minZ, double maxX, double maxZ) {
            for (int x = (int) Math.floor(minX) >> 4; x <= (int) Math.floor(maxX) >> 4; x++) {
                for (int z = (int) Math.floor(minZ) >> 4; z <= (int) Math.floor(maxZ) >> 4; z++) {
                    if (level.getChunkSource().getChunkNow(x, z) == null) return false;
                }
            }
            return true;
        }

        private boolean forbidden(BlockState state) {
            if (state.isAir()) return false;
            return !state.getFluidState().isEmpty() || state.is(BlockTags.FIRE) || state.is(BlockTags.DOORS)
                    || state.is(BlockTags.TRAPDOORS) || state.is(BlockTags.FENCE_GATES) || GameUtils.isTmmDoorBlock(state.getBlock())
                    || state.getBlock() instanceof io.wifi.starrailexpress.content.block.SmallDoorBlock
                    || state.is(Blocks.BARRIER) || state.is(Blocks.CACTUS) || state.is(Blocks.MAGMA_BLOCK)
                    || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE) || state.is(Blocks.SWEET_BERRY_BUSH)
                    || state.is(Blocks.WITHER_ROSE) || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.POINTED_DRIPSTONE)
                    || state.is(Blocks.NETHER_PORTAL) || state.is(Blocks.END_PORTAL) || state.is(Blocks.END_GATEWAY)
                    || state.is(Blocks.COBWEB) || state.is(Blocks.BIG_DRIPLEAF) || state.is(Blocks.SCAFFOLDING)
                    || state.is(Blocks.MOVING_PISTON) || !banned.isEmpty() && banned.contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        }

        @Override
        public List<AABB> shapes(int x, int y, int z) {
            if (y < level.getMinBuildHeight() || y >= level.getMaxBuildHeight() || !loaded(x - 1, z - 1, x + 1, z + 1))
                return List.of();
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            return state.isAir() || forbidden(state) ? List.of() : state.getCollisionShape(level, pos).toAabbs();
        }

        @Override
        public boolean clear(AABB box) {
            var border = level.getWorldBorder();
            if (box.minY < level.getMinBuildHeight() || box.maxY > level.getMaxBuildHeight()
                    || box.minX < border.getMinX() || box.maxX > border.getMaxX()
                    || box.minZ < border.getMinZ() || box.maxZ > border.getMaxZ()
                    || !areas.areasSettings.randomTrain && box.maxZ >= 19000
                    || !loaded(box.minX - 2, box.minZ - 2, box.maxX + 2, box.maxZ + 2)) return false;
            for (BlockPos pos : BlockPos.betweenClosed(
                    BlockPos.containing(box.minX - .01, box.minY - .01, box.minZ - .01),
                    BlockPos.containing(box.maxX + .01, box.maxY + .01, box.maxZ + .01))) {
                if (forbidden(level.getBlockState(pos))) return false;
            }
            return !level.getBlockCollisions(null, box.deflate(1.0E-7)).iterator().hasNext();
        }
    }
}
