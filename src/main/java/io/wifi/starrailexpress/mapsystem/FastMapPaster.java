/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.mapsystem;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;

/**
 * 极速分帧区块段粘贴/捕获引擎。
 *
 * <p>
 * 性能设计：
 * <ul>
 *   <li>绕过逐方块 {@code level.setBlock}（避免每格邻居更新与单格发包），直接操作 {@link LevelChunkSection}；</li>
 *   <li>差分跳过（Diff-Skip）：若目标位置已是同一 {@link BlockState} 且无方块实体差异则直接跳过，
 *       同图对局间重置通常在 <b>1 tick (&lt;5ms)</b> 内完成；</li>
 *   <li>整区块同步：每个实际修改过的区块仅向追踪玩家发送 <b>1 个</b> {@link ClientboundLevelChunkWithLightPacket}；</li>
 *   <li>严格每 tick 纳秒时间预算（默认 12ms），大地图不会卡顿主线程；压缩与调色板解析全部在 {@link MapAsyncExecutor} 完成。</li>
 * </ul>
 */
public final class FastMapPaster {
    private static final long TICK_BUDGET_NANOS = 12_000_000L; // 12ms/tick
    private static final EnumSet<Heightmap.Types> REBUILD_HEIGHTMAPS = EnumSet.of(
            Heightmap.Types.WORLD_SURFACE,
            Heightmap.Types.MOTION_BLOCKING,
            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            Heightmap.Types.OCEAN_FLOOR);

    private static final Queue<TickJob> ACTIVE_JOBS = new ConcurrentLinkedQueue<>();

    /** 标记当前是否正在由 FastMapPaster 写入，防止触发编辑模式方块脏标记循环。 */
    private static volatile boolean pastingInternal = false;

    public record PasteStats(int chunksProcessed, int chunksModified, int blocksChanged, int blockEntitiesRestored,
                             long elapsedMs) {
    }

    private interface TickJob {
        boolean tick(MinecraftServer server);
    }

    private FastMapPaster() {
    }

    public static boolean isPastingInternal() {
        return pastingInternal;
    }

    /** 由 {@code ServerTickEvents.END_SERVER_TICK} 驱动所有异步捕获/粘贴作业。 */
    public static void tick(MinecraftServer server) {
        if (ACTIVE_JOBS.isEmpty()) return;
        TickJob job = ACTIVE_JOBS.peek();
        if (job != null && job.tick(server)) {
            ACTIVE_JOBS.poll();
        }
    }

    public static void clearJobs() {
        ACTIVE_JOBS.clear();
    }

    // ======================== Async Capture ========================

    /**
     * 异步捕获世界区域内的所有方块与方块实体：按每 tick 12ms 预算从 {@link LevelChunkSection} 直接读取，
     * 读取完成后在后台线程完成字符串调色板编码与稀疏段打包。
     */
    public static CompletableFuture<MapBlockPayload> captureRegionAsync(ServerLevel level, BoundingBox box) {
        try { MapTerrain.check(level, box); }
        catch (RuntimeException error) { return CompletableFuture.failedFuture(error); }
        CompletableFuture<MapBlockPayload> future = new CompletableFuture<>();
        CaptureJob job = new CaptureJob(level, box, future);
        ACTIVE_JOBS.add(job);
        return future;
    }

    private static final class CaptureJob implements TickJob {
        private final ServerLevel level;
        private final BoundingBox box;
        private final CompletableFuture<MapBlockPayload> future;
        private final int sizeX, sizeY, sizeZ;
        private final List<ChunkPos> chunks = new ArrayList<>();
        private final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<int[]> capturedSections = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
        private final it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap<BlockState> paletteIndices = new it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap<>();
        private final List<BlockState> states = new ArrayList<>();
        private final List<MapBlockPayload.BlockEntityEntry> capturedBEs = new ArrayList<>();
        private int chunkCursor = 0;

        private int intern(BlockState state) {
            int index = paletteIndices.getInt(state);
            if (index != 0) return index;
            states.add(state);
            paletteIndices.put(state, states.size());
            return states.size();
        }

        private CaptureJob(ServerLevel level, BoundingBox box, CompletableFuture<MapBlockPayload> future) {
            this.level = level;
            this.box = box;
            this.future = future;
            this.sizeX = box.getXSpan();
            this.sizeY = box.getYSpan();
            this.sizeZ = box.getZSpan();
            int minCX = box.minX() >> 4;
            int maxCX = box.maxX() >> 4;
            int minCZ = box.minZ() >> 4;
            int maxCZ = box.maxZ() >> 4;
            for (int cx = minCX; cx <= maxCX; cx++) {
                for (int cz = minCZ; cz <= maxCZ; cz++) {
                    chunks.add(new ChunkPos(cx, cz));
                }
            }
        }

        @Override
        public boolean tick(MinecraftServer server) {
            long deadline = System.nanoTime() + TICK_BUDGET_NANOS;
            BlockPos.MutableBlockPos mutablePos = new BlockPos.MutableBlockPos();
            int minWorldY = level.getMinBuildHeight();
            int maxWorldY = level.getMaxBuildHeight() - 1;
            int yStart = Math.max(box.minY(), minWorldY);
            int yEnd = Math.min(box.maxY(), maxWorldY);

            try {
                while (chunkCursor < chunks.size()) {
                    ChunkPos cp = chunks.get(chunkCursor++);
                    LevelChunk chunk = level.getChunk(cp.x, cp.z);

                    int xStart = Math.max(box.minX(), cp.getMinBlockX());
                    int xEnd = Math.min(box.maxX(), cp.getMaxBlockX());
                    int zStart = Math.max(box.minZ(), cp.getMinBlockZ());
                    int zEnd = Math.min(box.maxZ(), cp.getMaxBlockZ());

                    // 按 sectionY 分组直读，跳过全空气段
                    int minSecY = yStart >> 4;
                    int maxSecY = yEnd >> 4;
                    for (int secY = minSecY; secY <= maxSecY; secY++) {
                        int secIdx = chunk.getSectionIndexFromSectionY(secY);
                        if (secIdx < 0 || secIdx >= chunk.getSections().length) continue;
                        LevelChunkSection section = chunk.getSection(secIdx);
                        if (section.hasOnlyAir()) continue;

                        int syStart = Math.max(yStart, secY << 4);
                        int syEnd = Math.min(yEnd, (secY << 4) + 15);
                        for (int wy = syStart; wy <= syEnd; wy++) {
                            int ly = wy - box.minY();
                            int ry = wy & 15;
                            for (int wz = zStart; wz <= zEnd; wz++) {
                                int lz = wz - box.minZ();
                                int rz = wz & 15;
                                for (int wx = xStart; wx <= xEnd; wx++) {
                                    BlockState state = section.getBlockState(wx & 15, ry, rz);
                                    int lx = wx - box.minX();
                                    if (!state.isAir()) {
                                        long key = packSec(lx >> 4, ly >> 4, lz >> 4);
                                        var indices = capturedSections.computeIfAbsent(key, k -> new int[MapBlockPayload.SECTION_VOLUME]);
                                        indices[MapBlockPayload.localIndex(lx & 15, ly & 15, lz & 15)] = intern(state);
                                    }
                                    if (state.hasBlockEntity()) {
                                        mutablePos.set(wx, wy, wz);
                                        BlockEntity be = chunk.getBlockEntity(mutablePos);
                                        if (be != null) {
                                            CompoundTag tag = be.saveWithFullMetadata(level.registryAccess());
                                            tag.remove("x");
                                            tag.remove("y");
                                            tag.remove("z");
                                            capturedBEs.add(new MapBlockPayload.BlockEntityEntry(
                                                    wx - box.minX(), ly, lz, tag));
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (System.nanoTime() >= deadline) {
                        break;
                    }
                }

                if (chunkCursor >= chunks.size()) {
                    MapAsyncExecutor.runAsync(() -> {
                        try {
                            var palette = new ArrayList<String>(states.size() + 1);
                            palette.add(MapBlockPayload.AIR_SPEC);
                            for (BlockState state : states) palette.add(BlockStateSerializer.encode(state));
                            var sections = new ArrayList<MapBlockPayload.Section>(capturedSections.size());
                            for (var entry : capturedSections.long2ObjectEntrySet()) {
                                long key = entry.getLongKey();
                                sections.add(new MapBlockPayload.Section((int) (key >>> 40), (int) (key & 0xFFFFF),
                                        (int) ((key >>> 20) & 0xFFFFF), entry.getValue()));
                            }
                            sections.sort(java.util.Comparator.comparingInt((MapBlockPayload.Section s) -> s.sx)
                                    .thenComparingInt(s -> s.sz).thenComparingInt(s -> s.sy));
                            future.complete(new MapBlockPayload(sizeX, sizeY, sizeZ, palette, sections, capturedBEs));
                        } catch (Throwable t) {
                            future.completeExceptionally(t);
                        }
                    });
                    return true;
                }
                return false;
            } catch (Throwable t) {
                future.completeExceptionally(t);
                return true;
            }
        }
    }

    // ======================== Fast Chunk-Section Paste ========================

    /**
     * 异步准备并分帧极速粘贴方块包到指定目标世界坐标 {@code targetOrigin}。
     */
    public static CompletableFuture<PasteStats> pastePayloadAsync(
            ServerLevel level,
            MapBlockPayload payload,
            BlockPos targetOrigin,
            boolean showProgress) {
        CompletableFuture<PasteStats> future = new CompletableFuture<>();
        if (payload == null || payload.sizeX <= 0 || payload.sizeY <= 0 || payload.sizeZ <= 0) {
            future.complete(new PasteStats(0, 0, 0, 0, 0L));
            return future;
        }
        try { MapTerrain.check(level, MapTerrain.bounds(targetOrigin, payload.sizeX, payload.sizeY, payload.sizeZ)); }
        catch (RuntimeException error) { return CompletableFuture.failedFuture(error); }
        // 在后台线程预解析调色板并构建按局部段键索引的 O(1) 查找表
        MapAsyncExecutor.supplyAsync(() -> preparePlan(payload)).whenComplete((plan, err) -> {
            if (err != null) {
                future.completeExceptionally(err);
                return;
            }
            level.getServer().execute(() -> {
                PasteJob job = new PasteJob(level, plan, targetOrigin, showProgress, future);
                ACTIVE_JOBS.add(job);
            });
        });
        return future;
    }

    /** 创建可直接放入 {@code GameUtils.serverTaskQueue} 的极速地图重置任务。 */
    public static ServerTaskInfoClasses.ServerTaskInfo createQueuePasteTask(
            ServerLevel level,
            MapBlockPayload payload,
            BlockPos targetOrigin,
            boolean showProgress,
            Consumer<PasteStats> onComplete) {
        return new QueuePasteServerTask(level, payload, targetOrigin, showProgress, onComplete);
    }

    /**
     * 极速异步清空指定世界区域为空气（用于清除旧地图方块、释放空间防止重叠）。
     * 复用与 {@link #pastePayloadAsync} 相同的全空气空载荷 + 差分跳过逻辑：已为空气的方块零开销跳过。
     */
    public static CompletableFuture<PasteStats> clearRegionAsync(
            ServerLevel level,
            BoundingBox box,
            boolean showProgress) {
        if (box == null) {
            return CompletableFuture.completedFuture(new PasteStats(0, 0, 0, 0, 0L));
        }
        MapBlockPayload emptyPayload = new MapBlockPayload(
                box.getXSpan(), box.getYSpan(), box.getZSpan(),
                List.of(MapBlockPayload.AIR_SPEC), List.of(), List.of());
        BlockPos origin = new BlockPos(box.minX(), box.minY(), box.minZ());
        return pastePayloadAsync(level, emptyPayload, origin, showProgress);
    }

    private static final class PreparedPlan {
        final MapBlockPayload payload;
        final BlockState[] palette;
        final Map<Long, MapBlockPayload.Section> sectionLookup;
        final Map<Long, List<MapBlockPayload.BlockEntityEntry>> blockEntitiesByLocalChunk;

        PreparedPlan(MapBlockPayload payload,
                     BlockState[] palette,
                     Map<Long, MapBlockPayload.Section> sectionLookup,
                     Map<Long, List<MapBlockPayload.BlockEntityEntry>> blockEntitiesByLocalChunk) {
            this.payload = payload;
            this.palette = palette;
            this.sectionLookup = sectionLookup;
            this.blockEntitiesByLocalChunk = blockEntitiesByLocalChunk;
        }
    }

    private static PreparedPlan preparePlan(MapBlockPayload payload) {
        BlockState[] palette = payload.resolvePalette();
        Map<Long, MapBlockPayload.Section> sectionLookup = new HashMap<>(payload.sections.size() * 2 + 1);
        for (MapBlockPayload.Section sec : payload.sections) {
            sectionLookup.put(packSec(sec.sx, sec.sy, sec.sz), sec);
        }
        Map<Long, List<MapBlockPayload.BlockEntityEntry>> beByPos = new HashMap<>();
        for (MapBlockPayload.BlockEntityEntry be : payload.blockEntities) {
            long key = BlockPos.asLong(be.lx(), be.ly(), be.lz());
            beByPos.computeIfAbsent(key, ignored -> new ArrayList<>(1)).add(be);
        }
        return new PreparedPlan(payload, palette, sectionLookup, beByPos);
    }

    private static long packSec(int sx, int sy, int sz) {
        return ((long) (sx & 0xFFFFF) << 40) | ((long) (sz & 0xFFFFF) << 20) | (sy & 0xFFFFFL);
    }

    private static final class PasteJob implements TickJob {
        private final ServerLevel level;
        private final PreparedPlan plan;
        private final BlockPos origin;
        private final boolean showProgress;
        private final CompletableFuture<PasteStats> future;
        private final List<ChunkPos> targetChunks = new ArrayList<>();
        private final long startTimeMs = System.currentTimeMillis();
        private int chunkCursor = 0;
        private int tickCounter = 0;
        private int chunksModified = 0;
        private int blocksChanged = 0;
        private int blockEntitiesRestored = 0;

        private PasteJob(ServerLevel level, PreparedPlan plan, BlockPos origin, boolean showProgress,
                         CompletableFuture<PasteStats> future) {
            this.level = level;
            this.plan = plan;
            this.origin = origin;
            this.showProgress = showProgress;
            this.future = future;

            int minX = origin.getX();
            int maxX = origin.getX() + plan.payload.sizeX - 1;
            int minZ = origin.getZ();
            int maxZ = origin.getZ() + plan.payload.sizeZ - 1;
            for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
                for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
                    targetChunks.add(new ChunkPos(cx, cz));
                }
            }
        }

        @Override
        public boolean tick(MinecraftServer server) {
            tickCounter++;
            long deadline = System.nanoTime() + TICK_BUDGET_NANOS;
            pastingInternal = true;
            try {
                while (chunkCursor < targetChunks.size()) {
                    ChunkPos cp = targetChunks.get(chunkCursor++);
                    pasteSingleChunk(cp);
                    if (System.nanoTime() >= deadline) {
                        break;
                    }
                }
            } catch (Throwable t) {
                SRE.LOGGER.error("[MapSystem] FastMapPaster failed during chunk paste", t);
                future.completeExceptionally(t);
                return true;
            } finally {
                pastingInternal = false;
            }

            if (showProgress && !targetChunks.isEmpty() && (tickCounter % 5 == 1 || chunkCursor >= targetChunks.size())) {
                int pct = Math.min(100, chunkCursor * 100 / targetChunks.size());
                Component msg = Component.translatable("message.sre.reseting", String.valueOf(pct))
                        .withStyle(ChatFormatting.YELLOW);
                for (ServerPlayer p : level.players()) {
                    p.displayClientMessage(msg, true);
                }
            }

            if (chunkCursor >= targetChunks.size()) {
                long elapsed = System.currentTimeMillis() - startTimeMs;
                PasteStats stats = new PasteStats(targetChunks.size(), chunksModified, blocksChanged,
                        blockEntitiesRestored, elapsed);
                SRE.LOGGER.info("[MapSystem] Fast paste complete: origin={} chunks={}/{} changedBlocks={} BEs={} elapsed={}ms",
                        origin.toShortString(), chunksModified, targetChunks.size(), blocksChanged,
                        blockEntitiesRestored, elapsed);
                future.complete(stats);
                return true;
            }
            return false;
        }

        private void pasteSingleChunk(ChunkPos cp) {
            LevelChunk chunk = level.getChunk(cp.x, cp.z);
            MapBlockPayload payload = plan.payload;
            BlockState[] palette = plan.palette;
            BlockState air = Blocks.AIR.defaultBlockState();

            int minX = Math.max(origin.getX(), cp.getMinBlockX());
            int maxX = Math.min(origin.getX() + payload.sizeX - 1, cp.getMaxBlockX());
            int minZ = Math.max(origin.getZ(), cp.getMinBlockZ());
            int maxZ = Math.min(origin.getZ() + payload.sizeZ - 1, cp.getMaxBlockZ());
            int minY = Math.max(origin.getY(), level.getMinBuildHeight());
            int maxY = Math.min(origin.getY() + payload.sizeY - 1, level.getMaxBuildHeight() - 1);

            boolean modified = false;
            List<BlockPos> lightUpdates = new ArrayList<>();
            List<MapBlockPayload.BlockEntityEntry> pendingBEs = new ArrayList<>();
            BlockPos.MutableBlockPos mutablePos = new BlockPos.MutableBlockPos();

            int minWorldSecY = minY >> 4;
            int maxWorldSecY = maxY >> 4;

            for (int wSecY = minWorldSecY; wSecY <= maxWorldSecY; wSecY++) {
                int secIdx = chunk.getSectionIndexFromSectionY(wSecY);
                if (secIdx < 0 || secIdx >= chunk.getSections().length) continue;
                LevelChunkSection chunkSection = chunk.getSection(secIdx);

                int y0 = Math.max(minY, wSecY << 4);
                int y1 = Math.min(maxY, (wSecY << 4) + 15);

                for (int wy = y0; wy <= y1; wy++) {
                    int ly = wy - origin.getY();
                    int lSecY = ly >> 4;
                    int lry = ly & 15;
                    int wry = wy & 15;

                    for (int wz = minZ; wz <= maxZ; wz++) {
                        int lz = wz - origin.getZ();
                        int lSecZ = lz >> 4;
                        int lrz = lz & 15;
                        int wrz = wz & 15;

                        int cachedLSecX = Integer.MIN_VALUE;
                        MapBlockPayload.Section cachedSection = null;

                        for (int wx = minX; wx <= maxX; wx++) {
                            int lx = wx - origin.getX();
                            int lSecX = lx >> 4;
                            if (lSecX != cachedLSecX) {
                                cachedLSecX = lSecX;
                                cachedSection = plan.sectionLookup.get(packSec(lSecX, lSecY, lSecZ));
                            }

                            BlockState targetState;
                            if (cachedSection == null) {
                                targetState = air;
                            } else {
                                int pIdx = cachedSection.paletteIndexAt(lx & 15, lry, lrz);
                                targetState = (pIdx >= 0 && pIdx < palette.length) ? palette[pIdx] : air;
                            }

                            int wrx = wx & 15;
                            BlockState currentState = chunkSection.getBlockState(wrx, wry, wrz);

                            long localKey = BlockPos.asLong(lx, ly, lz);
                            List<MapBlockPayload.BlockEntityEntry> targetBEList = plan.blockEntitiesByLocalChunk.get(localKey);
                            boolean hasTargetBE = targetBEList != null && !targetBEList.isEmpty();

                            if (currentState == targetState && !hasTargetBE && !currentState.hasBlockEntity()) {
                                continue;
                            }

                            mutablePos.set(wx, wy, wz);
                            if (currentState.hasBlockEntity()) {
                                BlockEntity oldBE = chunk.getBlockEntity(mutablePos);
                                if (oldBE != null) {
                                    Clearable.tryClear(oldBE);
                                    chunk.removeBlockEntity(mutablePos);
                                    modified = true;
                                }
                            }

                            if (currentState != targetState) {
                                chunkSection.setBlockState(wrx, wry, wrz, targetState, false);
                                modified = true;
                                blocksChanged++;
                                if (lightChanged(level, mutablePos, currentState, targetState)) {
                                    lightUpdates.add(mutablePos.immutable());
                                }
                            }

                            if (hasTargetBE) {
                                pendingBEs.addAll(targetBEList);
                                modified = true;
                            }
                        }
                    }
                }
            }

            if (!modified) {
                return;
            }

            chunksModified++;
            // 重建该区块高度图
            Heightmap.primeHeightmaps(chunk, REBUILD_HEIGHTMAPS);

            // 还原方块实体（自动平移 x/y/z 到目标坐标）
            for (MapBlockPayload.BlockEntityEntry entry : pendingBEs) {
                BlockPos dstPos = origin.offset(entry.lx(), entry.ly(), entry.lz());
                BlockState dstState = chunk.getBlockState(dstPos);
                if (!dstState.hasBlockEntity()) throw new IllegalStateException(SreI18n.tr("sre.auto.a0e33c55af9d") + dstPos);
                CompoundTag tag = entry.nbt().copy();
                tag.putInt("x", dstPos.getX());
                tag.putInt("y", dstPos.getY());
                tag.putInt("z", dstPos.getZ());
                BlockEntity be = BlockEntity.loadStatic(dstPos, dstState, tag, level.registryAccess());
                if (be == null) throw new IllegalStateException(SreI18n.tr("sre.auto.394cb6b3cdd1") + dstPos);
                chunk.setBlockEntity(be);
                be.setChanged();
                blockEntitiesRestored++;
            }

            // 批量更新光照
            var lightEngine = level.getChunkSource().getLightEngine();
            for (BlockPos lp : lightUpdates) {
                lightEngine.checkBlock(lp);
            }

            chunk.setUnsaved(true);

            // 一次性推送整区块同步包给所有追踪此区块的客户端（替代数万个单方块包）
            List<ServerPlayer> trackers = level.getChunkSource().chunkMap.getPlayers(cp, false);
            if (!trackers.isEmpty()) {
                ClientboundLevelChunkWithLightPacket packet = new ClientboundLevelChunkWithLightPacket(
                        chunk, lightEngine, null, null);
                for (ServerPlayer player : trackers) {
                    player.connection.send(packet);
                }
            }
        }

        private static boolean lightChanged(ServerLevel level, BlockPos pos, BlockState oldState, BlockState newState) {
            return oldState.getLightEmission() != newState.getLightEmission()
                    || oldState.useShapeForLightOcclusion() != newState.useShapeForLightOcclusion()
                    || oldState.getLightBlock(level, pos) != newState.getLightBlock(level, pos);
        }
    }

    /** 适配 {@code GameUtils.serverTaskQueue} 的异步准备 + 极速分帧粘贴任务。 */
    private static final class QueuePasteServerTask extends ServerTaskInfoClasses.ServerTaskInfo {
        private final ServerLevel level;
        private final BlockPos targetOrigin;
        private final boolean showProgress;
        private final Consumer<PasteStats> onComplete;
        private volatile PreparedPlan preparedPlan;
        private volatile Throwable prepareError;
        private PasteJob activeJob;
        private final CompletableFuture<PasteStats> jobFuture = new CompletableFuture<>();

        private QueuePasteServerTask(ServerLevel level, MapBlockPayload payload, BlockPos targetOrigin,
                                     boolean showProgress, Consumer<PasteStats> onComplete) {
            this.level = level;
            this.targetOrigin = targetOrigin;
            this.showProgress = showProgress;
            this.onComplete = onComplete;
            MapAsyncExecutor.supplyAsync(() -> preparePlan(payload)).whenComplete((plan, err) -> {
                if (err != null) {
                    this.prepareError = err;
                } else {
                    this.preparedPlan = plan;
                }
            });
        }

        @Override
        public boolean onTick(MinecraftServer server) {
            if (prepareError != null) {
                SRE.LOGGER.error("[MapSystem] Failed preparing paste plan", prepareError);
                return true;
            }
            if (preparedPlan == null) {
                return false; // 后台线程仍在解析调色板，不阻塞主线程
            }
            if (activeJob == null) {
                activeJob = new PasteJob(level, preparedPlan, targetOrigin, showProgress, jobFuture);
            }
            return activeJob.tick(server);
        }

        @Override
        public void onFinished() {
            if (onComplete != null) {
                PasteStats stats = jobFuture.getNow(new PasteStats(0, 0, 0, 0, 0L));
                onComplete.accept(stats);
            }
        }
    }
}
