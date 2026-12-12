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

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;

/** UI 消息（ActionBar / Title / Subtitle）的无损尾沿合并器：冷却内保留最新一条并在到期时补发。 */
public final class UiMessageCoalescer {

    public enum Channel {
        ACTIONBAR,
        TITLE,
        SUBTITLE
    }

    record ChannelKey(UUID playerUuid, Channel channel) {
    }

    static final class SentState {
        long tick;
        Object lastContent;

        SentState(long tick, Object lastContent) {
            this.tick = tick;
            this.lastContent = lastContent;
        }
    }

    static final class PendingMessage {
        long flushAtTick;
        final Object content;
        final Runnable sendAction;

        PendingMessage(long flushAtTick, Object content, Runnable sendAction) {
            this.flushAtTick = flushAtTick;
            this.content = content;
            this.sendAction = sendAction;
        }
    }

    record TitleTimeSpec(int fadeIn, int stay, int fadeOut) {
    }

    private static final long PURGE_INTERVAL_TICKS = 200L;
    private static final long TICK_ROLLBACK_THRESHOLD = 12_000L;

    private final Map<ChannelKey, SentState> lastSent = new HashMap<>();
    private final Map<ChannelKey, PendingMessage> pending = new LinkedHashMap<>();
    private final Map<UUID, PendingMessage> pendingTitleTime = new HashMap<>();
    private long lastPurgeTick = Long.MIN_VALUE;

    public void sendActionbar(ServerPlayer target, Component message) {
        if (target == null || message == null || target.hasDisconnected()) {
            return;
        }
        int interval = TrafficOptimization.actionBarIntervalTicks();
        MinecraftServer server = target.getServer();
        if (interval <= 0 || server == null || !server.isSameThread()) {
            dispatchActionbar(target, message);
            return;
        }
        submitCore(
                target.getUUID(),
                Channel.ACTIONBAR,
                message,
                server.getTickCount(),
                interval,
                () -> {
                    if (!target.hasDisconnected()) {
                        dispatchActionbar(target, message);
                    }
                });
    }

    public void sendTitle(ServerPlayer target, Component message) {
        if (target == null || message == null || target.hasDisconnected()) {
            return;
        }
        int interval = TrafficOptimization.titleIntervalTicks();
        MinecraftServer server = target.getServer();
        if (interval <= 0 || server == null || !server.isSameThread()) {
            flushPendingTitleTime(target.getUUID());
            dispatchTitle(target, message);
            return;
        }
        UUID uuid = target.getUUID();
        submitCore(
                uuid,
                Channel.TITLE,
                message,
                server.getTickCount(),
                interval,
                () -> {
                    if (!target.hasDisconnected()) {
                        flushPendingTitleTime(uuid);
                        dispatchTitle(target, message);
                    }
                });
    }

    public void sendSubtitle(ServerPlayer target, Component message) {
        if (target == null || message == null || target.hasDisconnected()) {
            return;
        }
        int interval = TrafficOptimization.subtitleIntervalTicks();
        MinecraftServer server = target.getServer();
        if (interval <= 0 || server == null || !server.isSameThread()) {
            dispatchSubtitle(target, message);
            return;
        }
        submitCore(
                target.getUUID(),
                Channel.SUBTITLE,
                message,
                server.getTickCount(),
                interval,
                () -> {
                    if (!target.hasDisconnected()) {
                        dispatchSubtitle(target, message);
                    }
                });
    }

    public void sendTitleTime(ServerPlayer target, int fadeIn, int stay, int fadeOut) {
        if (target == null || target.hasDisconnected()) {
            return;
        }
        int interval = TrafficOptimization.titleIntervalTicks();
        MinecraftServer server = target.getServer();
        if (interval <= 0 || server == null || !server.isSameThread()) {
            pendingTitleTime.remove(target.getUUID());
            dispatchTitleTime(target, fadeIn, stay, fadeOut);
            return;
        }
        submitTitleTimeCore(
                target.getUUID(),
                fadeIn,
                stay,
                fadeOut,
                server.getTickCount(),
                interval,
                () -> {
                    if (!target.hasDisconnected()) {
                        dispatchTitleTime(target, fadeIn, stay, fadeOut);
                    }
                });
    }

    void submitCore(
            UUID playerUuid,
            Channel channel,
            Object content,
            long nowTick,
            int interval,
            Runnable sendAction) {
        if (interval <= 0) {
            if (channel == Channel.TITLE) {
                flushPendingTitleTime(playerUuid);
            }
            sendAction.run();
            return;
        }
        ChannelKey key = new ChannelKey(playerUuid, channel);
        SentState sent = lastSent.get(key);
        if (sent == null || nowTick < sent.tick || nowTick - sent.tick >= interval) {
            pending.remove(key);
            if (channel == Channel.TITLE) {
                flushPendingTitleTime(playerUuid);
            }
            lastSent.put(key, new SentState(nowTick, content));
            sendAction.run();
            return;
        }

        // 冷却窗口内如果新内容和刚发出的一致且无旧 pending，直接跳过无意义重复包
        if (!pending.containsKey(key) && Objects.equals(content, sent.lastContent)) {
            return;
        }
        pending.put(key, new PendingMessage(sent.tick + interval, content, sendAction));
    }

    void submitTitleTimeCore(
            UUID playerUuid,
            int fadeIn,
            int stay,
            int fadeOut,
            long nowTick,
            int titleInterval,
            Runnable sendAction) {
        if (titleInterval <= 0) {
            pendingTitleTime.remove(playerUuid);
            sendAction.run();
            return;
        }
        ChannelKey titleKey = new ChannelKey(playerUuid, Channel.TITLE);
        SentState titleSent = lastSent.get(titleKey);
        boolean inTitleCooldown = titleSent != null && nowTick >= titleSent.tick && nowTick - titleSent.tick < titleInterval;
        if (pending.containsKey(titleKey) || inTitleCooldown) {
            long flushAt = titleSent != null ? titleSent.tick + titleInterval : nowTick;
            pendingTitleTime.put(playerUuid, new PendingMessage(
                    flushAt, new TitleTimeSpec(fadeIn, stay, fadeOut), sendAction));
            return;
        }
        pendingTitleTime.remove(playerUuid);
        sendAction.run();
    }

    private void flushPendingTitleTime(UUID playerUuid) {
        PendingMessage queued = pendingTitleTime.remove(playerUuid);
        if (queued != null) {
            queued.sendAction.run();
        }
    }

    public void tick(MinecraftServer server) {
        if (server == null) {
            return;
        }
        tickCore(
                server.getTickCount(),
                TrafficOptimization.actionBarIntervalTicks(),
                TrafficOptimization.titleIntervalTicks(),
                TrafficOptimization.subtitleIntervalTicks());
    }

    public void flushAll(MinecraftServer server) {
        if (server == null) {
            return;
        }
        tickCore(server.getTickCount(), 0, 0, 0);
    }

    void tickCore(long nowTick, int actionBarInterval, int titleInterval, int subtitleInterval) {
        if (!pending.isEmpty()) {
            List<Map.Entry<ChannelKey, PendingMessage>> due = null;
            Iterator<Map.Entry<ChannelKey, PendingMessage>> it = pending.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<ChannelKey, PendingMessage> entry = it.next();
                int chInterval = intervalFor(entry.getKey().channel(), actionBarInterval, titleInterval, subtitleInterval);
                long flushAt = entry.getValue().flushAtTick;
                if (chInterval <= 0 || nowTick >= flushAt || flushAt - nowTick > TICK_ROLLBACK_THRESHOLD) {
                    if (due == null) {
                        due = new ArrayList<>();
                    }
                    due.add(entry);
                    it.remove();
                }
            }
            if (due != null) {
                for (Map.Entry<ChannelKey, PendingMessage> entry : due) {
                    ChannelKey key = entry.getKey();
                    PendingMessage msg = entry.getValue();
                    if (key.channel() == Channel.TITLE) {
                        flushPendingTitleTime(key.playerUuid());
                    }
                    lastSent.put(key, new SentState(nowTick, msg.content));
                    msg.sendAction.run();
                }
            }
        }

        // 若只发送了 TitleTime 而后续没有紧跟 Title，在标题窗口到期后仍保证发出去避免永久丢失
        if (!pendingTitleTime.isEmpty()) {
            Iterator<Map.Entry<UUID, PendingMessage>> it = pendingTitleTime.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, PendingMessage> entry = it.next();
                ChannelKey titleKey = new ChannelKey(entry.getKey(), Channel.TITLE);
                if (pending.containsKey(titleKey)) {
                    continue;
                }
                long flushAt = entry.getValue().flushAtTick;
                if (titleInterval <= 0 || nowTick >= flushAt || flushAt - nowTick > TICK_ROLLBACK_THRESHOLD) {
                    it.remove();
                    entry.getValue().sendAction.run();
                }
            }
        }

        if (lastPurgeTick == Long.MIN_VALUE || nowTick < lastPurgeTick || nowTick - lastPurgeTick >= PURGE_INTERVAL_TICKS) {
            lastPurgeTick = nowTick;
            if (!lastSent.isEmpty()) {
                int maxInterval = Math.max(actionBarInterval, Math.max(titleInterval, subtitleInterval));
                long retain = Math.max(PURGE_INTERVAL_TICKS, maxInterval * 4L);
                lastSent.entrySet().removeIf(entry -> {
                    long sent = entry.getValue().tick;
                    return (nowTick < sent || nowTick - sent > retain) && !pending.containsKey(entry.getKey());
                });
            }
        }
    }

    private static int intervalFor(Channel ch, int actionBarInterval, int titleInterval, int subtitleInterval) {
        return switch (ch) {
            case ACTIONBAR -> actionBarInterval;
            case TITLE -> titleInterval;
            case SUBTITLE -> subtitleInterval;
        };
    }

    private static void dispatchActionbar(ServerPlayer target, Component message) {
        target.displayClientMessage(message, true);
        if (TrafficOptimization.isMeteringActive()) {
            TrafficOptimization.meter().recordVanillaPackets(1, 50);
        }
    }

    private static void dispatchTitle(ServerPlayer target, Component message) {
        target.connection.send(new ClientboundSetTitleTextPacket(message));
        if (TrafficOptimization.isMeteringActive()) {
            TrafficOptimization.meter().recordVanillaPackets(1, 40);
        }
    }

    private static void dispatchSubtitle(ServerPlayer target, Component message) {
        target.connection.send(new ClientboundSetSubtitleTextPacket(message));
        if (TrafficOptimization.isMeteringActive()) {
            TrafficOptimization.meter().recordVanillaPackets(1, 40);
        }
    }

    private static void dispatchTitleTime(ServerPlayer target, int fadeIn, int stay, int fadeOut) {
        target.connection.send(new ClientboundSetTitlesAnimationPacket(fadeIn, stay, fadeOut));
        if (TrafficOptimization.isMeteringActive()) {
            TrafficOptimization.meter().recordVanillaPackets(1, 20);
        }
    }

    public void onPlayerDisconnect(UUID playerUuid) {
        if (playerUuid == null) {
            return;
        }
        pending.keySet().removeIf(k -> k.playerUuid().equals(playerUuid));
        lastSent.keySet().removeIf(k -> k.playerUuid().equals(playerUuid));
        pendingTitleTime.remove(playerUuid);
    }

    public void clear() {
        pending.clear();
        lastSent.clear();
        pendingTitleTime.clear();
        lastPurgeTick = Long.MIN_VALUE;
    }

    int pendingSize() {
        return pending.size();
    }
}
