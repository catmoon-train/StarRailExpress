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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 带宽预算守护：出站速率逼近管理员设定的预算时，按优先级给出分级降级信号。
 *
 * <p><b>降级阶梯</b>（以预算的百分比为界）：
 * <ul>
 *   <li>速率 &lt; 80% 预算：一切正常；</li>
 *   <li>速率 ≥ 80% 预算：装饰性消息（{@link TrafficPriority#P2_DECORATIVE}）开始降频；</li>
 *   <li>速率 ≥ 100% 预算：装饰性消息直接暂停；重要信息（{@link TrafficPriority#P1_INFORMATION}）
 *       降频；游戏状态（{@link TrafficPriority#P0_GAMEPLAY}）永不丢弃。</li>
 * </ul>
 *
 * <p><b>一致性</b>：降级信号是全局的（不看单个玩家），避免"部分玩家收不到进度条、
 * 部分玩家能收到"这种不一致的体验。
 *
 * <p>预算为 0（未配置）时全部判定返回 false，即完全不介入。
 */
public final class TrafficBudgetGuard {

    private static final Logger LOGGER = LoggerFactory.getLogger("SRE/Traffic");

    /** 降级开始生效的阈值（预算百分比）。 */
    private static final int DEGRADE_START_PERCENT = 80;

    /** 同一条降级提示的最小间隔（毫秒），避免刷屏。 */
    private static final long LOG_INTERVAL_MS = 30_000L;

    private final OutboundTrafficMeter meter;

    /** 上次打印降级提示的时间戳。 */
    private volatile long lastWarnAt;

    public TrafficBudgetGuard(OutboundTrafficMeter meter) {
        this.meter = meter;
    }

    /** 预算（Kbps）；0 表示不限流。 */
    public int budgetKbps() {
        return TrafficOptimization.bandwidthBudgetKbps();
    }

    /** 当前出站速率（Kbps）。 */
    public long currentKbps() {
        return meter.currentKbps();
    }

    /** 当前是否已经超出预算。 */
    public boolean overBudget() {
        int budget = budgetKbps();
        return budget > 0 && currentKbps() >= budget;
    }

    /** 当前是否已逼近预算（≥ 80%）。 */
    public boolean nearBudget() {
        int budget = budgetKbps();
        return budget > 0 && currentKbps() >= (budget * DEGRADE_START_PERCENT) / 100L;
    }

    /**
     * 该优先级的消息此刻是否应当被丢弃。
     *
     * <p>只有装饰性消息会被丢弃；游戏状态类永远返回 false。
     */
    public boolean shouldDrop(TrafficPriority priority) {
        if (priority == null || priority == TrafficPriority.P0_GAMEPLAY) {
            return false;
        }
        if (!overBudget()) {
            return false;
        }
        if (priority == TrafficPriority.P2_DECORATIVE) {
            logDegradeOnce("带宽超预算，已暂停装饰性消息（粒子 / 进度条）");
            return true;
        }
        return false;
    }

    /**
     * 该优先级的消息此刻是否应当被降频（延长最小发送间隔）。
     */
    public boolean shouldThrottle(TrafficPriority priority) {
        if (priority == null || priority == TrafficPriority.P0_GAMEPLAY) {
            return false;
        }
        if (overBudget()) {
            logDegradeOnce("带宽超预算，已降频重要信息（外观 / 语音同步）");
            return true;
        }
        if (nearBudget() && priority == TrafficPriority.P2_DECORATIVE) {
            logDegradeOnce("带宽逼近预算，已降频装饰性消息");
            return true;
        }
        return false;
    }

    /**
     * 降级时的额外间隔（tick）。超预算时把间隔放大，未超预算时返回 0（不改间隔）。
     */
    public int extraIntervalTicks(TrafficPriority priority) {
        if (priority == null || priority == TrafficPriority.P0_GAMEPLAY) {
            return 0;
        }
        if (overBudget()) {
            return 20;
        }
        if (nearBudget() && priority == TrafficPriority.P2_DECORATIVE) {
            return 10;
        }
        return 0;
    }

    /** 降级提示做频率限制：同一条提示最多每 30 秒打一次。 */
    private void logDegradeOnce(String message) {
        long now = System.currentTimeMillis();
        long last = lastWarnAt;
        if (now - last < LOG_INTERVAL_MS) {
            return;
        }
        lastWarnAt = now;
        LOGGER.warn("[流量优化] {}（当前出站 {} Kbps / 预算 {} Kbps）", message, currentKbps(), budgetKbps());
    }
}
