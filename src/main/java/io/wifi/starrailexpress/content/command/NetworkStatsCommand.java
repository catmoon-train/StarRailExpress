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

package io.wifi.starrailexpress.content.command;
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
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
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
 * 服务端网络统计命令 {@code /tmm:netstats}。
 *
 * <p>统计需要先 {@code start} 才会写入内存；{@code start} 会清空上一次的数据，开始新的统计会话。
 * 数据是本服务端的流量（本服发出与本服收到），导出到服务端运行目录下的 {@code netstats/}。
 * 客户端的对应命令是 {@code /tmm:netstatsc}。
 *
 * <p>除自定义载荷包外，还有 HTTP 与 SQL 两条通道各自统计，用 {@code http} / {@code sql}
 * 子命令独立 start/stop/show；主 {@code start} 会联动开启两条通道，{@code http stop} 之类可以单独停。
 */
public class NetworkStatsCommand {

    private static final int DEFAULT_RANKING_LIMIT = 10;
    private static final int DEFAULT_EXPORT_LIMIT = 200;
    private static final int MAX_LIMIT = 5000;
    /** 聊天里每个玩家最多列几种包类型，完整数据看导出文件。 */
    private static final int MAX_TYPES_PER_PLAYER = 8;

    private static final DateTimeFormatter TIME_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tmm:netstats")
                .requires(source -> source.hasPermission(2))
                .executes(NetworkStatsCommand::showGlobalStats)
                .then(Commands.literal("start").executes(NetworkStatsCommand::startRecording))
                .then(Commands.literal("stop").executes(NetworkStatsCommand::stopRecording))
                .then(Commands.literal("status").executes(NetworkStatsCommand::showStatus))
                .then(Commands.literal("reset").executes(NetworkStatsCommand::resetStats))
                .then(Commands.literal("global").executes(NetworkStatsCommand::showGlobalStats))
                .then(rankingBranch("rankings", null))
                .then(rankingBranch("outbound_rankings", Boolean.TRUE))
                .then(rankingBranch("inbound_rankings", Boolean.FALSE))
                // 旧名别名：原名里的 server/client 指的是包的方向，容易误解，保留仅为兼容。
                .then(rankingBranch("server_rankings", Boolean.TRUE))
                .then(rankingBranch("client_rankings", Boolean.FALSE))
                .then(Commands.literal("byplayer").executes(NetworkStatsCommand::showStatsByPlayer))
                .then(Commands.literal("player")
                        .executes(ctx -> showPlayerStats(ctx, ctx.getSource().getPlayer()))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> showPlayerStats(ctx, EntityArgument.getPlayer(ctx, "target")))))
                // HTTP / SQL 流量各成一条通道，能被单独 start/stop/show。
                .then(channelBranch(TrafficChannel.HTTP))
                .then(channelBranch(TrafficChannel.SQL))
                .then(Commands.literal("export")
                        .executes(ctx -> exportStats(ctx, DEFAULT_EXPORT_LIMIT))
                        .then(Commands.argument("limit", IntegerArgumentType.integer(1, MAX_LIMIT))
                                .executes(ctx -> exportStats(ctx,
                                        IntegerArgumentType.getInteger(ctx, "limit")))))
        );
    }

    private static NetworkStatistics stats() {
        return NetworkStatistics.getInstance();
    }

    private static void reply(CommandSourceStack source, Component message) {
        source.sendSuccess(() -> message, false);
    }

    // ------------------------------------------------------------------ 记录开关

    private static int startRecording(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        stats().startRecording();
        reply(source, Component.translatable("sre.auto.853893506859").withStyle(ChatFormatting.GREEN));
        reply(source, Component.translatable("sre.auto.e6fd46390994")
                .withStyle(ChatFormatting.GRAY));
        reply(source, Component.translatable("sre.auto.d92b2c2a586a")
                .withStyle(ChatFormatting.GRAY));
        reply(source, Component.translatable("sre.auto.11e3f4bd2d2d").withStyle(ChatFormatting.GRAY));
        return 1;
    }

    private static int stopRecording(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        NetworkStatistics stats = stats();
        // 主 stop 联动三项，只要有一项在记录就算「停到了东西」。
        boolean wasRecording = stats.isRecording() || stats.isHttpRecording() || stats.isSqlRecording();
        stats.stopRecording();
        reply(source, (wasRecording
                ? Component.translatable("sre.auto.586ccaf6b811")
                : Component.translatable("sre.auto.da04c5ad2a6e"))
                .withStyle(wasRecording ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        return 1;
    }

    private static int resetStats(CommandContext<CommandSourceStack> context) {
        stats().resetStats();
        reply(context.getSource(), Component.translatable("sre.auto.0cd380046fdc").withStyle(ChatFormatting.YELLOW));
        return 1;
    }

    private static int showStatus(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        NetworkStatistics stats = stats();

        reply(source, Component.translatable("sre.auto.f76a93f84cda").withStyle(ChatFormatting.BOLD));
        reply(source, Component.translatable("sre.auto.16e1eae96df8")
                .append(stats.isRecording() ? Component.translatable("sre.auto.0a60ac8f02cc")
                        : Component.translatable("sre.auto.c9744f45e76d"))
                .withStyle(stats.isRecording() ? ChatFormatting.GREEN : ChatFormatting.RED));
        long startedAt = stats.getRecordingStartedAt();
        reply(source, Component.translatable("sre.auto.8259b388110e")
                .append(startedAt > 0L ? Component.literal(formatTime(startedAt))
                        : Component.translatable("sre.auto.c5a0acc99859")));
        reply(source, Component.translatable("sre.auto.ca120c9a8db2").append(String.valueOf(stats.getTrackedTypeCount())));
        reply(source, Component.translatable("sre.auto.e0d7420204e6").append(String.valueOf(stats.getMeasuredSizeCount())).append(Component.translatable("sre.auto.a667104d30bc")).append(String.valueOf(stats.getFallbackSizeCount())).append(Component.translatable("sre.auto.ebe1f697a55c")));
        for (TrafficChannel channel : TrafficChannel.values()) {
            reply(source, Component.literal(channel.label())
                    .append(Component.translatable("sre.auto.d05cd02fc224"))
                    .append(channel.isRecording(stats) ? Component.translatable("sre.auto.0a60ac8f02cc")
                            : Component.translatable("sre.auto.c9744f45e76d"))
                    .append(Component.translatable("sre.auto.1493271b49c6"))
                    .append(String.valueOf(channel.stats(stats).getOutboundCount()))
                    .append(Component.translatable("sre.auto.95410f85b8e2"))
                    .withStyle(channel.isRecording(stats) ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
        reply(source, Component.translatable("sre.auto.11169a932454").append(String.valueOf(NetworkStatsExporter.exportDirectory())));
        return 1;
    }

    // ------------------------------------------------------------------ 展示

    private static int showGlobalStats(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        NetworkStatistics stats = stats();

        reply(source, Component.translatable("sre.auto.476d60a62706").withStyle(ChatFormatting.BOLD));
        reply(source, Component.translatable("sre.auto.16e1eae96df8")
                .append(stats.isRecording() ? Component.translatable("sre.auto.0a60ac8f02cc")
                        : Component.translatable("sre.auto.c9744f45e76d"))
                .withStyle(stats.isRecording() ? ChatFormatting.GREEN : ChatFormatting.RED));
        reply(source, Component.translatable("sre.auto.b443b30a370f").append(String.valueOf(stats.getOutboundPackets())).append(Component.translatable("sre.auto.38be9d71bd30")).append(String.valueOf(stats.getOutboundBytes())).append(Component.translatable("sre.auto.06f6fa402828")));
        reply(source, Component.translatable("sre.auto.de8329d6e609").append(String.valueOf(stats.getInboundPackets())).append(Component.translatable("sre.auto.38be9d71bd30")).append(String.valueOf(stats.getInboundBytes())).append(Component.translatable("sre.auto.06f6fa402828")));
        reply(source, Component.translatable("sre.auto.ed856e7cfa4a").append(String.valueOf(NetworkStatsDisplay.format(stats.getAveragePacketSize()))).append(Component.translatable("sre.auto.06f6fa402828")));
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
    private static LiteralArgumentBuilder<CommandSourceStack> rankingBranch(String name,
                                                                           @Nullable Boolean outbound) {
        LiteralArgumentBuilder<CommandSourceStack> branch = Commands.literal(name)
                .executes(ctx -> showRankings(ctx, DEFAULT_RANKING_LIMIT, outbound, RankingMode.COUNT));
        for (RankingMode mode : RankingMode.values()) {
            branch.then(Commands.literal(mode.argument())
                    .executes(ctx -> showRankings(ctx, DEFAULT_RANKING_LIMIT, outbound, mode))
                    .then(Commands.argument("limit", IntegerArgumentType.integer(1, MAX_LIMIT))
                            .executes(ctx -> showRankings(ctx,
                                    IntegerArgumentType.getInteger(ctx, "limit"), outbound, mode))));
        }
        branch.then(Commands.argument("limit", IntegerArgumentType.integer(1, MAX_LIMIT))
                .executes(ctx -> showRankings(ctx,
                        IntegerArgumentType.getInteger(ctx, "limit"), outbound, RankingMode.COUNT)));
        return branch;
    }

    private static int showRankings(CommandContext<CommandSourceStack> context, int limit,
                                    @Nullable Boolean outbound, RankingMode mode) {
        CommandSourceStack source = context.getSource();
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
    private static LiteralArgumentBuilder<CommandSourceStack> channelBranch(TrafficChannel channel) {
        return Commands.literal(channel.argument())
                .executes(ctx -> showChannel(ctx, channel, DEFAULT_RANKING_LIMIT, null))
                .then(Commands.literal("start").executes(ctx -> startChannel(ctx, channel)))
                .then(Commands.literal("stop").executes(ctx -> stopChannel(ctx, channel)))
                .then(Commands.literal("status").executes(ctx -> showChannelStatus(ctx, channel)))
                .then(Commands.literal("reset").executes(ctx -> resetChannel(ctx, channel)))
                .then(channelShowBranch(channel));
    }

    /** {@code show [outbound|inbound] [limit]}：不带方向时收发两个排行都打印。 */
    private static LiteralArgumentBuilder<CommandSourceStack> channelShowBranch(TrafficChannel channel) {
        LiteralArgumentBuilder<CommandSourceStack> show = Commands.literal("show")
                .executes(ctx -> showChannel(ctx, channel, DEFAULT_RANKING_LIMIT, null));
        show.then(directionBranch(channel, "outbound", Boolean.TRUE));
        show.then(directionBranch(channel, "inbound", Boolean.FALSE));
        show.then(Commands.argument("limit", IntegerArgumentType.integer(1, MAX_LIMIT))
                .executes(ctx -> showChannel(ctx, channel,
                        IntegerArgumentType.getInteger(ctx, "limit"), null)));
        return show;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> directionBranch(TrafficChannel channel,
                                                                             String name,
                                                                             boolean outbound) {
        return Commands.literal(name)
                .executes(ctx -> showChannel(ctx, channel, DEFAULT_RANKING_LIMIT, outbound))
                .then(Commands.argument("limit", IntegerArgumentType.integer(1, MAX_LIMIT))
                        .executes(ctx -> showChannel(ctx, channel,
                                IntegerArgumentType.getInteger(ctx, "limit"), outbound)));
    }

    private static int startChannel(CommandContext<CommandSourceStack> context, TrafficChannel channel) {
        CommandSourceStack source = context.getSource();
        channel.start(stats());
        reply(source, Component.translatable("sre.auto.33db5e9987cd").append(String.valueOf(channel.label())).append(Component.translatable("sre.auto.ea97ddd5c3c6"))
                .withStyle(ChatFormatting.GREEN));
        reply(source, Component.translatable("sre.auto.cbf1cbaf77e7").append(String.valueOf(channel.argument())).append(Component.translatable("sre.auto.486ca6bff8c7"))
                .withStyle(ChatFormatting.GRAY));
        reply(source, Component.literal(channel.scopeNote(true)).withStyle(ChatFormatting.GRAY));
        return 1;
    }

    private static int stopChannel(CommandContext<CommandSourceStack> context, TrafficChannel channel) {
        CommandSourceStack source = context.getSource();
        boolean wasRecording = channel.isRecording(stats());
        channel.stop(stats());
        reply(source, (wasRecording
                ? Component.translatable("sre.auto.e3cc7f9a7eac").append(channel.label())
                        .append(Component.translatable("sre.auto.df5b654d9896"))
                : Component.literal(channel.label()).append(Component.translatable("sre.auto.ab1e199ee838")))
                .withStyle(wasRecording ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        return 1;
    }

    private static int resetChannel(CommandContext<CommandSourceStack> context, TrafficChannel channel) {
        channel.reset(stats());
        reply(context.getSource(), Component.translatable("sre.auto.d50da4ebd738").append(String.valueOf(channel.label())).append(Component.translatable("sre.auto.a9cf9aa8f54f"))
                .withStyle(ChatFormatting.YELLOW));
        return 1;
    }

    private static int showChannelStatus(CommandContext<CommandSourceStack> context, TrafficChannel channel) {
        CommandSourceStack source = context.getSource();
        NetworkStatistics stats = stats();
        ChannelTrafficStats traffic = channel.stats(stats);
        boolean recording = channel.isRecording(stats);

        reply(source, Component.literal("=== ").append(String.valueOf(channel.label())).append(Component.translatable("sre.auto.98580b2fb8b0"))
                .withStyle(ChatFormatting.BOLD));
        reply(source, Component.translatable("sre.auto.16e1eae96df8")
                .append(recording ? Component.translatable("sre.auto.0a60ac8f02cc")
                        : Component.translatable("sre.auto.c9744f45e76d"))
                .withStyle(recording ? ChatFormatting.GREEN : ChatFormatting.RED));
        long startedAt = channel.recordingStartedAt(stats);
        reply(source, Component.translatable("sre.auto.8259b388110e")
                .append(startedAt > 0L ? Component.literal(formatTime(startedAt))
                        : Component.translatable("sre.auto.c5a0acc99859")));
        reply(source, Component.translatable("sre.auto.a6466d85b1b6").append(String.valueOf(traffic.getOutboundCount())));
        reply(source, Component.translatable("sre.auto.2546d12462c9").append(String.valueOf(traffic.getOutboundBytes())).append(Component.translatable("sre.auto.09e40fc2184f")).append(String.valueOf(traffic.getInboundBytes())));
        reply(source, Component.translatable("sre.auto.33eeae879075").append(String.valueOf(traffic.getEndpointCount())));
        reply(source, Component.literal(channel.scopeNote(true)).withStyle(ChatFormatting.GRAY));
        return 1;
    }

    private static int showChannel(CommandContext<CommandSourceStack> context, TrafficChannel channel,
                                   int limit, @Nullable Boolean outbound) {
        CommandSourceStack source = context.getSource();
        NetworkStatistics stats = stats();

        if (outbound == null || outbound) {
            NetworkStatsDisplay.channelDetailLines(channel, stats, SreI18n.tr("sre.auto.55abea2d610b"), true, limit)
                    .forEach(line -> reply(source, line));
        }
        if (outbound == null || !outbound) {
            NetworkStatsDisplay.channelDetailLines(channel, stats, SreI18n.tr("sre.auto.55abea2d610b"), false, limit)
                    .forEach(line -> reply(source, line));
        }
        reply(source, NetworkStatsDisplay.endpointPlaceholderNote());
        return 1;
    }

    private static int showStatsByPlayer(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        Map<String, PlayerPacketStats> all = stats().getPlayerStats();

        reply(source, Component.translatable("sre.auto.a57808effa97").withStyle(ChatFormatting.BOLD));
        if (all.isEmpty()) {
            reply(source, Component.translatable("sre.auto.ed535d3d5b25").withStyle(ChatFormatting.GRAY));
            return 1;
        }

        for (Map.Entry<String, PlayerPacketStats> entry : all.entrySet()) {
            PlayerPacketStats playerStats = entry.getValue();
            reply(source, Component.translatable("sre.auto.2ab57ba361be").append(String.valueOf(entry.getKey())).withStyle(ChatFormatting.YELLOW));
            reply(source, Component.translatable("sre.auto.956ed7d91220").append(String.valueOf(playerStats.getOutboundPackets())).append(Component.translatable("sre.auto.38be9d71bd30")).append(String.valueOf(playerStats.getOutboundBytes())).append(Component.translatable("sre.auto.06f6fa402828")));
            reply(source, Component.translatable("sre.auto.85f898a1a01d").append(String.valueOf(playerStats.getInboundPackets())).append(Component.translatable("sre.auto.38be9d71bd30")).append(String.valueOf(playerStats.getInboundBytes())).append(Component.translatable("sre.auto.06f6fa402828")));
            for (Map.Entry<String, PacketStats> typeEntry : topTypes(playerStats.getPacketTypeStats())) {
                reply(source, NetworkStatsDisplay.typeLine(typeEntry.getKey(), typeEntry.getValue(), "    "));
            }
        }
        return 1;
    }

    private static int showPlayerStats(CommandContext<CommandSourceStack> context, @Nullable ServerPlayer target) {
        CommandSourceStack source = context.getSource();
        if (target == null) {
            source.sendFailure(Component.translatable("sre.auto.68a49cb034df"));
            return 0;
        }

        PlayerPacketStats playerStats = stats().getPlayerStats().get(target.getName().getString());
        if (playerStats == null) {
            reply(source, Component.translatable("sre.auto.2be5fba93fb7").append(String.valueOf(target.getName().getString())).append(Component.translatable("sre.auto.8f03a8272890"))
                    .withStyle(ChatFormatting.GRAY));
            return 1;
        }

        reply(source, Component.translatable("sre.auto.305e45a8e518").append(String.valueOf(target.getName().getString())).append(Component.translatable("sre.auto.29254b253e1f"))
                .withStyle(ChatFormatting.BOLD));
        reply(source, Component.translatable("sre.auto.8c3cebac20bd").append(String.valueOf(playerStats.getOutboundPackets())).append(Component.translatable("sre.auto.38be9d71bd30")).append(String.valueOf(playerStats.getOutboundBytes())).append(Component.translatable("sre.auto.06f6fa402828")));
        reply(source, Component.translatable("sre.auto.242be4318baf").append(String.valueOf(playerStats.getInboundPackets())).append(Component.translatable("sre.auto.38be9d71bd30")).append(String.valueOf(playerStats.getInboundBytes())).append(Component.translatable("sre.auto.06f6fa402828")));
        for (Map.Entry<String, PacketStats> typeEntry : topTypes(playerStats.getPacketTypeStats())) {
            reply(source, NetworkStatsDisplay.typeLine(typeEntry.getKey(), typeEntry.getValue(), "  "));
        }
        return 1;
    }

    // ------------------------------------------------------------------ 导出

    private static int exportStats(CommandContext<CommandSourceStack> context, int limit) {
        CommandSourceStack source = context.getSource();
        try {
            Path file = NetworkStatsExporter.export(stats(), limit);
            reply(source, Component.translatable("sre.auto.7c0a857ca985").withStyle(ChatFormatting.GREEN)
                    .append(Component.literal(file.toAbsolutePath().toString()).withStyle(ChatFormatting.WHITE)));
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.translatable("sre.auto.a0f17f4dfa1d").append(String.valueOf(e.getMessage())));
            return 0;
        }
    }

    // ------------------------------------------------------------------ 工具

    /** 取玩家按包类型统计里计数最高的若干项。 */
    private static List<Map.Entry<String, PacketStats>> topTypes(Map<String, PacketStats> typeStats) {
        List<Map.Entry<String, PacketStats>> entries = new ArrayList<>(typeStats.entrySet());
        entries.sort(Comparator.comparingLong((Map.Entry<String, PacketStats> e) -> e.getValue().getCount()).reversed());
        return entries.size() > MAX_TYPES_PER_PLAYER ? entries.subList(0, MAX_TYPES_PER_PLAYER) : entries;
    }

    private static String formatTime(long epochMillis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneId.systemDefault()).format(TIME_STAMP);
    }
}
