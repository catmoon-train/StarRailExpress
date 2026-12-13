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

package io.wifi.starrailexpress.client.command;
import io.wifi.utils.SreI18n;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.wifi.starrailexpress.network.ChannelTrafficStats;
import io.wifi.starrailexpress.network.NetworkStatsDisplay;
import io.wifi.starrailexpress.network.NetworkStatsDisplay.RankingMode;
import io.wifi.starrailexpress.network.NetworkStatsExporter;
import io.wifi.starrailexpress.network.NetworkStatistics;
import io.wifi.starrailexpress.network.PacketStats;
import io.wifi.starrailexpress.network.PlayerPacketStats;
import io.wifi.starrailexpress.network.TrafficChannel;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 客户端网络统计命令 {@code /tmm:netstatsc}。
 *
 * <p>统计的是客户端这一侧看到的流量（本客户端发出与本客户端收到），数据存在客户端本地，
 * 导出到客户端运行目录（{@code .minecraft}）下的 {@code netstats/}。服务端的对应命令是
 * {@code /tmm:netstats}，两侧的 {@code start}/{@code stop} 互不影响。
 *
 * <p>客户端命令没有权限体系，因此不加 {@code requires} 判断。
 *
 * <p>除自定义载荷包外，还有 HTTP 与 SQL 两条通道各自统计，用 {@code http} / {@code sql}
 * 子命令独立 start/stop/show；主 {@code start} 会联动开启两条通道，{@code http stop} 之类可以单独停。
 */
public class NetworkStatsClientCommand {

    private static final int DEFAULT_RANKING_LIMIT = 10;
    private static final int DEFAULT_EXPORT_LIMIT = 200;
    private static final int MAX_LIMIT = 5000;
    private static final int MAX_TYPES_PER_PLAYER = 8;

    private static final DateTimeFormatter TIME_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                register(dispatcher));
    }

    public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        dispatcher.register(ClientCommandManager.literal("tmm:netstatsc")
                .executes(NetworkStatsClientCommand::showGlobalStats)
                .then(ClientCommandManager.literal("start").executes(NetworkStatsClientCommand::startRecording))
                .then(ClientCommandManager.literal("stop").executes(NetworkStatsClientCommand::stopRecording))
                .then(ClientCommandManager.literal("status").executes(NetworkStatsClientCommand::showStatus))
                .then(ClientCommandManager.literal("reset").executes(NetworkStatsClientCommand::resetStats))
                .then(ClientCommandManager.literal("global").executes(NetworkStatsClientCommand::showGlobalStats))
                .then(rankingBranch("rankings", null))
                .then(rankingBranch("outbound_rankings", Boolean.TRUE))
                .then(rankingBranch("inbound_rankings", Boolean.FALSE))
                .then(ClientCommandManager.literal("byplayer").executes(NetworkStatsClientCommand::showStatsByPlayer))
                .then(ClientCommandManager.literal("player").executes(NetworkStatsClientCommand::showPlayerStats))
                // HTTP / SQL 流量各成一条通道，能被单独 start/stop/show。
                .then(channelBranch(TrafficChannel.HTTP))
                .then(channelBranch(TrafficChannel.SQL))
                .then(ClientCommandManager.literal("export")
                        .executes(ctx -> exportStats(ctx, DEFAULT_EXPORT_LIMIT))
                        .then(ClientCommandManager.argument("limit", IntegerArgumentType.integer(1, MAX_LIMIT))
                                .executes(ctx -> exportStats(ctx,
                                        IntegerArgumentType.getInteger(ctx, "limit")))))
        );
    }

    private static NetworkStatistics stats() {
        return NetworkStatistics.getClientInstance();
    }

    private static void reply(FabricClientCommandSource source, Component message) {
        source.sendFeedback(message);
    }

    private static void hint(FabricClientCommandSource source, Component message) {
        source.sendFeedback(message.copy().withStyle(ChatFormatting.GRAY));
    }

    // ------------------------------------------------------------------ 记录开关

    private static int startRecording(CommandContext<FabricClientCommandSource> context) {
        FabricClientCommandSource source = context.getSource();
        stats().startRecording();
        reply(source, Component.literal(SreI18n.tr("sre.auto.8f19fedcb375"))
                .withStyle(ChatFormatting.GREEN));
        hint(source, Component.literal(SreI18n.tr("sre.auto.e6fd46390994")));
        hint(source, Component.literal(SreI18n.tr("sre.auto.766a43493f5b")));
        hint(source, Component.literal(SreI18n.tr("sre.auto.0de3c7af843e")));
        return 1;
    }

    private static int stopRecording(CommandContext<FabricClientCommandSource> context) {
        FabricClientCommandSource source = context.getSource();
        NetworkStatistics stats = stats();
        // 主 stop 联动三项，只要有一项在记录就算「停到了东西」。
        boolean wasRecording = stats.isRecording() || stats.isHttpRecording() || stats.isSqlRecording();
        stats.stopRecording();
        reply(source, Component.literal(wasRecording
                ? SreI18n.tr("sre.auto.586ccaf6b811")
                : SreI18n.tr("sre.auto.da04c5ad2a6e")).withStyle(wasRecording ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        return 1;
    }

    private static int resetStats(CommandContext<FabricClientCommandSource> context) {
        stats().resetStats();
        reply(context.getSource(), Component.literal(SreI18n.tr("sre.auto.c134fb156396"))
                .withStyle(ChatFormatting.YELLOW));
        return 1;
    }

    private static int showStatus(CommandContext<FabricClientCommandSource> context) {
        FabricClientCommandSource source = context.getSource();
        NetworkStatistics stats = stats();

        reply(source, Component.literal(SreI18n.tr("sre.auto.91d76921d2f3")).withStyle(ChatFormatting.BOLD));
        reply(source, Component.literal(SreI18n.tr("sre.auto.16e1eae96df8") + (stats.isRecording() ? SreI18n.tr("sre.auto.0a60ac8f02cc") : SreI18n.tr("sre.auto.c9744f45e76d")))
                .withStyle(stats.isRecording() ? ChatFormatting.GREEN : ChatFormatting.RED));
        long startedAt = stats.getRecordingStartedAt();
        reply(source, Component.literal(SreI18n.tr("sre.auto.8259b388110e")
                + (startedAt > 0L ? formatTime(startedAt) : SreI18n.tr("sre.auto.c5a0acc99859"))));
        reply(source, Component.literal(SreI18n.tr("sre.auto.ca120c9a8db2") + stats.getTrackedTypeCount()));
        reply(source, Component.literal(SreI18n.tr("sre.auto.e0d7420204e6") + stats.getMeasuredSizeCount()
                + SreI18n.tr("sre.auto.a667104d30bc") + stats.getFallbackSizeCount() + SreI18n.tr("sre.auto.ebe1f697a55c")));
        for (TrafficChannel channel : TrafficChannel.values()) {
            reply(source, Component.literal(channel.label() + SreI18n.tr("sre.auto.d05cd02fc224")
                    + (channel.isRecording(stats) ? SreI18n.tr("sre.auto.0a60ac8f02cc") : SreI18n.tr("sre.auto.c9744f45e76d"))
                    + SreI18n.tr("sre.auto.1493271b49c6") + channel.stats(stats).getOutboundCount() + SreI18n.tr("sre.auto.95410f85b8e2"))
                    .withStyle(channel.isRecording(stats) ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
        reply(source, Component.literal(SreI18n.tr("sre.auto.11169a932454") + NetworkStatsExporter.exportDirectory()));
        return 1;
    }

    // ------------------------------------------------------------------ 展示

    private static int showGlobalStats(CommandContext<FabricClientCommandSource> context) {
        FabricClientCommandSource source = context.getSource();
        NetworkStatistics stats = stats();

        reply(source, Component.literal(SreI18n.tr("sre.auto.b61daa78d13f")).withStyle(ChatFormatting.BOLD));
        reply(source, Component.literal(SreI18n.tr("sre.auto.16e1eae96df8") + (stats.isRecording() ? SreI18n.tr("sre.auto.0a60ac8f02cc") : SreI18n.tr("sre.auto.c9744f45e76d")))
                .withStyle(stats.isRecording() ? ChatFormatting.GREEN : ChatFormatting.RED));
        reply(source, Component.literal(SreI18n.tr("sre.auto.b443b30a370f") + stats.getOutboundPackets() + SreI18n.tr("sre.auto.38be9d71bd30")
                + stats.getOutboundBytes() + SreI18n.tr("sre.auto.06f6fa402828")));
        reply(source, Component.literal(SreI18n.tr("sre.auto.de8329d6e609") + stats.getInboundPackets() + SreI18n.tr("sre.auto.38be9d71bd30")
                + stats.getInboundBytes() + SreI18n.tr("sre.auto.06f6fa402828")));
        reply(source, Component.literal(SreI18n.tr("sre.auto.ed856e7cfa4a") + NetworkStatsDisplay.format(stats.getAveragePacketSize()) + SreI18n.tr("sre.auto.06f6fa402828")));
        NetworkStatsDisplay.channelSummaryLines(stats).forEach(line -> reply(source, line));
        return 1;
    }

    /**
     * 构造一条排行分支：{@code <名字> [count|bytes|avg_size] [limit]}。
     *
     * <p>不带维度时默认按包数量；{@code <名字> <limit>} 这种旧写法也仍然有效。
     *
     * @param outbound {@code null} 表示分支同时显示收发两个方向
     */
    private static LiteralArgumentBuilder<FabricClientCommandSource> rankingBranch(String name,
                                                                                  @Nullable Boolean outbound) {
        LiteralArgumentBuilder<FabricClientCommandSource> branch = ClientCommandManager.literal(name)
                .executes(ctx -> showRankings(ctx, DEFAULT_RANKING_LIMIT, outbound, RankingMode.COUNT));
        for (RankingMode mode : RankingMode.values()) {
            branch.then(ClientCommandManager.literal(mode.argument())
                    .executes(ctx -> showRankings(ctx, DEFAULT_RANKING_LIMIT, outbound, mode))
                    .then(ClientCommandManager.argument("limit", IntegerArgumentType.integer(1, MAX_LIMIT))
                            .executes(ctx -> showRankings(ctx,
                                    IntegerArgumentType.getInteger(ctx, "limit"), outbound, mode))));
        }
        branch.then(ClientCommandManager.argument("limit", IntegerArgumentType.integer(1, MAX_LIMIT))
                .executes(ctx -> showRankings(ctx,
                        IntegerArgumentType.getInteger(ctx, "limit"), outbound, RankingMode.COUNT)));
        return branch;
    }

    private static int showRankings(CommandContext<FabricClientCommandSource> context, int limit,
                                    @Nullable Boolean outbound, RankingMode mode) {
        FabricClientCommandSource source = context.getSource();
        NetworkStatistics stats = stats();

        if (outbound == null || outbound) {
            NetworkStatsDisplay.rankingLines(stats, true, mode, limit)
                    .forEach(line -> reply(source, line));
        }
        if (outbound == null || !outbound) {
            NetworkStatsDisplay.rankingLines(stats, false, mode, limit)
                    .forEach(line -> reply(source, line));
        }
        return 1;
    }

    // ------------------------------------------------------------------ HTTP / SQL 通道

    /** 构造 {@code http} / {@code sql} 分支：{@code <通道> [start|stop|status|reset|show]}。 */
    private static LiteralArgumentBuilder<FabricClientCommandSource> channelBranch(TrafficChannel channel) {
        return ClientCommandManager.literal(channel.argument())
                .executes(ctx -> showChannel(ctx, channel, DEFAULT_RANKING_LIMIT, null))
                .then(ClientCommandManager.literal("start").executes(ctx -> startChannel(ctx, channel)))
                .then(ClientCommandManager.literal("stop").executes(ctx -> stopChannel(ctx, channel)))
                .then(ClientCommandManager.literal("status").executes(ctx -> showChannelStatus(ctx, channel)))
                .then(ClientCommandManager.literal("reset").executes(ctx -> resetChannel(ctx, channel)))
                .then(channelShowBranch(channel));
    }

    /** {@code show [outbound|inbound] [limit]}：不带方向时收发两个排行都打印。 */
    private static LiteralArgumentBuilder<FabricClientCommandSource> channelShowBranch(TrafficChannel channel) {
        LiteralArgumentBuilder<FabricClientCommandSource> show = ClientCommandManager.literal("show")
                .executes(ctx -> showChannel(ctx, channel, DEFAULT_RANKING_LIMIT, null));
        show.then(directionBranch(channel, "outbound", Boolean.TRUE));
        show.then(directionBranch(channel, "inbound", Boolean.FALSE));
        show.then(ClientCommandManager.argument("limit", IntegerArgumentType.integer(1, MAX_LIMIT))
                .executes(ctx -> showChannel(ctx, channel,
                        IntegerArgumentType.getInteger(ctx, "limit"), null)));
        return show;
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> directionBranch(TrafficChannel channel,
                                                                                    String name,
                                                                                    boolean outbound) {
        return ClientCommandManager.literal(name)
                .executes(ctx -> showChannel(ctx, channel, DEFAULT_RANKING_LIMIT, outbound))
                .then(ClientCommandManager.argument("limit", IntegerArgumentType.integer(1, MAX_LIMIT))
                        .executes(ctx -> showChannel(ctx, channel,
                                IntegerArgumentType.getInteger(ctx, "limit"), outbound)));
    }

    private static int startChannel(CommandContext<FabricClientCommandSource> context, TrafficChannel channel) {
        FabricClientCommandSource source = context.getSource();
        channel.start(stats());
        reply(source, Component.literal(SreI18n.tr("sre.auto.33db5e9987cd") + channel.label() + SreI18n.tr("sre.auto.ea97ddd5c3c6"))
                .withStyle(ChatFormatting.GREEN));
        hint(source, Component.literal(SreI18n.tr("sre.auto.bcd78022bb8d") + channel.argument() + SreI18n.tr("sre.auto.486ca6bff8c7")));
        hint(source, Component.literal(channel.scopeNote(false)));
        return 1;
    }

    private static int stopChannel(CommandContext<FabricClientCommandSource> context, TrafficChannel channel) {
        FabricClientCommandSource source = context.getSource();
        boolean wasRecording = channel.isRecording(stats());
        channel.stop(stats());
        reply(source, Component.literal(wasRecording
                ? SreI18n.tr("sre.auto.e3cc7f9a7eac") + channel.label() + SreI18n.tr("sre.auto.df5b654d9896")
                : channel.label() + SreI18n.tr("sre.auto.ab1e199ee838"))
                .withStyle(wasRecording ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        return 1;
    }

    private static int resetChannel(CommandContext<FabricClientCommandSource> context, TrafficChannel channel) {
        channel.reset(stats());
        reply(context.getSource(), Component.literal(SreI18n.tr("sre.auto.d50da4ebd738") + channel.label() + SreI18n.tr("sre.auto.a9cf9aa8f54f"))
                .withStyle(ChatFormatting.YELLOW));
        return 1;
    }

    private static int showChannelStatus(CommandContext<FabricClientCommandSource> context, TrafficChannel channel) {
        FabricClientCommandSource source = context.getSource();
        NetworkStatistics stats = stats();
        ChannelTrafficStats traffic = channel.stats(stats);
        boolean recording = channel.isRecording(stats);

        reply(source, Component.literal("=== " + channel.label() + SreI18n.tr("sre.auto.c021b23f6ece"))
                .withStyle(ChatFormatting.BOLD));
        reply(source, Component.literal(SreI18n.tr("sre.auto.16e1eae96df8") + (recording ? SreI18n.tr("sre.auto.0a60ac8f02cc") : SreI18n.tr("sre.auto.c9744f45e76d")))
                .withStyle(recording ? ChatFormatting.GREEN : ChatFormatting.RED));
        long startedAt = channel.recordingStartedAt(stats);
        reply(source, Component.literal(SreI18n.tr("sre.auto.8259b388110e") + (startedAt > 0L ? formatTime(startedAt) : SreI18n.tr("sre.auto.c5a0acc99859"))));
        reply(source, Component.literal(SreI18n.tr("sre.auto.a6466d85b1b6") + traffic.getOutboundCount()));
        reply(source, Component.literal(SreI18n.tr("sre.auto.2546d12462c9") + traffic.getOutboundBytes()
                + SreI18n.tr("sre.auto.09e40fc2184f") + traffic.getInboundBytes()));
        reply(source, Component.literal(SreI18n.tr("sre.auto.33eeae879075") + traffic.getEndpointCount()));
        hint(source, Component.literal(channel.scopeNote(false)));
        return 1;
    }

    private static int showChannel(CommandContext<FabricClientCommandSource> context, TrafficChannel channel,
                                   int limit, @Nullable Boolean outbound) {
        FabricClientCommandSource source = context.getSource();
        NetworkStatistics stats = stats();

        if (outbound == null || outbound) {
            NetworkStatsDisplay.channelDetailLines(channel, stats, SreI18n.tr("sre.auto.efc6882b4eb7"), true, limit)
                    .forEach(line -> reply(source, line));
        }
        if (outbound == null || !outbound) {
            NetworkStatsDisplay.channelDetailLines(channel, stats, SreI18n.tr("sre.auto.efc6882b4eb7"), false, limit)
                    .forEach(line -> reply(source, line));
        }
        hint(source, NetworkStatsDisplay.endpointPlaceholderNote());
        return 1;
    }

    private static int showStatsByPlayer(CommandContext<FabricClientCommandSource> context) {
        FabricClientCommandSource source = context.getSource();
        Map<String, PlayerPacketStats> all = stats().getPlayerStats();

        reply(source, Component.literal(SreI18n.tr("sre.auto.e7900a3045a9")).withStyle(ChatFormatting.BOLD));
        if (all.isEmpty()) {
            hint(source, Component.literal(SreI18n.tr("sre.auto.ed535d3d5b25")));
            return 1;
        }
        for (Map.Entry<String, PlayerPacketStats> entry : all.entrySet()) {
            PlayerPacketStats playerStats = entry.getValue();
            reply(source, Component.literal(SreI18n.tr("sre.auto.2ab57ba361be") + entry.getKey()).withStyle(ChatFormatting.YELLOW));
            reply(source, Component.literal(SreI18n.tr("sre.auto.956ed7d91220") + playerStats.getOutboundPackets() + SreI18n.tr("sre.auto.38be9d71bd30")
                    + playerStats.getOutboundBytes() + SreI18n.tr("sre.auto.06f6fa402828")));
            reply(source, Component.literal(SreI18n.tr("sre.auto.85f898a1a01d") + playerStats.getInboundPackets() + SreI18n.tr("sre.auto.38be9d71bd30")
                    + playerStats.getInboundBytes() + SreI18n.tr("sre.auto.06f6fa402828")));
            for (Map.Entry<String, PacketStats> typeEntry : topTypes(playerStats.getPacketTypeStats())) {
                reply(source, NetworkStatsDisplay.typeLine(typeEntry.getKey(), typeEntry.getValue(), "    "));
            }
        }
        return 1;
    }

    /** 客户端只认识本地玩家，因此这个子命令固定展示本地玩家的统计。 */
    private static int showPlayerStats(CommandContext<FabricClientCommandSource> context) {
        FabricClientCommandSource source = context.getSource();
        NetworkStatistics stats = stats();

        Player localPlayer = stats.getLocalPlayer();
        if (localPlayer == null) {
            hint(source, Component.literal(SreI18n.tr("sre.auto.f9eddc2eb012")));
            return 1;
        }
        String name = localPlayer.getName().getString();

        PlayerPacketStats playerStats = stats.getPlayerStats().get(name);
        if (playerStats == null) {
            hint(source, Component.literal(SreI18n.tr("sre.auto.d3ac582f5ee9") + name + SreI18n.tr("sre.auto.8f03a8272890")));
            return 1;
        }

        reply(source, Component.literal(SreI18n.tr("sre.auto.305e45a8e518") + name + SreI18n.tr("sre.auto.c20fffd67290")).withStyle(ChatFormatting.BOLD));
        reply(source, Component.literal(SreI18n.tr("sre.auto.8c3cebac20bd") + playerStats.getOutboundPackets() + SreI18n.tr("sre.auto.38be9d71bd30")
                + playerStats.getOutboundBytes() + SreI18n.tr("sre.auto.06f6fa402828")));
        reply(source, Component.literal(SreI18n.tr("sre.auto.242be4318baf") + playerStats.getInboundPackets() + SreI18n.tr("sre.auto.38be9d71bd30")
                + playerStats.getInboundBytes() + SreI18n.tr("sre.auto.06f6fa402828")));
        for (Map.Entry<String, PacketStats> typeEntry : topTypes(playerStats.getPacketTypeStats())) {
            reply(source, NetworkStatsDisplay.typeLine(typeEntry.getKey(), typeEntry.getValue(), "  "));
        }
        return 1;
    }

    // ------------------------------------------------------------------ 导出

    private static int exportStats(CommandContext<FabricClientCommandSource> context, int limit) {
        FabricClientCommandSource source = context.getSource();
        try {
            Path file = NetworkStatsExporter.export(stats(), limit);
            reply(source, Component.literal(SreI18n.tr("sre.auto.7c0a857ca985")).withStyle(ChatFormatting.GREEN)
                    .append(Component.literal(file.toAbsolutePath().toString()).withStyle(ChatFormatting.WHITE)));
            return 1;
        } catch (Exception e) {
            source.sendError(Component.literal(SreI18n.tr("sre.auto.a0f17f4dfa1d") + e.getMessage()));
            return 0;
        }
    }

    // ------------------------------------------------------------------ 工具

    private static List<Map.Entry<String, PacketStats>> topTypes(Map<String, PacketStats> typeStats) {
        List<Map.Entry<String, PacketStats>> entries = new ArrayList<>(typeStats.entrySet());
        entries.sort(Comparator.comparingLong((Map.Entry<String, PacketStats> e) -> e.getValue().getCount()).reversed());
        return entries.size() > MAX_TYPES_PER_PLAYER ? entries.subList(0, MAX_TYPES_PER_PLAYER) : entries;
    }

    private static String formatTime(long epochMillis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault()).format(TIME_STAMP);
    }
}
