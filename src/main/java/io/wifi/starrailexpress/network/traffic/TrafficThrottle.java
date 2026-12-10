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

package io.wifi.starrailexpress.network.traffic;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 通用「最小发送间隔」节流器。
 *
 * <p>用于把高频、重复、观感上不需要每次都刷新的消息（ActionBar 进度、标题、字幕…）
 * 压到最低间隔一次，从而减少出站包数量。
 *
 * <p><b>为什么不是逐点改</b>：模组里 {@code displayClientMessage} 有 2000 多处调用，
 * 但绝大多数是一次性事件（角色提示、投票结果、死亡信息）。一刀切节流会破坏玩法反馈，
 * 所以这里只对「已确认的高频出口」显式调用 {@link #allow(String, int)}。
 *
 * <p><b>内存</b>：key 的数量等于「频道 × 玩家数」量级（几十到几千），用
 * {@link ConcurrentHashMap} 存放即可；{@link #purge(int)} 定期清掉长时间未更新的条目，
 * 避免玩家反复进出导致 key 无限增长。
 */
public final class TrafficThrottle {

    /** 上次发送 tick 的记录。key -> tick。 */
    private final Map<String, Long> lastSent = new ConcurrentHashMap<>();

    /** 未指定间隔时使用的默认间隔（tick）；0 表示不限。 */
    private final int defaultIntervalTicks;

    /** 多久清理一次过期条目（tick）。 */
    private final int purgeIntervalTicks;

    public TrafficThrottle() {
        this(0, 600);
    }

    public TrafficThrottle(int defaultIntervalTicks) {
        this(defaultIntervalTicks, 600);
    }

    public TrafficThrottle(int defaultIntervalTicks, int purgeIntervalTicks) {
        this.defaultIntervalTicks = Math.max(0, defaultIntervalTicks);
        this.purgeIntervalTicks = Math.max(20, purgeIntervalTicks);
    }

    /**
     * 判断某个 key 在最小间隔内是否允许发送。
     *
     * @param key             频道标识（应包含目标玩家与消息类别）
     * @param minIntervalTicks 最小间隔（tick）；<= 0 时回落到构造时给的默认间隔
     * @return true 表示允许发送；调用方在真正发出后应调用 {@link #markSent(String)}
     */
    public boolean allow(String key, int minIntervalTicks) {
        int interval = minIntervalTicks > 0 ? minIntervalTicks : defaultIntervalTicks;
        if (interval <= 0) {
            return true;
        }
        Long last = lastSent.get(key);
        if (last == null) {
            return true;
        }
        long now = TrafficOptimization.currentTick();
        // 服务器 tick 可能回退（重载），此时保守地放行
        if (now < last) {
            return true;
        }
        return now - last >= interval;
    }

    /**
     * 记录一次已发送。放在真正发出之后调用，这样"间隔内被拦下"不会推迟下一次发送。
     */
    public void markSent(String key) {
        lastSent.put(key, (long) TrafficOptimization.currentTick());
    }

    /**
     * 记录一次已发送，并同时告知时间基准（供有自定义 tick 源的调用方使用）。
     */
    public void markSent(String key, int tick) {
        lastSent.put(key, (long) tick);
    }

    /**
     * 清理超过保留窗口的条目。
     *
     * @param serverTick 当前 tick
     */
    public void purge(int serverTick) {
        if (lastSent.isEmpty()) {
            return;
        }
        long cutoff = (long) serverTick - purgeIntervalTicks * 4L;
        lastSent.entrySet().removeIf(entry -> entry.getValue() < cutoff);
    }

    /** 清空全部记录（服务器重载或关闭时用）。 */
    public void clear() {
        lastSent.clear();
    }

    /** 当前记录的条目数（供诊断使用）。 */
    public int size() {
        return lastSent.size();
    }
}
