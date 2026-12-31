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

package org.agmas.noellesroles.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.*;

/**
 * 客户端墙管理器
 * 管理建筑师建造的客户端墙
 * 墙不是真正的方块，而是渲染用的客户端方块+碰撞体积
 *
 * 防止左右键刷新：每tick重新检查并恢复被破坏的方块
 * 第三行（顶部）为蜘蛛网，其余为砖块
 *
 * <p>
 * 生命周期以<b>世界时间截止点</b>为准（{@code level.getGameTime()}），不再用逐 tick 自减的计数器：
 * 计数器一旦被跳过（例如 {@code SREClient.gameComponent} 尚未同步/已清空、世界切换期间）
 * 就会和世界时间脱节，墙会一直挂在画面上；截止点则只要世界在走就一定会到期。
 * 同时墙会记住自己是在哪个 {@link ClientLevel} 里画的，切维度/重连后旧世界的记录直接丢弃，
 * 避免旧坐标被 {@code restoreIfNeeded} 重新画成砖块。
 * </p>
 */
@Environment(EnvType.CLIENT)
public class ClientWallManager {

    // 所有活跃的客户端墙
    private static final Map<UUID, ClientWall> activeWalls = new LinkedHashMap<>();

    // 砖块方块状态
    private static final BlockState BRICK_STATE = Blocks.BRICKS.defaultBlockState();
    // 蜘蛛网方块状态
    private static final BlockState COBWEB_STATE = Blocks.COBWEB.defaultBlockState();

    /**
     * 创建一堵客户端墙
     */
    public static void createWall(UUID wallId, List<BlockPos> brickPositions, List<BlockPos> cobwebPositions, int durationTicks) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;

        // 同 id 的旧墙先还原：否则旧墙占用的方块被新墙顶掉后，旧墙记录就成了没人清理的孤儿，
        // 到点也清不掉。
        ClientWall previous = activeWalls.remove(wallId);
        if (previous != null) {
            previous.remove(level);
        }

        // 记录被替换的方块（只替换空气）
        Map<BlockPos, BlockState> replacedBlocks = new HashMap<>();
        List<BlockPos> actualWallPositions = new ArrayList<>();
        Set<BlockPos> cobwebSet = new HashSet<>(cobwebPositions);

        // 放置砖块
        for (BlockPos pos : brickPositions) {
            BlockState existingState = level.getBlockState(pos);
            if (existingState.isAir()) {
                actualWallPositions.add(pos);
                replacedBlocks.put(pos, existingState);
                level.setBlock(pos, BRICK_STATE, 3);
            }
        }

        // 放置蜘蛛网
        for (BlockPos pos : cobwebPositions) {
            BlockState existingState = level.getBlockState(pos);
            if (existingState.isAir()) {
                actualWallPositions.add(pos);
                replacedBlocks.put(pos, existingState);
                level.setBlock(pos, COBWEB_STATE, 3);
            }
        }

        activeWalls.put(wallId,
                new ClientWall(wallId, level, actualWallPositions, cobwebSet, durationTicks, replacedBlocks));
    }

    /**
     * 移除一堵客户端墙
     */
    public static void removeWall(UUID wallId) {
        ClientWall wall = activeWalls.remove(wallId);
        if (wall != null) {
            wall.remove(Minecraft.getInstance().level);
        }
    }

    /**
     * 每tick更新
     */
    public static void tick() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;

        Iterator<Map.Entry<UUID, ClientWall>> iterator = activeWalls.entrySet().iterator();
        while (iterator.hasNext()) {
            ClientWall wall = iterator.next().getValue();
            if (wall.level != level) {
                // 客户端已经换了世界/维度：旧世界连同里面的假方块一起没了，
                // 记录必须丢掉，否则旧坐标会在新世界被 restoreIfNeeded 重新画成砖块。
                iterator.remove();
                continue;
            }
            if (wall.isExpired(level)) {
                wall.remove(level);
                iterator.remove();
                continue;
            }
            wall.tickFlash(level);
        }

        // 每tick重新检查并恢复被破坏的砖块方块
        // 这防止玩家通过左右键（破坏/交互）移除客户端墙
        for (ClientWall wall : activeWalls.values()) {
            wall.restoreIfNeeded(level);
        }
    }

    /**
     * 清除所有墙（游戏结束 / 断开连接时调用）
     */
    public static void clearAll() {
        ClientLevel level = Minecraft.getInstance().level;
        for (ClientWall wall : activeWalls.values()) {
            wall.remove(level);
        }
        activeWalls.clear();
    }

    /**
     * 检查某个位置是否有客户端墙（用于碰撞检测）
     */
    public static boolean isWallAt(BlockPos pos) {
        ClientLevel level = Minecraft.getInstance().level;
        for (ClientWall wall : activeWalls.values()) {
            // 旧世界残留的墙不该再拦新世界的方块更新
            if (wall.level == level && wall.positions.contains(pos)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 获取某个位置的碰撞盒（如果该位置有墙）
     */
    public static AABB getWallCollisionBox(BlockPos pos) {
        if (isWallAt(pos)) {
            return new AABB(pos);
        }
        return null;
    }

    /**
     * 客户端墙数据类
     */
    private static class ClientWall {
        final UUID wallId;
        /** 这堵墙是在哪个客户端世界画出来的 */
        final ClientLevel level;
        final List<BlockPos> positions;
        final Set<BlockPos> cobwebPositions;
        /** 到期时的世界时间（{@code level.getGameTime()}） */
        final long expiresAtGameTime;
        final Map<BlockPos, BlockState> replacedBlocks;

        ClientWall(UUID wallId, ClientLevel level, List<BlockPos> positions, Set<BlockPos> cobwebPositions,
                int durationTicks, Map<BlockPos, BlockState> replacedBlocks) {
            this.wallId = wallId;
            this.level = level;
            this.positions = positions;
            this.cobwebPositions = cobwebPositions;
            this.expiresAtGameTime = level.getGameTime() + Math.max(0, durationTicks);
            this.replacedBlocks = replacedBlocks;
        }

        /**
         * 是否已经到期
         */
        boolean isExpired(ClientLevel currentLevel) {
            return currentLevel.getGameTime() >= this.expiresAtGameTime;
        }

        /**
         * 最后5秒闪烁提示
         */
        void tickFlash(ClientLevel level) {
            long remaining = this.expiresAtGameTime - level.getGameTime();
            if (remaining >= 100 || remaining % 10 != 0) {
                return;
            }
            Minecraft client = Minecraft.getInstance();
            if (client.player == null) {
                return;
            }
            for (BlockPos pos : positions) {
                if (pos.distSqr(client.player.blockPosition()) < 256) {
                    // 在墙附近生成粒子提示即将消失
                    level.addAlwaysVisibleParticle(ParticleTypes.CLOUD, true,
                            pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                            0, 0.05, 0);
                }
            }
        }

        /**
         * 恢复被破坏的砖块方块
         * 防止玩家通过左右键移除客户端墙
         */
        public void restoreIfNeeded(ClientLevel level) {
            for (BlockPos pos : positions) {
                BlockState currentState = level.getBlockState(pos);
                BlockState expectedState = cobwebPositions.contains(pos) ? COBWEB_STATE : BRICK_STATE;
                if (!currentState.is(expectedState.getBlock())) {
                    if (replacedBlocks.containsKey(pos)) {
                        level.setBlock(pos, expectedState, 3);
                    }
                }
            }
        }

        /**
         * 移除墙，恢复原始方块
         */
        public void remove(ClientLevel level) {
            if (level == null) return;
            for (Map.Entry<BlockPos, BlockState> entry : replacedBlocks.entrySet()) {
                BlockPos pos = entry.getKey();
                BlockState currentState = level.getBlockState(pos);
                // 只还原仍然是我们画上去的假方块：空气不用动，
                // 别的方块（真实方块 / 其它客户端系统画的）不覆盖
                if (currentState.is(Blocks.BRICKS) || currentState.is(Blocks.COBWEB)) {
                    level.setBlock(pos, entry.getValue(), 3);
                }
            }
        }
    }
}
