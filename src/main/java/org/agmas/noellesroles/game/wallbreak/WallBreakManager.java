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

package org.agmas.noellesroles.game.wallbreak;

import io.wifi.StarRailExpressID;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 破墙弹逻辑：命中方块后拆除半径内的墙壁（记入 {@link WallBreakSavedData}），
 * {@link #RESTORE_DELAY_TICKS}（5s）后按持久化记录恢复。
 * 带 BlockEntity/NBT 的方块（容器、售货机、抽奖机、小游戏任务点等）不拆除；恢复时把卡在墙里的玩家顶到安全位置。
 */
public final class WallBreakManager {

    /** 恢复延迟：5 秒。 */
    private static final int RESTORE_DELAY_TICKS = 100;

    /** 「不按时间恢复」的哨兵值：等 {@link #restoreAllNow(MinecraftServer)} 统一还原。 */
    private static final long RESTORE_AT_GAME_END = Long.MAX_VALUE;

    /** 屏障镶板的方块路径：OP 建造用，即使是 -1 硬度也不允许破墙弹拆除。 */
    private static final String BARRIER_PANEL_PATH = "barrier_panel";

    private WallBreakManager() {
    }

    /** 命中落点：拆除以 center 为球心、半径 radius 内的可拆方块。 */
    public static void breakWalls(ServerLevel world, BlockPos center, int radius, @Nullable ServerPlayer thrower) {
        WallBreakSavedData data = WallBreakSavedData.get(world.getServer());
        long restoreAt = world.getGameTime() + RESTORE_DELAY_TICKS;
        ResourceLocation dim = world.dimension().location();
        int r2 = radius * radius;
        int broken = 0;
        List<BlockPos> brokenPositions = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dy * dy + dz * dz > r2) {
                        continue;
                    }
                    BlockPos pos = center.offset(dx, dy, dz);
                    BlockState state = world.getBlockState(pos);
                    if (!isBreakable(world, pos, state)) {
                        continue;
                    }
                    data.add(new WallBreakSavedData.Entry(dim, pos.immutable(), state, restoreAt));
                    world.removeBlock(pos, false);
                    brokenPositions.add(pos.immutable());
                    broken++;
                }
            }
        }
        // 连锁移除被拆方块正上方的重力方块（沙子/砂砾等）：
        // 否则它们会因失去支撑而下落，恢复时原位已被下落的方块占据（或留下空洞），无法原样恢复。
        // 链条按列自下而上记录；同一爆炸共享同一恢复时刻，恢复按记录顺序执行，会先恢复下方支撑再恢复上方方块。
        for (BlockPos brokenPos : brokenPositions) {
            BlockPos above = brokenPos.above();
            while (world.getBlockState(above).getBlock() instanceof FallingBlock) {
                BlockState state = world.getBlockState(above);
                data.add(new WallBreakSavedData.Entry(dim, above.immutable(), state, restoreAt));
                world.removeBlock(above, false);
                above = above.above();
            }
        }
        if (broken > 0) {
            // 所有被拆方块合并成一个包（原实现是每个方块一个包，半径大时单 tick 上千个包）
            ParticleFx.burst(world, ParticleTypes.CLOUD,
                    center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5,
                    Math.min(broken * 3, 400),
                    radius * 0.4, radius * 0.4, radius * 0.4, 0.01);
            world.playSound(null, center, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1.2F, 1.1F);
        }
    }

    /**
     * 激光轰击：拆除轰击中心四周的墙面方块。
     *
     * <p>只从中心所在高度往上拆（{@code dy >= 0}），所以<strong>自身、自身上方一格、下方地面都不动</strong>；
     * 拆下来的方块记进持久化恢复表，等一局结束（或下一局开始）由 {@link #restoreAllNow(MinecraftServer)}
     * 统一还原，而不是像破墙弹那样 5 秒后自己长回来。
     *
     * @return 实际拆掉的方块数量
     */
    public static int breakWallsForLaser(ServerLevel world, BlockPos center, int radius) {
        WallBreakSavedData data = WallBreakSavedData.get(world.getServer());
        ResourceLocation dim = world.dimension().location();
        int r2 = radius * radius;
        BlockPos above = center.above();
        int broken = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > r2) {
                    continue;
                }
                for (int dy = 0; dy <= radius; dy++) {
                    BlockPos pos = center.offset(dx, dy, dz);
                    if (pos.equals(center) || pos.equals(above)) {
                        continue;
                    }
                    BlockState state = world.getBlockState(pos);
                    if (!isBreakable(world, pos, state)) {
                        continue;
                    }
                    data.add(new WallBreakSavedData.Entry(dim, pos.immutable(), state, RESTORE_AT_GAME_END));
                    world.removeBlock(pos, false);
                    broken++;
                }
            }
        }
        return broken;
    }

    /** 立刻还原恢复表里的所有方块（激光破坏的墙面在游戏结束 / 新局开始时调用）。 */
    public static void restoreAllNow(MinecraftServer server) {
        WallBreakSavedData data = WallBreakSavedData.get(server);
        if (data.entries().isEmpty()) {
            return;
        }
        List<WallBreakSavedData.Entry> entries = new ArrayList<>(data.entries());
        for (WallBreakSavedData.Entry entry : entries) {
            ServerLevel world = server.getLevel(dimensionKey(entry.dimension));
            if (world != null) {
                restore(world, entry);
            }
            data.remove(entry);
        }
    }

    /**
     * 能否拆除：跳过空气、液体、不可破坏方块（基岩/屏障），以及一切带 BlockEntity/NBT 的方块
     * （容器、售货机、抽奖机、供给箱、小游戏任务点、赌台等均为 BaseEntityBlock，此判定即可全部排除）。
     * 本模组为防玩家手拆而把车厢装修方块设为 destroyTime = -1，破墙弹对这批方块放行，见
     * {@link #isUnbreakableButRemovable(BlockState)}。
     */
    private static boolean isBreakable(ServerLevel world, BlockPos pos, BlockState state) {
        if (state.isAir()) {
            return false;
        }
        if (state.getBlock() instanceof LiquidBlock) {
            return false;
        }
        if (state.getDestroySpeed(world, pos) < 0 && !isUnbreakableButRemovable(state)) {
            return false;
        }
        return !state.hasBlockEntity();
    }

    /**
     * 硬度为 -1（destroyTime = -1）但破墙弹仍可临时拆除的方块：
     * 车厢装修方块（乌木/桃花心木/布宾加木板、不锈钢、船体玻璃、moquette 地毯等）为了
     * 防止玩家用手或工具拆掉车厢，全部注册为不可破坏；破墙弹是临时拆除且 5 秒后原样恢复，
     * 因此对本模组相关命名空间放行。
     * <p>
     * 仅放行 trainmurdermystery / starrailexpress / wathe* 命名空间，避免误拆第三方模组的不可破坏方块。
     * 屏障镶板（barrier_panel，OP 建造用）不放行。
     */
    private static boolean isUnbreakableButRemovable(BlockState state) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (id == null) {
            return false;
        }
        if (BARRIER_PANEL_PATH.equals(id.getPath())) {
            return false;
        }
        String namespace = id.getNamespace();
        return namespace.equals(StarRailExpressID.TMM_MOD_ID)
                || namespace.equals(StarRailExpressID.MOD_ID)
                || namespace.startsWith(StarRailExpressID.WATHE_MOD_ID);
    }

    /** 每服务端 tick：恢复到期的被拆方块（读取持久化记录，重启后照常继续）。 */
    public static void tick(MinecraftServer server) {
        WallBreakSavedData data = WallBreakSavedData.get(server);
        if (data.entries().isEmpty()) {
            return;
        }
        List<WallBreakSavedData.Entry> due = new ArrayList<>();
        for (WallBreakSavedData.Entry entry : data.entries()) {
            ServerLevel world = server.getLevel(dimensionKey(entry.dimension));
            if (world != null && world.getGameTime() >= entry.restoreAtGameTime) {
                due.add(entry);
            }
        }
        for (WallBreakSavedData.Entry entry : due) {
            ServerLevel world = server.getLevel(dimensionKey(entry.dimension));
            if (world != null) {
                restore(world, entry);
            }
            data.remove(entry);
        }
    }

    private static void restore(ServerLevel world, WallBreakSavedData.Entry entry) {
        BlockState current = world.getBlockState(entry.pos);
        // 仅当原位为空气/可替换时恢复，避免覆盖玩家新放置的方块
        if (current.isAir() || current.canBeReplaced()) {
            world.setBlock(entry.pos, entry.state, Block.UPDATE_ALL);
            pushPlayersOut(world, entry.pos);
        }
    }

    /** 把卡在恢复方块里的玩家向上顶到无碰撞的安全位置。 */
    private static void pushPlayersOut(ServerLevel world, BlockPos pos) {
        AABB blockBox = new AABB(pos).inflate(0.5);
        for (ServerPlayer player : world.getEntitiesOfClass(ServerPlayer.class, blockBox)) {
            int attempts = 0;
            while (!world.noBlockCollision(player, player.getBoundingBox()) && attempts++ < 12) {
                player.teleportTo(player.getX(), player.getY() + 1.0, player.getZ());
            }
        }
    }

    private static ResourceKey<Level> dimensionKey(ResourceLocation dimension) {
        return ResourceKey.create(Registries.DIMENSION, dimension);
    }
}
