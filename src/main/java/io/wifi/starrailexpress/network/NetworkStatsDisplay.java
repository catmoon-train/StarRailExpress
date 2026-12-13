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

package io.wifi.starrailexpress.network;
import io.wifi.utils.SreI18n;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 命令里展示网络统计的公共部分，服务端与客户端命令共用，保证两侧输出一致。
 */
public final class NetworkStatsDisplay {

    /** 排行的度量维度。 */
    public enum RankingMode {
        COUNT(SreI18n.tr("sre.auto.bfd2ac8b0ad5"), "count"),
        BYTES(SreI18n.tr("sre.auto.b9f0f4cd800a"), "bytes"),
        AVG_SIZE(SreI18n.tr("sre.auto.bf8611826bb6"), "avg_size");

        private final String label;
        private final String argument;

        RankingMode(String label, String argument) {
            this.label = label;
            this.argument = argument;
        }

        /** 中文标签，例如「平均包大小」。 */
        public String label() {
            return label;
        }

        /** 命令里使用的字面量，例如 {@code avg_size}。 */
        public String argument() {
            return argument;
        }
    }

    private NetworkStatsDisplay() {
    }

    /**
     * 生成某一方向、某一维度的排行文本行。
     *
     * @param outbound {@code true} 排本端发出的，{@code false} 排本端收到的
     */
    public static List<Component> rankingLines(NetworkStatistics stats, boolean outbound,
                                               RankingMode mode, int limit) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(SreI18n.tr("sre.auto.80ef04db84a0") + (outbound ? SreI18n.tr("sre.auto.bf09ef8b0619") : SreI18n.tr("sre.auto.15e9238b799e")) + SreI18n.tr("sre.auto.0da40656c6f9") + mode.label()
                + SreI18n.tr("sre.auto.05c00d86c13b") + limit + SreI18n.tr("sre.auto.8de95df7a8a5")).withStyle(ChatFormatting.BOLD));

        List<NetworkStatistics.PacketTypeStats> entries = switch (mode) {
            case COUNT -> stats.topBy(outbound, false, limit);
            case BYTES -> stats.topBy(outbound, true, limit);
            case AVG_SIZE -> stats.topByAverageSize(outbound, limit);
        };

        if (entries.isEmpty()) {
            lines.add(Component.literal(SreI18n.tr("sre.auto.029c536705ef")).withStyle(ChatFormatting.GRAY));
            return lines;
        }

        for (int i = 0; i < entries.size(); i++) {
            NetworkStatistics.PacketTypeStats entry = entries.get(i);
            PacketStats counters = outbound ? entry.getOutbound() : entry.getInbound();
            lines.add(Component.literal((i + 1) + ". " + entry.getId() + " — " + describe(counters, mode)));
        }
        return lines;
    }

    /** 以当前维度为主指标，并附带另外两个维度的数值，便于一次看清楚。 */
    private static String describe(PacketStats stats, RankingMode mode) {
        String count = stats.getCount() + SreI18n.tr("sre.auto.ebe1f697a55c");
        String total = stats.getTotalSize() + SreI18n.tr("sre.auto.06f6fa402828");
        String average = format(stats.getAverageSize()) + SreI18n.tr("sre.auto.f673b40272b7");
        return switch (mode) {
            case COUNT -> count + SreI18n.tr("sre.auto.23e0e2d95bdc") + total + SreI18n.tr("sre.auto.0fd52c1aaecc") + average + "）";
            case BYTES -> total + "（" + count + SreI18n.tr("sre.auto.0fd52c1aaecc") + average + "）";
            case AVG_SIZE -> average + "（" + count + SreI18n.tr("sre.auto.95fcb9ad68d2") + total + "）";
        };
    }

    /** 玩家维度的明细行：一份数据本就不大，直接把三个数值都列出来。 */
    public static Component typeLine(String packetId, PacketStats stats, String indent) {
        return Component.literal(indent + packetId + ": " + stats.getCount() + SreI18n.tr("sre.auto.a0fcf5374d03")
                + stats.getTotalSize() + SreI18n.tr("sre.auto.671511c7ccfa") + format(stats.getAverageSize()) + SreI18n.tr("sre.auto.f673b40272b7"));
    }

    // ------------------------------------------------------------------ HTTP / SQL 通道

    /**
     * HTTP 与 SQL 各自的汇总行，用在 {@code global} 末尾。通道没数据时也照常显示，
     * 以免看起来像统计丢了。
     */
    public static List<Component> channelSummaryLines(NetworkStatistics stats) {
        List<Component> lines = new ArrayList<>();
        for (TrafficChannel channel : TrafficChannel.values()) {
            lines.add(channelSummaryLine(channel, stats));
        }
        lines.add(Component.literal(SreI18n.tr("sre.auto.c52119f89dd5") + stats.getTotalBytes() + SreI18n.tr("sre.auto.06f6fa402828"))
                .withStyle(ChatFormatting.GRAY));
        return lines;
    }

    private static Component channelSummaryLine(TrafficChannel channel, NetworkStatistics stats) {
        ChannelTrafficStats traffic = channel.stats(stats);
        boolean recording = channel.isRecording(stats);
        String state = recording ? SreI18n.tr("sre.auto.a0277385ce6b") : SreI18n.tr("sre.auto.ea4a363d8fa5");
        String body = traffic.hasData()
                ? traffic.getOutboundCount() + SreI18n.tr("sre.auto.1d654875aebd") + traffic.getOutboundBytes()
                        + SreI18n.tr("sre.auto.e4d935ad6824") + traffic.getInboundBytes() + SreI18n.tr("sre.auto.06f6fa402828")
                : SreI18n.tr("sre.auto.21efd88b67a3");
        return Component.literal(channel.label() + ": " + state + " · " + body)
                .withStyle(recording ? ChatFormatting.GREEN : ChatFormatting.GRAY);
    }

    /**
     * 单条通道的明细：汇总 + 按字节倒序的端点排行。
     *
     * @param sideLabel 侧别，例如 {@code 服务端}
     * @param outbound  {@code true} 排本端发出的，{@code false} 排本端收到的
     */
    public static List<Component> channelDetailLines(TrafficChannel channel, NetworkStatistics stats,
                                                     String sideLabel, boolean outbound, int limit) {
        ChannelTrafficStats traffic = channel.stats(stats);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("=== " + channel.label() + SreI18n.tr("sre.auto.96d278b99bac") + sideLabel + ") ===")
                .withStyle(ChatFormatting.BOLD));

        if (outbound) {
            lines.add(Component.literal(SreI18n.tr("sre.auto.8c3cebac20bd") + traffic.getOutboundCount() + SreI18n.tr("sre.auto.954b6a764f51")
                    + traffic.getOutboundBytes() + SreI18n.tr("sre.auto.706af16c177c")
                    + format(traffic.getOutbound().getAverageSize()) + SreI18n.tr("sre.auto.cfcfaa3f15db")));
        } else {
            lines.add(Component.literal(SreI18n.tr("sre.auto.242be4318baf") + traffic.getInboundCount() + SreI18n.tr("sre.auto.954b6a764f51")
                    + traffic.getInboundBytes() + SreI18n.tr("sre.auto.706af16c177c")
                    + format(traffic.getInbound().getAverageSize()) + SreI18n.tr("sre.auto.cfcfaa3f15db")));
        }
        lines.add(Component.literal(SreI18n.tr("sre.auto.a399f9ac2533") + traffic.getEndpointCount() + SreI18n.tr("sre.auto.5d2af7d2aee5")).withStyle(ChatFormatting.GRAY));

        lines.add(Component.literal(SreI18n.tr("sre.auto.43637f829122") + (outbound ? SreI18n.tr("sre.auto.bf09ef8b0619") : SreI18n.tr("sre.auto.15e9238b799e")) + SreI18n.tr("sre.auto.fc70ee1bc75a")
                + limit + SreI18n.tr("sre.auto.1eec11be83d2")).withStyle(ChatFormatting.BOLD));

        List<Map.Entry<String, PacketStats>> entries = traffic.topEndpoints(outbound, true, limit);
        if (entries.isEmpty()) {
            lines.add(Component.literal(SreI18n.tr("sre.auto.70351d9c6c43")).withStyle(ChatFormatting.GRAY));
            return lines;
        }
        for (int i = 0; i < entries.size(); i++) {
            Map.Entry<String, PacketStats> entry = entries.get(i);
            PacketStats counters = entry.getValue();
            lines.add(Component.literal((i + 1) + ". " + entry.getKey() + " — "
                    + counters.getTotalSize() + SreI18n.tr("sre.auto.31e9d04fa799") + counters.getCount() + SreI18n.tr("sre.auto.d6935ce60653")
                    + format(counters.getAverageSize()) + SreI18n.tr("sre.auto.a5811b460f85")));
        }
        return lines;
    }

    /** 端点标签里 {@code {uuid}} / {@code {token}} 占位符的含义，跟在明细后面输出。 */
    public static Component endpointPlaceholderNote() {
        return Component.literal(SreI18n.tr("sre.auto.70bdd3d44fde")
                + SreI18n.tr("sre.auto.f37d0daca58e")).withStyle(ChatFormatting.GRAY);
    }

    public static String format(double value) {
        return String.format("%.2f", value);
    }
}
