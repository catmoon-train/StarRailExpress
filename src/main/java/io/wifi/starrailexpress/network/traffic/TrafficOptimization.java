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

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「启动流量优化」的静态门面。
 *
 * <p><b>设计要点</b>：所有读取方法在总开关关闭时一律返回「现状语义」的值，
 * 因此调用方不需要写 {@code if (启用)} 分支——关掉开关时行为与优化前逐字节一致。
 *
 * <p>配置读取发生在启动与配置重载时（{@link #reload()}），之后只读 volatile 字段。
 * 热路径（每包、每 tick）上因此只有一次 volatile 读，与
 * {@code io.wifi.starrailexpress.network.NetworkStatistics#isRecording()} 同量级。
 */
public final class TrafficOptimization {

    private static final Logger LOGGER = LoggerFactory.getLogger("SRE/Traffic");

    // ===== 内置默认值，全部等于「优化前」的现状值 =====

    /** 邻近广播半径（格）。现状：{@code NetworkHandler} 硬编码 64。 */
    public static final int DEFAULT_BROADCAST_RANGE = 64;
    /** 自定义形状粒子广播半径（格）。现状：{@code ParticleFx.CUSTOM_FX_RANGE} 硬编码 64。 */
    public static final int DEFAULT_PARTICLE_RANGE = 64;
    /** 原版粒子接收者裁剪半径（格）。现状：不裁剪。 */
    public static final int DEFAULT_PARTICLE_SEND_RANGE = 0;
    /** ActionBar 最小发送间隔（tick）。现状：不限。 */
    public static final int DEFAULT_ACTION_BAR_INTERVAL = 0;
    /** 标题/字幕最小发送间隔（tick）。现状：不限。 */
    public static final int DEFAULT_TITLE_INTERVAL = 0;
    /** CCA 组件同步最小发送间隔（tick）。现状：不限。 */
    public static final int DEFAULT_CCA_SYNC_INTERVAL = 0;
    /** 玩家统计快照最小下发间隔（tick）。现状：不限。 */
    public static final int DEFAULT_STATS_SYNC_INTERVAL = 0;
    /** 语音效果跨玩家同步间隔（tick）。现状：10。 */
    public static final int DEFAULT_VOICE_EFFECT_INTERVAL = 10;
    /** 服务端视距（区块）。现状：0 = 完全不干预，沿用 server.properties。 */
    public static final int DEFAULT_VIEW_DISTANCE = 0;
    /** 服务端模拟距离（区块）。现状：0 = 完全不干预。 */
    public static final int DEFAULT_SIMULATION_DISTANCE = 0;
    /** 出站带宽预算（Kbps）。现状：0 = 不限流。 */
    public static final int DEFAULT_BANDWIDTH_BUDGET_KBPS = 0;
    /** 区块预览单玩家上限（个）。现状：128。 */
    public static final int DEFAULT_CHUNK_PREVIEW_LIMIT = 128;
    /** 隐藏效果跨玩家同步间隔（tick）。现状：10。 */
    public static final int DEFAULT_EFFECT_SYNC_INTERVAL = 10;
    /** 隐藏效果续期间隔的上限（tick）：下发时长 240 tick 的一半，保证客户端效果不闪断。 */
    public static final int EFFECT_SYNC_MAX_INTERVAL = 120;
    /** 结算快照每 tick 每观众片数上限。现状：2。 */
    public static final int DEFAULT_SETTLEMENT_FRAGMENTS = 2;
    /** 高频粒子频率除数。现状：1（不改变频率）。 */
    public static final int DEFAULT_PARTICLE_FREQUENCY_DIVISOR = 1;

    // ===== volatile 快照 =====

    private static volatile boolean enabled = false;
    private static volatile int broadcastRange = DEFAULT_BROADCAST_RANGE;
    private static volatile int particleRange = DEFAULT_PARTICLE_RANGE;
    private static volatile int particleSendRange = DEFAULT_PARTICLE_SEND_RANGE;
    private static volatile int actionBarIntervalTicks = DEFAULT_ACTION_BAR_INTERVAL;
    private static volatile int titleIntervalTicks = DEFAULT_TITLE_INTERVAL;
    private static volatile int subtitleIntervalTicks = DEFAULT_TITLE_INTERVAL;
    private static volatile int ccaSyncIntervalTicks = DEFAULT_CCA_SYNC_INTERVAL;
    private static volatile int statsSyncIntervalTicks = DEFAULT_STATS_SYNC_INTERVAL;
    private static volatile int voiceEffectIntervalTicks = DEFAULT_VOICE_EFFECT_INTERVAL;
    private static volatile int viewDistance = DEFAULT_VIEW_DISTANCE;
    private static volatile int simulationDistance = DEFAULT_SIMULATION_DISTANCE;
    private static volatile int bandwidthBudgetKbps = DEFAULT_BANDWIDTH_BUDGET_KBPS;
    private static volatile int chunkPreviewLimit = DEFAULT_CHUNK_PREVIEW_LIMIT;
    private static volatile int effectSyncIntervalTicks = DEFAULT_EFFECT_SYNC_INTERVAL;
    private static volatile int settlementFragmentsPerTick = DEFAULT_SETTLEMENT_FRAGMENTS;
    private static volatile int particleFrequencyDivisor = DEFAULT_PARTICLE_FREQUENCY_DIVISOR;

    private TrafficOptimization() {
    }

    /**
     * 从 {@link SREConfig} 读入一份新的快照。
     *
     * <p>在服务端启动（配置加载完成之后）与配置重载时调用。读配置失败时保持旧快照不变，
     * 不把异常抛给调用方——流量优化只是"锦上添花"，不应该因为它把整个服务器拖垮。
     */
    public static void reload() {
        try {
            SREConfig config = SREConfig.instance();
            if (config == null) {
                return;
            }
            enabled = config.trafficOptimizationEnabled;
            broadcastRange = positiveOr(config.trafficBroadcastRange, DEFAULT_BROADCAST_RANGE);
            particleRange = positiveOr(config.trafficParticleRange, DEFAULT_PARTICLE_RANGE);
            particleSendRange = Math.max(0, config.trafficParticleSendRange);
            actionBarIntervalTicks = Math.max(0, config.trafficActionBarIntervalTicks);
            titleIntervalTicks = Math.max(0, config.trafficTitleIntervalTicks);
            subtitleIntervalTicks = Math.max(0, config.trafficSubtitleIntervalTicks);
            ccaSyncIntervalTicks = Math.max(0, config.trafficCcaSyncIntervalTicks);
            statsSyncIntervalTicks = Math.max(0, config.trafficStatsSyncIntervalTicks);
            voiceEffectIntervalTicks = positiveOr(config.trafficVoiceEffectIntervalTicks, DEFAULT_VOICE_EFFECT_INTERVAL);
            viewDistance = Math.max(0, config.trafficViewDistance);
            simulationDistance = Math.max(0, config.trafficSimulationDistance);
            bandwidthBudgetKbps = Math.max(0, config.trafficBandwidthBudgetKbps);
            chunkPreviewLimit = positiveOr(config.trafficChunkPreviewLimit, DEFAULT_CHUNK_PREVIEW_LIMIT);
            effectSyncIntervalTicks = positiveOr(config.trafficEffectSyncIntervalTicks, DEFAULT_EFFECT_SYNC_INTERVAL);
            settlementFragmentsPerTick = Math.max(1, config.trafficSettlementFragmentsPerTick);
            particleFrequencyDivisor = Math.max(1, config.trafficParticleFrequencyDivisor);
            if (enabled) {
                LOGGER.info("[流量优化] 已启用：广播半径={} 粒子裁剪半径={} 粒子频率除数={} ActionBar间隔={} 标题/字幕间隔={} "
                                + "CCA间隔={} 统计间隔={} 隐藏效果间隔={} 语音间隔={} 视距={} 模拟距离={} 带宽预算={}Kbps "
                                + "区块预览上限={} 结算片数/tick={}",
                        broadcastRange, particleSendRange, particleFrequencyDivisor, actionBarIntervalTicks,
                        titleIntervalTicks, subtitleIntervalTicks, ccaSyncIntervalTicks, statsSyncIntervalTicks,
                        effectSyncIntervalTicks, voiceEffectIntervalTicks, viewDistance, simulationDistance,
                        bandwidthBudgetKbps, chunkPreviewLimit, settlementFragmentsPerTick);
            } else {
                LOGGER.info("[流量优化] 未启用，所有子项不生效（行为与优化前一致）");
            }
        } catch (Throwable throwable) {
            LOGGER.error("[流量优化] 读取配置失败，沿用上一份快照", throwable);
        }
    }

    private static int positiveOr(int value, int fallback) {
        return value > 0 ? value : fallback;
    }

    // ===== 读取接口（关闭总开关时返回现状语义） =====

    /** 总开关是否开启。热路径上直接读 volatile。 */
    public static boolean enabled() {
        return enabled;
    }

    /** 邻近广播半径（格）。关闭总开关时为现状的 64。 */
    public static int broadcastRange() {
        return enabled ? broadcastRange : DEFAULT_BROADCAST_RANGE;
    }

    /** 自定义形状粒子广播半径（格）。关闭总开关时为现状的 64。 */
    public static int particleRange() {
        return enabled ? particleRange : DEFAULT_PARTICLE_RANGE;
    }

    /** 原版粒子接收者裁剪半径（格）；0 = 不裁剪。关闭总开关时为 0（不裁剪）。 */
    public static int particleSendRange() {
        return enabled ? particleSendRange : DEFAULT_PARTICLE_SEND_RANGE;
    }

    /** ActionBar 最小发送间隔（tick）；0 = 不限。关闭总开关时为 0。 */
    public static int actionBarIntervalTicks() {
        return enabled ? actionBarIntervalTicks : DEFAULT_ACTION_BAR_INTERVAL;
    }

    /** 标题最小发送间隔（tick）；0 = 不限。关闭总开关时为 0。 */
    public static int titleIntervalTicks() {
        return enabled ? titleIntervalTicks : DEFAULT_TITLE_INTERVAL;
    }

    /** 字幕最小发送间隔（tick）；0 = 不限。关闭总开关时为 0。 */
    public static int subtitleIntervalTicks() {
        return enabled ? subtitleIntervalTicks : DEFAULT_TITLE_INTERVAL;
    }

    /** CCA 组件同步最小发送间隔（tick）；0 = 不限。关闭总开关时为 0。 */
    public static int ccaSyncIntervalTicks() {
        return enabled ? ccaSyncIntervalTicks : DEFAULT_CCA_SYNC_INTERVAL;
    }

    /** 玩家统计快照最小下发间隔（tick）；0 = 不限。关闭总开关时为 0。 */
    public static int statsSyncIntervalTicks() {
        return enabled ? statsSyncIntervalTicks : DEFAULT_STATS_SYNC_INTERVAL;
    }

    /** 语音效果跨玩家同步间隔（tick）。关闭总开关时为现状的 10。 */
    public static int voiceEffectIntervalTicks() {
        return enabled ? voiceEffectIntervalTicks : DEFAULT_VOICE_EFFECT_INTERVAL;
    }

    /** 服务端视距（区块）；0 = 不干预。关闭总开关时为 0。 */
    public static int viewDistance() {
        return enabled ? viewDistance : DEFAULT_VIEW_DISTANCE;
    }

    /** 服务端模拟距离（区块）；0 = 不干预。关闭总开关时为 0。 */
    public static int simulationDistance() {
        return enabled ? simulationDistance : DEFAULT_SIMULATION_DISTANCE;
    }

    /** 出站带宽预算（Kbps）；0 = 不限流。关闭总开关时为 0。 */
    public static int bandwidthBudgetKbps() {
        return enabled ? bandwidthBudgetKbps : DEFAULT_BANDWIDTH_BUDGET_KBPS;
    }

    /** 区块预览单玩家上限（个）。关闭总开关时为现状的 128。 */
    public static int chunkPreviewLimit() {
        return enabled ? chunkPreviewLimit : DEFAULT_CHUNK_PREVIEW_LIMIT;
    }

    /** 隐藏药水效果跨玩家同步间隔（tick）。关闭总开关时为现状的 10。 */
    public static int effectSyncIntervalTicks() {
        if (!enabled) {
            return DEFAULT_EFFECT_SYNC_INTERVAL;
        }
        // 安全钳制：各广播器下发给客户端的效果时长是 240 tick（12 秒），
        // 续期间隔超过它的一半时客户端效果会在两次续期之间到期（表现为闪断）。
        return Math.min(effectSyncIntervalTicks, EFFECT_SYNC_MAX_INTERVAL);
    }

    /**
     * 隐藏效果续期包的<b>节流窗口</b>（tick）；0 = 不节流。
     *
     * <p><b>与 {@link #effectSyncIntervalTicks()} 的区别</b>：后者是「广播器多久刷新一次」
     * （关闭总开关时也要保持现状的 10 tick），而节流窗口是「流量优化」这项功能本身引入的
     * <b>发送层拦截</b>。总开关关闭时它必须完全旁路，否则即使没开优化，
     * 同一个广播里也只有第一个接收者能收到包（伪装、描边、语音等隐藏效果会大面积失效）。
     *
     * @return 总开关关闭时为 0（不节流）；开启时为配置的隐藏效果同步间隔
     */
    public static int hiddenEffectThrottleIntervalTicks() {
        if (!enabled) {
            return 0;
        }
        return Math.min(effectSyncIntervalTicks, EFFECT_SYNC_MAX_INTERVAL);
    }

    /**
     * 隐藏效果下发时长（tick）。
     *
     * <p>必须显著大于刷新间隔，否则两次刷新之间客户端的效果会到期消失（表现为「闪断」）。
     * 这里取间隔的 6 倍并保证至少 120 tick（6 秒）。
     */
    public static int effectSyncDurationTicks() {
        int interval = effectSyncIntervalTicks();
        return Math.max(120, interval * 6);
    }

    /** 结算快照每 tick 每观众片数上限。关闭总开关时为现状的 2。 */
    public static int settlementFragmentsPerTick() {
        return enabled ? settlementFragmentsPerTick : DEFAULT_SETTLEMENT_FRAGMENTS;
    }

    /** 高频粒子频率除数；1 表示不改变频率。关闭总开关时为 1。 */
    public static int particleFrequencyDivisor() {
        return enabled ? particleFrequencyDivisor : DEFAULT_PARTICLE_FREQUENCY_DIVISOR;
    }

    /**
     * 当前服务器 tick（用于节流器的时间基准）。
     *
     * <p>服务端未启动时返回 0；此时节流器会因为"上一次发送 tick = 0"而误判，
     * 但客户端/未启动阶段本来也不会有服务端发包，所以没有实际影响。
     */
    public static int currentTick() {
        var server = SRE.SERVER;
        return server == null ? 0 : server.getTickCount();
    }

    // ===== 全局服务单例 =====

    private static final OutboundTrafficMeter METER = new OutboundTrafficMeter();
    private static final TrafficBudgetGuard GUARD = new TrafficBudgetGuard(METER);
    private static final TrafficThrottle ACTION_BAR_THROTTLE = new TrafficThrottle();
    private static final TrafficThrottle TITLE_THROTTLE = new TrafficThrottle();
    private static final TrafficThrottle SUBTITLE_THROTTLE = new TrafficThrottle();
    private static final TrafficThrottle STATS_THROTTLE = new TrafficThrottle();
    private static final TrafficThrottle CCA_THROTTLE = new TrafficThrottle();

    /** 出站流量计量器。 */
    public static OutboundTrafficMeter meter() {
        return METER;
    }

    /** 带宽预算守护。 */
    public static TrafficBudgetGuard guard() {
        return GUARD;
    }

    /** ActionBar 节流器。 */
    public static TrafficThrottle actionBarThrottle() {
        return ACTION_BAR_THROTTLE;
    }

    /** 标题节流器。 */
    public static TrafficThrottle titleThrottle() {
        return TITLE_THROTTLE;
    }

    /** 字幕节流器。 */
    public static TrafficThrottle subtitleThrottle() {
        return SUBTITLE_THROTTLE;
    }

    /** 玩家统计快照节流器。 */
    public static TrafficThrottle statsThrottle() {
        return STATS_THROTTLE;
    }

    /** CCA 组件同步节流器。 */
    public static TrafficThrottle ccaThrottle() {
        return CCA_THROTTLE;
    }

    /** CCA 组件同步记录：(组件 identity, 玩家实体 id) → 上次同步的 tick。 */
    private static final Map<Long, Long> CCA_SYNC_TICKS = new ConcurrentHashMap<>();

    /**
     * CCA 组件同步的最小间隔判定。
     *
     * <p>CCA 的组件同步包写的是组件的<b>当前完整状态</b>（不是增量），因此跳过中间的
     * 若干次同步不会丢信息——客户端最终会拿到最新状态，只是滞后最多一个间隔。
     *
     * <p>间隔为 0（默认）或总开关关闭时一律放行，行为与优化前完全一致。
     *
     * @param componentKey 组件 key（用 identity 区分）
     * @param entityId     目标玩家的实体 id
     * @return true 表示允许本次同步
     */
    public static boolean allowCcaSync(Object componentKey, int entityId) {
        int interval = ccaSyncIntervalTicks();
        if (interval <= 0) {
            return true;
        }
        long key = (long) System.identityHashCode(componentKey) * 1000003L + entityId;
        int now = currentTick();
        Long last = CCA_SYNC_TICKS.get(key);
        if (last != null) {
            long elapsed = now - last;
            if (elapsed < interval) {
                return false;
            }
        }
        CCA_SYNC_TICKS.put(key, (long) now);
        return true;
    }
}
