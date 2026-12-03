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

package org.agmas.noellesroles.game.laser;

import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameStarted;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.block_entity.scene.LaserStrikeCenterBlockEntity;
import org.agmas.noellesroles.game.wallbreak.WallBreakManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 激光轰击中心的全局调度。
 *
 * <p>每个被加载的激光轰击中心都会在 tick 里把自己登记进 {@link #CENTERS}（只登记一次，见
 * {@code LaserStrikeCenterBlockEntity#serverTick}）；本类挂在<strong>唯一的</strong>世界 tick 事件上统一调度，
 * 不给每个方块实体单独注册事件。
 *
 * <p>调度规则：
 * <ul>
 *   <li>用绑定工具串起来的多个中心属于同一条「序列链」，链内按 <em>轰击序列数</em> 从小到大依次轰击；</li>
 *   <li>每个中心各自遵守自己设置的<em>轰击间隔</em>：轮到它但间隔还没到，就原地等待；</li>
 *   <li>排在后面的中心必须等前面的中心这一轮<strong>轰击完毕</strong>（预警 + 落地都结束）才能开始；</li>
 *   <li>链内走完一遍后回到最小的序列，开始新的一轮循环。</li>
 * </ul>
 *
 * <p>每条链的进度只保存在本局的瞬态表里，游戏开始 / 结束时整体清空。
 */
public final class LaserStrikeDirector {

    /** 已登记的中心坐标（按维度）。 */
    private static final Map<ResourceKey<Level>, Set<BlockPos>> CENTERS = new HashMap<>();
    /** 每局开始时的 gameTime（按维度）。 */
    private static final Map<ResourceKey<Level>, Long> GAME_START = new HashMap<>();
    /** 每条序列链当前进行到第几个成员。 */
    private static final Map<String, Integer> CURSORS = new HashMap<>();

    private LaserStrikeDirector() {
    }

    /** 注册全局 tick 与开局 / 结束钩子（只调用一次）。 */
    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(LaserStrikeDirector::tick);
        OnGameStarted.EVENT.register(LaserStrikeDirector::onGameStarted);
        OnGameEnd.EVENT.register((level, game) -> onGameEnd(level));
        // 维度卸载 / 换存档时必须清空登记表，否则旧世界的坐标会带到下一个世界，
        // 每 tick 去查一个不存在的坐标就会触发区块加载（卡顿甚至卡在保存世界）。
        ServerWorldEvents.UNLOAD.register((server, level) -> {
            CENTERS.remove(level.dimension());
            GAME_START.remove(level.dimension());
            clearChains(level);
        });
    }

    /** 方块实体把自己登记进调度表。 */
    public static void track(ServerLevel level, BlockPos pos) {
        CENTERS.computeIfAbsent(level.dimension(), key -> new HashSet<>()).add(pos);
    }

    /** 方块被拆 / 区块卸载时注销。 */
    public static void untrack(ServerLevel level, BlockPos pos) {
        Set<BlockPos> centers = CENTERS.get(level.dimension());
        if (centers != null) {
            centers.remove(pos);
        }
    }

    private static void onGameStarted(ServerLevel level) {
        GAME_START.put(level.dimension(), level.getGameTime());
        clearChains(level);
    }

    private static void onGameEnd(ServerLevel level) {
        GAME_START.remove(level.dimension());
        clearChains(level);
        // 激光破坏的墙面一局结束就还原，下一局开局时地图就是干净的。
        if (level.getServer() != null) {
            WallBreakManager.restoreAllNow(level.getServer());
        }
    }

    private static void clearChains(ServerLevel level) {
        String prefix = level.dimension().location() + "@";
        CURSORS.keySet().removeIf(key -> key.startsWith(prefix));
    }

    private static void tick(ServerLevel level) {
        Set<BlockPos> centers = CENTERS.get(level.dimension());
        if (centers == null || centers.isEmpty()) {
            return;
        }
        if (!GameUtils.isGameStarted) {
            return;
        }
        long start = GAME_START.computeIfAbsent(level.dimension(), key -> level.getGameTime());
        Set<String> visited = new HashSet<>();
        for (BlockPos pos : new ArrayList<>(centers)) {
            // 未加载的区块一律跳过：getBlockEntity 会强制加载区块，保存世界时会导致死锁。
            if (!level.isLoaded(pos)) {
                continue;
            }
            if (!(level.getBlockEntity(pos) instanceof LaserStrikeCenterBlockEntity be)) {
                continue;
            }
            if (be.getGameStartTick() != start) {
                be.resetForGame(start);
            }
            List<BlockPos> chain = sortedChain(level, be);
            String key = chainKey(level, chain);
            if (!visited.add(key)) {
                continue;
            }
            tickChain(level, key, chain);
        }
    }

    /** 同一条序列链：按序列数升序（同序列按坐标稳定排序）。 */
    private static List<BlockPos> sortedChain(ServerLevel level, LaserStrikeCenterBlockEntity be) {
        List<BlockPos> chain = be.chainMembers();
        chain.sort((a, b) -> {
            int bySequence = Integer.compare(sequenceOf(level, a), sequenceOf(level, b));
            if (bySequence != 0) {
                return bySequence;
            }
            if (a.getY() != b.getY()) {
                return Integer.compare(a.getY(), b.getY());
            }
            if (a.getX() != b.getX()) {
                return Integer.compare(a.getX(), b.getX());
            }
            return Integer.compare(a.getZ(), b.getZ());
        });
        return chain;
    }

    private static int sequenceOf(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof LaserStrikeCenterBlockEntity be
                ? be.getSequence()
                : Integer.MAX_VALUE;
    }

    /** 链的稳定标识：维度 + 链内最小坐标（成员变化时会自然换一条新链）。 */
    private static String chainKey(ServerLevel level, List<BlockPos> chain) {
        long min = Long.MAX_VALUE;
        for (BlockPos pos : chain) {
            min = Math.min(min, pos.asLong());
        }
        return level.dimension().location() + "@" + min;
    }

    /**
     * 推进一条链：一次只会开始一次轰击。
     *
     * <p>游标指向「这一轮还没轰击、且轰击次数没用完」的成员；它没到自己的间隔就等待，
     * 它正在预警 / 落地就等待落地结束，全部走完则回到第一个成员开新一轮。
     */
    private static void tickChain(ServerLevel level, String key, List<BlockPos> chain) {
        int size = chain.size();
        int cursor = CURSORS.getOrDefault(key, 0);
        long now = level.getGameTime();

        for (int guard = 0; guard <= size; guard++) {
            if (cursor >= size) {
                // 一轮结束：回到最初的序列，并清掉「本轮已轰击」标记
                cursor = 0;
                for (BlockPos pos : chain) {
                    if (level.getBlockEntity(pos) instanceof LaserStrikeCenterBlockEntity be) {
                        be.markRoundStruck(false);
                    }
                }
                break;
            }
            LaserStrikeCenterBlockEntity be = level.getBlockEntity(chain.get(cursor))
                    instanceof LaserStrikeCenterBlockEntity found ? found : null;
            if (be == null || be.isExhausted() || be.hasStruckThisRound()) {
                cursor++;
                continue;
            }
            if (be.isStriking()) {
                // 上一个序列的激光还没落地，等它轰击完
                break;
            }
            if (now < be.getNextAllowedTick()) {
                // 自己的轰击间隔还没满足
                break;
            }
            be.beginStrike(now);
            break;
        }
        CURSORS.put(key, cursor);
    }
}
