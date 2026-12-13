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
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.SREConfig;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicBoolean;

/** 流量优化总门面：热路径仅读 volatile 字段，总开关关闭时零额外序列化或节流损耗。 */
public final class TrafficOptimization {

    private static final Logger LOGGER = LoggerFactory.getLogger("SRE/Traffic");

    public static final int DEFAULT_BROADCAST_RANGE = 64;
    public static final int DEFAULT_PARTICLE_RANGE = 64;
    public static final int DEFAULT_PARTICLE_SEND_RANGE = 0;
    public static final int DEFAULT_ACTION_BAR_INTERVAL = 0;
    public static final int DEFAULT_TITLE_INTERVAL = 0;
    public static final int DEFAULT_CCA_SYNC_INTERVAL = 0;
    public static final int DEFAULT_STATS_SYNC_INTERVAL = 0;
    /** 隐藏药水状态由源头变更即时广播，关闭优化时稳态保活默认 40 tick。 */
    public static final int DEFAULT_EFFECT_SYNC_INTERVAL = 40;
    public static final int DEFAULT_VOICE_EFFECT_INTERVAL = 40;
    public static final int EFFECT_SYNC_MIN_INTERVAL = 5;
    public static final int EFFECT_SYNC_MAX_INTERVAL = 600;
    public static final int DEFAULT_VIEW_DISTANCE = 0;
    public static final int DEFAULT_SIMULATION_DISTANCE = 0;
    public static final int DEFAULT_BANDWIDTH_BUDGET_KBPS = 0;
    /** 优化前 ArsonistOverviewChunks.MAX_SNAPSHOTS 原值为 512。 */
    public static final int DEFAULT_CHUNK_PREVIEW_LIMIT = 512;
    public static final int DEFAULT_SETTLEMENT_FRAGMENTS = 2;
    public static final int DEFAULT_PARTICLE_FREQUENCY_DIVISOR = 1;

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
    private static volatile @Nullable MinecraftServer activeServer;

    private static final OutboundTrafficMeter METER = new OutboundTrafficMeter();
    private static final TrafficBudgetGuard GUARD = new TrafficBudgetGuard(METER);
    private static final CcaSyncCoalescer CCA_COALESCER = new CcaSyncCoalescer();
    private static final UiMessageCoalescer UI_COALESCER = new UiMessageCoalescer();
    private static final AtomicBoolean HOOKS_REGISTERED = new AtomicBoolean(false);

    private TrafficOptimization() {
    }

    public static void registerLifecycleHooks() {
        if (!HOOKS_REGISTERED.compareAndSet(false, true)) {
            return;
        }
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            HiddenEffectBroadcaster.tick(server);
            CCA_COALESCER.tick(server);
            UI_COALESCER.tick(server);
        });
        EntityTrackingEvents.START_TRACKING.register(HiddenEffectBroadcaster::onStartTracking);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            HiddenEffectBroadcaster.onPlayerDisconnect(handler.player);
            if (handler.player != null) {
                CCA_COALESCER.onPlayerDisconnect(handler.player.getUUID());
                UI_COALESCER.onPlayerDisconnect(handler.player.getUUID());
            }
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> activeServer = server);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            activeServer = null;
            HiddenEffectBroadcaster.clear();
            CCA_COALESCER.clear();
            UI_COALESCER.clear();
            METER.reset();
        });
    }

    public static void attachServer(@Nullable MinecraftServer server) {
        activeServer = server;
    }

    public static void reload() {
        try {
            SREConfig config = SREConfig.instance();
            if (config == null) {
                return;
            }
            applySnapshot(
                    config.trafficOptimizationEnabled,
                    config.trafficBroadcastRange,
                    config.trafficParticleRange,
                    config.trafficParticleSendRange,
                    config.trafficActionBarIntervalTicks,
                    config.trafficTitleIntervalTicks,
                    config.trafficSubtitleIntervalTicks,
                    config.trafficCcaSyncIntervalTicks,
                    config.trafficStatsSyncIntervalTicks,
                    config.trafficVoiceEffectIntervalTicks,
                    config.trafficViewDistance,
                    config.trafficSimulationDistance,
                    config.trafficBandwidthBudgetKbps,
                    config.trafficChunkPreviewLimit,
                    config.trafficEffectSyncIntervalTicks,
                    config.trafficSettlementFragmentsPerTick,
                    config.trafficParticleFrequencyDivisor);
            if (enabled) {
                LOGGER.info("[流量优化] 已启用：广播半径={} 粒子裁剪半径={} 粒子频率除数={} ActionBar间隔={} 标题/字幕间隔={} "
                                + SreI18n.tr("sre.auto.c080681c726c")
                                + SreI18n.tr("sre.auto.120454ba609c"),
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

    static void applySnapshot(
            boolean isEnabled,
            int cfgBroadcastRange,
            int cfgParticleRange,
            int cfgParticleSendRange,
            int cfgActionBarInterval,
            int cfgTitleInterval,
            int cfgSubtitleInterval,
            int cfgCcaSyncInterval,
            int cfgStatsSyncInterval,
            int cfgVoiceEffectInterval,
            int cfgViewDistance,
            int cfgSimulationDistance,
            int cfgBandwidthBudgetKbps,
            int cfgChunkPreviewLimit,
            int cfgEffectSyncInterval,
            int cfgSettlementFragments,
            int cfgParticleDivisor) {
        enabled = isEnabled;
        broadcastRange = positiveOr(cfgBroadcastRange, DEFAULT_BROADCAST_RANGE);
        particleRange = positiveOr(cfgParticleRange, DEFAULT_PARTICLE_RANGE);
        particleSendRange = Math.max(0, cfgParticleSendRange);
        actionBarIntervalTicks = Math.max(0, cfgActionBarInterval);
        titleIntervalTicks = Math.max(0, cfgTitleInterval);
        subtitleIntervalTicks = Math.max(0, cfgSubtitleInterval);
        ccaSyncIntervalTicks = Math.max(0, cfgCcaSyncInterval);
        statsSyncIntervalTicks = Math.max(0, cfgStatsSyncInterval);
        voiceEffectIntervalTicks = clampInterval(positiveOr(cfgVoiceEffectInterval, 10));
        viewDistance = Math.max(0, cfgViewDistance);
        simulationDistance = Math.max(0, cfgSimulationDistance);
        bandwidthBudgetKbps = Math.max(0, cfgBandwidthBudgetKbps);
        chunkPreviewLimit = positiveOr(cfgChunkPreviewLimit, DEFAULT_CHUNK_PREVIEW_LIMIT);
        effectSyncIntervalTicks = clampInterval(positiveOr(cfgEffectSyncInterval, 10));
        settlementFragmentsPerTick = Math.max(1, cfgSettlementFragments);
        particleFrequencyDivisor = Math.max(1, cfgParticleDivisor);

        if (!isMeteringActive()) {
            METER.reset();
        }
        MinecraftServer server = activeServer;
        if (server != null) {
            server.execute(() -> {
                CCA_COALESCER.tick(server);
                UI_COALESCER.tick(server);
            });
        }
    }

    static void resetForTest() {
        enabled = false;
        broadcastRange = DEFAULT_BROADCAST_RANGE;
        particleRange = DEFAULT_PARTICLE_RANGE;
        particleSendRange = DEFAULT_PARTICLE_SEND_RANGE;
        actionBarIntervalTicks = DEFAULT_ACTION_BAR_INTERVAL;
        titleIntervalTicks = DEFAULT_TITLE_INTERVAL;
        subtitleIntervalTicks = DEFAULT_TITLE_INTERVAL;
        ccaSyncIntervalTicks = DEFAULT_CCA_SYNC_INTERVAL;
        statsSyncIntervalTicks = DEFAULT_STATS_SYNC_INTERVAL;
        voiceEffectIntervalTicks = DEFAULT_VOICE_EFFECT_INTERVAL;
        viewDistance = DEFAULT_VIEW_DISTANCE;
        simulationDistance = DEFAULT_SIMULATION_DISTANCE;
        bandwidthBudgetKbps = DEFAULT_BANDWIDTH_BUDGET_KBPS;
        chunkPreviewLimit = DEFAULT_CHUNK_PREVIEW_LIMIT;
        effectSyncIntervalTicks = DEFAULT_EFFECT_SYNC_INTERVAL;
        settlementFragmentsPerTick = DEFAULT_SETTLEMENT_FRAGMENTS;
        particleFrequencyDivisor = DEFAULT_PARTICLE_FREQUENCY_DIVISOR;
        CCA_COALESCER.clear();
        UI_COALESCER.clear();
        METER.reset();
    }

    private static int positiveOr(int value, int fallback) {
        return value > 0 ? value : fallback;
    }

    private static int clampInterval(int value) {
        return Math.max(EFFECT_SYNC_MIN_INTERVAL, Math.min(EFFECT_SYNC_MAX_INTERVAL, value));
    }

    public static boolean enabled() {
        return enabled;
    }

    public static boolean isMeteringActive() {
        return enabled && bandwidthBudgetKbps > 0;
    }

    public static int broadcastRange() {
        return enabled ? broadcastRange : DEFAULT_BROADCAST_RANGE;
    }

    public static int particleRange() {
        return enabled ? particleRange : DEFAULT_PARTICLE_RANGE;
    }

    public static int particleSendRange() {
        return enabled ? particleSendRange : DEFAULT_PARTICLE_SEND_RANGE;
    }

    public static int actionBarIntervalTicks() {
        return enabled ? actionBarIntervalTicks : DEFAULT_ACTION_BAR_INTERVAL;
    }

    public static int titleIntervalTicks() {
        return enabled ? titleIntervalTicks : DEFAULT_TITLE_INTERVAL;
    }

    public static int subtitleIntervalTicks() {
        return enabled ? subtitleIntervalTicks : DEFAULT_TITLE_INTERVAL;
    }

    public static int ccaSyncIntervalTicks() {
        return enabled ? ccaSyncIntervalTicks : DEFAULT_CCA_SYNC_INTERVAL;
    }

    public static int statsSyncIntervalTicks() {
        return enabled ? statsSyncIntervalTicks : DEFAULT_STATS_SYNC_INTERVAL;
    }

    public static int voiceEffectIntervalTicks() {
        return enabled ? voiceEffectIntervalTicks : DEFAULT_VOICE_EFFECT_INTERVAL;
    }

    public static int viewDistance() {
        return enabled ? viewDistance : DEFAULT_VIEW_DISTANCE;
    }

    public static int simulationDistance() {
        return enabled ? simulationDistance : DEFAULT_SIMULATION_DISTANCE;
    }

    public static int bandwidthBudgetKbps() {
        return enabled ? bandwidthBudgetKbps : DEFAULT_BANDWIDTH_BUDGET_KBPS;
    }

    public static int chunkPreviewLimit() {
        return enabled ? chunkPreviewLimit : DEFAULT_CHUNK_PREVIEW_LIMIT;
    }

    public static int effectSyncIntervalTicks() {
        return enabled ? effectSyncIntervalTicks : DEFAULT_EFFECT_SYNC_INTERVAL;
    }

    public static int effectSyncDurationTicks() {
        return effectSyncDurationTicks(effectSyncIntervalTicks());
    }

    public static int effectSyncDurationTicks(int intervalTicks) {
        return Math.max(240, Math.min(2400, Math.max(EFFECT_SYNC_MIN_INTERVAL, intervalTicks) * 4));
    }

    public static int settlementFragmentsPerTick() {
        return enabled ? settlementFragmentsPerTick : DEFAULT_SETTLEMENT_FRAGMENTS;
    }

    public static int particleFrequencyDivisor() {
        return enabled ? particleFrequencyDivisor : DEFAULT_PARTICLE_FREQUENCY_DIVISOR;
    }

    public static int currentTick() {
        MinecraftServer server = activeServer;
        return server == null ? 0 : server.getTickCount();
    }

    public static OutboundTrafficMeter meter() {
        return METER;
    }

    public static TrafficBudgetGuard guard() {
        return GUARD;
    }

    public static CcaSyncCoalescer ccaCoalescer() {
        return CCA_COALESCER;
    }

    public static UiMessageCoalescer uiCoalescer() {
        return UI_COALESCER;
    }
}
