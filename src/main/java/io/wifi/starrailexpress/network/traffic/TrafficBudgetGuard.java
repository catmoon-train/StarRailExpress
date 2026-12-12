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

/** 带宽预算守护：仅对可安全丢弃的装饰粒子生效，绝不拦截状态同步与 UI 消息。 */
public final class TrafficBudgetGuard {

    private static final Logger LOGGER = LoggerFactory.getLogger("SRE/Traffic");
    private static final int DEGRADE_START_PERCENT = 80;
    private static final long LOG_INTERVAL_MS = 30_000L;

    private final OutboundTrafficMeter meter;
    private volatile long lastWarnAt;

    public TrafficBudgetGuard(OutboundTrafficMeter meter) {
        this.meter = meter;
    }

    public int budgetKbps() {
        return TrafficOptimization.bandwidthBudgetKbps();
    }

    public long currentKbps() {
        return meter.currentKbps();
    }

    public boolean overBudget() {
        int budget = budgetKbps();
        return budget > 0 && TrafficOptimization.isMeteringActive() && currentKbps() >= budget;
    }

    public boolean nearBudget() {
        int budget = budgetKbps();
        return budget > 0 && TrafficOptimization.isMeteringActive()
                && currentKbps() >= (budget * DEGRADE_START_PERCENT) / 100L;
    }

    public boolean shouldDrop(TrafficPriority priority) {
        if (priority != TrafficPriority.P2_DECORATIVE || !TrafficOptimization.isMeteringActive()) {
            return false;
        }
        if (!overBudget()) {
            return false;
        }
        logDegradeOnce("带宽超预算，已暂停装饰性粒子");
        return true;
    }

    public boolean shouldThrottle(TrafficPriority priority) {
        if (priority == null || priority == TrafficPriority.P0_GAMEPLAY || !TrafficOptimization.isMeteringActive()) {
            return false;
        }
        if (overBudget()) {
            logDegradeOnce("带宽超预算，已触发降级");
            return true;
        }
        if (nearBudget() && priority == TrafficPriority.P2_DECORATIVE) {
            logDegradeOnce("带宽逼近预算，已降频装饰性粒子");
            return true;
        }
        return false;
    }

    public int extraIntervalTicks(TrafficPriority priority) {
        if (priority == null || priority == TrafficPriority.P0_GAMEPLAY || !TrafficOptimization.isMeteringActive()) {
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
