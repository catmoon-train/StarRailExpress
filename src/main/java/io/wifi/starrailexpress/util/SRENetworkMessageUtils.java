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

package io.wifi.starrailexpress.util;

import io.wifi.starrailexpress.content.command.NarratorCommand;
import io.wifi.starrailexpress.network.packet.ShowCustomNewspaperPacket;
import io.wifi.starrailexpress.network.traffic.TrafficOptimization;
import io.wifi.starrailexpress.network.traffic.TrafficPriority;
import io.wifi.starrailexpress.network.traffic.TrafficThrottle;
import net.exmo.sre.subtitle.SubtitleCommand;
import net.exmo.sre.subtitle.SubtitleS2CPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.commands.BroadcastCommand;

import java.util.List;
import java.util.Optional;

public class SRENetworkMessageUtils {

    public static void sendNewspaper(ServerPlayer target,
            Component message, Optional<Component> title, Optional<Component> author) {
        ServerPlayNetworking.send(target,
                new ShowCustomNewspaperPacket(List.of(message), title, author));
    }

    public static void sendNewspaper(ServerPlayer target,
            List<Component> message, Optional<Component> title, Optional<Component> author) {
        ServerPlayNetworking.send(target,
                new ShowCustomNewspaperPacket(message, title, author));
    }

    public static void sendTitle(ServerPlayer target, Component message) {
        if (!allowThrottle(target, "title", TrafficOptimization.titleIntervalTicks())) {
            return;
        }
        target.connection.send(new ClientboundSetTitleTextPacket(message));
        TrafficOptimization.meter().recordVanillaPackets(1, 40);
    }

    public static void sendSubtitle(ServerPlayer target, Component message) {
        if (!allowThrottle(target, "subtitle", TrafficOptimization.subtitleIntervalTicks())) {
            return;
        }
        target.connection.send(new ClientboundSetSubtitleTextPacket(message));
        TrafficOptimization.meter().recordVanillaPackets(1, 40);
    }

    public static void sendTitleTime(ServerPlayer target, int fadeIn, int stay, int fadeOut) {
        if (!allowThrottle(target, "titletime", TrafficOptimization.titleIntervalTicks())) {
            return;
        }
        target.connection.send(new ClientboundSetTitlesAnimationPacket(fadeIn, stay, fadeOut));
        TrafficOptimization.meter().recordVanillaPackets(1, 20);
    }

    public static void sendBroadcast(ServerPlayer target, Component message) {
        BroadcastCommand.BroadcastMessage(target, message);
    }

    public static void sendNarrator(ServerPlayer target, Component message, boolean shouldInterrupt) {
        NarratorCommand.sendNarratorToPlayer(target, message, shouldInterrupt);
    }

    public static void sendActionbar(ServerPlayer target, Component message) {
        if (!allowThrottle(target, "actionbar", TrafficOptimization.actionBarIntervalTicks())) {
            return;
        }
        target.displayClientMessage(message, true);
        TrafficOptimization.meter().recordVanillaPackets(1, 50);
    }

    /**
     * 按「目标玩家 + 频道」做最小发送间隔节流。
     *
     * <p>间隔为 0（默认）或总开关关闭时一律放行，行为与优化前完全一致。
     * 带宽超预算时，装饰类消息会被额外暂停。
     *
     * @return true 表示允许发送
     */
    private static boolean allowThrottle(ServerPlayer target, String channel, int intervalTicks) {
        if (target == null) {
            return false;
        }
        if (TrafficOptimization.guard().shouldDrop(TrafficPriority.P2_DECORATIVE)) {
            return false;
        }
        if (intervalTicks <= 0) {
            return true;
        }
        String key = channel + ':' + target.getUUID();
        TrafficThrottle throttle = switch (channel) {
            case "title", "titletime" -> TrafficOptimization.titleThrottle();
            case "subtitle" -> TrafficOptimization.subtitleThrottle();
            default -> TrafficOptimization.actionBarThrottle();
        };
        if (!throttle.allow(key, intervalTicks)) {
            return false;
        }
        throttle.markSent(key);
        return true;
    }

    /** 简单发送字幕给单个玩家（CENTER 模式） */
    public static void sendCODSubtitleToPlayer(ServerPlayer player, Component mainText) {
        SubtitleCommand.sendToPlayer(player, mainText);
    }

    /** 发送 TOP 模式字幕给单个玩家（方便在任务系统中调用） */
    public static void sendCODSubtitleToPlayerTop(ServerPlayer player, Component mainText, Component subText,
            int durationTicks) {
        SubtitleCommand.sendToPlayerTop(player, mainText, subText, durationTicks);
    }

    /** 发送 BOTTOM 模式字幕给单个玩家 */
    public static void sendCODSubtitleToPlayerBottom(ServerPlayer player, Component mainText, Component subText,
            int durationTicks) {
        SubtitleCommand.sendToPlayerBottom(player, mainText, subText, durationTicks);
    }

    /** 发送字幕给单个玩家（完整参数） */
    public static void sendCODSubtitleToPlayer(ServerPlayer player, Component mainText, Component subText,
            int durationTicks, int color, boolean typewriter, int screenPosition) {
        SubtitleCommand.sendToPlayer(player, mainText, subText, durationTicks, color, typewriter, screenPosition);
    }

    /** 发送字幕给所有在线玩家（CENTER 模式） */
    public static void sendCODSubtitleToAll(Component mainText) {
        SubtitleCommand.sendToAll(mainText, Component.empty(), 100, 0xFFFFFFFF, false, SubtitleS2CPayload.POS_CENTER);
    }

    /** 发送字幕给所有在线玩家（完整参数） */
    public static void sendCODSubtitleToAll(Component mainText, Component subText,
            int durationTicks, int color, boolean typewriter, int screenPosition) {
        SubtitleCommand.sendToAll(mainText, subText, durationTicks, color, typewriter, screenPosition);
    }
}
