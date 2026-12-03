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
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.agmas.noellesroles.content.block_entity.scene.LaserStrikeCenterBlockEntity;
import org.agmas.noellesroles.game.wallbreak.WallBreakManager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 激光轰击中心的序列调度。
 *
 * <p>与飓风装置一样是<strong>纯方块实体驱动</strong>：没有全局 tick 监听、没有坐标注册表，
 * 由每个激光轰击中心在自己的 {@code serverTick} 里调用 {@link #tick}。
 * 地图里没有这个方块时，就没有任何方块实体会 tick，功能等于完全停用——不需要扫描、也不需要加载。
 *
 * <p>调度规则：
 * <ul>
 *   <li>用绑定工具串起来的多个中心属于同一条「序列链」，链内按 <em>轰击序列数</em> 从小到大依次轰击；</li>
 *   <li>每个中心各自遵守自己设置的<em>轰击间隔</em>：轮到它但间隔还没到，就原地等待；</li>
 *   <li>排在后面的中心必须等前面的中心这一轮<strong>轰击完毕</strong>（预警 + 落地都结束）才能开始；</li>
 *   <li>链内走完一遍后回到最小的序列，开始新的一轮循环。</li>
 * </ul>
 *
 * <p>同一条链上的每个方块实体每 tick 都会调用 {@link #tick}，因此用 {@code lastTick} 去重，
 * 保证一个游戏 tick 内只推进一次。
 */
public final class LaserStrikeDirector {

    /** 每条序列链的进度（瞬态，不存档）。 */
    private static final Map<String, ChainState> CHAINS = new HashMap<>();
    /** 局次编号：每次开局 +1。同一条链上的方块实体都用它对齐「本局」状态。 */
    private static long SESSION_ID = 0L;

    private LaserStrikeDirector() {
    }

    /** 当前局次编号；方块实体用它判断是否已经进入新的一局。 */
    public static long sessionId() {
        return SESSION_ID;
    }

    /** 只注册「开局换局次 + 一局结束时还原被激光拆掉的墙面」这两件低频事件。 */
    public static void register() {
        OnGameStarted.EVENT.register(level -> {
            SESSION_ID++;
            CHAINS.clear();
        });
        OnGameEnd.EVENT.register((level, game) -> {
            CHAINS.clear();
            if (level.getServer() != null) {
                WallBreakManager.restoreAllNow(level.getServer());
            }
        });
    }

    /** 由序列链上的任意一个方块实体每 tick 调用；同 tick 内只会真正推进一次。 */
    public static void tick(ServerLevel level, LaserStrikeCenterBlockEntity be) {
        // 轰击次数用完了就彻底不参与调度（同链上还有别的方块在 tick，不会漏推进）
        if (be.isExhausted() && !be.isStriking()) {
            return;
        }
        List<BlockPos> chain = sortedChain(level, be);
        String key = chainKey(level, chain);
        long now = level.getGameTime();

        ChainState state = CHAINS.computeIfAbsent(key, ignored -> new ChainState());
        if (state.lastTick == now) {
            return;
        }
        state.lastTick = now;

        // 新的一局：游标归零，清掉「本轮已轰击」标记
        if (state.session != SESSION_ID) {
            state.session = SESSION_ID;
            state.cursor = 0;
            for (BlockPos pos : chain) {
                if (level.getBlockEntity(pos) instanceof LaserStrikeCenterBlockEntity member) {
                    member.markRoundStruck(false);
                }
            }
        }
        tickChain(level, state, chain, now);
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
    private static void tickChain(ServerLevel level, ChainState state, List<BlockPos> chain, long now) {
        int size = chain.size();
        int cursor = state.cursor;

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
        state.cursor = cursor;
    }

    /** 一条序列链的运行进度。 */
    private static final class ChainState {
        /** 当前对应的那一局（开局 gameTime）；换了局就把游标归零。 */
        private long session = Long.MIN_VALUE;
        /** 本轮进行到第几个成员。 */
        private int cursor;
        /** 上次推进的 tick，用于同一 tick 去重（同一条链上的每个方块实体都会调用 tick）。 */
        private long lastTick = Long.MIN_VALUE;
    }
}
