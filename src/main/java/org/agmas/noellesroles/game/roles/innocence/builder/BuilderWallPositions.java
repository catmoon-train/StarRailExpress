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

package org.agmas.noellesroles.game.roles.innocence.builder;

import net.minecraft.core.BlockPos;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务端全局墙位置注册表
 * 用于弹射物碰撞检测等服务端逻辑
 *
 * <p>
 * 按<b>引用计数</b>管理：建筑师、鸟兽兽、Steve、模仿者都会往这里登记墙，两堵墙完全可能重叠。
 * 以前是一个裸 Set，先到期的那堵墙 {@code removeWall} 会把重叠位置直接删掉，另一堵墙还在却被
 * 当成空气放行；反过来只要有一堵墙没走到移除分支，位置就会永久留在表里，弹射物一直被看不见的
 * 墙挡下。现在改成「位置 -> 覆盖它的墙数量」，谁登记谁释放，互不影响。
 * </p>
 */
public class BuilderWallPositions {

    /** 所有活跃的客户端墙方块位置 -> 覆盖该位置的墙数量（线程安全） */
    private static final Map<BlockPos, Integer> activePositions = new ConcurrentHashMap<>();

    /**
     * 添加一堵墙的所有位置
     */
    public static void addWall(Set<BlockPos> positions) {
        for (BlockPos pos : positions) {
            activePositions.merge(pos, 1, Integer::sum);
        }
    }

    /**
     * 移除一堵墙的所有位置
     */
    public static void removeWall(Set<BlockPos> positions) {
        for (BlockPos pos : positions) {
            activePositions.computeIfPresent(pos, (key, count) -> count <= 1 ? null : count - 1);
        }
    }

    /**
     * 检查某个位置是否有建筑师墙
     */
    public static boolean isWallAt(BlockPos pos) {
        return activePositions.containsKey(pos);
    }

    /**
     * 获取所有活跃墙位置（只读）
     */
    public static Set<BlockPos> getActivePositions() {
        return Collections.unmodifiableSet(activePositions.keySet());
    }

    /**
     * 清除所有墙位置（游戏结束时调用）
     */
    public static void clearAll() {
        activePositions.clear();
    }
}
